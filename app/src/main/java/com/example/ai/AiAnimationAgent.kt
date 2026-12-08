package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.CanvasPreset
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAnimationAgent"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES =
  listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
  )

data class VisualBibleDescriptions(
  val heroDescription: String,
  val villainDescription: String,
  val settingDescription: String,
)

data class KeyframeBeat(
  val index: Int,
  val sceneLabel: String,
  val actionDescription: String,
  val cameraAngle: String,
  val includeHero: Boolean,
  val includeVillain: Boolean,
  val visualPrompt: String,
)

class AiAnimationAgent {

  private val visualBibleSchema =
    Schema.obj(
      properties =
        mapOf(
          "heroDescription" to
            Schema.string(description = "Detailed consistent anime character design for the hero"),
          "villainDescription" to
            Schema.string(
              description = "Detailed consistent anime character design for the villain"
            ),
          "settingDescription" to
            Schema.string(
              description = "Detailed consistent anime environment/background design"
            ),
        )
    )

  private val batchPlanSchema =
    Schema.obj(
      properties =
        mapOf(
          "keyframes" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "index" to Schema.integer(description = "1-based index of the keyframe"),
                      "sceneLabel" to Schema.string(description = "Short 2-4 word shot title"),
                      "actionDescription" to
                        Schema.string(description = "Character pose and motion in this frame"),
                      "cameraAngle" to
                        Schema.string(description = "Camera framing, e.g. wide, close-up, dynamic"),
                      "includeHero" to Schema.boolean(description = "Whether hero appears"),
                      "includeVillain" to Schema.boolean(description = "Whether villain appears"),
                      "visualPrompt" to
                        Schema.string(
                          description =
                            "Detailed anime keyframe generation prompt preserving character and background continuity"
                        ),
                    )
                ),
              description = "Ordered list of sequential animation keyframes for this batch",
            )
        )
    )

  private fun createJsonModel(
    modelName: String,
    level: ThinkingLevel,
    schema: Schema,
  ): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = schema
          maxOutputTokens = 8192
          thinkingConfig = thinkingConfig { thinkingLevel = level }
        },
    )

  private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          maxOutputTokens = 2048
          thinkingConfig = thinkingConfig { thinkingLevel = level }
        },
    )

  private val primaryBibleModel by lazy {
    createJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, visualBibleSchema)
  }
  private val fallbackBibleModel by lazy {
    createJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, visualBibleSchema)
  }

  private val primaryBatchModel by lazy {
    createJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, batchPlanSchema)
  }
  private val fallbackBatchModel by lazy {
    createJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, batchPlanSchema)
  }

  private val primaryVisionModel by lazy {
    createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW)
  }
  private val fallbackVisionModel by lazy {
    createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
  }

  private fun imageModelForPreset(preset: CanvasPreset): GenerativeModel {
    val ratio =
      when (preset) {
        CanvasPreset.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
        CanvasPreset.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
        CanvasPreset.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
        CanvasPreset.CLASSIC_4_3 -> AspectRatio.LANDSCAPE_4x3
      }
    return Firebase.ai.generativeModel(
      modelName = "gemini-nano-banana-2.1",
      generationConfig =
        generationConfig {
          responseModalities = listOf(ResponseModality.IMAGE)
          imageConfig =
            ImageConfig.builder().setAspectRatio(ratio).setImageSize(ImageSize.SIZE_1K).build()
        },
    )
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    block: suspend (GenerativeModel) -> T,
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) throw e
      Log.w(TAG, "Primary model transient failure; failing over to gemini-3.5-flash-lite", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  suspend fun buildVisualBible(
    scriptText: String,
    animeStyle: String,
    heroOverride: String,
    villainOverride: String,
    settingOverride: String,
    heroImage: Bitmap?,
    villainImage: Bitmap?,
    settingImage: Bitmap?,
  ): VisualBibleDescriptions {
    val prompt = content {
      text(
        """
        You are an Anime Art Director building a strict visual consistency bible for frame-by-frame animation.
        Analyze the story script and any provided reference images.
        Anime style: $animeStyle
        Story script:
        $scriptText

        User hints:
        Hero hint: ${heroOverride.ifBlank { "Infer hero from script and design in anime style" }}
        Villain hint: ${villainOverride.ifBlank { "Infer villain/antagonist from script and design in anime style" }}
        Setting hint: ${settingOverride.ifBlank { "Infer main location/world from script" }}

        Return concise, concrete visual descriptions (hair color/style, outfit colors, accessories, colors, lighting, architecture) so every frame stays 100% consistent.
        """.trimIndent()
      )
      heroImage?.let {
        text("Reference image for Hero:")
        image(downscaleForPrompt(it))
      }
      villainImage?.let {
        text("Reference image for Villain:")
        image(downscaleForPrompt(it))
      }
      settingImage?.let {
        text("Reference image for Location/Setting:")
        image(downscaleForPrompt(it))
      }
    }

    val jsonString =
      runWithFallback(primaryBibleModel, fallbackBibleModel) { model ->
        val sb = StringBuilder()
        model.generateContentStream(prompt).collect { chunk -> sb.append(chunk.text.orEmpty()) }
        sb.toString()
      }
    val obj = JSONObject(jsonString)
    return VisualBibleDescriptions(
      heroDescription =
        heroOverride.ifBlank { obj.optString("heroDescription", "Anime hero in signature outfit") },
      villainDescription =
        villainOverride.ifBlank {
          obj.optString("villainDescription", "Anime villain in dark armored cloak")
        },
      settingDescription =
        settingOverride.ifBlank {
          obj.optString("settingDescription", "Atmospheric anime world background")
        },
    )
  }

  suspend fun generateReferenceSheet(
    roleLabel: String,
    description: String,
    animeStyle: String,
    preset: CanvasPreset,
  ): Bitmap {
    val model = imageModelForPreset(preset)
    val promptText =
      if (roleLabel.equals("Location", ignoreCase = true)) {
        "Anime background environment concept sheet, $animeStyle. Setting: $description. Clean wide establishing shot, rich lighting, no text, no watermarks."
      } else {
        "Anime character design reference sheet for $roleLabel, $animeStyle. Exact appearance: $description. Clean full-body front/three-quarter pose on simple neutral studio backdrop, crisp linework, cel-shaded colors, no text."
      }
    return withTimeout(IMAGE_TIMEOUT_MS) {
      val response = model.generateContent(promptText)
      response.candidates
        .firstOrNull()
        ?.content
        ?.parts
        ?.filterIsInstance<ImagePart>()
        ?.firstOrNull()
        ?.image
        ?: error("No reference sheet image returned for $roleLabel.")
    }
  }

  suspend fun planStoryboardBatch(
    scriptText: String,
    animeStyle: String,
    bible: VisualBibleDescriptions,
    batchSize: Int,
    batchNumber: Int,
  ): List<KeyframeBeat> {
    val safeCount = batchSize.coerceIn(1, 24)
    val promptText =
      """
      You are an Anime Storyboard Agent planning Batch #$batchNumber of exactly $safeCount sequential animation keyframes.
      Every consecutive frame must represent natural progressive motion and storytelling continuity from the previous frame.
      Keep character faces, outfits, hair, and location architecture identical across all frames.

      Anime style: $animeStyle
      Locked Hero design: ${bible.heroDescription}
      Locked Villain design: ${bible.villainDescription}
      Locked Setting design: ${bible.settingDescription}

      Story Script:
      $scriptText

      Generate exactly $safeCount keyframes numbered 1 to $safeCount.
      """.trimIndent()

    val jsonString =
      runWithFallback(primaryBatchModel, fallbackBatchModel) { model ->
        val sb = StringBuilder()
        model.generateContentStream(promptText).collect { chunk -> sb.append(chunk.text.orEmpty()) }
        sb.toString()
      }
    val root = JSONObject(jsonString)
    val arr = root.optJSONArray("keyframes") ?: error("AI storyboard did not return keyframes.")
    val list = mutableListOf<KeyframeBeat>()
    for (i in 0 until arr.length()) {
      val item = arr.getJSONObject(i)
      list +=
        KeyframeBeat(
          index = item.optInt("index", i + 1),
          sceneLabel = item.optString("sceneLabel", "Scene ${i + 1}"),
          actionDescription = item.optString("actionDescription", ""),
          cameraAngle = item.optString("cameraAngle", "medium shot"),
          includeHero = item.optBoolean("includeHero", true),
          includeVillain = item.optBoolean("includeVillain", false),
          visualPrompt = item.optString("visualPrompt", item.optString("actionDescription", "")),
        )
    }
    return list.take(safeCount)
  }

  suspend fun generateBatchKeyframe(
    beat: KeyframeBeat,
    animeStyle: String,
    bible: VisualBibleDescriptions,
    preset: CanvasPreset,
    heroRef: Bitmap?,
    villainRef: Bitmap?,
    settingRef: Bitmap?,
    previousKeyframe: Bitmap?,
  ): Bitmap {
    val model = imageModelForPreset(preset)
    val prompt = content {
      if (beat.includeHero && heroRef != null) {
        text("Character Reference (Hero — keep identical face, hair, outfit):")
        image(downscaleForPrompt(heroRef))
      }
      if (beat.includeVillain && villainRef != null) {
        text("Character Reference (Villain — keep identical face, armor, colors):")
        image(downscaleForPrompt(villainRef))
      }
      if (settingRef != null) {
        text("Environment Reference (Location — keep identical setting & lighting):")
        image(downscaleForPrompt(settingRef))
      }
      if (previousKeyframe != null) {
        text("Previous Animation Frame (continue smoothly from this pose and composition):")
        image(downscaleForPrompt(previousKeyframe))
      }
      text(
        """
        Render animation keyframe #${beat.index} in $animeStyle.
        Camera: ${beat.cameraAngle}.
        Action: ${beat.actionDescription}.
        Visual direction: ${beat.visualPrompt}.
        Consistency lock — Hero: ${bible.heroDescription}. Villain: ${bible.villainDescription}. Setting: ${bible.settingDescription}.
        Crisp anime frame, cinematic lighting, zero text or speech bubbles.
        """.trimIndent()
      )
    }

    return withTimeout(IMAGE_TIMEOUT_MS) {
      val response = model.generateContent(prompt)
      response.candidates
        .firstOrNull()
        ?.content
        ?.parts
        ?.filterIsInstance<ImagePart>()
        ?.firstOrNull()
        ?.image
        ?: error("No image returned for keyframe #${beat.index}.")
    }
  }

  private fun downscaleForPrompt(bmp: Bitmap, maxEdge: Int = 512): Bitmap {
    val w = bmp.width
    val h = bmp.height
    if (w <= maxEdge && h <= maxEdge) return bmp
    val scale = maxEdge.toFloat() / maxOf(w, h)
    val newW = (w * scale).toInt().coerceAtLeast(1)
    val newH = (h * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bmp, newW, newH, true)
  }
}
