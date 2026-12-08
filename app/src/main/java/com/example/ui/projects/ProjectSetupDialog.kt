package com.example.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.CanvasPreset
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectSetupDialog(
  initialTitle: String = "My Animation",
  confirmLabel: String = "Start Animating",
  onDismiss: () -> Unit,
  onConfirm: (title: String, fps: Int, preset: CanvasPreset, backgroundArgb: Long) -> Unit,
) {
  var title by remember { mutableStateOf(initialTitle) }
  var fps by remember { mutableIntStateOf(12) }
  var selectedPreset by remember { mutableStateOf(CanvasPreset.PORTRAIT_9_16) }
  var selectedBg by remember { mutableLongStateOf(0xFFFFFFFFL) }

  // Live FPS cadence indicator
  var bounceStep by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(fps) {
    val frameDelayMs = (1000L / fps.coerceIn(1, 60)).coerceAtLeast(16L)
    var pos = 0
    while (true) {
      bounceStep = (pos % 12) / 11f
      pos++
      delay(frameDelayMs)
    }
  }

  val bgOptions =
    listOf(
      "Paper White" to 0xFFFFFFFFL,
      "Warm Cream" to 0xFFFDF6E3L,
      "Dark Slate" to 0xFF151822L,
      "Obsidian" to 0xFF0A0C10L,
    )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp)
          .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "Pre-Start Project Setup",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Choose your frame rate (FPS) and canvas before starting",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Default.Close, contentDescription = "Close setup")
        }
      }

      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("Animation Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("project_title_input"),
      )

      // FPS Chooser with live animated preview
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Default.Speed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = "Frame Rate",
                style = MaterialTheme.typography.titleMedium,
              )
            }
            Text(
              text = "$fps FPS",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }

          // Live cadence bar showing how smooth the chosen FPS feels
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              repeat(12) { idx ->
                val active = (idx / 11f) <= bounceStep && (idx / 11f) >= (bounceStep - 0.12f)
                Box(
                  modifier =
                    Modifier.size(if (active) 12.dp else 6.dp)
                      .clip(CircleShape)
                      .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline
                      )
                )
              }
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(6, 12, 18, 24, 30, 60).forEach { presetFps ->
              FilterChip(
                selected = fps == presetFps,
                onClick = { fps = presetFps },
                label = { Text("$presetFps FPS") },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  ),
              )
            }
          }

          Slider(
            value = fps.toFloat(),
            onValueChange = { fps = it.roundToInt().coerceIn(1, 60) },
            valueRange = 1f..60f,
            colors =
              SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
              ),
          )
          Text(
            text = "1,000 frames at $fps FPS = ${"%.1f".format(1000f / fps)}s max video",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Canvas Aspect Ratio
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Canvas Format", style = MaterialTheme.typography.titleMedium)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CanvasPreset.entries.forEach { preset ->
            val selected = preset == selectedPreset
            Surface(
              shape = MaterialTheme.shapes.small,
              color =
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
              modifier =
                Modifier.weight(1f)
                  .clip(MaterialTheme.shapes.small)
                  .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color =
                      if (selected) MaterialTheme.colorScheme.secondary
                      else MaterialTheme.colorScheme.outline,
                    shape = MaterialTheme.shapes.small,
                  )
                  .clickable { selectedPreset = preset }
                  .padding(vertical = 10.dp, horizontal = 6.dp),
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = preset.label,
                  style = MaterialTheme.typography.titleMedium,
                  color =
                    if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = preset.subtitle.substringBefore(" •"),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      // Background Paper Swatches
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Canvas Paper", style = MaterialTheme.typography.titleMedium)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          bgOptions.forEach { (label, argb) ->
            val isSelected = selectedBg == argb
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier =
                Modifier.weight(1f)
                  .clip(MaterialTheme.shapes.small)
                  .clickable { selectedBg = argb }
                  .padding(4.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(36.dp)
                    .clip(CircleShape)
                    .background(Color(argb.toInt()))
                    .border(
                      width = if (isSelected) 2.5.dp else 1.dp,
                      color =
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline,
                      shape = CircleShape,
                    )
              )
              Spacer(Modifier.height(4.dp))
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      Button(
        onClick = { onConfirm(title, fps, selectedPreset, selectedBg) },
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("confirm_project_setup_button"),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      ) {
        Text(confirmLabel, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}
