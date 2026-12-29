package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.StudioOptions
import com.example.data.storyStarterPresets
import com.example.ui.DirectorDraftState
import com.example.ui.PipelineState
import com.example.ui.components.SectionHeader
import com.example.ui.components.SelectableStudioChip
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelemetryCyan

@Composable
fun DirectorScreen(
    draft: DirectorDraftState,
    pipelineState: PipelineState,
    onUpdateDraft: ((DirectorDraftState) -> DirectorDraftState) -> Unit,
    onGenerateClick: () -> Unit,
    onDismissPipelineError: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    var showAdvancedSpecs by remember { mutableStateOf(false) }

    val charPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 2)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onUpdateDraft { it.copy(characterRefUris = (it.characterRefUris + uris).distinct().take(2)) }
        }
    }

    val bgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 2)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onUpdateDraft { it.copy(backgroundRefUris = (it.backgroundRefUris + uris).distinct().take(2)) }
        }
    }

    val isGenerating = pipelineState is PipelineState.Running
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_studio)
    } else null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Hero Banner Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(20.dp))
            ) {
                AsyncImage(
                    model = R.drawable.img_hero_studio,
                    contentDescription = stringResource(R.string.cd_hero_banner),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to ObsidianCanvas.copy(alpha = 0.15f),
                                0.5f to ObsidianCanvas.copy(alpha = 0.45f),
                                1f to ObsidianCanvas.copy(alpha = 0.92f),
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TelemetryBadge(
                        text = "ANIMAX STUDIO",
                        accentColor = CinemaAmber,
                        containerColor = ObsidianCanvas.copy(alpha = 0.72f),
                        icon = Icons.Rounded.MovieCreation,
                    )
                    TelemetryBadge(
                        text = "${if (draft.resolution == "4k") "4K UHD" else "1080P"} · 60 FPS",
                        accentColor = TelemetryCyan,
                        containerColor = ObsidianCanvas.copy(alpha = 0.72f),
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                ) {
                    Text(
                        text = "Script to 2.5D Cinema",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Locked character continuity, dynamic camera work, voice-over, subtitles & H.264 MP4 export.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD5DCE8),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Starter Presets
        item {
            SectionHeader(
                eyebrow = "Quick Launch",
                title = "Story Starters",
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(storyStarterPresets, key = { it.id }) { preset ->
                    SelectableStudioChip(
                        label = preset.label,
                        selected = draft.title == preset.title,
                        onClick = {
                            onUpdateDraft {
                                it.copy(
                                    title = preset.title,
                                    script = preset.script,
                                    artStyle = preset.artStyle,
                                    musicMood = preset.musicMood,
                                )
                            }
                        },
                        leadingIcon = Icons.Rounded.AutoAwesome,
                    )
                }
            }
        }

        // Title & Full Script Card
        item {
            StudioCard {
                Text(
                    text = "PRODUCTION SCRIPT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { v -> onUpdateDraft { it.copy(title = v) } },
                    label = { Text(stringResource(R.string.label_movie_title)) },
                    placeholder = { Text("e.g., Lanterns Over Neo Kyoto") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CinemaAmber,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("movie_title_input"),
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = draft.script,
                    onValueChange = { v -> onUpdateDraft { it.copy(script = v) } },
                    label = { Text(stringResource(R.string.label_story_script)) },
                    placeholder = { Text("Paste or write your full story script, scenes, and dialogue. Every line will be preserved…") },
                    minLines = 6,
                    maxLines = 12,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CinemaAmber,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("story_script_input"),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            charPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("attach_char_ref_button"),
                    ) {
                        Icon(
                            Icons.Rounded.PersonOutline,
                            contentDescription = stringResource(R.string.cd_add_character_ref),
                            modifier = Modifier.size(18.dp),
                            tint = TelemetryCyan,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (draft.characterRefUris.isEmpty()) "Char Refs" else "Chars (${draft.characterRefUris.size})",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            bgPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("attach_bg_ref_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Landscape,
                            contentDescription = stringResource(R.string.cd_add_bg_ref),
                            modifier = Modifier.size(18.dp),
                            tint = CinemaAmber,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (draft.backgroundRefUris.isEmpty()) "World Refs" else "World (${draft.backgroundRefUris.size})",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                        )
                    }
                }

                // Thumbnails of attached reference images
                if (draft.characterRefUris.isNotEmpty() || draft.backgroundRefUris.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(draft.characterRefUris) { uri ->
                            RefThumb(
                                model = uri,
                                badge = "CHAR",
                                onRemove = {
                                    onUpdateDraft { it.copy(characterRefUris = it.characterRefUris - uri) }
                                }
                            )
                        }
                        items(draft.backgroundRefUris) { uri ->
                            RefThumb(
                                model = uri,
                                badge = "BG",
                                onRemove = {
                                    onUpdateDraft { it.copy(backgroundRefUris = it.backgroundRefUris - uri) }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Production Specs Selector
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PRODUCTION SPECS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "${draft.artStyle} · ${draft.voiceLanguage} · ${draft.targetDurationSec}s",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = { showAdvancedSpecs = !showAdvancedSpecs },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.height(48.dp).testTag("toggle_specs_button"),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (showAdvancedSpecs) "Hide" else "Customize", style = MaterialTheme.typography.titleSmall)
                    }
                }

                AnimatedVisibility(visible = showAdvancedSpecs) {
                    Column(
                        modifier = Modifier.padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SpecChipRow("ART STYLE", StudioOptions.artStyles, draft.artStyle) { v ->
                            onUpdateDraft { it.copy(artStyle = v) }
                        }
                        SpecChipRow("VOICE LANGUAGE", StudioOptions.voiceLanguages, draft.voiceLanguage) { v ->
                            onUpdateDraft { it.copy(voiceLanguage = v) }
                        }
                        SpecChipRow("VOICE CAST", StudioOptions.voiceGenders, draft.voiceGender) { v ->
                            onUpdateDraft { it.copy(voiceGender = v) }
                        }
                        SpecChipRow("MUSIC MOOD", StudioOptions.musicMoods, draft.musicMood) { v ->
                            onUpdateDraft { it.copy(musicMood = v) }
                        }
                        SpecChipRow(
                            "DURATION",
                            StudioOptions.durationsSec.map { "${it}s" },
                            "${draft.targetDurationSec}s"
                        ) { label ->
                            val sec = label.removeSuffix("s").toLongOrNull() ?: 60L
                            onUpdateDraft { it.copy(targetDurationSec = sec) }
                        }
                        SpecChipRow(
                            "RESOLUTION (60 FPS · H.264)",
                            listOf("1920×1080 Full HD", "3840×2160 4K UHD"),
                            if (draft.resolution == "4k") "3840×2160 4K UHD" else "1920×1080 Full HD"
                        ) { label ->
                            onUpdateDraft { it.copy(resolution = if ("4K" in label) "4k" else "1080p") }
                        }
                        OutlinedTextField(
                            value = draft.characterNotes,
                            onValueChange = { v -> onUpdateDraft { it.copy(characterNotes = v) } },
                            label = { Text("Character Consistency Notes (Optional)") },
                            placeholder = { Text("Age, clothes, hair, height, accessories…") },
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = draft.backgroundNotes,
                            onValueChange = { v -> onUpdateDraft { it.copy(backgroundNotes = v) } },
                            label = { Text("Background & World Notes (Optional)") },
                            placeholder = { Text("Weather, lighting, architecture, mood…") },
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Pipeline Status Card (Running / Error / Completed)
        when (val st = pipelineState) {
            is PipelineState.Running -> item {
                StudioCard(
                    borderColor = TelemetryCyan.copy(alpha = 0.55f),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = TelemetryCyan,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AI DIRECTOR RUNNING",
                                style = MaterialTheme.typography.labelMedium,
                                color = TelemetryCyan,
                            )
                            Text(
                                text = st.stage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { st.progressHint },
                        color = CinemaAmber,
                        trackColor = MaterialTheme.colorScheme.outline,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                }
            }
            is PipelineState.Failed -> item {
                StudioCard(
                    borderColor = SignalCrimson.copy(alpha = 0.65f),
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GENERATION ERROR",
                                style = MaterialTheme.typography.labelMedium,
                                color = SignalCrimson,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = st.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        IconButton(onClick = onDismissPipelineError) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = SignalCrimson)
                        }
                    }
                }
            }
            is PipelineState.Completed -> item {
                StudioCard(
                    borderColor = SignalEmerald.copy(alpha = 0.6f),
                ) {
                    Text(
                        text = "READY IN CINEMA",
                        style = MaterialTheme.typography.labelMedium,
                        color = SignalEmerald,
                    )
                    Text(
                        text = "\"${st.projectTitle}\" built and saved to your cloud studio.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            PipelineState.Idle -> Unit
        }

        // Primary Generate CTA
        item {
            Button(
                onClick = onGenerateClick,
                enabled = !isGenerating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CinemaAmber,
                    contentColor = Color(0xFF161002),
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("generate_movie_button"),
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = CinemaAmber,
                        strokeWidth = 2.5.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Directing Movie…",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = CinemaAmber,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_generate_movie),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Voice + Lip-Sync + Weather FX + Subtitles + H.264 MP4",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SpecChipRow(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options) { option ->
                SelectableStudioChip(
                    label = option,
                    selected = option == selected,
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

@Composable
private fun RefThumb(
    model: Any,
    badge: String,
    onRemove: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        AsyncImage(
            model = model,
            contentDescription = "$badge reference image",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Surface(
            color = ObsidianCanvas.copy(alpha = 0.78f),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp),
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = CinemaAmber,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            Surface(
                color = ObsidianCanvas.copy(alpha = 0.85f),
                shape = RoundedCornerShape(50),
                modifier = Modifier.size(22.dp),
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Remove reference image",
                    tint = Color.White,
                    modifier = Modifier
                        .padding(3.dp)
                        .size(16.dp),
                )
            }
        }
    }
}
