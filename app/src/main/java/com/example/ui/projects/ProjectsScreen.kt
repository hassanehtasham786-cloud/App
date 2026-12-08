package com.example.ui.projects

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.MAX_TOTAL_PLAYBACK_FRAMES
import com.example.data.local.ProjectWithStats
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.io.File

private const val GOOGLE_FLOW_URL = "https://labs.google/fx/tools/flow"

@Composable
fun ProjectsScreen(
  viewModel: ProjectsViewModel,
  onOpenProject: (String) -> Unit,
  onCreateAndImportImages: (projectId: String, uris: List<Uri>) -> Unit,
  onOpenAiAgent: () -> Unit,
) {
  val projects by viewModel.projects.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val signedInEmail = Firebase.auth.currentUser?.email

  var setupMode by remember { mutableStateOf<String?>(null) } // "sketch" or "import"
  var pendingImportProjectId by remember { mutableStateOf<String?>(null) }

  val multiImagePicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_TOTAL_PLAYBACK_FRAMES)
    ) { uris ->
      val pid = pendingImportProjectId
      pendingImportProjectId = null
      if (pid != null) {
        onCreateAndImportImages(pid, uris)
      }
    }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      val gridColumns =
        when {
          maxWidth >= 840.dp -> 3
          maxWidth >= 560.dp -> 2
          else -> 1
        }

      LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        // Top Header
        item(span = { GridItemSpan(gridColumns) }) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier =
                  Modifier.size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                      Brush.linearGradient(
                        listOf(
                          MaterialTheme.colorScheme.primary,
                          MaterialTheme.colorScheme.secondary,
                        )
                      )
                    ),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  Icons.Default.MovieCreation,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(22.dp),
                )
              }
              Spacer(Modifier.width(12.dp))
              Column {
                Text(
                  text = "FrameCraft",
                  style = MaterialTheme.typography.headlineMedium,
                  color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                  text = "2D Animation & AI Story Studio",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = {
                  val intent = Intent(Intent.ACTION_VIEW, Uri.parse(GOOGLE_FLOW_URL))
                  context.startActivity(intent)
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.testTag("open_google_flow_button"),
              ) {
                Icon(
                  Icons.AutoMirrored.Filled.OpenInNew,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Flow", style = MaterialTheme.typography.labelMedium)
              }

              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier =
                  Modifier.clip(CircleShape)
                    .clickable { onOpenAiAgent() }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("gmail_status_chip"),
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    Icons.Default.AccountCircle,
                    contentDescription = "Google Account",
                    tint =
                      if (signedInEmail != null) MaterialTheme.colorScheme.secondary
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                  )
                  if (signedInEmail != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                      text = signedInEmail.substringBefore("@"),
                      style = MaterialTheme.typography.labelSmall,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        }

        // Action Launchpad Cards
        item(span = { GridItemSpan(gridColumns) }) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              StudioLaunchCard(
                title = "New Sketch",
                subtitle = "Choose FPS & draw",
                icon = Icons.Default.Add,
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).testTag("new_sketch_button"),
                onClick = { setupMode = "sketch" },
              )
              StudioLaunchCard(
                title = "Multi-Import",
                subtitle = "1–1000 images → frames",
                icon = Icons.Default.Collections,
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f).testTag("multi_import_project_button"),
                onClick = { setupMode = "import" },
              )
            }

            // AI Story Agent Banner Card
            Surface(
              shape = MaterialTheme.shapes.large,
              color = MaterialTheme.colorScheme.surfaceContainer,
              modifier =
                Modifier.fillMaxWidth()
                  .clip(MaterialTheme.shapes.large)
                  .border(
                    1.dp,
                    Brush.horizontalGradient(
                      listOf(
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                      )
                    ),
                    MaterialTheme.shapes.large,
                  )
                  .clickable { onOpenAiAgent() }
                  .testTag("ai_story_agent_card"),
            ) {
              Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.weight(1f),
                ) {
                  Box(
                    modifier =
                      Modifier.size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      Icons.Default.AutoAwesome,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.tertiary,
                    )
                  }
                  Spacer(Modifier.width(12.dp))
                  Column {
                    Text(
                      text = "AI Anime Story Agent",
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text =
                        if (signedInEmail != null)
                          "Script → consistent 24-frame batches → 1000 frames"
                        else "Sign in with Gmail to unlock consistent AI character & scene generation",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = MaterialTheme.colorScheme.tertiary,
                ) {
                  Text(
                    text = if (signedInEmail != null) "Open" else "Unlock",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }
        }

        // Empty Hero or Project Grid
        if (projects.isEmpty()) {
          item(span = { GridItemSpan(gridColumns) }) {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column {
                Image(
                  painter = painterResource(id = R.drawable.img_studio_hero),
                  contentDescription = "Dark animation studio illustration",
                  modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                  contentScale = ContentScale.Crop,
                )
                Column(
                  modifier = Modifier.padding(18.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = "Your Animation Desk Awaits",
                    style = MaterialTheme.typography.titleLarge,
                  )
                  Text(
                    text =
                      "Pick your FPS before starting, import up to 1,000 sequential images, sketch with layers & onion skinning, or let the AI Story Agent render consistent anime scenes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(Modifier.height(4.dp))
                  Button(
                    onClick = { setupMode = "sketch" },
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                      ),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("empty_start_button"),
                  ) {
                    Text("Create First Animation")
                  }
                }
              }
            }
          }
        } else {
          item(span = { GridItemSpan(gridColumns) }) {
            Text(
              text = "Recent Animations (${projects.size})",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 4.dp),
            )
          }

          items(projects, key = { it.project.id }) { item ->
            ProjectCard(
              item = item,
              onClick = { onOpenProject(item.project.id) },
              onDelete = { viewModel.deleteProject(item.project.id) },
            )
          }
        }
      }
    }
  }

  if (setupMode != null) {
    val isImportMode = setupMode == "import"
    ProjectSetupDialog(
      initialTitle = if (isImportMode) "Photo Flipbook" else "New Sketch",
      confirmLabel =
        if (isImportMode) "Choose Images & Start" else "Open Drawing Studio",
      onDismiss = { setupMode = null },
      onConfirm = { title, fps, preset, bg ->
        val mode = setupMode
        setupMode = null
        viewModel.createProject(title, fps, preset, bg) { createdId ->
          if (mode == "import") {
            pendingImportProjectId = createdId
            multiImagePicker.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          } else {
            onOpenProject(createdId)
          }
        }
      },
    )
  }
}

@Composable
private fun StudioLaunchCard(
  title: String,
  subtitle: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  accent: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainer,
    modifier =
      modifier
        .clip(MaterialTheme.shapes.large)
        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
        .clickable(onClick = onClick),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(icon, contentDescription = null, tint = accent)
      }
      Text(title, style = MaterialTheme.typography.titleMedium)
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ProjectCard(
  item: ProjectWithStats,
  onClick: () -> Unit,
  onDelete: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .testTag("project_card_${item.project.id}"),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(72.dp)
            .clip(MaterialTheme.shapes.small)
            .background(Color(item.project.backgroundColorArgb.toInt()))
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
      ) {
        val thumbFile = item.coverThumbnailPath?.let { File(it) }
        if (thumbFile != null && thumbFile.exists()) {
          AsyncImage(
            model = thumbFile,
            contentDescription = item.project.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
          )
        } else {
          Icon(
            Icons.Default.MovieCreation,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = item.project.title,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
          ) {
            Text(
              text = "${item.project.fps} FPS",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
          ) {
            Text(
              text = "${item.totalPlaybackFrames}/1000 frames",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text =
            "${item.keyframeCount} key(s) • ${"%.1f".format(item.durationSeconds)}s • ${item.project.canvasWidth}x${item.project.canvasHeight}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      IconButton(onClick = onDelete) {
        Icon(
          Icons.Default.DeleteOutline,
          contentDescription = "Delete project",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
