package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.CharacterProfile
import com.example.data.CinematicShot
import com.example.data.EnvironmentSpec
import com.example.data.MovieProject
import com.example.data.MovieScene
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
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
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AnimaxAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

data class StoryGenerationRequest(
    val title: String,
    val script: String,
    val characterNotes: String,
    val backgroundNotes: String,
    val voiceLanguage: String,
    val voiceGender: String,
    val artStyle: String,
    val musicMood: String,
    val targetDurationSec: Long,
    val resolution: String,
    val characterRefBitmaps: List<Bitmap> = emptyList(),
    val backgroundRefBitmaps: List<Bitmap> = emptyList(),
)

class AnimaxAiEngine {

    private val movieSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Cinematic movie title"),
            "logline" to Schema.string(description = "Compelling one-sentence movie logline"),
            "genre" to Schema.string(description = "Primary genre such as Cyberpunk Noir, Fantasy, Sci-Fi Thriller, Drama, Action, Comedy, Horror"),
            "characters" to Schema.array(
                description = "100% locked character consistency bible. Every speaking or visible character.",
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "name" to Schema.string(),
                        "role" to Schema.string(),
                        "age" to Schema.string(),
                        "height" to Schema.string(),
                        "bodyShape" to Schema.string(),
                        "face" to Schema.string(description = "Locked facial structure, eyes, distinctive marks"),
                        "hair" to Schema.string(description = "Locked hairstyle, length, color"),
                        "clothes" to Schema.string(description = "Locked outfit colors, materials, silhouettes"),
                        "accessories" to Schema.string(),
                        "voiceTone" to Schema.string(),
                        "expressionProfile" to Schema.string(),
                        "movementProfile" to Schema.string(),
                        "lipSyncStyle" to Schema.string(),
                        "accentColorHex" to Schema.string(description = "Hex color like #F5A623 or #22D3EE"),
                    )
                )
            ),
            "environments" to Schema.array(
                description = "Locked locations and layered 2.5D background specs.",
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "name" to Schema.string(),
                        "description" to Schema.string(),
                        "lighting" to Schema.string(),
                        "weather" to Schema.string(),
                        "paletteHex" to Schema.string(description = "Dominant dark atmospheric hex color"),
                    )
                )
            ),
            "scenes" to Schema.array(
                description = "Ordered scenes covering 100% of the story without skipping any dialogue.",
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "sceneNumber" to Schema.integer(),
                        "title" to Schema.string(),
                        "summary" to Schema.string(),
                        "environmentId" to Schema.string(),
                        "mood" to Schema.string(),
                        "transitionOut" to Schema.string(),
                        "shots" to Schema.array(
                            description = "Dynamic cinematic shots for this scene. Never static.",
                            items = Schema.obj(
                                properties = mapOf(
                                    "id" to Schema.string(),
                                    "shotNumber" to Schema.integer(),
                                    "title" to Schema.string(),
                                    "durationSec" to Schema.integer(description = "Shot length between 3 and 10 seconds"),
                                    "cameraShotType" to Schema.string(description = "Wide Shot, Close-up, Medium Shot, Extreme Close-up, Over Shoulder, or Drone Shot"),
                                    "cameraMovement" to Schema.string(description = "Dolly, Orbit, Crane, Pan, Zoom, or Tracking Shot"),
                                    "parallaxDepth" to Schema.string(description = "Multi-plane 2.5D depth note"),
                                    "lighting" to Schema.string(),
                                    "weatherFx" to Schema.string(description = "None, Rain, Snow, Fog, Dust, Smoke, Fire, or Magic"),
                                    "particles" to Schema.string(),
                                    "clothHairPhysics" to Schema.string(),
                                    "characterIds" to Schema.array(items = Schema.string()),
                                    "actionDirection" to Schema.string(),
                                    "facialExpression" to Schema.string(),
                                    "eyeMovement" to Schema.string(),
                                    "handGesture" to Schema.string(),
                                    "locomotion" to Schema.string(description = "standing, walking, running, sitting, or action"),
                                    "dialogueSpeaker" to Schema.string(),
                                    "dialogueText" to Schema.string(description = "Exact full dialogue line for lip-sync voiceover in requested language"),
                                    "emotion" to Schema.string(),
                                    "subtitleText" to Schema.string(description = "Synchronized readable subtitle with punctuation"),
                                    "sfxTags" to Schema.array(items = Schema.string()),
                                    "musicCue" to Schema.string(),
                                    "imagePrompt" to Schema.string(description = "Detailed 2.5D keyframe prompt repeating exact locked character face/hair/clothes/accessories and art style"),
                                    "transitionIn" to Schema.string(),
                                )
                            )
                        )
                    )
                )
            )
        )
    )

    private val directorSystemInstruction = content {
        text(
            """
            You are Animax AI, a world-class 2.5D animated movie director and cinematographer.
            Analyze the user's story script completely. Never skip dialogue and never shorten scenes.
            Create a 100% locked character consistency bible (face, hair, clothes, age, height, body shape, accessories)
            and repeat those exact visual details inside every shot's imagePrompt so characters never change.
            Split the story into cinematic scenes and dynamic shots using professional camera language
            (Wide Shot, Close-up, Medium Shot, Extreme Close-up, Over Shoulder, Drone Shot) paired with continuous
            motion (Dolly, Orbit, Crane, Pan, Zoom, Tracking Shot). Never leave the camera static.
            Include eye movement, facial expressions, hand gestures, locomotion (standing/walking/running/sitting/action),
            natural breathing, lip-sync cadence, cloth/hair physics, lighting shifts, weather effects
            (None, Rain, Snow, Fog, Dust, Smoke, Fire, Magic), particles, SFX tags (footsteps, wind, rain, birds,
            crowd, traffic, door, gun, explosion, etc.), music cues, and perfectly punctuated subtitles in the
            requested voiceLanguage.
            Keep total scenes concise enough to stay richly detailed inside JSON output (aim for 2-4 scenes and 6-12 shots total).
            Output strictly raw JSON adhering to the responseSchema.
            """.trimIndent()
        )
    }

    private fun movieGenConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = movieSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryDirectorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = movieGenConfig(ThinkingLevel.LOW),
            systemInstruction = directorSystemInstruction,
        )
    }

    private val fallbackDirectorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = movieGenConfig(ThinkingLevel.MINIMAL),
            systemInstruction = directorSystemInstruction,
        )
    }

    private val frameImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private val portraitImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.SQUARE_1x1)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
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
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateMovieBlueprint(
        request: StoryGenerationRequest,
        onStageUpdate: (String) -> Unit,
    ): MovieProject {
        onStageUpdate("Analyzing story script & locking continuity...")
        val userPrompt: Content = content {
            text(
                """
                Movie Title Hint: ${request.title.ifBlank { "Generate a compelling title" }}
                Art Style: ${request.artStyle}
                Voice Language: ${request.voiceLanguage}
                Voice Gender: ${request.voiceGender}
                Background Music Mood: ${request.musicMood}
                Target Duration: ${request.targetDurationSec} seconds
                Resolution Target: ${request.resolution} at 60 FPS (H.264 MP4)
                Character Notes: ${request.characterNotes.ifBlank { "Extract every character from script" }}
                Background Notes: ${request.backgroundNotes.ifBlank { "Extract environments from script" }}

                FULL STORY SCRIPT (do not skip any dialogue):
                ${request.script}
                """.trimIndent()
            )
            request.characterRefBitmaps.take(2).forEachIndexed { idx, bmp ->
                text("Attached Character Reference #${idx + 1} — lock their face, hair, clothes, and accessories:")
                image(scaleBitmapUnderLimit(bmp, 768))
            }
            request.backgroundRefBitmaps.take(2).forEachIndexed { idx, bmp ->
                text("Attached Background Reference #${idx + 1} — match environment palette, architecture, and lighting:")
                image(scaleBitmapUnderLimit(bmp, 768))
            }
        }

        val jsonText = runWithFallback(primaryDirectorModel, fallbackDirectorModel) { model ->
            val buffer = StringBuilder()
            var stageReported = false
            model.generateContentStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    if (!stageReported && buffer.length > 250) {
                        stageReported = true
                        onStageUpdate("Directing scenes, camera moves, lip-sync & FX...")
                    } else if (buffer.length > 1200) {
                        onStageUpdate("Synchronizing subtitles, SFX cues & parallax planes...")
                    }
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI Director returned an empty response. Please try again.")
        }

        onStageUpdate("Assembling 2.5D movie project...")
        return parseMovieJson(jsonText, request)
    }

    suspend fun generateShotKeyframe(
        project: MovieProject,
        shot: CinematicShot,
        referenceBitmaps: List<Bitmap> = emptyList(),
    ): Bitmap {
        val characterLocks = project.characters
            .filter { shot.characterIds.isEmpty() || shot.characterIds.contains(it.id) }
            .joinToString("; ") { c ->
                "${c.name}: ${c.age}, ${c.height}, ${c.bodyShape}, face(${c.face}), hair(${c.hair}), clothes(${c.clothes}), accessories(${c.accessories})"
            }
        val promptText = """
            Cinematic 16:9 2.5D animated film keyframe.
            Art Style: ${project.artStyle}.
            Shot Type: ${shot.cameraShotType}, Camera Motion: ${shot.cameraMovement}, Depth: ${shot.parallaxDepth}.
            Lighting: ${shot.lighting}. Weather: ${shot.weatherFx}. Particles: ${shot.particles}.
            Locked Characters (keep 100% consistent): $characterLocks.
            Action & Acting: ${shot.actionDirection}. Expression: ${shot.facialExpression}. Gesture: ${shot.handGesture}. Cloth/Hair Physics: ${shot.clothHairPhysics}.
            Scene Prompt: ${shot.imagePrompt}.
            Masterpiece film frame, rich layered depth planes, volumetric light, zero text, zero subtitles, zero watermarks.
        """.trimIndent()

        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            if (referenceBitmaps.isNotEmpty()) {
                frameImageModel.generateContent(
                    content {
                        referenceBitmaps.take(2).forEach { image(scaleBitmapUnderLimit(it, 768)) }
                        text("Maintain 100% character visual consistency with the reference image(s). $promptText")
                    }
                )
            } else {
                frameImageModel.generateContent(promptText)
            }
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        return imagePart?.image
            ?: throw IllegalStateException("Image model did not return a frame image. Please retry.")
    }

    suspend fun generateCharacterPortrait(
        project: MovieProject,
        character: CharacterProfile,
    ): Bitmap {
        val promptText = """
            Official 2.5D animated film character model sheet portrait, centered head-and-shoulders framing on a moody dark studio backdrop.
            Art Style: ${project.artStyle}.
            Character: ${character.name} (${character.role}).
            Age: ${character.age}. Height/Build: ${character.height}, ${character.bodyShape}.
            Face: ${character.face}.
            Hair: ${character.hair}.
            Clothes: ${character.clothes}.
            Accessories: ${character.accessories}.
            Signature Expression: ${character.expressionProfile}.
            Rim lighting, cinematic depth, crisp linework, zero text, zero labels, zero watermark.
        """.trimIndent()

        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            portraitImageModel.generateContent(promptText)
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        return imagePart?.image
            ?: throw IllegalStateException("Image model did not return a portrait image. Please retry.")
    }

    private fun parseMovieJson(raw: String, req: StoryGenerationRequest): MovieProject {
        val root = JSONObject(raw)
        val characters = parseCharacters(root.optJSONArray("characters"))
        val environments = parseEnvironments(root.optJSONArray("environments"))
        val scenes = parseScenes(root.optJSONArray("scenes"))

        return MovieProject(
            title = req.title.ifBlank { root.optString("title", "Untitled 2.5D Film") }.take(140),
            logline = root.optString("logline", "An AI-directed 2.5D animated short film.").take(600),
            script = req.script.take(20000),
            genre = root.optString("genre", "Cinematic").take(60),
            artStyle = req.artStyle,
            voiceLanguage = req.voiceLanguage,
            voiceGender = req.voiceGender,
            musicMood = req.musicMood,
            targetDurationSec = req.targetDurationSec,
            resolution = if (req.resolution == "4k") "4k" else "1080p",
            fps = 60L,
            codec = "H.264",
            status = "ready",
            characters = characters,
            environments = environments,
            scenes = scenes,
        )
    }

    private fun parseCharacters(array: JSONArray?): List<CharacterProfile> {
        if (array == null) return emptyList()
        val accents = listOf("#F5A623", "#22D3EE", "#FF4D6A", "#2DD4BF", "#A78BFA")
        return (0 until array.length().coerceAtMost(16)).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            CharacterProfile(
                id = obj.optString("id", "char_${i + 1}").ifBlank { "char_${i + 1}" },
                name = obj.optString("name", "Character ${i + 1}"),
                role = obj.optString("role", "Lead"),
                age = obj.optString("age", ""),
                height = obj.optString("height", ""),
                bodyShape = obj.optString("bodyShape", ""),
                face = obj.optString("face", ""),
                hair = obj.optString("hair", ""),
                clothes = obj.optString("clothes", ""),
                accessories = obj.optString("accessories", ""),
                voiceTone = obj.optString("voiceTone", "Expressive"),
                expressionProfile = obj.optString("expressionProfile", "Natural nuanced acting"),
                movementProfile = obj.optString("movementProfile", "Fluid 2.5D motion"),
                lipSyncStyle = obj.optString("lipSyncStyle", "Natural cinematic cadence"),
                accentColorHex = obj.optString("accentColorHex", accents[i % accents.size])
                    .takeIf { it.startsWith("#") && (it.length == 7 || it.length == 9) }
                    ?: accents[i % accents.size],
            )
        }
    }

    private fun parseEnvironments(array: JSONArray?): List<EnvironmentSpec> {
        if (array == null) return emptyList()
        return (0 until array.length().coerceAtMost(16)).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            EnvironmentSpec(
                id = obj.optString("id", "env_${i + 1}").ifBlank { "env_${i + 1}" },
                name = obj.optString("name", "Location ${i + 1}"),
                description = obj.optString("description", ""),
                lighting = obj.optString("lighting", "Volumetric key & rim light"),
                weather = obj.optString("weather", "Clear"),
                paletteHex = obj.optString("paletteHex", "#0F172A")
                    .takeIf { it.startsWith("#") && (it.length == 7 || it.length == 9) }
                    ?: "#0F172A",
            )
        }
    }

    private fun parseScenes(array: JSONArray?): List<MovieScene> {
        if (array == null) return emptyList()
        var globalShotCounter = 1L
        return (0 until array.length().coerceAtMost(30)).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val sceneNum = obj.optLong("sceneNumber", (i + 1).toLong()).coerceAtLeast(1L)
            val shotsArr = obj.optJSONArray("shots")
            val shots = if (shotsArr != null) {
                (0 until shotsArr.length()).mapNotNull { j ->
                    val s = shotsArr.optJSONObject(j) ?: return@mapNotNull null
                    val charIds = s.optJSONArray("characterIds")?.let { arr ->
                        (0 until arr.length()).mapNotNull { k -> arr.optString(k).takeIf(String::isNotBlank) }
                    } ?: emptyList()
                    val sfx = s.optJSONArray("sfxTags")?.let { arr ->
                        (0 until arr.length()).mapNotNull { k -> arr.optString(k).takeIf(String::isNotBlank) }
                    } ?: emptyList()
                    val shotNum = globalShotCounter++
                    val dialogue = s.optString("dialogueText", "")
                    val sub = s.optString("subtitleText", "").ifBlank { dialogue }
                    CinematicShot(
                        id = s.optString("id", "shot_$shotNum").ifBlank { "shot_$shotNum" },
                        shotNumber = shotNum,
                        sceneNumber = sceneNum,
                        title = s.optString("title", "Shot $shotNum"),
                        durationSec = s.optLong("durationSec", 6L).coerceIn(3L, 12L),
                        cameraShotType = s.optString("cameraShotType", "Medium Shot"),
                        cameraMovement = s.optString("cameraMovement", "Dolly"),
                        parallaxDepth = s.optString("parallaxDepth", "3-Plane Depth"),
                        lighting = s.optString("lighting", "Dramatic rim lighting"),
                        weatherFx = s.optString("weatherFx", "None"),
                        particles = s.optString("particles", "Dust"),
                        clothHairPhysics = s.optString("clothHairPhysics", "Subtle breeze"),
                        characterIds = charIds,
                        actionDirection = s.optString("actionDirection", ""),
                        facialExpression = s.optString("facialExpression", "Focused"),
                        eyeMovement = s.optString("eyeMovement", "Steady gaze"),
                        handGesture = s.optString("handGesture", "Natural gesture"),
                        locomotion = s.optString("locomotion", "standing"),
                        dialogueSpeaker = s.optString("dialogueSpeaker", ""),
                        dialogueText = dialogue,
                        emotion = s.optString("emotion", "Cinematic"),
                        subtitleText = sub,
                        sfxTags = sfx,
                        musicCue = s.optString("musicCue", ""),
                        imagePrompt = s.optString("imagePrompt", ""),
                        transitionIn = s.optString("transitionIn", "Cross dissolve"),
                    )
                }
            } else {
                emptyList()
            }
            MovieScene(
                id = obj.optString("id", "scene_$sceneNum").ifBlank { "scene_$sceneNum" },
                sceneNumber = sceneNum,
                title = obj.optString("title", "Scene $sceneNum"),
                summary = obj.optString("summary", ""),
                environmentId = obj.optString("environmentId", ""),
                mood = obj.optString("mood", "Cinematic"),
                transitionOut = obj.optString("transitionOut", "Cross dissolve"),
                shots = shots,
            )
        }
    }

    private fun scaleBitmapUnderLimit(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
