package com.example.data.local

import android.graphics.Bitmap
import android.net.Uri
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

const val MAX_TOTAL_PLAYBACK_FRAMES = 1000

class StudioRepository(
  private val dao: StudioDao,
  val bitmapStore: BitmapFileStore,
) {
  fun observeProjectsWithStats(): Flow<List<ProjectWithStats>> {
    return combine(dao.observeAllProjects(), dao.observeAllFrames()) { projects, allFrames ->
      val framesByProject = allFrames.groupBy { it.projectId }
      projects.map { project ->
        val projectFrames = framesByProject[project.id].orEmpty()
        val totalPlayback = projectFrames.sumOf { it.holdCount.coerceAtLeast(1) }
        val cover = projectFrames.firstOrNull { !it.thumbnailPath.isNullOrBlank() }?.thumbnailPath
        ProjectWithStats(
          project = project,
          keyframeCount = projectFrames.size,
          totalPlaybackFrames = totalPlayback,
          coverThumbnailPath = cover,
        )
      }
    }
  }

  fun observeProject(projectId: String): Flow<AnimationProjectEntity?> = dao.observeProjectById(projectId)

  fun observeFramesWithLayers(projectId: String): Flow<List<FrameWithLayers>> =
    dao.observeFramesWithLayers(projectId)

  suspend fun getProject(projectId: String): AnimationProjectEntity? =
    withContext(Dispatchers.IO) { dao.getProjectById(projectId) }

  suspend fun getFramesWithLayers(projectId: String): List<FrameWithLayers> =
    withContext(Dispatchers.IO) { dao.getFramesWithLayers(projectId) }

  suspend fun createProject(
    title: String,
    fps: Int,
    preset: CanvasPreset,
    backgroundArgb: Long = 0xFFFFFFFFL,
  ): String =
    withContext(Dispatchers.IO) {
      val projectId = UUID.randomUUID().toString()
      val frameId = UUID.randomUUID().toString()
      val layerId = UUID.randomUUID().toString()
      val now = System.currentTimeMillis()
      val project =
        AnimationProjectEntity(
          id = projectId,
          title = title.trim().ifBlank { "Untitled Sketch" },
          fps = fps.coerceIn(1, 60),
          canvasWidth = preset.width,
          canvasHeight = preset.height,
          backgroundColorArgb = backgroundArgb,
          createdAt = now,
          updatedAt = now,
        )
      dao.insertProject(project)

      val layerPath = bitmapStore.createBlankPng(projectId, layerId, preset.width, preset.height)
      val layer =
        FrameLayerEntity(
          id = layerId,
          frameId = frameId,
          projectId = projectId,
          name = "Sketch",
          layerIndex = 0,
          isVisible = true,
          opacity = 1f,
          bitmapPath = layerPath,
        )
      val thumbPath =
        bitmapStore.saveThumbnailFromLayers(
          projectId = projectId,
          frameId = frameId,
          width = preset.width,
          height = preset.height,
          backgroundArgb = backgroundArgb,
          layers = listOf(layer),
        )
      val frame =
        AnimationFrameEntity(
          id = frameId,
          projectId = projectId,
          orderIndex = 0,
          holdCount = 1,
          thumbnailPath = thumbPath,
        )
      dao.insertFrame(frame)
      dao.insertLayer(layer)
      projectId
    }

  suspend fun updateProjectFps(projectId: String, fps: Int) =
    withContext(Dispatchers.IO) {
      dao.updateProjectFps(projectId, fps.coerceIn(1, 60), System.currentTimeMillis())
    }

  suspend fun deleteProject(projectId: String) =
    withContext(Dispatchers.IO) {
      dao.deleteProjectById(projectId)
      bitmapStore.deleteProjectFiles(projectId)
    }

  suspend fun addBlankFrame(projectId: String, afterOrderIndex: Int? = null): String? =
    withContext(Dispatchers.IO) {
      val project = dao.getProjectById(projectId) ?: return@withContext null
      val existing = dao.getFramesForProject(projectId)
      val currentPlayback = existing.sumOf { it.holdCount.coerceAtLeast(1) }
      if (currentPlayback >= MAX_TOTAL_PLAYBACK_FRAMES) return@withContext null

      val insertPos =
        if (afterOrderIndex != null) (afterOrderIndex + 1).coerceIn(0, existing.size)
        else existing.size

      val shifted =
        existing.map { frame ->
          if (frame.orderIndex >= insertPos) frame.copy(orderIndex = frame.orderIndex + 1) else frame
        }
      dao.updateFrames(shifted)

      val frameId = UUID.randomUUID().toString()
      val layerId = UUID.randomUUID().toString()
      val layerPath =
        bitmapStore.createBlankPng(projectId, layerId, project.canvasWidth, project.canvasHeight)
      val layer =
        FrameLayerEntity(
          id = layerId,
          frameId = frameId,
          projectId = projectId,
          name = "Sketch",
          layerIndex = 0,
          isVisible = true,
          opacity = 1f,
          bitmapPath = layerPath,
        )
      val thumbPath =
        bitmapStore.saveThumbnailFromLayers(
          projectId,
          frameId,
          project.canvasWidth,
          project.canvasHeight,
          project.backgroundColorArgb,
          listOf(layer),
        )
      val newFrame =
        AnimationFrameEntity(
          id = frameId,
          projectId = projectId,
          orderIndex = insertPos,
          holdCount = 1,
          thumbnailPath = thumbPath,
        )
      dao.insertFrame(newFrame)
      dao.insertLayer(layer)
      dao.touchProject(projectId, System.currentTimeMillis())
      frameId
    }

  suspend fun duplicateFrame(projectId: String, frameId: String): String? =
    withContext(Dispatchers.IO) {
      val project = dao.getProjectById(projectId) ?: return@withContext null
      val allFrames = dao.getFramesWithLayers(projectId)
      val currentPlayback = allFrames.sumOf { it.frame.holdCount.coerceAtLeast(1) }
      if (currentPlayback >= MAX_TOTAL_PLAYBACK_FRAMES) return@withContext null

      val source = allFrames.firstOrNull { it.frame.id == frameId } ?: return@withContext null
      val insertPos = source.frame.orderIndex + 1
      val shifted =
        allFrames.mapNotNull { fwl ->
          if (fwl.frame.orderIndex >= insertPos) fwl.frame.copy(orderIndex = fwl.frame.orderIndex + 1)
          else null
        }
      if (shifted.isNotEmpty()) dao.updateFrames(shifted)

      val newFrameId = UUID.randomUUID().toString()
      val newLayers =
        source.layers.mapIndexed { idx, srcLayer ->
          val newLayerId = UUID.randomUUID().toString()
          val destFile = bitmapStore.layerFile(projectId, newLayerId)
          val copiedPath = bitmapStore.copyPng(srcLayer.bitmapPath, destFile)
          srcLayer.copy(
            id = newLayerId,
            frameId = newFrameId,
            layerIndex = idx,
            bitmapPath = copiedPath,
          )
        }
      val thumbPath =
        bitmapStore.saveThumbnailFromLayers(
          projectId,
          newFrameId,
          project.canvasWidth,
          project.canvasHeight,
          project.backgroundColorArgb,
          newLayers,
        )
      val newFrame =
        AnimationFrameEntity(
          id = newFrameId,
          projectId = projectId,
          orderIndex = insertPos,
          holdCount = 1,
          thumbnailPath = thumbPath,
        )
      dao.insertFrame(newFrame)
      dao.insertLayers(newLayers)
      dao.touchProject(projectId, System.currentTimeMillis())
      newFrameId
    }

  suspend fun deleteFrame(projectId: String, frameId: String) =
    withContext(Dispatchers.IO) {
      val allFrames = dao.getFramesWithLayers(projectId)
      if (allFrames.size <= 1) return@withContext
      val target = allFrames.firstOrNull { it.frame.id == frameId } ?: return@withContext
      dao.deleteFrameById(frameId)
      target.layers.forEach { bitmapStore.deleteFile(it.bitmapPath) }
      bitmapStore.deleteFile(target.frame.thumbnailPath)

      val remaining =
        allFrames
          .filter { it.frame.id != frameId }
          .sortedBy { it.frame.orderIndex }
          .mapIndexed { idx, fwl -> fwl.frame.copy(orderIndex = idx) }
      dao.updateFrames(remaining)
      dao.touchProject(projectId, System.currentTimeMillis())
    }

  suspend fun reorderFrames(projectId: String, orderedFrameIds: List<String>) =
    withContext(Dispatchers.IO) {
      val current = dao.getFramesForProject(projectId).associateBy { it.id }
      val reindexed =
        orderedFrameIds.mapIndexedNotNull { idx, id ->
          current[id]?.copy(orderIndex = idx)
        }
      if (reindexed.isNotEmpty()) {
        dao.updateFrames(reindexed)
        dao.touchProject(projectId, System.currentTimeMillis())
      }
    }

  suspend fun updateFrameHoldCount(projectId: String, frameId: String, desiredHold: Int) =
    withContext(Dispatchers.IO) {
      val frames = dao.getFramesForProject(projectId)
      val target = frames.firstOrNull { it.id == frameId } ?: return@withContext
      val othersTotal = frames.filter { it.id != frameId }.sumOf { it.holdCount.coerceAtLeast(1) }
      val maxAllowedForThis = (MAX_TOTAL_PLAYBACK_FRAMES - othersTotal).coerceAtLeast(1)
      val clamped = desiredHold.coerceIn(1, minOf(60, maxAllowedForThis))
      dao.updateFrameHoldCount(frameId, clamped)
      dao.touchProject(projectId, System.currentTimeMillis())
    }

  suspend fun applyUniformHoldFill(projectId: String, targetTotalFrames: Int) =
    withContext(Dispatchers.IO) {
      val frames = dao.getFramesForProject(projectId)
      if (frames.isEmpty()) return@withContext
      val goal = targetTotalFrames.coerceIn(frames.size, MAX_TOTAL_PLAYBACK_FRAMES)
      val baseHold = (goal / frames.size).coerceIn(1, 60)
      var remainder = (goal - baseHold * frames.size).coerceAtLeast(0)
      val updated =
        frames.map { frame ->
          val extra = if (remainder > 0 && baseHold < 60) {
            remainder--
            1
          } else 0
          frame.copy(holdCount = (baseHold + extra).coerceIn(1, 60))
        }
      dao.updateFrames(updated)
      dao.touchProject(projectId, System.currentTimeMillis())
    }

  suspend fun saveLayerBitmapAndRefreshThumb(
    project: AnimationProjectEntity,
    frameWithLayers: FrameWithLayers,
    layerId: String,
    bitmap: Bitmap,
  ) =
    withContext(Dispatchers.IO) {
      val targetLayer = frameWithLayers.layers.firstOrNull { it.id == layerId } ?: return@withContext
      bitmapStore.saveBitmapPng(targetLayer.bitmapPath, bitmap)
      val thumbPath =
        bitmapStore.saveThumbnailFromLayers(
          project.id,
          frameWithLayers.frame.id,
          project.canvasWidth,
          project.canvasHeight,
          project.backgroundColorArgb,
          frameWithLayers.layers,
        )
      dao.updateFrameThumbnail(frameWithLayers.frame.id, thumbPath)
      dao.touchProject(project.id, System.currentTimeMillis())
    }

  suspend fun addLayerToFrame(projectId: String, frameId: String, name: String): String? =
    withContext(Dispatchers.IO) {
      val project = dao.getProjectById(projectId) ?: return@withContext null
      val fwl = dao.getFramesWithLayers(projectId).firstOrNull { it.frame.id == frameId }
        ?: return@withContext null
      val nextIdx = (fwl.layers.maxOfOrNull { it.layerIndex } ?: -1) + 1
      val layerId = UUID.randomUUID().toString()
      val path = bitmapStore.createBlankPng(projectId, layerId, project.canvasWidth, project.canvasHeight)
      val layer =
        FrameLayerEntity(
          id = layerId,
          frameId = frameId,
          projectId = projectId,
          name = name.ifBlank { "Layer ${nextIdx + 1}" },
          layerIndex = nextIdx,
          isVisible = true,
          opacity = 1f,
          bitmapPath = path,
        )
      dao.insertLayer(layer)
      dao.touchProject(projectId, System.currentTimeMillis())
      layerId
    }

  suspend fun updateLayerMetadata(
    project: AnimationProjectEntity,
    frameWithLayers: FrameWithLayers,
    updatedLayer: FrameLayerEntity,
  ) =
    withContext(Dispatchers.IO) {
      dao.updateLayer(updatedLayer)
      val newLayers = frameWithLayers.layers.map { if (it.id == updatedLayer.id) updatedLayer else it }
      val thumb =
        bitmapStore.saveThumbnailFromLayers(
          project.id,
          frameWithLayers.frame.id,
          project.canvasWidth,
          project.canvasHeight,
          project.backgroundColorArgb,
          newLayers,
        )
      dao.updateFrameThumbnail(frameWithLayers.frame.id, thumb)
      dao.touchProject(project.id, System.currentTimeMillis())
    }

  suspend fun deleteLayer(
    project: AnimationProjectEntity,
    frameWithLayers: FrameWithLayers,
    layerId: String,
  ) =
    withContext(Dispatchers.IO) {
      if (frameWithLayers.layers.size <= 1) return@withContext
      val target = frameWithLayers.layers.firstOrNull { it.id == layerId } ?: return@withContext
      dao.deleteLayerById(layerId)
      bitmapStore.deleteFile(target.bitmapPath)
      val remaining =
        frameWithLayers.layers
          .filter { it.id != layerId }
          .mapIndexed { idx, l -> l.copy(layerIndex = idx) }
      dao.updateLayers(remaining)
      val thumb =
        bitmapStore.saveThumbnailFromLayers(
          project.id,
          frameWithLayers.frame.id,
          project.canvasWidth,
          project.canvasHeight,
          project.backgroundColorArgb,
          remaining,
        )
      dao.updateFrameThumbnail(frameWithLayers.frame.id, thumb)
      dao.touchProject(project.id, System.currentTimeMillis())
    }

  suspend fun importMultipleImagesSequentially(
    projectId: String,
    uris: List<Uri>,
    replaceSingleEmptyFrame: Boolean,
    onProgress: (done: Int, total: Int) -> Unit,
  ): Int =
    withContext(Dispatchers.IO) {
      if (uris.isEmpty()) return@withContext 0
      val project = dao.getProjectById(projectId) ?: return@withContext 0
      val existing = dao.getFramesWithLayers(projectId)
      val currentPlayback = existing.sumOf { it.frame.holdCount.coerceAtLeast(1) }
      val availableSlots = (MAX_TOTAL_PLAYBACK_FRAMES - currentPlayback).coerceAtLeast(0)

      val shouldReplaceStarter =
        replaceSingleEmptyFrame &&
          existing.size == 1 &&
          existing.first().layers.size == 1 &&
          existing.first().frame.holdCount == 1

      val effectiveAvailable = if (shouldReplaceStarter) MAX_TOTAL_PLAYBACK_FRAMES else availableSlots
      val toImport = uris.take(effectiveAvailable)
      if (toImport.isEmpty()) return@withContext 0

      if (shouldReplaceStarter) {
        val starter = existing.first()
        dao.deleteFrameById(starter.frame.id)
        starter.layers.forEach { bitmapStore.deleteFile(it.bitmapPath) }
        bitmapStore.deleteFile(starter.frame.thumbnailPath)
      }

      val startIndex = if (shouldReplaceStarter) 0 else existing.size
      val newFrames = mutableListOf<AnimationFrameEntity>()
      val newLayers = mutableListOf<FrameLayerEntity>()

      toImport.forEachIndexed { idx, uri ->
        val bmp = bitmapStore.decodeScaledBitmapFromUri(uri, project.canvasWidth, project.canvasHeight)
        if (bmp != null) {
          val frameId = UUID.randomUUID().toString()
          val photoLayerId = UUID.randomUUID().toString()
          val photoFile = bitmapStore.layerFile(projectId, photoLayerId)
          bitmapStore.saveBitmapPng(photoFile, bmp)
          bmp.recycle()

          val sketchLayerId = UUID.randomUUID().toString()
          val sketchPath =
            bitmapStore.createBlankPng(
              projectId,
              sketchLayerId,
              project.canvasWidth,
              project.canvasHeight,
            )

          val photoLayer =
            FrameLayerEntity(
              id = photoLayerId,
              frameId = frameId,
              projectId = projectId,
              name = "Imported Image",
              layerIndex = 0,
              isVisible = true,
              opacity = 1f,
              bitmapPath = photoFile.absolutePath,
            )
          val sketchLayer =
            FrameLayerEntity(
              id = sketchLayerId,
              frameId = frameId,
              projectId = projectId,
              name = "Sketch",
              layerIndex = 1,
              isVisible = true,
              opacity = 1f,
              bitmapPath = sketchPath,
            )
          val thumbPath =
            bitmapStore.saveThumbnailFromLayers(
              projectId,
              frameId,
              project.canvasWidth,
              project.canvasHeight,
              project.backgroundColorArgb,
              listOf(photoLayer, sketchLayer),
            )
          newFrames +=
            AnimationFrameEntity(
              id = frameId,
              projectId = projectId,
              orderIndex = startIndex + idx,
              holdCount = 1,
              thumbnailPath = thumbPath,
            )
          newLayers += photoLayer
          newLayers += sketchLayer
        }
        onProgress(idx + 1, toImport.size)
      }

      if (newFrames.isNotEmpty()) {
        dao.insertFrames(newFrames)
        dao.insertLayers(newLayers)
        dao.touchProject(projectId, System.currentTimeMillis())
      }
      newFrames.size
    }

  suspend fun assembleAiKeyframesProject(
    title: String,
    fps: Int,
    preset: CanvasPreset,
    keyframeBitmaps: List<Bitmap>,
    targetTotalFrames: Int,
  ): String =
    withContext(Dispatchers.IO) {
      val projectId = UUID.randomUUID().toString()
      val now = System.currentTimeMillis()
      val safeFps = fps.coerceIn(1, 60)
      val project =
        AnimationProjectEntity(
          id = projectId,
          title = title.trim().ifBlank { "AI Anime Story" },
          fps = safeFps,
          canvasWidth = preset.width,
          canvasHeight = preset.height,
          backgroundColorArgb = 0xFF0E1014L,
          createdAt = now,
          updatedAt = now,
        )
      dao.insertProject(project)

      if (keyframeBitmaps.isEmpty()) {
        return@withContext createProject(title, safeFps, preset, 0xFF0E1014L)
      }

      val goal = targetTotalFrames.coerceIn(keyframeBitmaps.size, MAX_TOTAL_PLAYBACK_FRAMES)
      val baseHold = (goal / keyframeBitmaps.size).coerceIn(1, 60)
      var remainder = (goal - baseHold * keyframeBitmaps.size).coerceAtLeast(0)

      val frames = mutableListOf<AnimationFrameEntity>()
      val layers = mutableListOf<FrameLayerEntity>()

      keyframeBitmaps.forEachIndexed { idx, rawBmp ->
        val fitted = bitmapStore.fitCenterToCanvas(rawBmp, preset.width, preset.height)
        val frameId = UUID.randomUUID().toString()
        val aiLayerId = UUID.randomUUID().toString()
        val aiFile = bitmapStore.layerFile(projectId, aiLayerId)
        bitmapStore.saveBitmapPng(aiFile, fitted)
        fitted.recycle()

        val sketchLayerId = UUID.randomUUID().toString()
        val sketchPath =
          bitmapStore.createBlankPng(projectId, sketchLayerId, preset.width, preset.height)

        val aiLayer =
          FrameLayerEntity(
            id = aiLayerId,
            frameId = frameId,
            projectId = projectId,
            name = "AI Keyframe",
            layerIndex = 0,
            isVisible = true,
            opacity = 1f,
            bitmapPath = aiFile.absolutePath,
          )
        val sketchLayer =
          FrameLayerEntity(
            id = sketchLayerId,
            frameId = frameId,
            projectId = projectId,
            name = "Sketch Overlay",
            layerIndex = 1,
            isVisible = true,
            opacity = 1f,
            bitmapPath = sketchPath,
          )
        val thumb =
          bitmapStore.saveThumbnailFromLayers(
            projectId,
            frameId,
            preset.width,
            preset.height,
            project.backgroundColorArgb,
            listOf(aiLayer, sketchLayer),
          )
        val extra = if (remainder > 0 && baseHold < 60) {
          remainder--
          1
        } else 0
        val hold = (baseHold + extra).coerceIn(1, 60)
        frames +=
          AnimationFrameEntity(
            id = frameId,
            projectId = projectId,
            orderIndex = idx,
            holdCount = hold,
            thumbnailPath = thumb,
          )
        layers += aiLayer
        layers += sketchLayer
      }

      dao.insertFrames(frames)
      dao.insertLayers(layers)
      projectId
    }
}
