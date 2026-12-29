package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionOff
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.CinemaAudioEngine
import com.example.core.MediaStorageHelper
import com.example.data.CinematicShot
import com.example.data.MovieProject
import com.example.data.flattenedShots
import com.example.ui.components.CinemaViewport
import com.example.ui.components.SectionHeader
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelemetryCyan

@Composable
fun CinemaScreen(
    project: MovieProject?,
    generatingShotIds: Set<String>,
    mediaVersion: Int,
    onGenerateShotFrame: (MovieProject, CinematicShot) -> Unit,
    onGoToDirector: () -> Unit,
    onGoToExport: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    if (project == null) {
        EmptyCinemaState(onGoToDirector = onGoToDirector, contentPadding = contentPadding)
        return
    }

    val context = LocalContext.current
    val shots = remember(project) { project.flattenedShots() }
    if (shots.isEmpty()) {
        EmptyCinemaState(onGoToDirector = onGoToDirector, contentPadding = contentPadding)
        return
    }

    var currentShotIndex by remember(project.id) { mutableIntStateOf(0) }
    val safeIndex = currentShotIndex.coerceIn(0, shots.lastIndex)
    val activeShot = shots[safeIndex]
    val shotDurationSec = activeShot.durationSec.coerceAtLeast(2L).toFloat()

    var isPlaying by remember(project.id) { mutableStateOf(false) }
    var shotElapsedSec by remember(project.id, safeIndex) { mutableFloatStateOf(0f) }
    var globalTimeSec by remember(project.id) { mutableFloatStateOf(0f) }
    var isMuted by remember { mutableStateOf(false) }
    var showSubtitles by remember { mutableStateOf(true) }
    var loopEnabled by remember { mutableStateOf(true) }

    val audioEngine = remember(context) { CinemaAudioEngine(context) }
    DisposableEffect(Unit) {
        onDispose { audioEngine.release() }
    }

    LaunchedEffect(isMuted) {
        audioEngine.setMuted(isMuted)
        if (!isMuted && isPlaying) {
            audioEngine.startAmbientBed(project.musicMood, activeShot.weatherFx)
        }
    }

    // Trigger voice-over & ambient bed when playback starts or shot changes
    LaunchedEffect(isPlaying, safeIndex, project.id, isMuted) {
        if (isPlaying && !isMuted) {
            audioEngine.speakShot(activeShot, project.voiceLanguage, project.voiceGender)
            audioEngine.startAmbientBed(project.musicMood, activeShot.weatherFx)
        } else {
            audioEngine.stopAll()
        }
    }

    // 60 FPS frame ticker driving 2.5D parallax & weather particles even when paused (gentle ambient)
    LaunchedEffect(isPlaying, safeIndex, shots.size, loopEnabled) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0f else ((nanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                lastNanos = nanos
                globalTimeSec += dt
                if (isPlaying) {
                    val nextElapsed = shotElapsedSec + dt
                    if (nextElapsed >= shotDurationSec) {
                        if (safeIndex < shots.lastIndex) {
                            currentShotIndex = safeIndex + 1
                            shotElapsedSec = 0f
                        } else if (loopEnabled) {
                            currentShotIndex = 0
                            shotElapsedSec = 0f
                        } else {
                            shotElapsedSec = shotDurationSec
                            isPlaying = false
                        }
                    } else {
                        shotElapsedSec = nextElapsed
                    }
                }
            }
        }
    }

    val shotBitmap = remember(project.id, activeShot.localFrameKey, mediaVersion) {
        MediaStorageHelper.loadBitmap(context, project.id, activeShot.localFrameKey)
    }

    val shotProgress = (shotElapsedSec / shotDurationSec).coerceIn(0f, 1f)
    val cumulativeElapsed = shots.take(safeIndex).sumOf { it.durationSec.coerceAtLeast(2L) } + shotElapsedSec
    val totalDurationSec = shots.sumOf { it.durationSec.coerceAtLeast(2L) }.toFloat().coerceAtLeast(1f)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Movie Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.genre.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = CinemaAmber,
                    )
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onGoToExport,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cinema_export_shortcut"),
                ) {
                    Text("Export MP4", style = MaterialTheme.typography.titleSmall, color = CinemaAmber)
                }
            }
        }

        // 2.5D Animated Viewport
        item {
            CinemaViewport(
                movieTitle = project.title,
                shot = activeShot,
                shotBitmap = shotBitmap,
                shotProgress = if (isPlaying || shotElapsedSec > 0f) shotProgress else (globalTimeSec * 0.08f) % 1f,
                globalTimeSec = globalTimeSec,
                isPlaying = isPlaying,
                showSubtitles = showSubtitles,
                isGeneratingFrame = activeShot.id in generatingShotIds,
                onGenerateFrameClick = { onGenerateShotFrame(project, activeShot) },
            )
        }

        // Playback Transport & Timeline
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = MediaStorageHelper.formatTimecode(cumulativeElapsed, 60),
                        style = MaterialTheme.typography.labelMedium,
                        color = TelemetryCyan,
                    )
                    Text(
                        text = "SHOT ${safeIndex + 1} / ${shots.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = MediaStorageHelper.formatTimecode(totalDurationSec, 60),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Slider(
                    value = (cumulativeElapsed / totalDurationSec).coerceIn(0f, 1f),
                    onValueChange = { frac ->
                        val targetSec = frac * totalDurationSec
                        var cursor = 0f
                        for ((i, s) in shots.withIndex()) {
                            val d = s.durationSec.coerceAtLeast(2L).toFloat()
                            if (targetSec <= cursor + d || i == shots.lastIndex) {
                                currentShotIndex = i
                                shotElapsedSec = (targetSec - cursor).coerceIn(0f, d)
                                break
                            }
                            cursor += d
                        }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = CinemaAmber,
                        activeTrackColor = CinemaAmber,
                        inactiveTrackColor = MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier.testTag("cinema_timeline_slider"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { isMuted = !isMuted }, modifier = Modifier.testTag("mute_button")) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.cd_mute_audio),
                            tint = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else TelemetryCyan,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(
                            onClick = {
                                currentShotIndex = (safeIndex - 1).coerceAtLeast(0)
                                shotElapsedSec = 0f
                            },
                            modifier = Modifier.testTag("prev_shot_button"),
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.cd_previous_shot),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Surface(
                            onClick = { isPlaying = !isPlaying },
                            shape = CircleShape,
                            color = CinemaAmber,
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("play_pause_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play_pause),
                                    tint = Color(0xFF161002),
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                currentShotIndex = (safeIndex + 1).coerceAtMost(shots.lastIndex)
                                shotElapsedSec = 0f
                            },
                            modifier = Modifier.testTag("next_shot_button"),
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.cd_next_shot),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = { showSubtitles = !showSubtitles }, modifier = Modifier.testTag("subtitles_toggle")) {
                            Icon(
                                imageVector = if (showSubtitles) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionOff,
                                contentDescription = stringResource(R.string.cd_toggle_subtitles),
                                tint = if (showSubtitles) CinemaAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { loopEnabled = !loopEnabled }, modifier = Modifier.testTag("loop_toggle")) {
                            Icon(
                                Icons.Rounded.Repeat,
                                contentDescription = stringResource(R.string.cd_toggle_loop),
                                tint = if (loopEnabled) SignalEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Storyboard Shot Strip
        item {
            SectionHeader(
                eyebrow = "${project.scenes.size} Scenes · ${shots.size} Shots",
                title = "Cinematic Timeline",
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(shots, key = { _, s -> s.id }) { idx, shot ->
                    val selected = idx == safeIndex
                    val hasFrame = shot.localFrameKey.isNotBlank()
                    val generating = shot.id in generatingShotIds
                    Surface(
                        onClick = {
                            currentShotIndex = idx
                            shotElapsedSec = 0f
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) CinemaAmber else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier
                            .width(156.dp)
                            .testTag("shot_card_$idx"),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "SH ${shot.shotNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) CinemaAmber else TelemetryCyan,
                                )
                                Text(
                                    text = "${shot.durationSec}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = shot.title.ifBlank { "Shot ${shot.shotNumber}" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${shot.cameraShotType} · ${shot.cameraMovement}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = when {
                                    generating -> "Rendering…"
                                    hasFrame -> "AI Frame Ready"
                                    else -> "Slate Ready"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    generating -> TelemetryCyan
                                    hasFrame -> SignalEmerald
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }

        // Active Shot Director Breakdown Card
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SHOT ${activeShot.shotNumber} BREAKDOWN",
                            style = MaterialTheme.typography.labelMedium,
                            color = CinemaAmber,
                        )
                        Text(
                            text = activeShot.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Button(
                        onClick = { onGenerateShotFrame(project, activeShot) },
                        enabled = activeShot.id !in generatingShotIds,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = TelemetryCyan,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("shot_detail_generate_frame"),
                    ) {
                        if (activeShot.id in generatingShotIds) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = TelemetryCyan,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (activeShot.localFrameKey.isBlank()) "Render Frame" else "Re-render",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TelemetryBadge(activeShot.cameraShotType, TelemetryCyan, icon = Icons.Rounded.Videocam)
                    TelemetryBadge(activeShot.weatherFx, CinemaAmber, icon = Icons.Rounded.WaterDrop)
                    TelemetryBadge(activeShot.locomotion.uppercase(), SignalEmerald)
                }

                if (activeShot.dialogueText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "${activeShot.dialogueSpeaker.ifBlank { "VOICE" }.uppercase()} · ${activeShot.emotion.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CinemaAmber,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "\"${activeShot.dialogueText}\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                DetailRow("Action", activeShot.actionDirection)
                DetailRow("Acting & Eyes", "${activeShot.facialExpression} · ${activeShot.eyeMovement}")
                DetailRow("Gesture & Physics", "${activeShot.handGesture} · ${activeShot.clothHairPhysics}")
                DetailRow("Lighting & Depth", "${activeShot.lighting} · ${activeShot.parallaxDepth}")
                DetailRow("Particles", activeShot.particles)
                DetailRow("SFX & Score", (activeShot.sfxTags + activeShot.musicCue).filter { it.isNotBlank() }.joinToString(" · "))
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    if (value.isBlank()) return
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EmptyCinemaState(
    onGoToDirector: () -> Unit,
    contentPadding: PaddingValues,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(contentPadding)
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.MovieFilter,
                contentDescription = null,
                tint = CinemaAmber,
                modifier = Modifier.size(56.dp),
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "No Active Movie Loaded",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Head to Director Studio to generate your first 2.5D animated movie from a script.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onGoToDirector,
                colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = Color(0xFF161002)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp).testTag("empty_go_director_button"),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Director Studio", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
