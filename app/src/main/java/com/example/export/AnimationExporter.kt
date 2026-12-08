package com.example.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.local.AnimationProjectEntity
import com.example.data.local.BitmapFileStore
import com.example.data.local.FrameWithLayers
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ExportFormat(val label: String, val mimeType: String, val extension: String) {
  MP4("MP4 Video", "video/mp4", "mp4"),
  GIF("Animated GIF", "image/gif", "gif"),
}

enum class SocialShareTarget(val label: String, val packageNames: List<String>) {
  SYSTEM_SHARE("Share Anywhere", emptyList()),
  WHATSAPP("WhatsApp", listOf("com.whatsapp")),
  INSTAGRAM("Instagram", listOf("com.instagram.android")),
  TIKTOK("TikTok", listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")),
  YOUTUBE("YouTube", listOf("com.google.android.youtube")),
}

data class ExportResult(
  val file: File,
  val contentUri: Uri,
  val galleryUri: Uri?,
  val format: ExportFormat,
  val totalFramesRendered: Int,
)

class AnimationExporter(
  private val context: Context,
  private val bitmapStore: BitmapFileStore,
) {
  suspend fun exportProject(
    project: AnimationProjectEntity,
    frames: List<FrameWithLayers>,
    format: ExportFormat,
    onProgress: (renderedFrames: Int, totalFrames: Int) -> Unit,
  ): ExportResult =
    withContext(Dispatchers.IO) {
      val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
      val safeName =
        project.title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "framecraft" }
      val outFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.${format.extension}")

      val totalPlaybackFrames = frames.sumOf { it.frame.holdCount.coerceAtLeast(1) }
      if (format == ExportFormat.MP4) {
        encodeMp4(project, frames, outFile, totalPlaybackFrames, onProgress)
      } else {
        encodeGif(project, frames, outFile, totalPlaybackFrames, onProgress)
      }

      val shareUri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      val galleryUri = runCatching { saveToGallery(outFile, format) }.getOrNull()

      ExportResult(
        file = outFile,
        contentUri = shareUri,
        galleryUri = galleryUri,
        format = format,
        totalFramesRendered = totalPlaybackFrames,
      )
    }

  private fun encodeMp4(
    project: AnimationProjectEntity,
    frames: List<FrameWithLayers>,
    outFile: File,
    totalPlaybackFrames: Int,
    onProgress: (Int, Int) -> Unit,
  ) {
    val width = (project.canvasWidth and 1.inv()).coerceAtLeast(2)
    val height = (project.canvasHeight and 1.inv()).coerceAtLeast(2)
    val fps = project.fps.coerceIn(1, 60)
    val frameDurationUs = 1_000_000L / fps

    val mediaFormat =
      MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
        setInteger(
          MediaFormat.KEY_COLOR_FORMAT,
          MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
        )
        setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
      }

    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    encoder.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val inputSurface = encoder.createInputSurface()
    encoder.start()

    val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val bufferInfo = MediaCodec.BufferInfo()
    var trackIndex = -1
    var muxerStarted = false
    var emittedPtsIndex = 0L

    fun drainEncoder(endOfStream: Boolean) {
      if (endOfStream) encoder.signalEndOfInputStream()
      while (true) {
        val status = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
        if (status == MediaCodec.INFO_TRY_AGAIN_LATER) {
          if (!endOfStream) break
        } else if (status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          if (!muxerStarted) {
            trackIndex = muxer.addTrack(encoder.outputFormat)
            muxer.start()
            muxerStarted = true
          }
        } else if (status >= 0) {
          val encoded = encoder.getOutputBuffer(status)
          if (encoded != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0) {
            if (!muxerStarted) {
              trackIndex = muxer.addTrack(encoder.outputFormat)
              muxer.start()
              muxerStarted = true
            }
            encoded.position(bufferInfo.offset)
            encoded.limit(bufferInfo.offset + bufferInfo.size)
            bufferInfo.presentationTimeUs = emittedPtsIndex * frameDurationUs
            emittedPtsIndex++
            muxer.writeSampleData(trackIndex, encoded, bufferInfo)
          }
          encoder.releaseOutputBuffer(status, false)
          if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
        }
      }
    }

    try {
      var rendered = 0
      val destRect = RectF(0f, 0f, width.toFloat(), height.toFloat())
      for (fwl in frames) {
        val bmp =
          bitmapStore.compositeFrameBitmap(
            project.canvasWidth,
            project.canvasHeight,
            project.backgroundColorArgb,
            fwl.layers,
          )
        val repeats = fwl.frame.holdCount.coerceAtLeast(1)
        repeat(repeats) {
          val canvas = inputSurface.lockCanvas(null)
          try {
            canvas.drawBitmap(bmp, null, destRect, null)
          } finally {
            inputSurface.unlockCanvasAndPost(canvas)
          }
          drainEncoder(false)
          rendered++
          onProgress(rendered, totalPlaybackFrames)
        }
        bmp.recycle()
      }
      drainEncoder(true)
    } finally {
      runCatching { encoder.stop() }
      runCatching { encoder.release() }
      runCatching { inputSurface.release() }
      if (muxerStarted) {
        runCatching { muxer.stop() }
      }
      runCatching { muxer.release() }
    }
  }

  private fun encodeGif(
    project: AnimationProjectEntity,
    frames: List<FrameWithLayers>,
    outFile: File,
    totalPlaybackFrames: Int,
    onProgress: (Int, Int) -> Unit,
  ) {
    val maxGifDim = 480f
    val scale = min(maxGifDim / project.canvasWidth, maxGifDim / project.canvasHeight).coerceAtMost(1f)
    val gifW = (project.canvasWidth * scale).toInt().coerceAtLeast(64)
    val gifH = (project.canvasHeight * scale).toInt().coerceAtLeast(64)
    val fps = project.fps.coerceIn(1, 60)

    val encoder = Gif89aEncoder(gifW, gifH, loopForever = true)
    BufferedOutputStream(FileOutputStream(outFile)).use { out ->
      encoder.writeHeader(out)
      var rendered = 0
      for (fwl in frames) {
        val full =
          bitmapStore.compositeFrameBitmap(
            project.canvasWidth,
            project.canvasHeight,
            project.backgroundColorArgb,
            fwl.layers,
          )
        val scaled =
          if (full.width == gifW && full.height == gifH) full
          else Bitmap.createScaledBitmap(full, gifW, gifH, true).also { full.recycle() }

        val repeats = fwl.frame.holdCount.coerceAtLeast(1)
        val delayCs = ((100f * repeats) / fps).roundToInt().coerceIn(2, 6000)
        encoder.writeFrame(out, scaled, delayCs)
        scaled.recycle()
        rendered += repeats
        onProgress(rendered, totalPlaybackFrames)
      }
      encoder.writeTrailer(out)
      out.flush()
    }
  }

  private fun saveToGallery(file: File, format: ExportFormat): Uri? {
    val resolver = context.contentResolver
    val values =
      ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
        put(MediaStore.MediaColumns.MIME_TYPE, format.mimeType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val rel =
            if (format == ExportFormat.MP4) "${Environment.DIRECTORY_MOVIES}/FrameCraft"
            else "${Environment.DIRECTORY_PICTURES}/FrameCraft"
          put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
          put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
      }
    val collection =
      if (format == ExportFormat.MP4) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
      } else {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
      }
    val uri = resolver.insert(collection, values) ?: return null
    resolver.openOutputStream(uri)?.use { out ->
      file.inputStream().use { input -> input.copyTo(out) }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      values.clear()
      values.put(MediaStore.MediaColumns.IS_PENDING, 0)
      resolver.update(uri, values, null, null)
    }
    return uri
  }

  fun launchShareIntent(result: ExportResult, target: SocialShareTarget, title: String) {
    val baseIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = result.format.mimeType
        putExtra(Intent.EXTRA_STREAM, result.contentUri)
        putExtra(Intent.EXTRA_TEXT, "Created in FrameCraft: $title")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }

    val pm = context.packageManager
    val matchedPkg =
      target.packageNames.firstOrNull { pkg ->
        val probe = Intent(baseIntent).setPackage(pkg)
        probe.resolveActivity(pm) != null
      }

    if (matchedPkg != null) {
      val targeted = Intent(baseIntent).setPackage(matchedPkg)
      targeted.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(targeted)
    } else {
      val chooser = Intent.createChooser(baseIntent, "Share ${result.format.label}").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(chooser)
    }
  }
}
