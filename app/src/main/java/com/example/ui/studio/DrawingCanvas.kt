package com.example.ui.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.local.FrameLayerEntity
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun DrawingCanvas(
  canvasWidth: Int,
  canvasHeight: Int,
  backgroundArgb: Long,
  layers: List<FrameLayerEntity>,
  bitmapProvider: (String) -> Bitmap?,
  prevOnionBitmap: Bitmap?,
  nextOnionBitmap: Bitmap?,
  onionSkin: OnionSkinConfig,
  activeTool: StudioTool,
  brushColor: Color,
  brushSizePx: Float,
  brushOpacity: Float,
  isPlaying: Boolean,
  bitmapVersion: Int,
  onCommitStroke: (List<Pair<Float, Float>>) -> Unit,
  modifier: Modifier = Modifier,
) {
  var zoom by remember { mutableFloatStateOf(1f) }
  var pan by remember { mutableStateOf(Offset.Zero) }
  val activeStroke = remember { mutableStateListOf<Pair<Float, Float>>() }
  var isDrawing by remember { mutableStateOf(false) }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .clipToBounds()
        .background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.Center,
  ) {
    val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    val padFactor = 0.92f
    val fitScale = min((stageW * padFactor) / canvasWidth, (stageH * padFactor) / canvasHeight)

    val displayScale = fitScale * zoom
    val drawW = canvasWidth * displayScale
    val drawH = canvasHeight * displayScale
    val originX = (stageW - drawW) / 2f + pan.x
    val originY = (stageH - drawH) / 2f + pan.y

    val gestureModifier =
      if (isPlaying) Modifier
      else
        Modifier.pointerInput(canvasWidth, canvasHeight, displayScale, originX, originY) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var multiTouchStarted = false
            activeStroke.clear()

            val startBmpX = ((down.position.x - originX) / displayScale).coerceIn(0f, canvasWidth.toFloat())
            val startBmpY = ((down.position.y - originY) / displayScale).coerceIn(0f, canvasHeight.toFloat())
            activeStroke.add(startBmpX to startBmpY)
            isDrawing = true

            while (true) {
              val event = awaitPointerEvent()
              val pressedCount = event.changes.count { it.pressed }
              if (pressedCount > 1) {
                multiTouchStarted = true
                isDrawing = false
                activeStroke.clear()

                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                zoom = (zoom * zoomChange).coerceIn(0.6f, 5f)
                pan += panChange
                event.changes.forEach { if (it.positionChanged()) it.consume() }
              } else if (pressedCount == 1) {
                val change = event.changes.firstOrNull { it.pressed } ?: break
                if (!multiTouchStarted && isDrawing) {
                  val bx = ((change.position.x - originX) / displayScale).coerceIn(0f, canvasWidth.toFloat())
                  val by = ((change.position.y - originY) / displayScale).coerceIn(0f, canvasHeight.toFloat())
                  val last = activeStroke.lastOrNull()
                  if (last == null || kotlin.math.hypot((bx - last.first).toDouble(), (by - last.second).toDouble()) >= 1.5) {
                    activeStroke.add(bx to by)
                  }
                  change.consume()
                }
              } else {
                break
              }
            }

            if (!multiTouchStarted && activeStroke.isNotEmpty()) {
              onCommitStroke(activeStroke.toList())
            }
            activeStroke.clear()
            isDrawing = false
          }
        }

    Canvas(modifier = Modifier.fillMaxSize().then(gestureModifier)) {
      // Touch bitmapVersion to recompose when offscreen bitmaps update
      @Suppress("UNUSED_EXPRESSION")
      bitmapVersion

      val dstOffset = IntOffset(originX.roundToInt(), originY.roundToInt())
      val dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))

      // Drop shadow frame border
      drawRect(
        color = Color(0xFF2B3242),
        topLeft = Offset(originX - 2f, originY - 2f),
        size = androidx.compose.ui.geometry.Size(drawW + 4f, drawH + 4f),
      )

      // Paper background
      drawRect(
        color = Color(backgroundArgb.toInt()),
        topLeft = Offset(originX, originY),
        size = androidx.compose.ui.geometry.Size(drawW, drawH),
      )

      // Onion skin overlays (hidden during active playback)
      if (!isPlaying && onionSkin.enabled) {
        if (onionSkin.showPrev && prevOnionBitmap != null) {
          drawImage(
            image = prevOnionBitmap.asImageBitmap(),
            dstOffset = dstOffset,
            dstSize = dstSize,
            alpha = onionSkin.opacity,
            colorFilter = ColorFilter.tint(StudioCyan, BlendMode.SrcAtop),
          )
        }
        if (onionSkin.showNext && nextOnionBitmap != null) {
          drawImage(
            image = nextOnionBitmap.asImageBitmap(),
            dstOffset = dstOffset,
            dstSize = dstSize,
            alpha = onionSkin.opacity,
            colorFilter = ColorFilter.tint(StudioCoral, BlendMode.SrcAtop),
          )
        }
      }

      // Frame layers
      for (layer in layers.sortedBy { it.layerIndex }) {
        if (!layer.isVisible || layer.opacity <= 0.005f) continue
        val bmp = bitmapProvider(layer.id) ?: continue
        drawImage(
          image = bmp.asImageBitmap(),
          dstOffset = dstOffset,
          dstSize = dstSize,
          alpha = layer.opacity.coerceIn(0f, 1f),
        )
      }

      // Live stroke preview
      if (activeStroke.isNotEmpty() && activeTool != StudioTool.EYEDROPPER) {
        val previewColor =
          if (activeTool == StudioTool.ERASER) Color(backgroundArgb.toInt()).copy(alpha = 0.85f)
          else brushColor.copy(alpha = brushOpacity)
        val strokeW = (brushSizePx * displayScale).coerceAtLeast(2f)

        if (activeStroke.size == 1) {
          val p = activeStroke.first()
          drawCircle(
            color = previewColor,
            radius = strokeW / 2f,
            center = Offset(originX + p.first * displayScale, originY + p.second * displayScale),
          )
        } else {
          val path = Path().apply {
            val first = activeStroke.first()
            moveTo(originX + first.first * displayScale, originY + first.second * displayScale)
            for (i in 1 until activeStroke.size) {
              val prev = activeStroke[i - 1]
              val curr = activeStroke[i]
              val px = originX + prev.first * displayScale
              val py = originY + prev.second * displayScale
              val cx = originX + curr.first * displayScale
              val cy = originY + curr.second * displayScale
              quadraticTo(px, py, (px + cx) / 2f, (py + cy) / 2f)
            }
            val last = activeStroke.last()
            lineTo(originX + last.first * displayScale, originY + last.second * displayScale)
          }
          drawPath(
            path = path,
            color = previewColor,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        }
      }
    }

    // Zoom indicator & reset pill
    if (zoom != 1f || pan != Offset.Zero) {
      SmallFloatingActionButton(
        onClick = {
          zoom = 1f
          pan = Offset.Zero
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            Icons.Default.CenterFocusStrong,
            contentDescription = "Reset zoom",
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text("${(zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        }
      }
    }

    // Onion skin legend badge
    if (!isPlaying && onionSkin.enabled && (prevOnionBitmap != null || nextOnionBitmap != null)) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier =
          Modifier.align(Alignment.TopStart)
            .padding(10.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (onionSkin.showPrev && prevOnionBitmap != null) {
            Box(Modifier.size(8.dp).background(StudioCyan, RoundedCornerShape(4.dp)))
            Spacer(Modifier.width(4.dp))
            Text("Prev", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(8.dp))
          }
          if (onionSkin.showNext && nextOnionBitmap != null) {
            Box(Modifier.size(8.dp).background(StudioCoral, RoundedCornerShape(4.dp)))
            Spacer(Modifier.width(4.dp))
            Text("Next", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }
}
