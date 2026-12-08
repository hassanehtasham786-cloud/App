package com.example.ui.ai

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiAnimationAgent
import com.example.ai.VisualBibleDescriptions
import com.example.data.local.CanvasPreset
import com.example.data.local.StudioRepository
import com.example.firebase.AiStoryBible
import com.example.firebase.AiStoryBibleRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "AiAgentViewModel"

enum class AgentStep {
  SCRIPT_INPUT,
  VISUAL_BIBLE,
  BATCH_GENERATING,
  ASSEMBLED,
}

sealed interface BiblesUiState {
  data object Loading : BiblesUiState
  data class Success(val items: List<AiStoryBible>) : BiblesUiState
  data class Error(val message: String) : BiblesUiState
}

data class AiAgentUiState(
  val step: AgentStep = AgentStep.SCRIPT_INPUT,
  val title: String = "Shadow Clash Episode 1",
  val scriptText: String = "",
  val animeStyle: String = "High-contrast cel-shaded action anime",
  val fps: Int = 12,
  val targetTotalFrames: Int = 240,
  val batchKeyframeCount: Int = 12,
  val canvasPreset: CanvasPreset = CanvasPreset.PORTRAIT_9_16,
  val heroHint: String = "",
  val villainHint: String = "",
  val settingHint: String = "",
  val heroDescription: String = "",
  val villainDescription: String = "",
  val settingDescription: String = "",
  val heroBitmap: Bitmap? = null,
  val villainBitmap: Bitmap? = null,
  val settingBitmap: Bitmap? = null,
  val generatedKeyframes: List<Bitmap> = emptyList(),
  val isWorking: Boolean = false,
  val progressLabel: String = "",
  val currentKeyframeIndex: Int = 0,
  val totalKeyframesToBuild: Int = 0,
  val errorMessage: String? = null,
  val assembledProjectId: String? = null,
)

class AiAgentViewModel(
  private val currentUserId: String,
  private val bibleRepository: AiStoryBibleRepository,
  private val studioRepository: StudioRepository,
  private val agent: AiAnimationAgent,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AiAgentUiState())
  val uiState: StateFlow<AiAgentUiState> = _uiState.asStateFlow()

  val savedBibles: StateFlow<BiblesUiState> =
    bibleRepository
      .observeBibles(currentUserId)
      .map<List<AiStoryBible>, BiblesUiState> { BiblesUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing AI story bibles", rootError)
        emit(BiblesUiState.Error(rootError.message ?: "Failed to load saved story bibles"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BiblesUiState.Loading,
      )

  fun updateTitle(v: String) = _uiState.update { it.copy(title = v) }
  fun updateScript(v: String) = _uiState.update { it.copy(scriptText = v) }
  fun updateAnimeStyle(v: String) = _uiState.update { it.copy(animeStyle = v) }
  fun updateFps(fps: Int) = _uiState.update { it.copy(fps = fps.coerceIn(1, 60)) }
  fun updateTargetTotalFrames(frames: Int) =
    _uiState.update { it.copy(targetTotalFrames = frames.coerceIn(1, 1000)) }
  fun updateBatchKeyframeCount(count: Int) =
    _uiState.update { it.copy(batchKeyframeCount = count.coerceIn(1, 24)) }
  fun updateCanvasPreset(preset: CanvasPreset) = _uiState.update { it.copy(canvasPreset = preset) }
  fun updateHeroHint(v: String) = _uiState.update { it.copy(heroHint = v) }
  fun updateVillainHint(v: String) = _uiState.update { it.copy(villainHint = v) }
  fun updateSettingHint(v: String) = _uiState.update { it.copy(settingHint = v) }
  fun clearError() = _uiState.update { it.copy(errorMessage = null) }

  fun loadSavedBible(bible: AiStoryBible) {
    _uiState.update {
      it.copy(
        title = bible.title,
        scriptText = bible.scriptText,
        animeStyle = bible.animeStyle,
        heroDescription = bible.heroDescription,
        villainDescription = bible.villainDescription,
        settingDescription = bible.settingDescription,
        heroHint = bible.heroDescription,
        villainHint = bible.villainDescription,
        settingHint = bible.settingDescription,
        fps = bible.fps,
        targetTotalFrames = bible.targetTotalFrames,
        batchKeyframeCount = bible.keyframeCount,
      )
    }
  }

  fun setReferencePhoto(slot: String, uri: Uri) {
    val preset = _uiState.value.canvasPreset
    viewModelScope.launch {
      val bmp =
        withContext(Dispatchers.IO) {
          studioRepository.bitmapStore.decodeScaledBitmapFromUri(uri, preset.width, preset.height)
        }
      if (bmp != null) {
        _uiState.update { state ->
          when (slot) {
            "hero" -> state.copy(heroBitmap = bmp)
            "villain" -> state.copy(villainBitmap = bmp)
            else -> state.copy(settingBitmap = bmp)
          }
        }
      }
    }
  }

  fun clearReferencePhoto(slot: String) {
    _uiState.update { state ->
      when (slot) {
        "hero" -> state.copy(heroBitmap = null)
        "villain" -> state.copy(villainBitmap = null)
        else -> state.copy(settingBitmap = null)
      }
    }
  }

  fun buildVisualBibleAndMissingRefs() {
    val state = _uiState.value
    if (state.scriptText.isBlank()) {
      _uiState.update { it.copy(errorMessage = "Please enter your story script first.") }
      return
    }
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isWorking = true,
          errorMessage = null,
          progressLabel = "Analyzing story script & locking character designs...",
        )
      }
      try {
        val descriptions =
          agent.buildVisualBible(
            scriptText = state.scriptText,
            animeStyle = state.animeStyle,
            heroOverride = state.heroHint,
            villainOverride = state.villainHint,
            settingOverride = state.settingHint,
            heroImage = state.heroBitmap,
            villainImage = state.villainBitmap,
            settingImage = state.settingBitmap,
          )

        _uiState.update {
          it.copy(
            heroDescription = descriptions.heroDescription,
            villainDescription = descriptions.villainDescription,
            settingDescription = descriptions.settingDescription,
            step = AgentStep.VISUAL_BIBLE,
          )
        }

        var heroBmp = state.heroBitmap
        if (heroBmp == null) {
          _uiState.update { it.copy(progressLabel = "Generating anime Hero reference sheet...") }
          heroBmp =
            agent.generateReferenceSheet(
              roleLabel = "Hero",
              description = descriptions.heroDescription,
              animeStyle = state.animeStyle,
              preset = state.canvasPreset,
            )
          _uiState.update { it.copy(heroBitmap = heroBmp) }
        }

        var villainBmp = state.villainBitmap
        if (villainBmp == null) {
          _uiState.update { it.copy(progressLabel = "Generating anime Villain reference sheet...") }
          villainBmp =
            agent.generateReferenceSheet(
              roleLabel = "Villain",
              description = descriptions.villainDescription,
              animeStyle = state.animeStyle,
              preset = state.canvasPreset,
            )
          _uiState.update { it.copy(villainBitmap = villainBmp) }
        }

        var settingBmp = state.settingBitmap
        if (settingBmp == null) {
          _uiState.update { it.copy(progressLabel = "Generating anime Location reference sheet...") }
          settingBmp =
            agent.generateReferenceSheet(
              roleLabel = "Location",
              description = descriptions.settingDescription,
              animeStyle = state.animeStyle,
              preset = state.canvasPreset,
            )
          _uiState.update { it.copy(settingBitmap = settingBmp) }
        }

        bibleRepository.saveBible(
          AiStoryBible(
            userId = currentUserId,
            title = state.title,
            scriptText = state.scriptText,
            animeStyle = state.animeStyle,
            heroDescription = descriptions.heroDescription,
            villainDescription = descriptions.villainDescription,
            settingDescription = descriptions.settingDescription,
            fps = state.fps,
            targetTotalFrames = state.targetTotalFrames,
            keyframeCount = state.batchKeyframeCount,
          )
        )

        _uiState.update { it.copy(isWorking = false, progressLabel = "") }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Visual bible generation timed out", e)
        _uiState.update {
          it.copy(
            isWorking = false,
            errorMessage = "AI generation timed out. Check connection and try again.",
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Visual bible generation failed", e)
        _uiState.update {
          it.copy(
            isWorking = false,
            errorMessage = e.localizedMessage ?: "Failed to build character bible.",
          )
        }
      }
    }
  }

  fun regenerateReferenceSheet(slot: String) {
    val state = _uiState.value
    viewModelScope.launch {
      _uiState.update {
        it.copy(isWorking = true, errorMessage = null, progressLabel = "Regenerating $slot anime sheet...")
      }
      try {
        val desc =
          when (slot) {
            "hero" -> state.heroDescription.ifBlank { state.heroHint.ifBlank { "Anime hero" } }
            "villain" -> state.villainDescription.ifBlank { state.villainHint.ifBlank { "Anime villain" } }
            else -> state.settingDescription.ifBlank { state.settingHint.ifBlank { "Anime world" } }
          }
        val role =
          when (slot) {
            "hero" -> "Hero"
            "villain" -> "Villain"
            else -> "Location"
          }
        val bmp = agent.generateReferenceSheet(role, desc, state.animeStyle, state.canvasPreset)
        _uiState.update { cur ->
          when (slot) {
            "hero" -> cur.copy(heroBitmap = bmp, isWorking = false, progressLabel = "")
            "villain" -> cur.copy(villainBitmap = bmp, isWorking = false, progressLabel = "")
            else -> cur.copy(settingBitmap = bmp, isWorking = false, progressLabel = "")
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Regenerate sheet failed", e)
        _uiState.update {
          it.copy(isWorking = false, errorMessage = e.localizedMessage ?: "Failed to regenerate sheet.")
        }
      }
    }
  }

  fun generateBatchAndAssemble() {
    val state = _uiState.value
    val count = state.batchKeyframeCount.coerceIn(1, 24)
    val bible =
      VisualBibleDescriptions(
        heroDescription = state.heroDescription.ifBlank { state.heroHint },
        villainDescription = state.villainDescription.ifBlank { state.villainHint },
        settingDescription = state.settingDescription.ifBlank { state.settingHint },
      )
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          step = AgentStep.BATCH_GENERATING,
          isWorking = true,
          errorMessage = null,
          generatedKeyframes = emptyList(),
          currentKeyframeIndex = 0,
          totalKeyframesToBuild = count,
          progressLabel = "Planning $count consistent anime keyframes...",
        )
      }
      try {
        val beats =
          agent.planStoryboardBatch(
            scriptText = state.scriptText,
            animeStyle = state.animeStyle,
            bible = bible,
            batchSize = count,
            batchNumber = 1,
          )

        val frames = mutableListOf<Bitmap>()
        var prevFrame: Bitmap? = null
        beats.forEachIndexed { idx, beat ->
          _uiState.update {
            it.copy(
              currentKeyframeIndex = idx + 1,
              progressLabel = "Rendering keyframe ${idx + 1}/${beats.size}: ${beat.sceneLabel}",
            )
          }
          val rendered =
            agent.generateBatchKeyframe(
              beat = beat,
              animeStyle = state.animeStyle,
              bible = bible,
              preset = state.canvasPreset,
              heroRef = state.heroBitmap,
              villainRef = state.villainBitmap,
              settingRef = state.settingBitmap,
              previousKeyframe = prevFrame,
            )
          frames += rendered
          prevFrame = rendered
          _uiState.update { it.copy(generatedKeyframes = frames.toList()) }
        }

        _uiState.update {
          it.copy(
            progressLabel =
              "Assembling ${frames.size} keyframes with hold-fill into ${state.targetTotalFrames} timeline frames...",
          )
        }

        val projectId =
          studioRepository.assembleAiKeyframesProject(
            title = state.title,
            fps = state.fps,
            preset = state.canvasPreset,
            keyframeBitmaps = frames,
            targetTotalFrames = state.targetTotalFrames,
          )

        _uiState.update {
          it.copy(
            step = AgentStep.ASSEMBLED,
            isWorking = false,
            progressLabel = "",
            assembledProjectId = projectId,
          )
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Batch keyframe generation timed out", e)
        _uiState.update {
          it.copy(
            isWorking = false,
            errorMessage = "Keyframe generation timed out. Try a smaller batch or retry.",
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Batch keyframe generation failed", e)
        _uiState.update {
          it.copy(
            isWorking = false,
            errorMessage = e.localizedMessage ?: "AI batch generation failed.",
          )
        }
      }
    }
  }

  fun backToStep(step: AgentStep) = _uiState.update { it.copy(step = step) }

  companion object {
    fun provideFactory(
      currentUserId: String,
      bibleRepository: AiStoryBibleRepository,
      studioRepository: StudioRepository,
      agent: AiAnimationAgent,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer { AiAgentViewModel(currentUserId, bibleRepository, studioRepository, agent) }
    }
  }
}
