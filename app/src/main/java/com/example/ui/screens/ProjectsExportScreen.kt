package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.MediaStorageHelper
import com.example.data.ExportRecord
import com.example.data.MovieProject
import com.example.data.shotCount
import com.example.data.totalShotDurationSec
import com.example.ui.CloudListState
import com.example.ui.ExportUiState
import com.example.ui.components.SectionHeader
import com.example.ui.components.SelectableStudioChip
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelemetryCyan

@Composable
fun ProjectsExportScreen(
    userEmail: String,
    activeProject: MovieProject?,
    projectsState: CloudListState<List<MovieProject>>,
    exportsState: CloudListState<List<ExportRecord>>,
    exportUiState: ExportUiState,
    onSelectProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onExportMp4: (MovieProject, String, Int) -> Unit,
    onDeleteExport: (String) -> Unit,
    onSignOut: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    var selectedRes by remember(activeProject?.id) {
        mutableStateOf(activeProject?.resolution ?: "1080p")
    }
    var selectedFps by remember { mutableStateOf(60) }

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
        // Export Studio Panel for Active Project
        item {
            SectionHeader(
                eyebrow = "H.264 MP4 Studio",
                title = "Render & Download",
            )
            Spacer(modifier = Modifier.height(10.dp))
            StudioCard {
                if (activeProject == null) {
                    Text(
                        text = "Select or generate a movie project below to export MP4, SRT subtitles, or script JSON.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = activeProject.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${activeProject.scenes.size} scenes · ${activeProject.shotCount()} shots · ~${activeProject.totalShotDurationSec()}s · ${activeProject.voiceLanguage}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectableStudioChip(
                            label = "1920×1080",
                            selected = selectedRes == "1080p",
                            onClick = { selectedRes = "1080p" },
                            modifier = Modifier.weight(1f),
                        )
                        SelectableStudioChip(
                            label = "3840×2160 4K",
                            selected = selectedRes == "4k",
                            onClick = { selectedRes = "4k" },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectableStudioChip(
                            label = "60 FPS",
                            selected = selectedFps == 60,
                            onClick = { selectedFps = 60 },
                            modifier = Modifier.weight(1f),
                        )
                        SelectableStudioChip(
                            label = "30 FPS",
                            selected = selectedFps == 30,
                            onClick = { selectedFps = 30 },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    when (val ex = exportUiState) {
                        is ExportUiState.Rendering -> {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = ex.statusLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TelemetryCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${(ex.progress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CinemaAmber,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { ex.progress },
                                    color = CinemaAmber,
                                    trackColor = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                )
                            }
                        }
                        is ExportUiState.Done -> {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "MP4 EXPORTED · ${ex.width}×${ex.height} @ ${ex.fps} FPS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SignalEmerald,
                                    )
                                    Text(
                                        text = "${ex.fileName} (${MediaStorageHelper.formatFileSize(ex.fileSizeBytes)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = ex.encoderNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (ex.mediaStoreUri.isNotBlank()) {
                                            Button(
                                                onClick = { MediaStorageHelper.openVideoUri(context, ex.mediaStoreUri) },
                                                colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald, contentColor = Color(0xFF021A18)),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f).height(48.dp),
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Play MP4", style = MaterialTheme.typography.titleSmall)
                                            }
                                            OutlinedButton(
                                                onClick = { MediaStorageHelper.shareUri(context, ex.mediaStoreUri, "video/mp4", "Share Movie MP4") },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f).height(48.dp),
                                            ) {
                                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Share", style = MaterialTheme.typography.titleSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        is ExportUiState.Failed -> {
                            Text(
                                text = "Export error: ${ex.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SignalCrimson,
                            )
                        }
                        ExportUiState.Idle -> Unit
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onExportMp4(activeProject, selectedRes, selectedFps) },
                        enabled = exportUiState !is ExportUiState.Rendering,
                        colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = Color(0xFF161002)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("export_mp4_button"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_export_mp4),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val srt = MediaStorageHelper.buildSrtContent(activeProject)
                                val name = "${MediaStorageHelper.sanitizeFileName(activeProject.title)}.srt"
                                MediaStorageHelper.writeTextAndShare(context, name, srt, "application/x-subrip")
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_srt_button"),
                        ) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(".SRT", style = MaterialTheme.typography.titleSmall)
                        }
                        OutlinedButton(
                            onClick = {
                                val json = MediaStorageHelper.buildProjectJson(activeProject)
                                val name = "${MediaStorageHelper.sanitizeFileName(activeProject.title)}.json"
                                MediaStorageHelper.writeTextAndShare(context, name, json, "application/json")
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_json_button"),
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(".JSON", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }

        // Cloud Projects Library
        item {
            SectionHeader(
                eyebrow = "Cloud Studio",
                title = "Your Movie Projects",
            )
        }

        when (projectsState) {
            CloudListState.Loading -> item {
                BoxCenterProgress()
            }
            is CloudListState.Error -> item {
                StudioCard(borderColor = SignalCrimson.copy(alpha = 0.6f)) {
                    Text(projectsState.message, style = MaterialTheme.typography.bodySmall, color = SignalCrimson)
                }
            }
            is CloudListState.Success -> {
                if (projectsState.items.isEmpty()) {
                    item {
                        StudioCard {
                            Text(
                                text = "No saved films yet. Generate your first movie in Director Studio.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(projectsState.items, key = { it.id }) { proj ->
                        val isActive = proj.id == activeProject?.id
                        StudioCard(
                            borderColor = if (isActive) CinemaAmber else MaterialTheme.colorScheme.outline,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        TelemetryBadge(
                                            text = proj.status.uppercase(),
                                            accentColor = if (proj.status == "exported") SignalEmerald else TelemetryCyan,
                                        )
                                        Text(
                                            text = "${proj.shotCount()} shots · ${proj.resolution.uppercase()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = proj.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = proj.logline,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteProject(proj.id) },
                                    modifier = Modifier.testTag("delete_project_${proj.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_project),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { onSelectProject(proj.id) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (isActive) CinemaAmber else MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(16.dp), tint = CinemaAmber)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isActive) "Open in Cinema" else "Load Project", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
        }

        // Export History
        if (exportsState is CloudListState.Success && exportsState.items.isNotEmpty()) {
            item {
                SectionHeader(
                    eyebrow = "Downloads",
                    title = "Export History",
                )
            }
            items(exportsState.items, key = { it.id }) { rec ->
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rec.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${rec.width}×${rec.height} · ${rec.fps} FPS · ${MediaStorageHelper.formatFileSize(rec.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TelemetryCyan,
                            )
                        }
                        if (rec.mediaStoreUri.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    MediaStorageHelper.shareUri(context, rec.mediaStoreUri, "video/mp4", "Share MP4")
                                }
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.cd_share_export), tint = CinemaAmber)
                            }
                        }
                        IconButton(onClick = { onDeleteExport(rec.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete export record", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Account Footer
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SIGNED IN ACCOUNT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = userEmail.ifBlank { "Google Account" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_sign_out), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxCenterProgress() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = CinemaAmber, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
    }
}
