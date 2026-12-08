package com.example.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.data.local.FrameLayerEntity
import com.example.data.local.FrameWithLayers
import com.example.data.local.MAX_TOTAL_PLAYBACK_FRAMES
import com.example.export.ExportFormat
import com.example.export.SocialShareTarget
import java.io.File
import kotlin.math.roundToInt

@Composable
fun TimelineFilmstrip(
  frames: List<FrameWithLayers>,
  currentFrameIndex: Int,
  totalPlaybackFrames: Int,
  fps: Int,
  isPlaying: Boolean,
  loopPlayback: Boolean,
  backgroundArgb: Long,
  onSelectFrame: (Int) -> Unit,
  onTogglePlay: () -> Unit,
  onToggleLoop: () -> Unit,
  onAddBlankFrame: () -> Unit,
  onDuplicateFrame: () -> Unit,
  onDeleteFrame: () -> Unit,
  onUpdateHold: (Int) -> Unit,
  onOpenGridOrganizer: () -> Unit,
) {
  val listState = rememberLazyListState()
  LaunchedEffect(currentFrameIndex) {
    if (currentFrameIndex in frames.indices) {
      listState.animateScrollToItem(currentFrameIndex)
    }
  }

  val activeFrame = frames.getOrNull(currentFrameIndex)
  val currentHold = activeFrame?.frame?.holdCount ?: 1

  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 4.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Playback & Frame Action Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onTogglePlay,
            modifier = Modifier.size(44.dp).testTag("play_pause_button"),
          ) {
            Icon(
              imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
              contentDescription = if (isPlaying) "Pause" else "Play",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(onClick = onToggleLoop, modifier = Modifier.size(40.dp)) {
            Icon(
              imageVector = Icons.Default.Loop,
              contentDescription = "Loop playback",
              tint =
                if (loopPlayback) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Text(
            text = "${currentFrameIndex + 1}/${frames.size} • $totalPlaybackFrames/$MAX_TOTAL_PLAYBACK_FRAMES @ ${fps}fps",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          // Per-frame hold stepper
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.padding(end = 4.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              TextButton(
                onClick = { if (currentHold > 1) onUpdateHold(currentHold - 1) },
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.size(32.dp),
              ) {
                Text("-", style = MaterialTheme.typography.labelLarge)
              }
              Text(
                text = "${currentHold}x",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
              TextButton(
                onClick = { onUpdateHold(currentHold + 1) },
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.size(32.dp),
              ) {
                Text("+", style = MaterialTheme.typography.labelLarge)
              }
            }
          }

          IconButton(
            onClick = onDuplicateFrame,
            modifier = Modifier.size(38.dp).testTag("duplicate_frame_button"),
          ) {
            Icon(
              Icons.Default.ContentCopy,
              contentDescription = "Duplicate frame",
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(
            onClick = onDeleteFrame,
            modifier = Modifier.size(38.dp).testTag("delete_frame_button"),
          ) {
            Icon(
              Icons.Default.Delete,
              contentDescription = "Delete frame",
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(
            onClick = onOpenGridOrganizer,
            modifier = Modifier.size(40.dp).testTag("open_grid_reorder_button"),
          ) {
            Icon(
              Icons.Default.GridView,
              contentDescription = "Reorder frames drag and drop",
              tint = MaterialTheme.colorScheme.tertiary,
            )
          }
        }
      }

      // Filmstrip
      LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        itemsIndexed(frames, key = { _, item -> item.frame.id }) { idx, fwl ->
          val selected = idx == currentFrameIndex
          Box(
            modifier =
              Modifier.size(width = 60.dp, height = 68.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(backgroundArgb.toInt()))
                .border(
                  width = if (selected) 2.5.dp else 1.dp,
                  color =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                  shape = RoundedCornerShape(8.dp),
                )
                .clickable { onSelectFrame(idx) }
                .testTag("timeline_frame_$idx"),
          ) {
            val thumb = fwl.frame.thumbnailPath?.let { File(it) }
            if (thumb != null && thumb.exists()) {
              AsyncImage(
                model = thumb,
                contentDescription = "Frame ${idx + 1}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
              )
            }
            // Frame index badge
            Surface(
              color = Color.Black.copy(alpha = 0.65f),
              shape = RoundedCornerShape(4.dp),
              modifier = Modifier.align(Alignment.TopStart).padding(3.dp),
            ) {
              Text(
                text = "${idx + 1}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
              )
            }
            if (fwl.frame.holdCount > 1) {
              Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp),
              ) {
                Text(
                  text = "${fwl.frame.holdCount}x",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
                )
              }
            }
          }
        }

        item {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier =
              Modifier.size(width = 56.dp, height = 68.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .clickable(onClick = onAddBlankFrame)
                .testTag("add_frame_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                Icons.Default.Add,
                contentDescription = "Add blank frame",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameGridDragDropSheet(
  frames: List<FrameWithLayers>,
  totalPlaybackFrames: Int,
  backgroundArgb: Long,
  onSelectFrame: (Int) -> Unit,
  onReorderFrames: (List<String>) -> Unit,
  onUpdateHold: (frameId: String, hold: Int) -> Unit,
  onExpandTo1000Frames: () -> Unit,
  onImportMoreImages: () -> Unit,
  onDeleteFrame: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  val localFrames = remember { mutableStateListOf<FrameWithLayers>() }
  var draggingId by remember { mutableStateOf<String?>(null) }
  var dragDeltaX by remember { mutableFloatStateOf(0f) }
  var dragDeltaY by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(frames) {
    if (draggingId == null) {
      localFrames.clear()
      localFrames.addAll(frames)
    }
  }

  val gridState = rememberLazyGridState()

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("Timeline Frame Organizer", style = MaterialTheme.typography.titleLarge)
          Text(
            "Long-press & drag any frame to reorder • $totalPlaybackFrames / $MAX_TOTAL_PLAYBACK_FRAMES frames",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Default.Close, contentDescription = "Close frame organizer")
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onImportMoreImages,
          modifier = Modifier.weight(1f).testTag("grid_import_images_button"),
        ) {
          Icon(Icons.Default.Collections, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Import Images", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(
          onClick = onExpandTo1000Frames,
          enabled = localFrames.isNotEmpty(),
          modifier = Modifier.weight(1f).testTag("expand_1000_frames_button"),
        ) {
          Text("Hold-Fill → 1000", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }

      LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        contentPadding = PaddingValues(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize().testTag("drag_drop_frame_grid"),
      ) {
        itemsIndexed(localFrames, key = { _, item -> item.frame.id }) { idx, fwl ->
          val isDragging = draggingId == fwl.frame.id
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = if (isDragging) 10.dp else 1.dp,
            modifier =
              Modifier.fillMaxWidth()
                .zIndex(if (isDragging) 1f else 0f)
                .offset {
                  if (isDragging) IntOffset(dragDeltaX.roundToInt(), dragDeltaY.roundToInt())
                  else IntOffset.Zero
                }
                .border(
                  width = if (isDragging) 2.dp else 1.dp,
                  color =
                    if (isDragging) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                  shape = MaterialTheme.shapes.small,
                )
                .pointerInput(fwl.frame.id) {
                  detectDragGesturesAfterLongPress(
                    onDragStart = {
                      draggingId = fwl.frame.id
                      dragDeltaX = 0f
                      dragDeltaY = 0f
                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDrag = { change, dragAmount ->
                      change.consume()
                      dragDeltaX += dragAmount.x
                      dragDeltaY += dragAmount.y

                      val fromIdx = localFrames.indexOfFirst { it.frame.id == fwl.frame.id }
                      if (fromIdx == -1) return@detectDragGesturesAfterLongPress

                      val currentInfo =
                        gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == fromIdx }
                          ?: return@detectDragGesturesAfterLongPress
                      val centerX = currentInfo.offset.x + currentInfo.size.width / 2f + dragDeltaX
                      val centerY = currentInfo.offset.y + currentInfo.size.height / 2f + dragDeltaY

                      val targetInfo =
                        gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                          item.index != fromIdx &&
                            centerX >= item.offset.x &&
                            centerX <= item.offset.x + item.size.width &&
                            centerY >= item.offset.y &&
                            centerY <= item.offset.y + item.size.height
                        }
                      if (targetInfo != null && targetInfo.index in localFrames.indices) {
                        val moved = localFrames.removeAt(fromIdx)
                        localFrames.add(targetInfo.index, moved)
                        dragDeltaX -= (targetInfo.offset.x - currentInfo.offset.x)
                        dragDeltaY -= (targetInfo.offset.y - currentInfo.offset.y)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      }
                    },
                    onDragEnd = {
                      draggingId = null
                      dragDeltaX = 0f
                      dragDeltaY = 0f
                      onReorderFrames(localFrames.map { it.frame.id })
                    },
                    onDragCancel = {
                      draggingId = null
                      dragDeltaX = 0f
                      dragDeltaY = 0f
                    },
                  )
                }
                .clickable {
                  onSelectFrame(idx)
                  onDismiss()
                },
          ) {
            Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Box(
                modifier =
                  Modifier.fillMaxWidth()
                    .height(86.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(backgroundArgb.toInt())),
              ) {
                val thumb = fwl.frame.thumbnailPath?.let { File(it) }
                if (thumb != null && thumb.exists()) {
                  AsyncImage(
                    model = thumb,
                    contentDescription = "Frame ${idx + 1}",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                  )
                }
                Icon(
                  Icons.Default.DragIndicator,
                  contentDescription = "Drag handle",
                  tint = Color.White.copy(alpha = 0.8f),
                  modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp),
                )
                Surface(
                  color = Color.Black.copy(alpha = 0.7f),
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                ) {
                  Text(
                    "#${idx + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  "Hold ${fwl.frame.holdCount}x",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.secondary,
                )
                Row {
                  Text(
                    "−",
                    style = MaterialTheme.typography.titleMedium,
                    modifier =
                      Modifier.clickable {
                          if (fwl.frame.holdCount > 1) {
                            onUpdateHold(fwl.frame.id, fwl.frame.holdCount - 1)
                          }
                        }
                        .padding(horizontal = 6.dp),
                  )
                  Text(
                    "+",
                    style = MaterialTheme.typography.titleMedium,
                    modifier =
                      Modifier.clickable {
                          onUpdateHold(fwl.frame.id, fwl.frame.holdCount + 1)
                        }
                        .padding(horizontal = 6.dp),
                  )
                  if (localFrames.size > 1) {
                    Icon(
                      Icons.Default.Close,
                      contentDescription = "Remove frame",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier =
                        Modifier.size(16.dp).clickable { onDeleteFrame(fwl.frame.id) },
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersBottomSheet(
  layers: List<FrameLayerEntity>,
  activeLayerId: String?,
  onSelectLayer: (String) -> Unit,
  onAddLayer: (String) -> Unit,
  onToggleVisibility: (FrameLayerEntity) -> Unit,
  onUpdateOpacity: (FrameLayerEntity, Float) -> Unit,
  onDeleteLayer: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
          Spacer(Modifier.width(8.dp))
          Text("Frame Layers", style = MaterialTheme.typography.titleLarge)
        }
        Button(
          onClick = { onAddLayer("Layer ${layers.size + 1}") },
          modifier = Modifier.testTag("add_layer_button"),
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Add Layer")
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxWidth().height(260.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        itemsIndexed(layers.sortedByDescending { it.layerIndex }, key = { _, l -> l.id }) { _, layer ->
          val selected = layer.id == activeLayerId
          Surface(
            shape = MaterialTheme.shapes.small,
            color =
              if (selected) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
              else MaterialTheme.colorScheme.surfaceContainer,
            modifier =
              Modifier.fillMaxWidth()
                .border(
                  width = if (selected) 1.5.dp else 1.dp,
                  color =
                    if (selected) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.outline,
                  shape = MaterialTheme.shapes.small,
                )
                .clickable { onSelectLayer(layer.id) },
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = layer.name,
                  style = MaterialTheme.typography.titleMedium,
                  modifier = Modifier.weight(1f),
                )
                Row {
                  IconButton(onClick = { onToggleVisibility(layer) }) {
                    Icon(
                      imageVector =
                        if (layer.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                      contentDescription = "Toggle layer visibility",
                    )
                  }
                  if (layers.size > 1) {
                    IconButton(onClick = { onDeleteLayer(layer.id) }) {
                      Icon(Icons.Default.Delete, contentDescription = "Delete layer")
                    }
                  }
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Opacity", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(8.dp))
                Slider(
                  value = layer.opacity,
                  onValueChange = { onUpdateOpacity(layer, it) },
                  valueRange = 0f..1f,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnionSkinSheet(
  config: OnionSkinConfig,
  onUpdate: (OnionSkinConfig) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text("Onion Skinning", style = MaterialTheme.typography.titleLarge)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Enable Onion Skin", style = MaterialTheme.typography.bodyLarge)
        Switch(
          checked = config.enabled,
          onCheckedChange = { onUpdate(config.copy(enabled = it)) },
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Previous Frame (Cyan)", style = MaterialTheme.typography.bodyMedium)
        Switch(
          checked = config.showPrev,
          onCheckedChange = { onUpdate(config.copy(showPrev = it)) },
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Next Frame (Coral)", style = MaterialTheme.typography.bodyMedium)
        Switch(
          checked = config.showNext,
          onCheckedChange = { onUpdate(config.copy(showNext = it)) },
        )
      }
      Column {
        Text(
          "Ghost Opacity: ${(config.opacity * 100).roundToInt()}%",
          style = MaterialTheme.typography.bodySmall,
        )
        Slider(
          value = config.opacity,
          onValueChange = { onUpdate(config.copy(opacity = it)) },
          valueRange = 0.08f..0.7f,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportAndShareSheet(
  projectTitle: String,
  fps: Int,
  totalPlaybackFrames: Int,
  exportState: ExportUiState,
  onStartExport: (ExportFormat) -> Unit,
  onShare: (com.example.export.ExportResult, SocialShareTarget) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedFormat by remember { mutableStateOf(ExportFormat.MP4) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text("Export & Share to Social Media", style = MaterialTheme.typography.titleLarge)
      Text(
        "$projectTitle • $totalPlaybackFrames frames @ $fps FPS (${"%.1f".format(totalPlaybackFrames.toFloat() / fps)}s)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ExportFormat.entries.forEach { format ->
          FilterChip(
            selected = selectedFormat == format,
            onClick = {
              selectedFormat = format
              onReset()
            },
            label = { Text(format.label) },
          )
        }
      }

      when (exportState) {
        is ExportUiState.Idle -> {
          Button(
            onClick = { onStartExport(selectedFormat) },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("render_export_button"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
          ) {
            Text("Render & Save ${selectedFormat.label}")
          }
        }
        is ExportUiState.Exporting -> {
          val fraction =
            if (exportState.total > 0) exportState.done.toFloat() / exportState.total else 0f
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            Text(
              "Encoding ${exportState.format.label}: ${exportState.done} / ${exportState.total} frames...",
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
        is ExportUiState.Done -> {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  "Ready! ${exportState.result.totalFramesRendered} frames rendered",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  if (exportState.result.galleryUri != null) "Saved to device Gallery & ready to share."
                  else "File rendered and ready to share.",
                  style = MaterialTheme.typography.bodySmall,
                )
              }
            }
          }

          Text("Direct Social Share", style = MaterialTheme.typography.titleMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(SocialShareTarget.entries) { _, target ->
              Button(
                onClick = { onShare(exportState.result, target) },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor =
                      if (target == SocialShareTarget.SYSTEM_SHARE) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor =
                      if (target == SocialShareTarget.SYSTEM_SHARE) MaterialTheme.colorScheme.onPrimary
                      else MaterialTheme.colorScheme.onSurface,
                  ),
                modifier = Modifier.testTag("share_${target.name.lowercase()}_button"),
              ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(target.label)
              }
            }
          }
        }
        is ExportUiState.Error -> {
          Text(
            text = exportState.message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
          )
          Button(onClick = { onStartExport(selectedFormat) }) {
            Text("Retry Export")
          }
        }
      }
    }
  }
}
