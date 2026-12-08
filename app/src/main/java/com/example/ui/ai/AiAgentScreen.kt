package com.example.ui.ai

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.AiAnimationAgent
import com.example.data.local.CanvasPreset
import com.example.data.local.StudioRepository
import com.example.firebase.AiStoryBibleRepository
import com.example.firebase.attemptAutoSignIn
import com.example.firebase.authStateFlow
import com.example.firebase.onGoogleSignInClicked
import com.example.firebase.signOutGoogle
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlin.math.roundToInt

private const val GOOGLE_FLOW_URL = "https://labs.google/fx/tools/flow"

@Composable
fun AiAgentEntryScreen(
  studioRepository: StudioRepository,
  firestoreDb: FirebaseFirestore,
  onOpenProject: (projectId: String, autoExport: Boolean) -> Unit,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)

  val auth = Firebase.auth
  val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  LaunchedEffect(Unit) {
    attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      scope = scope,
      onAuthSuccess = {},
      onUnauthenticated = {},
    )
  }

  val user = currentUser
  if (user == null) {
    AiGmailGateScreen(
      credentialManager = credentialManager,
      onBack = onBack,
    )
  } else {
    key(user.uid) {
      val vm: AiAgentViewModel =
        viewModel(
          key = user.uid,
          factory =
            AiAgentViewModel.provideFactory(
              currentUserId = user.uid,
              bibleRepository = AiStoryBibleRepository(firestoreDb, auth),
              studioRepository = studioRepository,
              agent = AiAnimationAgent(),
            ),
        )
      AiAgentStudioContent(
        userEmail = user.email ?: "Signed in",
        viewModel = vm,
        onSignOut = { signOutGoogle(credentialManager, scope) },
        onOpenProject = onOpenProject,
        onBack = onBack,
      )
    }
  }
}

@Composable
private fun AiGmailGateScreen(
  credentialManager: CredentialManager,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var isLoading by remember { mutableStateOf(false) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .padding(20.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Spacer(Modifier.width(8.dp))
        Text("AI Anime Story Agent", style = MaterialTheme.typography.titleLarge)
      }

      Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
      ) {
        Column(
          modifier = Modifier.padding(22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Box(
            modifier =
              Modifier.size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.tertiaryContainer),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Default.AutoAwesome,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.size(34.dp),
            )
          }

          Text(
            text = "Sign in with Gmail to Unlock AI Studio",
            style = MaterialTheme.typography.headlineSmall,
          )
          Text(
            text =
              "Connect your Google account to save Visual Bibles, auto-design anime Hero/Villain/Place sheets, generate up to 24 consistent keyframes per batch, and assemble 1,000-frame animations.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          if (errorMsg != null) {
            Text(
              text = errorMsg!!,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
            )
          }

          Button(
            onClick = {
              isLoading = true
              errorMsg = null
              onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { isLoading = false },
                onAuthError = { msg ->
                  isLoading = false
                  errorMsg = msg
                },
                onAuthCancelled = { isLoading = false },
              )
            },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("google_sign_in_button"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
          ) {
            if (isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
              )
            } else {
              Icon(Icons.Default.AccountCircle, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Sign in with Google")
            }
          }

          OutlinedButton(
            onClick = {
              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GOOGLE_FLOW_URL)))
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gate_google_flow_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open Google Flow on Web")
          }
        }
      }

      Spacer(Modifier.height(8.dp))
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiAgentStudioContent(
  userEmail: String,
  viewModel: AiAgentViewModel,
  onSignOut: () -> Unit,
  onOpenProject: (projectId: String, autoExport: Boolean) -> Unit,
  onBack: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val biblesState by viewModel.savedBibles.collectAsStateWithLifecycle()
  val context = LocalContext.current

  var pickingSlot by remember { mutableStateOf<String?>(null) }
  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      val slot = pickingSlot
      pickingSlot = null
      if (uri != null && slot != null) {
        viewModel.setReferencePhoto(slot, uri)
      }
    }

  val animeStyles =
    listOf(
      "High-contrast cel-shaded action anime",
      "90s Retro Shonen hand-drawn anime",
      "Soft Studio Ghibli watercolor anime",
      "Cyberpunk neon Tokyo anime",
    )

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      // Top Bar
      Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            IconButton(onClick = onBack) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column {
              Text("AI Story Agent", style = MaterialTheme.typography.titleLarge)
              Text(
                userEmail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
              onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GOOGLE_FLOW_URL)))
              }
            ) {
              Text("Flow")
              Spacer(Modifier.width(4.dp))
              Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
            }
            IconButton(onClick = onSignOut) {
              Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out")
            }
          }
        }
      }

      Column(
        modifier =
          Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Saved Cloud Bibles
        when (val b = biblesState) {
          is BiblesUiState.Success -> {
            if (b.items.isNotEmpty()) {
              Text("Saved Story Bibles", style = MaterialTheme.typography.titleMedium)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(b.items, key = { it.id }) { bible ->
                  FilterChip(
                    selected = false,
                    onClick = { viewModel.loadSavedBible(bible) },
                    label = { Text(bible.title, maxLines = 1) },
                  )
                }
              }
            }
          }
          is BiblesUiState.Error -> {
            Text(b.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
          }
          is BiblesUiState.Loading -> {}
        }

        if (state.errorMessage != null) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = state.errorMessage!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = viewModel::clearError) {
                Icon(Icons.Default.Clear, contentDescription = "Dismiss error")
              }
            }
          }
        }

        if (state.isWorking) {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(state.progressLabel, style = MaterialTheme.typography.bodyMedium)
              }
              if (state.totalKeyframesToBuild > 0) {
                LinearProgressIndicator(
                  progress = {
                    state.currentKeyframeIndex.toFloat() / state.totalKeyframesToBuild.coerceAtLeast(1)
                  },
                  modifier = Modifier.fillMaxWidth(),
                )
              } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
              }
            }
          }
        }

        when (state.step) {
          AgentStep.SCRIPT_INPUT -> {
            OutlinedTextField(
              value = state.title,
              onValueChange = viewModel::updateTitle,
              label = { Text("Episode / Animation Title") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("ai_title_input"),
            )

            OutlinedTextField(
              value = state.scriptText,
              onValueChange = viewModel::updateScript,
              label = { Text("Story Script (hero vs villain, action beats, setting)") },
              minLines = 4,
              maxLines = 8,
              modifier = Modifier.fillMaxWidth().testTag("ai_script_input"),
            )

            Text("Anime Art Style", style = MaterialTheme.typography.titleMedium)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              animeStyles.forEach { style ->
                FilterChip(
                  selected = state.animeStyle == style,
                  onClick = { viewModel::updateAnimeStyle.invoke(style) },
                  label = { Text(style.substringBefore(" anime"), maxLines = 1) },
                )
              }
            }

            // FPS, Batch Size (up to 24), and Hold-Fill Target (up to 1000 frames)
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text("FPS: ${state.fps} • Batch: ${state.batchKeyframeCount} keyframes • Target: ${state.targetTotalFrames} frames", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)

                Text("Frame Rate (${state.fps} FPS)", style = MaterialTheme.typography.bodySmall)
                Slider(
                  value = state.fps.toFloat(),
                  onValueChange = { viewModel.updateFps(it.roundToInt()) },
                  valueRange = 6f..60f,
                )

                Text("AI Keyframes Per Batch (${state.batchKeyframeCount} / 24 max)", style = MaterialTheme.typography.bodySmall)
                Slider(
                  value = state.batchKeyframeCount.toFloat(),
                  onValueChange = { viewModel.updateBatchKeyframeCount(it.roundToInt()) },
                  valueRange = 4f..24f,
                )

                Text("Assembled Video Frames (${state.targetTotalFrames} / 1000 max via hold fill)", style = MaterialTheme.typography.bodySmall)
                Slider(
                  value = state.targetTotalFrames.toFloat(),
                  onValueChange = { viewModel.updateTargetTotalFrames(it.roundToInt()) },
                  valueRange = 24f..1000f,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  CanvasPreset.entries.forEach { preset ->
                    FilterChip(
                      selected = state.canvasPreset == preset,
                      onClick = { viewModel.updateCanvasPreset(preset) },
                      label = { Text(preset.label) },
                    )
                  }
                }
              }
            }

            Text(
              "Optional Cast & Location References (AI auto-creates anime designs if blank)",
              style = MaterialTheme.typography.titleMedium,
            )

            ReferenceSlotCard(
              role = "Hero",
              hint = state.heroHint,
              bitmap = state.heroBitmap,
              onHintChange = viewModel::updateHeroHint,
              onPickPhoto = {
                pickingSlot = "hero"
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              },
              onClearPhoto = { viewModel.clearReferencePhoto("hero") },
            )
            ReferenceSlotCard(
              role = "Villain",
              hint = state.villainHint,
              bitmap = state.villainBitmap,
              onHintChange = viewModel::updateVillainHint,
              onPickPhoto = {
                pickingSlot = "villain"
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              },
              onClearPhoto = { viewModel.clearReferencePhoto("villain") },
            )
            ReferenceSlotCard(
              role = "Location / Place",
              hint = state.settingHint,
              bitmap = state.settingBitmap,
              onHintChange = viewModel::updateSettingHint,
              onPickPhoto = {
                pickingSlot = "setting"
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              },
              onClearPhoto = { viewModel.clearReferencePhoto("setting") },
            )

            Button(
              onClick = viewModel::buildVisualBibleAndMissingRefs,
              enabled = !state.isWorking,
              modifier = Modifier.fillMaxWidth().height(52.dp).testTag("prepare_visual_bible_button"),
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
              Icon(Icons.Default.AutoAwesome, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Lock Characters & Generate Anime Sheets")
            }
          }

          AgentStep.VISUAL_BIBLE -> {
            Text("Consistency Visual Bible Locked", style = MaterialTheme.typography.headlineSmall)
            Text(
              "These character & location references will be passed into every frame of the ${state.batchKeyframeCount}-keyframe batch so faces, outfits, and scenery stay consistent.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LockedSheetPreview(
              title = "Hero",
              description = state.heroDescription,
              bitmap = state.heroBitmap,
              isWorking = state.isWorking,
              onRegenerate = { viewModel.regenerateReferenceSheet("hero") },
            )
            LockedSheetPreview(
              title = "Villain",
              description = state.villainDescription,
              bitmap = state.villainBitmap,
              isWorking = state.isWorking,
              onRegenerate = { viewModel.regenerateReferenceSheet("villain") },
            )
            LockedSheetPreview(
              title = "Location / Setting",
              description = state.settingDescription,
              bitmap = state.settingBitmap,
              isWorking = state.isWorking,
              onRegenerate = { viewModel.regenerateReferenceSheet("setting") },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              OutlinedButton(
                onClick = { viewModel.backToStep(AgentStep.SCRIPT_INPUT) },
                enabled = !state.isWorking,
                modifier = Modifier.weight(1f).height(50.dp),
              ) {
                Text("Edit Script")
              }
              Button(
                onClick = viewModel::generateBatchAndAssemble,
                enabled = !state.isWorking,
                modifier = Modifier.weight(1.4f).height(50.dp).testTag("run_batch_agent_button"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
              ) {
                Text("Generate ${state.batchKeyframeCount}-Frame Batch")
              }
            }
          }

          AgentStep.BATCH_GENERATING, AgentStep.ASSEMBLED -> {
            if (state.generatedKeyframes.isNotEmpty()) {
              Text(
                "Generated Keyframes (${state.generatedKeyframes.size})",
                style = MaterialTheme.typography.titleMedium,
              )
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(state.generatedKeyframes) { idx, bmp ->
                  Box(
                    modifier =
                      Modifier.size(110.dp)
                        .clip(MaterialTheme.shapes.small)
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small),
                  ) {
                    Image(
                      bitmap = bmp.asImageBitmap(),
                      contentDescription = "Generated keyframe ${idx + 1}",
                      modifier = Modifier.fillMaxSize(),
                      contentScale = ContentScale.Crop,
                    )
                    Surface(
                      color = MaterialTheme.colorScheme.background.copy(alpha = 0.75f),
                      modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                    ) {
                      Text(
                        "#${idx + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                      )
                    }
                  }
                }
              }
            }

            if (state.step == AgentStep.ASSEMBLED && state.assembledProjectId != null) {
              val pid = state.assembledProjectId!!
              Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(8.dp))
                    Text("Assembled ${state.targetTotalFrames}-Frame Animation!", style = MaterialTheme.typography.titleMedium)
                  }
                  Text(
                    "${state.generatedKeyframes.size} consistent keyframes assembled with hold-fill @ ${state.fps} FPS.",
                    style = MaterialTheme.typography.bodySmall,
                  )

                  Button(
                    onClick = { onOpenProject(pid, false) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_assembled_studio_button"),
                  ) {
                    Icon(Icons.Default.MovieCreation, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Open in Drawing & Timeline Studio")
                  }

                  Button(
                    onClick = { onOpenProject(pid, true) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auto_export_assembled_button"),
                  ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Auto-Export MP4 / GIF & Share")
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

@Composable
private fun ReferenceSlotCard(
  role: String,
  hint: String,
  bitmap: Bitmap?,
  onHintChange: (String) -> Unit,
  onPickPhoto: () -> Unit,
  onClearPhoto: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(64.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
            .clickable(onClick = onPickPhoto),
        contentAlignment = Alignment.Center,
      ) {
        if (bitmap != null) {
          Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "$role reference",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
          )
        } else {
          Icon(
            Icons.Default.AddPhotoAlternate,
            contentDescription = "Pick $role image",
            tint = MaterialTheme.colorScheme.secondary,
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        OutlinedTextField(
          value = hint,
          onValueChange = onHintChange,
          label = { Text("$role (optional photo or description)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      if (bitmap != null) {
        IconButton(onClick = onClearPhoto) {
          Icon(Icons.Default.Clear, contentDescription = "Clear $role photo")
        }
      }
    }
  }
}

@Composable
private fun LockedSheetPreview(
  title: String,
  description: String,
  bitmap: Bitmap?,
  isWorking: Boolean,
  onRegenerate: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(84.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
      ) {
        if (bitmap != null) {
          Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "$title design sheet",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
          )
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(title, style = MaterialTheme.typography.titleMedium)
          TextButton(
            onClick = onRegenerate,
            enabled = !isWorking,
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Regen", style = MaterialTheme.typography.labelSmall)
          }
        }
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
