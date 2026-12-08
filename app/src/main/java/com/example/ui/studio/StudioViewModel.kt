package com.example.ui.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.AnimationProjectEntity
import com.example.data.local.FrameLayerEntity
import com.example.data.local.FrameWithLayers
import com.example.data.local.StudioRepository
import com.example.export.AnimationExporter
import com.example.export.ExportFormat
import com.example.export.ExportResult
import com.example.export.SocialShareTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class StudioTool {
  BRUSH,
  ERASER,
  EYEDROPPER,
}

data class OnionSkinConfig(
  val enabled: Boolean = true,
  val showPrev: Boolean = true,
  val showNext: Boolean = true,
  val opacity: Float = 0.28f,
)

data class ImportProgressState(
  val isImporting: Boolean = false,
  val done: Int = 0,
  val total: Int = 0,
)

sealed interface ExportUiState {
  data object Idle : ExportUiState
  data class Exporting(val format: ExportFormat, val done: Int, val total: Int) : ExportUiState
  data class Done(val result: ExportResult) : ExportUiState
  data class Error(val message: String) : ExportUiState
}

data class StudioUiState(
  val project: AnimationProjectEntity? = null,
  val frames: List<FrameWithLayers> = emptyList(),
  val currentFrameIndex: Int = 0,
  val activeLayerId: String? = null,
  val activeTool: StudioTool = StudioTool.BRUSH,
  val brushColor: Color = Color(0xFFFF6B4A),
  val brushSizePx: Float = 14f,
  val brushOpacity: Float = 1f,
  val onionSkin: OnionSkinConfig = OnionSkinConfig(),
  val isPlaying: Boolean = false,
  val loopPlayback: Boolean = true,
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val importProgress: ImportProgressState = ImportProgressState(),
  val exportState: ExportUiState = ExportUiState.Idle,
  val bitmapVersion: Int = 0,
  val statusMessage: String? = null,
) {
  val currentFrame: FrameWithLayers?
    get() = frames.getOrNull(currentFrameIndex)

  val totalPlaybackFrames: Int
    get() = frames.sumOf { it.frame.holdCount.coerceAtLeast(1) }
}

private data class UndoEntry(val layerId: String, val bitmap: Bitmap)

class StudioViewModel(
  private val projectId: String,
  private val repository: StudioRepository,
  private val exporter: AnimationExporter,
  private val autoOpenExport: Boolean = false,
) : ViewModel() {

  private val _uiState = MutableStateFlow(StudioUiState())
  val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

  private val activeLayerBitmaps = mutableMapOf<String, Bitmap>()
  private var prevOnionBitmap: Bitmap? = null
  private var nextOnionBitmap: Bitmap? = null
  private val undoStack = ArrayDeque<UndoEntry>()
  private val redoStack = ArrayDeque<UndoEntry>()
  private var playbackJob: Job? = null

  private val _showExportOnStart = MutableStateFlow(autoOpenExport)
  val showExportOnStart: StateFlow<Boolean> = _showExportOnStart.asStateFlow()

  fun consumeAutoOpenExport() {
    _showExportOnStart.value = false
  }

  init {
    viewModelScope.launch {
      repository.observeProject(projectId).collectLatest { project ->
        _uiState.update { it.copy(project = project) }
      }
    }
    viewModelScope.launch {
      repository.observeFramesWithLayers(projectId).collectLatest { frames ->
        val prevIdx = _uiState.value.currentFrameIndex
        val safeIdx =
          if (frames.isEmpty()) 0 else prevIdx.coerceIn(0, frames.lastIndex)
        val currentFrame = frames.getOrNull(safeIdx)
        val currentLayerId = _uiState.value.activeLayerId
        val resolvedLayerId =
          currentFrame?.layers?.firstOrNull { it.id == currentLayerId }?.id
            ?: currentFrame?.layers?.lastOrNull()?.id

        _uiState.update {
          it.copy(
            frames = frames,
            currentFrameIndex = safeIdx,
            activeLayerId = resolvedLayerId,
          )
        }
        loadBitmapsForFrame(safeIdx)
      }
    }
  }

  fun getLayerBitmap(layerId: String): Bitmap? = activeLayerBitmaps[layerId]

  fun getPrevOnionBitmap(): Bitmap? = prevOnionBitmap

  fun getNextOnionBitmap(): Bitmap? = nextOnionBitmap

  private fun loadBitmapsForFrame(index: Int) {
    val state = _uiState.value
    val project = state.project ?: return
    val frame = state.frames.getOrNull(index) ?: return

    viewModelScope.launch(Dispatchers.IO) {
      val newMap = mutableMapOf<String, Bitmap>()
      for (layer in frame.layers) {
        val loaded =
          repository.bitmapStore.loadBitmap(layer.bitmapPath)
            ?: Bitmap.createBitmap(project.canvasWidth, project.canvasHeight, Bitmap.Config.ARGB_8888)
        newMap[layer.id] = loaded
      }

      val prevFrame = state.frames.getOrNull(index - 1)
      val prevOnion =
        prevFrame?.let {
          repository.bitmapStore.compositeFrameBitmap(
            project.canvasWidth,
            project.canvasHeight,
            0x00000000L,
            it.layers,
          )
        }

      val nextFrame = state.frames.getOrNull(index + 1)
      val nextOnion =
        nextFrame?.let {
          repository.bitmapStore.compositeFrameBitmap(
            project.canvasWidth,
            project.canvasHeight,
            0x00000000L,
            it.layers,
          )
        }

      withContext(Dispatchers.Main) {
        activeLayerBitmaps.clear()
        activeLayerBitmaps.putAll(newMap)
        prevOnionBitmap = prevOnion
        nextOnionBitmap = nextOnion
        _uiState.update { it.copy(bitmapVersion = it.bitmapVersion + 1) }
      }
    }
  }

  fun selectFrame(index: Int) {
    val frames = _uiState.value.frames
    if (frames.isEmpty()) return
    val safeIdx = index.coerceIn(0, frames.lastIndex)
    if (safeIdx == _uiState.value.currentFrameIndex) return
    undoStack.clear()
    redoStack.clear()
    val targetLayer =
      frames[safeIdx].layers.lastOrNull()?.id
    _uiState.update {
      it.copy(
        currentFrameIndex = safeIdx,
        activeLayerId = targetLayer,
        canUndo = false,
        canRedo = false,
      )
    }
    loadBitmapsForFrame(safeIdx)
  }

  fun commitStroke(points: List<Pair<Float, Float>>) {
    if (points.isEmpty()) return
    val state = _uiState.value
    val project = state.project ?: return
    val frame = state.currentFrame ?: return
    val layerId = state.activeLayerId ?: return
    val bmp = activeLayerBitmaps[layerId] ?: return

    if (state.activeTool == StudioTool.EYEDROPPER) {
      val pt = points.last()
      val px = pt.first.toInt().coerceIn(0, bmp.width - 1)
      val py = pt.second.toInt().coerceIn(0, bmp.height - 1)
      val sampled = bmp.getPixel(px, py)
      val color = if (android.graphics.Color.alpha(sampled) > 0) Color(sampled) else Color(project.backgroundColorArgb.toInt())
      _uiState.update { it.copy(brushColor = color, activeTool = StudioTool.BRUSH) }
      return
    }

    val snapshot = bmp.copy(Bitmap.Config.ARGB_8888, true)
    if (undoStack.size >= 20) undoStack.removeFirst()
    undoStack.addLast(UndoEntry(layerId, snapshot))
    redoStack.clear()

    val canvas = Canvas(bmp)
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = state.brushSizePx
        if (state.activeTool == StudioTool.ERASER) {
          xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        } else {
          color = state.brushColor.toArgb()
          alpha = (state.brushOpacity.coerceIn(0.05f, 1f) * 255).toInt()
        }
      }

    if (points.size == 1) {
      val p = points.first()
      paint.style = Paint.Style.FILL
      canvas.drawCircle(p.first, p.second, state.brushSizePx / 2f, paint)
    } else {
      val path = Path().apply {
        moveTo(points.first().first, points.first().second)
        for (i in 1 until points.size) {
          val prev = points[i - 1]
          val curr = points[i]
          val midX = (prev.first + curr.first) / 2f
          val midY = (prev.second + curr.second) / 2f
          quadTo(prev.first, prev.second, midX, midY)
        }
        lineTo(points.last().first, points.last().second)
      }
      canvas.drawPath(path, paint)
    }

    val copyForSave = bmp.copy(Bitmap.Config.ARGB_8888, false)
    _uiState.update {
      it.copy(
        bitmapVersion = it.bitmapVersion + 1,
        canUndo = undoStack.isNotEmpty(),
        canRedo = false,
      )
    }

    viewModelScope.launch {
      repository.saveLayerBitmapAndRefreshThumb(project, frame, layerId, copyForSave)
      copyForSave.recycle()
    }
  }

  fun undo() {
    val entry = undoStack.removeLastOrNull() ?: return
    val current = activeLayerBitmaps[entry.layerId] ?: return
    val state = _uiState.value
    val project = state.project ?: return
    val frame = state.currentFrame ?: return

    redoStack.addLast(UndoEntry(entry.layerId, current.copy(Bitmap.Config.ARGB_8888, true)))
    activeLayerBitmaps[entry.layerId] = entry.bitmap
    val copyForSave = entry.bitmap.copy(Bitmap.Config.ARGB_8888, false)

    _uiState.update {
      it.copy(
        bitmapVersion = it.bitmapVersion + 1,
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
      )
    }
    viewModelScope.launch {
      repository.saveLayerBitmapAndRefreshThumb(project, frame, entry.layerId, copyForSave)
      copyForSave.recycle()
    }
  }

  fun redo() {
    val entry = redoStack.removeLastOrNull() ?: return
    val current = activeLayerBitmaps[entry.layerId] ?: return
    val state = _uiState.value
    val project = state.project ?: return
    val frame = state.currentFrame ?: return

    undoStack.addLast(UndoEntry(entry.layerId, current.copy(Bitmap.Config.ARGB_8888, true)))
    activeLayerBitmaps[entry.layerId] = entry.bitmap
    val copyForSave = entry.bitmap.copy(Bitmap.Config.ARGB_8888, false)

    _uiState.update {
      it.copy(
        bitmapVersion = it.bitmapVersion + 1,
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
      )
    }
    viewModelScope.launch {
      repository.saveLayerBitmapAndRefreshThumb(project, frame, entry.layerId, copyForSave)
      copyForSave.recycle()
    }
  }

  fun setTool(tool: StudioTool) = _uiState.update { it.copy(activeTool = tool) }

  fun setBrushColor(color: Color) =
    _uiState.update { it.copy(brushColor = color, activeTool = StudioTool.BRUSH) }

  fun setBrushSize(size: Float) = _uiState.update { it.copy(brushSizePx = size.coerceIn(2f, 80f)) }

  fun setBrushOpacity(opacity: Float) =
    _uiState.update { it.copy(brushOpacity = opacity.coerceIn(0.1f, 1f)) }

  fun updateOnionSkin(config: OnionSkinConfig) = _uiState.update { it.copy(onionSkin = config) }

  fun updateFps(newFps: Int) {
    viewModelScope.launch { repository.updateProjectFps(projectId, newFps) }
  }

  fun selectLayer(layerId: String) = _uiState.update { it.copy(activeLayerId = layerId) }

  fun addLayer(name: String) {
    val frameId = _uiState.value.currentFrame?.frame?.id ?: return
    viewModelScope.launch {
      val newLayerId = repository.addLayerToFrame(projectId, frameId, name)
      if (newLayerId != null) {
        _uiState.update { it.copy(activeLayerId = newLayerId) }
      }
    }
  }

  fun toggleLayerVisibility(layer: FrameLayerEntity) {
    val project = _uiState.value.project ?: return
    val frame = _uiState.value.currentFrame ?: return
    viewModelScope.launch {
      repository.updateLayerMetadata(project, frame, layer.copy(isVisible = !layer.isVisible))
    }
  }

  fun updateLayerOpacity(layer: FrameLayerEntity, opacity: Float) {
    val project = _uiState.value.project ?: return
    val frame = _uiState.value.currentFrame ?: return
    viewModelScope.launch {
      repository.updateLayerMetadata(
        project,
        frame,
        layer.copy(opacity = opacity.coerceIn(0f, 1f)),
      )
    }
  }

  fun deleteLayer(layerId: String) {
    val project = _uiState.value.project ?: return
    val frame = _uiState.value.currentFrame ?: return
    viewModelScope.launch { repository.deleteLayer(project, frame, layerId) }
  }

  fun addBlankFrame() {
    val currentOrder = _uiState.value.currentFrame?.frame?.orderIndex
    viewModelScope.launch {
      val createdId = repository.addBlankFrame(projectId, currentOrder)
      if (createdId == null) {
        _uiState.update { it.copy(statusMessage = "Reached 1,000 total frame limit.") }
      } else {
        val nextIdx = (_uiState.value.currentFrameIndex + 1)
        _uiState.update { it.copy(currentFrameIndex = nextIdx) }
      }
    }
  }

  fun duplicateCurrentFrame() {
    val frameId = _uiState.value.currentFrame?.frame?.id ?: return
    viewModelScope.launch {
      val createdId = repository.duplicateFrame(projectId, frameId)
      if (createdId == null) {
        _uiState.update { it.copy(statusMessage = "Reached 1,000 total frame limit.") }
      } else {
        _uiState.update { it.copy(currentFrameIndex = it.currentFrameIndex + 1) }
      }
    }
  }

  fun deleteCurrentFrame() {
    val frameId = _uiState.value.currentFrame?.frame?.id ?: return
    if (_uiState.value.frames.size <= 1) {
      _uiState.update { it.copy(statusMessage = "At least 1 frame is required.") }
      return
    }
    viewModelScope.launch { repository.deleteFrame(projectId, frameId) }
  }

  fun deleteFrameById(frameId: String) {
    if (_uiState.value.frames.size <= 1) return
    viewModelScope.launch { repository.deleteFrame(projectId, frameId) }
  }

  fun updateCurrentFrameHold(holdCount: Int) {
    val frameId = _uiState.value.currentFrame?.frame?.id ?: return
    viewModelScope.launch { repository.updateFrameHoldCount(projectId, frameId, holdCount) }
  }

  fun updateFrameHold(frameId: String, holdCount: Int) {
    viewModelScope.launch { repository.updateFrameHoldCount(projectId, frameId, holdCount) }
  }

  fun expandToTargetFrames(targetTotal: Int) {
    viewModelScope.launch {
      repository.applyUniformHoldFill(projectId, targetTotal)
      _uiState.update { it.copy(statusMessage = "Timeline holds balanced toward $targetTotal frames.") }
    }
  }

  fun reorderFrames(orderedFrameIds: List<String>) {
    viewModelScope.launch { repository.reorderFrames(projectId, orderedFrameIds) }
  }

  fun importMultipleImages(uris: List<Uri>, replaceEmptyStarter: Boolean) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(importProgress = ImportProgressState(isImporting = true, done = 0, total = uris.size))
      }
      val count =
        repository.importMultipleImagesSequentially(
          projectId = projectId,
          uris = uris,
          replaceSingleEmptyFrame = replaceEmptyStarter,
        ) { done, total ->
          _uiState.update {
            it.copy(importProgress = ImportProgressState(isImporting = true, done = done, total = total))
          }
        }
      _uiState.update {
        it.copy(
          importProgress = ImportProgressState(isImporting = false),
          statusMessage =
            if (count > 0) "Imported $count image(s) onto sequential frames."
            else "No free frame slots left (1,000 frame limit).",
        )
      }
    }
  }

  fun togglePlay() {
    if (_uiState.value.isPlaying) {
      playbackJob?.cancel()
      playbackJob = null
      _uiState.update { it.copy(isPlaying = false) }
      return
    }
    val frames = _uiState.value.frames
    if (frames.isEmpty()) return
    _uiState.update { it.copy(isPlaying = true) }

    playbackJob =
      viewModelScope.launch {
        var idx = _uiState.value.currentFrameIndex
        while (isActive) {
          val curState = _uiState.value
          val curFrames = curState.frames
          val fps = (curState.project?.fps ?: 12).coerceIn(1, 60)
          if (curFrames.isEmpty()) break
          if (idx >= curFrames.size) {
            if (curState.loopPlayback) idx = 0 else break
          }
          val f = curFrames[idx]
          _uiState.update { it.copy(currentFrameIndex = idx) }
          loadBitmapsForFrame(idx)
          val holdMs = (1000L * f.frame.holdCount.coerceAtLeast(1)) / fps
          delay(holdMs.coerceAtLeast(16L))
          idx++
        }
        _uiState.update { it.copy(isPlaying = false) }
      }
  }

  fun toggleLoop() = _uiState.update { it.copy(loopPlayback = !it.loopPlayback) }

  fun clearStatusMessage() = _uiState.update { it.copy(statusMessage = null) }

  fun resetExportState() = _uiState.update { it.copy(exportState = ExportUiState.Idle) }

  fun startExport(format: ExportFormat) {
    val project = _uiState.value.project ?: return
    val frames = _uiState.value.frames
    if (frames.isEmpty()) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(exportState = ExportUiState.Exporting(format, 0, _uiState.value.totalPlaybackFrames))
      }
      try {
        val result =
          exporter.exportProject(project, frames, format) { done, total ->
            _uiState.update {
              it.copy(exportState = ExportUiState.Exporting(format, done, total))
            }
          }
        _uiState.update { it.copy(exportState = ExportUiState.Done(result)) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(exportState = ExportUiState.Error(e.localizedMessage ?: "Export failed."))
        }
      }
    }
  }

  fun shareExportResult(result: ExportResult, target: SocialShareTarget) {
    val title = _uiState.value.project?.title ?: "FrameCraft Animation"
    exporter.launchShareIntent(result, target, title)
  }

  override fun onCleared() {
    super.onCleared()
    playbackJob?.cancel()
  }

  companion object {
    fun provideFactory(
      projectId: String,
      repository: StudioRepository,
      exporter: AnimationExporter,
      autoOpenExport: Boolean = false,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer { StudioViewModel(projectId, repository, exporter, autoOpenExport) }
    }
  }
}
