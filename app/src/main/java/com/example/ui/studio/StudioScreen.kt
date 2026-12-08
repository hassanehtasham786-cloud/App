package com.example.ui.studio

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.MAX_TOTAL_PLAYBACK_FRAMES
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
  viewModel: StudioViewModel,
  initialImportUris: List<Uri> = emptyList(),
  onConsumeInitialUris: () -> Unit = {},
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val autoOpenExport by viewModel.showExportOnStart.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  var showGridSheet by remember { mutableStateOf(false) }
  var showLayersSheet by remember { mutableStateOf(false) }
  var showOnionSheet by remember { mutableStateOf(false) }
  var showExportSheet by remember { mutableStateOf(false) }
  var showFpsDialog by remember { mutableStateOf(false) }
  var showBrushControls by remember { mutableStateOf(false) }

  LaunchedEffect(autoOpenExport) {
    if (autoOpenExport) {
      showExportSheet = true
      viewModel.consumeAutoOpenExport()
    }
  }

  LaunchedEffect(initialImportUris) {
    if (initialImportUris.isNotEmpty()) {
      viewModel.importMultipleImages(initialImportUris, replaceEmptyStarter = true)
      onConsumeInitialUris()
    }
  }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusMessage()
    }
  }

  val multiImagePicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_TOTAL_PLAYBACK_FRAMES)
    ) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.importMultipleImages(uris, replaceEmptyStarter = uiState.frames.size == 1)
      }
    }

  val swatches =
    listOf(
      Color(0xFFFF6B4A),
      Color(0xFF38BDF8),
      Color(0xFFA78BFA),
      Color(0xFF34D399),
      Color(0xFFFBBF24),
      Color(0xFFEF4444),
      Color(0xFF111827),
      Color(0xFFFFFFFF),
    )

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    val project = uiState.project
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      // Top Studio Bar
      Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("studio_back_button")) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to projects")
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = project?.title ?: "Studio",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (project != null) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  modifier =
                    Modifier.clickable { showFpsDialog = true }
                      .testTag("studio_fps_badge"),
                ) {
                  Text(
                    text = "${project.fps} FPS • Edit",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = { viewModel.undo() },
              enabled = uiState.canUndo,
              modifier = Modifier.size(40.dp).testTag("undo_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
            }
            IconButton(
              onClick = { viewModel.redo() },
              enabled = uiState.canRedo,
              modifier = Modifier.size(40.dp).testTag("redo_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
            }
            IconButton(
              onClick = {
                multiImagePicker.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              modifier = Modifier.size(40.dp).testTag("studio_import_images_button"),
            ) {
              Icon(
                Icons.Default.Collections,
                contentDescription = "Import multiple images sequentially",
                tint = MaterialTheme.colorScheme.secondary,
              )
            }
            IconButton(
              onClick = { showOnionSheet = true },
              modifier = Modifier.size(40.dp).testTag("onion_skin_button"),
            ) {
              Icon(
                Icons.Default.FilterNone,
                contentDescription = "Onion skin settings",
                tint =
                  if (uiState.onionSkin.enabled) MaterialTheme.colorScheme.secondary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = { showLayersSheet = true },
              modifier = Modifier.size(40.dp).testTag("layers_button"),
            ) {
              Icon(
                Icons.Default.Layers,
                contentDescription = "Frame layers",
                tint = MaterialTheme.colorScheme.tertiary,
              )
            }
            IconButton(
              onClick = {
                viewModel.resetExportState()
                showExportSheet = true
              },
              modifier = Modifier.size(42.dp).testTag("export_share_button"),
            ) {
              Icon(
                Icons.Default.Share,
                contentDescription = "Export and share animation",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      // Sequential Multi-Image Import Progress Bar
      if (uiState.importProgress.isImporting) {
        val p = uiState.importProgress
        val frac = if (p.total > 0) p.done.toFloat() / p.total else 0f
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .background(MaterialTheme.colorScheme.surfaceContainer)
              .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
          LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
          Spacer(Modifier.height(4.dp))
          Text(
            "Importing image ${p.done} of ${p.total} onto consecutive frames...",
            style = MaterialTheme.typography.labelSmall,
          )
        }
      }

      // Interactive Canvas Viewport
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        if (project != null) {
          DrawingCanvas(
            canvasWidth = project.canvasWidth,
            canvasHeight = project.canvasHeight,
            backgroundArgb = project.backgroundColorArgb,
            layers = uiState.currentFrame?.layers.orEmpty(),
            bitmapProvider = viewModel::getLayerBitmap,
            prevOnionBitmap = viewModel.getPrevOnionBitmap(),
            nextOnionBitmap = viewModel.getNextOnionBitmap(),
            onionSkin = uiState.onionSkin,
            activeTool = uiState.activeTool,
            brushColor = uiState.brushColor,
            brushSizePx = uiState.brushSizePx,
            brushOpacity = uiState.brushOpacity,
            isPlaying = uiState.isPlaying,
            bitmapVersion = uiState.bitmapVersion,
            onCommitStroke = viewModel::commitStroke,
          )
        }
      }

      // Expandable Brush & Color Dock
      if (showBrushControls) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          tonalElevation = 4.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              contentPadding = PaddingValues(vertical = 2.dp),
            ) {
              items(swatches) { swatch ->
                val selected = swatch == uiState.brushColor && uiState.activeTool == StudioTool.BRUSH
                Box(
                  modifier =
                    Modifier.size(30.dp)
                      .clip(CircleShape)
                      .background(swatch)
                      .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color =
                          if (selected) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.outline,
                        shape = CircleShape,
                      )
                      .clickable { viewModel.setBrushColor(swatch) }
                )
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("Size ${uiState.brushSizePx.roundToInt()}px", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(68.dp))
              Slider(
                value = uiState.brushSizePx,
                onValueChange = viewModel::setBrushSize,
                valueRange = 2f..64f,
                modifier = Modifier.weight(1f),
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("Alpha ${(uiState.brushOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(68.dp))
              Slider(
                value = uiState.brushOpacity,
                onValueChange = viewModel::setBrushOpacity,
                valueRange = 0.1f..1f,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }

      // Compact Tool Bar
      Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolChip(
              label = "Brush",
              icon = Icons.Default.Brush,
              selected = uiState.activeTool == StudioTool.BRUSH,
              onClick = { viewModel.setTool(StudioTool.BRUSH) },
            )
            ToolChip(
              label = "Eraser",
              icon = Icons.Default.AutoFixHigh,
              selected = uiState.activeTool == StudioTool.ERASER,
              onClick = { viewModel.setTool(StudioTool.ERASER) },
            )
            ToolChip(
              label = "Pick",
              icon = Icons.Default.Colorize,
              selected = uiState.activeTool == StudioTool.EYEDROPPER,
              onClick = { viewModel.setTool(StudioTool.EYEDROPPER) },
            )
          }

          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier =
              Modifier.clip(CircleShape)
                .clickable { showBrushControls = !showBrushControls }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("brush_settings_toggle"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier =
                  Modifier.size(16.dp)
                    .clip(CircleShape)
                    .background(uiState.brushColor)
                    .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = if (showBrushControls) "Hide" else "${uiState.brushSizePx.roundToInt()}px",
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }
      }

      // Timeline Filmstrip
      if (project != null) {
        TimelineFilmstrip(
          frames = uiState.frames,
          currentFrameIndex = uiState.currentFrameIndex,
          totalPlaybackFrames = uiState.totalPlaybackFrames,
          fps = project.fps,
          isPlaying = uiState.isPlaying,
          loopPlayback = uiState.loopPlayback,
          backgroundArgb = project.backgroundColorArgb,
          onSelectFrame = viewModel::selectFrame,
          onTogglePlay = viewModel::togglePlay,
          onToggleLoop = viewModel::toggleLoop,
          onAddBlankFrame = viewModel::addBlankFrame,
          onDuplicateFrame = viewModel::duplicateCurrentFrame,
          onDeleteFrame = viewModel::deleteCurrentFrame,
          onUpdateHold = viewModel::updateCurrentFrameHold,
          onOpenGridOrganizer = { showGridSheet = true },
        )
      }
    }
  }

  // Modals
  val project = uiState.project
  if (showGridSheet && project != null) {
    FrameGridDragDropSheet(
      frames = uiState.frames,
      totalPlaybackFrames = uiState.totalPlaybackFrames,
      backgroundArgb = project.backgroundColorArgb,
      onSelectFrame = viewModel::selectFrame,
      onReorderFrames = viewModel::reorderFrames,
      onUpdateHold = viewModel::updateFrameHold,
      onExpandTo1000Frames = { viewModel.expandToTargetFrames(MAX_TOTAL_PLAYBACK_FRAMES) },
      onImportMoreImages = {
        multiImagePicker.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
      },
      onDeleteFrame = viewModel::deleteFrameById,
      onDismiss = { showGridSheet = false },
    )
  }

  if (showLayersSheet) {
    LayersBottomSheet(
      layers = uiState.currentFrame?.layers.orEmpty(),
      activeLayerId = uiState.activeLayerId,
      onSelectLayer = viewModel::selectLayer,
      onAddLayer = viewModel::addLayer,
      onToggleVisibility = viewModel::toggleLayerVisibility,
      onUpdateOpacity = viewModel::updateLayerOpacity,
      onDeleteLayer = viewModel::deleteLayer,
      onDismiss = { showLayersSheet = false },
    )
  }

  if (showOnionSheet) {
    OnionSkinSheet(
      config = uiState.onionSkin,
      onUpdate = viewModel::updateOnionSkin,
      onDismiss = { showOnionSheet = false },
    )
  }

  if (showExportSheet && project != null) {
    ExportAndShareSheet(
      projectTitle = project.title,
      fps = project.fps,
      totalPlaybackFrames = uiState.totalPlaybackFrames,
      exportState = uiState.exportState,
      onStartExport = viewModel::startExport,
      onShare = viewModel::shareExportResult,
      onReset = viewModel::resetExportState,
      onDismiss = { showExportSheet = false },
    )
  }

  if (showFpsDialog && project != null) {
    var tempFps by remember(project.fps) { mutableIntStateOf(project.fps) }
    AlertDialog(
      onDismissRequest = { showFpsDialog = false },
      title = { Text("Adjust Project Frame Rate") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("$tempFps FPS", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
          Slider(
            value = tempFps.toFloat(),
            onValueChange = { tempFps = it.roundToInt().coerceIn(1, 60) },
            valueRange = 1f..60f,
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.updateFps(tempFps)
            showFpsDialog = false
          }
        ) {
          Text("Apply")
        }
      },
      dismissButton = {
        TextButton(onClick = { showFpsDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun ToolChip(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceContainer,
    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
      Spacer(Modifier.width(4.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color =
          if (selected) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
