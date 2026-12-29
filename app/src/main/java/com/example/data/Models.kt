package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CharacterProfile(
    val id: String = "",
    val name: String = "",
    val role: String = "Lead",
    val age: String = "",
    val height: String = "",
    val bodyShape: String = "",
    val face: String = "",
    val hair: String = "",
    val clothes: String = "",
    val accessories: String = "",
    val voiceTone: String = "",
    val expressionProfile: String = "",
    val movementProfile: String = "",
    val lipSyncStyle: String = "Natural cinematic cadence",
    val accentColorHex: String = "#F5A623",
    val localPortraitKey: String = "",
)

@Keep
@IgnoreExtraProperties
data class EnvironmentSpec(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val lighting: String = "",
    val weather: String = "Clear",
    val paletteHex: String = "#0B1220",
    val localBgKey: String = "",
)

@Keep
@IgnoreExtraProperties
data class CinematicShot(
    val id: String = "",
    val shotNumber: Long = 1L,
    val sceneNumber: Long = 1L,
    val title: String = "",
    val durationSec: Long = 6L,
    val cameraShotType: String = "Medium Shot",
    val cameraMovement: String = "Dolly",
    val parallaxDepth: String = "3-Plane Depth",
    val lighting: String = "",
    val weatherFx: String = "None",
    val particles: String = "Dust",
    val clothHairPhysics: String = "",
    val characterIds: List<String> = emptyList(),
    val actionDirection: String = "",
    val facialExpression: String = "",
    val eyeMovement: String = "",
    val handGesture: String = "",
    val locomotion: String = "standing",
    val dialogueSpeaker: String = "",
    val dialogueText: String = "",
    val emotion: String = "Neutral",
    val subtitleText: String = "",
    val sfxTags: List<String> = emptyList(),
    val musicCue: String = "",
    val imagePrompt: String = "",
    val transitionIn: String = "Cut",
    val localFrameKey: String = "",
)

@Keep
@IgnoreExtraProperties
data class MovieScene(
    val id: String = "",
    val sceneNumber: Long = 1L,
    val title: String = "",
    val summary: String = "",
    val environmentId: String = "",
    val mood: String = "Cinematic",
    val transitionOut: String = "Cross dissolve",
    val shots: List<CinematicShot> = emptyList(),
)

@Keep
@IgnoreExtraProperties
data class MovieProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val logline: String = "",
    val script: String = "",
    val genre: String = "Sci-Fi",
    val artStyle: String = "2.5D Anime Cinema",
    val voiceLanguage: String = "English",
    val voiceGender: String = "Dual-Cast",
    val musicMood: String = "Orchestral Epic",
    val targetDurationSec: Long = 60L,
    val resolution: String = "1080p",
    val fps: Long = 60L,
    val codec: String = "H.264",
    val status: String = "ready",
    val characters: List<CharacterProfile> = emptyList(),
    val environments: List<EnvironmentSpec> = emptyList(),
    val scenes: List<MovieScene> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ExportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val projectTitle: String = "",
    val fileName: String = "",
    val mediaStoreUri: String = "",
    val resolution: String = "1080p",
    val width: Long = 1920L,
    val height: Long = 1080L,
    val fps: Long = 60L,
    val durationSec: Long = 60L,
    val fileSizeBytes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

fun MovieProject.flattenedShots(): List<CinematicShot> =
    scenes.sortedBy { it.sceneNumber }.flatMap { scene ->
        scene.shots.sortedBy { it.shotNumber }
    }

fun MovieProject.totalShotDurationSec(): Long =
    flattenedShots().sumOf { it.durationSec.coerceAtLeast(2L) }.coerceAtLeast(targetDurationSec.coerceAtLeast(6L))

fun MovieProject.shotCount(): Int =
    scenes.sumOf { it.shots.size }

object StudioOptions {
    val voiceLanguages = listOf(
        "English", "Japanese", "Spanish", "Hindi", "Bengali", "French", "Korean", "German"
    )
    val voiceGenders = listOf(
        "Dual-Cast", "Female", "Male", "Narrator"
    )
    val artStyles = listOf(
        "2.5D Anime Cinema",
        "Painted Ghibli-Style",
        "Neo-Noir Graphic Novel",
        "Stylized 3D Cel-Shaded",
        "Dark Fantasy Concept",
        "Watercolor Storybook",
    )
    val musicMoods = listOf(
        "Orchestral Epic",
        "Synthwave Pulse",
        "Suspenseful Strings",
        "Piano Melancholy",
        "Action Percussion",
        "Lo-Fi Ambient",
    )
    val durationsSec = listOf(30L, 60L, 120L, 180L)
    val resolutions = listOf("1080p", "4k")
    val cameraShotTypes = listOf(
        "Wide Shot", "Close-up", "Medium Shot", "Extreme Close-up", "Over Shoulder", "Drone Shot"
    )
    val cameraMovements = listOf(
        "Dolly", "Orbit", "Crane", "Pan", "Zoom", "Tracking Shot"
    )
    val weatherEffects = listOf(
        "None", "Rain", "Snow", "Fog", "Dust", "Smoke", "Fire", "Magic"
    )
    val locomotionModes = listOf(
        "standing", "walking", "running", "sitting", "action"
    )
}

data class StoryStarterPreset(
    val id: String,
    val label: String,
    val title: String,
    val genre: String,
    val artStyle: String,
    val musicMood: String,
    val script: String,
)

val storyStarterPresets = listOf(
    StoryStarterPreset(
        id = "cyber_kyoto",
        label = "Cyberpunk Noir",
        title = "Lanterns Over Neo Kyoto",
        genre = "Cyberpunk Noir",
        artStyle = "2.5D Anime Cinema",
        musicMood = "Synthwave Pulse",
        script = """
EXT. RAIN-SLICK ROOFTOP - NIGHT
Thunder rolls across glowing amber towers. REN (24, lean, wet obsidian hair, graphite trench coat with cyan collar, holding a brass lantern compass) kneels beside a cracked skylight.

REN
(whispering)
If this vault opens, every erased memory in District Nine wakes up.

Down the flooded alley, KIRA (22, silver bob haircut, crimson flight jacket, visor goggles on forehead) sprints between neon steam vents, glancing over her shoulder at sweeping searchlight drones.

KIRA
(breathless)
Ren! Two hunter drones just locked onto your compass signal—move!

Ren rises, coat billowing in the crosswind, and slides the brass compass into the rooftop lock. Golden sparks burst upward through the rain as a towering holographic gate unfolds over the city.
        """.trimIndent(),
    ),
    StoryStarterPreset(
        id = "sky_citadel",
        label = "Mythic Fantasy",
        title = "The Last Ember Bridge",
        genre = "Fantasy",
        artStyle = "Painted Ghibli-Style",
        musicMood = "Orchestral Epic",
        script = """
EXT. CLOUD BRIDGE - DUSK
An ancient stone bridge floats between emerald mountain peaks and swirling lantern clouds. LYRA (19, braided auburn hair, indigo cloak pinned with a crescent brooch) walks slowly against golden dust motes.

LYRA
(soft, hopeful)
Grandfather swore the bridge only glows when someone refuses to leave it behind.

A tiny fire spirit drifts past her cheek, lighting up her eyes. Ahead, the stone guardian awakens with grinding rock and drifting blue fog, lowering its lantern staff toward her palm.

LYRA
(steady, emotional)
I'm not here to cross alone. Take us home.

Fire embers spiral into the twilight sky as the broken arches stitch themselves back together with radiant amber light.
        """.trimIndent(),
    ),
    StoryStarterPreset(
        id = "europa_drift",
        label = "Sci-Fi Thriller",
        title = "Signal Below Europa",
        genre = "Sci-Fi Thriller",
        artStyle = "Stylized 3D Cel-Shaded",
        musicMood = "Suspenseful Strings",
        script = """
INT. ICE SUBMERSIBLE COCKPIT - DEEP OCEAN
Blue sonar pings illuminate the frosted glass. CAPTAIN ARJUN (36, trimmed beard, amber-lit slate EVA suit, scar across left eyebrow) grips the thruster yoke as ice cracks violently outside.

ARJUN
(tense)
Hull integrity at sixty percent. That rhythm isn't geological—it's counting down.

Extreme close-up on his eyes as bioluminescent cyan rings bloom beyond the trench fog. A massive crystalline monolith slowly rotates in front of the flooded floodlights.

ARJUN
(awed, quiet)
Open the archive recorder. Someone waited ten thousand years for us to knock.
        """.trimIndent(),
    ),
)

data class CharacterRefInput(
    val name: String,
    val description: String,
)
