package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

class BitmapFileStore(private val context: Context) {
  private val rootDir: File
    get() = File(context.filesDir, "projects").apply { mkdirs() }

  fun layerFile(projectId: String, layerId: String): File {
    val dir = File(rootDir, "$projectId/layers").apply { mkdirs() }
    return File(dir, "$layerId.png")
  }

  fun thumbnailFile(projectId: String, frameId: String): File {
    val dir = File(rootDir, "$projectId/thumbs").apply { mkdirs() }
    return File(dir, "$frameId.jpg")
  }

  fun aiReferenceFile(bibleKey: String, slot: String): File {
    val dir = File(context.filesDir, "ai_refs/$bibleKey").apply { mkdirs() }
    return File(dir, "$slot.png")
  }

  fun createBlankPng(projectId: String, layerId: String, width: Int, height: Int): String {
    val file = layerFile(projectId, layerId)
    val bmp = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    saveBitmapPng(file, bmp)
    bmp.recycle()
    return file.absolutePath
  }

  fun saveBitmapPng(file: File, bitmap: Bitmap) {
    file.parentFile?.mkdirs()
    FileOutputStream(file).use { out ->
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      out.flush()
    }
  }

  fun saveBitmapPng(path: String, bitmap: Bitmap) {
    saveBitmapPng(File(path), bitmap)
  }

  fun copyPng(sourcePath: String, destFile: File): String {
    val src = File(sourcePath)
    destFile.parentFile?.mkdirs()
    if (src.exists()) {
      src.copyTo(destFile, overwrite = true)
    }
    return destFile.absolutePath
  }

  fun loadBitmap(path: String?): Bitmap? {
    if (path.isNullOrBlank()) return null
    val file = File(path)
    if (!file.exists()) return null
    return BitmapFactory.decodeFile(
      file.absolutePath,
      BitmapFactory.Options().apply { inMutable = true },
    )
  }

  fun decodeScaledBitmapFromUri(uri: Uri, targetW: Int, targetH: Int): Bitmap? {
    return try {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
      }
      val srcW = bounds.outWidth
      val srcH = bounds.outHeight
      if (srcW <= 0 || srcH <= 0) return null

      var sampleSize = 1
      while (srcW / sampleSize > targetW * 2 && srcH / sampleSize > targetH * 2) {
        sampleSize *= 2
      }

      val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      val raw =
        context.contentResolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

      val rotationDegrees =
        try {
          context.contentResolver.openInputStream(uri)?.use { exifStream ->
            val exif = ExifInterface(exifStream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
              ExifInterface.ORIENTATION_ROTATE_90 -> 90f
              ExifInterface.ORIENTATION_ROTATE_180 -> 180f
              ExifInterface.ORIENTATION_ROTATE_270 -> 270f
              else -> 0f
            }
          } ?: 0f
        } catch (_: Exception) {
          0f
        }

      val oriented =
        if (rotationDegrees != 0f) {
          val matrix = Matrix().apply { postRotate(rotationDegrees) }
          val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
          if (rotated != raw) raw.recycle()
          rotated
        } else {
          raw
        }

      val fitted = fitCenterToCanvas(oriented, targetW, targetH)
      if (fitted != oriented) oriented.recycle()
      fitted
    } catch (e: Exception) {
      Log.e("BitmapFileStore", "Failed to decode URI: $uri", e)
      null
    }
  }

  fun fitCenterToCanvas(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
    val result = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    val scale = min(targetW.toFloat() / source.width, targetH.toFloat() / source.height)
    val drawW = source.width * scale
    val drawH = source.height * scale
    val left = (targetW - drawW) / 2f
    val top = (targetH - drawH) / 2f
    val dest = RectF(left, top, left + drawW, top + drawH)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(source, null, dest, paint)
    return result
  }

  fun compositeFrameBitmap(
    width: Int,
    height: Int,
    backgroundArgb: Long,
    layers: List<FrameLayerEntity>,
  ): Bitmap {
    val output = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(backgroundArgb.toInt())

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    for (layer in layers.sortedBy { it.layerIndex }) {
      if (!layer.isVisible || layer.opacity <= 0.005f) continue
      val bmp = loadBitmap(layer.bitmapPath) ?: continue
      paint.alpha = (layer.opacity.coerceIn(0f, 1f) * 255).toInt()
      canvas.drawBitmap(bmp, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), paint)
      bmp.recycle()
    }
    return output
  }

  fun saveThumbnailFromLayers(
    projectId: String,
    frameId: String,
    width: Int,
    height: Int,
    backgroundArgb: Long,
    layers: List<FrameLayerEntity>,
  ): String {
    val full = compositeFrameBitmap(width, height, backgroundArgb, layers)
    val maxThumb = 240f
    val scale = min(maxThumb / max(width, 1), maxThumb / max(height, 1)).coerceAtMost(1f)
    val thumbW = (width * scale).toInt().coerceAtLeast(1)
    val thumbH = (height * scale).toInt().coerceAtLeast(1)
    val thumb = Bitmap.createScaledBitmap(full, thumbW, thumbH, true)
    if (thumb != full) full.recycle()

    val file = thumbnailFile(projectId, frameId)
    file.parentFile?.mkdirs()
    FileOutputStream(file).use { out ->
      thumb.compress(Bitmap.CompressFormat.JPEG, 82, out)
      out.flush()
    }
    thumb.recycle()
    return file.absolutePath
  }

  fun deleteProjectFiles(projectId: String) {
    File(rootDir, projectId).deleteRecursively()
  }

  fun deleteFile(path: String?) {
    if (!path.isNullOrBlank()) {
      File(path).delete()
    }
  }
}
