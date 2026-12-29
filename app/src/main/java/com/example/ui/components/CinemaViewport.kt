package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.CinematicShot
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.TelemetryCyan
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun CinemaViewport(
    movieTitle: String,
    shot: CinematicShot,
    shotBitmap: Bitmap?,
    shotProgress: Float,
    globalTimeSec: Float,
    isPlaying: Boolean,
    showSubtitles: Boolean,
    isGeneratingFrame: Boolean,
    onGenerateFrameClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(shotBitmap) { shotBitmap?.asImageBitmap() }
    val move = remember(shot.cameraMovement) { shot.cameraMovement.lowercase(Locale.US) }
    val weather = remember(shot.weatherFx) { shot.weatherFx.lowercase(Locale.US) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCanvas)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .testTag("cinema_viewport")
    ) {
        // Real 2.5D multi-plane animated camera & particle Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val camScale = when {
                "zoom" in move || "dolly" in move -> 1.03f + 0.14f * shotProgress
                "crane" in move || "drone" in move -> 1.15f - 0.10f * shotProgress
                else -> 1.08f + 0.04f * sin(shotProgress * PI).toFloat()
            }
            val panX = when {
                "pan" in move || "tracking" in move -> (shotProgress - 0.5f) * w * 0.08f
                "orbit" in move -> sin(shotProgress * PI * 0.9).toFloat() * w * 0.06f
                else -> (shotProgress - 0.5f) * w * 0.025f
            }
            val panY = when {
                "crane" in move -> (0.5f - shotProgress) * h * 0.07f
                "drone" in move -> (shotProgress - 0.5f) * h * 0.05f
                else -> cos(shotProgress * PI).toFloat() * h * 0.015f
            }

            if (imageBitmap != null) {
                val bmpRatio = imageBitmap.width.toFloat() / imageBitmap.height.toFloat()
                val viewRatio = w / h
                val baseW: Float
                val baseH: Float
                if (bmpRatio > viewRatio) {
                    baseH = h
                    baseW = h * bmpRatio
                } else {
                    baseW = w
                    baseH = w / bmpRatio
                }
                val dstW = (baseW * camScale).toInt()
                val dstH = (baseH * camScale).toInt()
                val dstX = ((w - dstW) / 2f + panX).toInt()
                val dstY = ((h - dstH) / 2f + panY).toInt()

                drawImage(
                    image = imageBitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(imageBitmap.width, imageBitmap.height),
                    dstOffset = IntOffset(dstX, dstY),
                    dstSize = IntSize(dstW, dstH),
                )
            } else {
                drawParallaxStoryboardBackdrop(w, h, shotProgress, weather)
            }

            // Atmospheric weather & particles layer
            drawAtmosphereParticles(w, h, weather, globalTimeSec)

            // Cinematic lighting rim & vignette
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0xAA05070B)),
                    center = Offset(w / 2f, h / 2f),
                    radius = w * 0.68f,
                )
            )

            // Director safe-area reticle corners
            val cornerLen = min(w, h) * 0.055f
            val pad = min(w, h) * 0.04f
            val retColor = Color.White.copy(alpha = 0.22f)
            drawLine(retColor, Offset(pad, pad), Offset(pad + cornerLen, pad), 1.5f)
            drawLine(retColor, Offset(pad, pad), Offset(pad, pad + cornerLen), 1.5f)
            drawLine(retColor, Offset(w - pad, pad), Offset(w - pad - cornerLen, pad), 1.5f)
            drawLine(retColor, Offset(w - pad, pad), Offset(w - pad, pad + cornerLen), 1.5f)
            drawLine(retColor, Offset(pad, h - pad), Offset(pad + cornerLen, h - pad), 1.5f)
            drawLine(retColor, Offset(pad, h - pad), Offset(pad, h - pad - cornerLen), 1.5f)
            drawLine(retColor, Offset(w - pad, h - pad), Offset(w - pad - cornerLen, h - pad), 1.5f)
            drawLine(retColor, Offset(w - pad, h - pad), Offset(w - pad, h - pad - cornerLen), 1.5f)

            // Transition fade edge
            val fadeAlpha = when {
                shotProgress < 0.06f -> (1f - shotProgress / 0.06f) * 0.72f
                shotProgress > 0.94f -> ((shotProgress - 0.94f) / 0.06f) * 0.65f
                else -> 0f
            }
            if (fadeAlpha > 0f) {
                drawRect(color = ObsidianCanvas.copy(alpha = fadeAlpha))
            }
        }

        // Storyboard Slate Overlay when AI keyframe hasn't been generated yet
        if (imageBitmap == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (isGeneratingFrame) {
                    CircularProgressIndicator(
                        color = CinemaAmber,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Rendering 2.5D AI keyframe…",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                    )
                    Text(
                        text = "Typically takes 30–60s",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f),
                    )
                } else {
                    Text(
                        text = "${movieTitle.uppercase(Locale.US)} · SC ${shot.sceneNumber} SH ${shot.shotNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CinemaAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = shot.title.ifBlank { "Shot ${shot.shotNumber}" },
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onGenerateFrameClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinemaAmber.copy(alpha = 0.92f),
                            contentColor = Color(0xFF161002),
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("viewport_generate_frame_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Generate 2.5D Frame",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        } else if (isGeneratingFrame) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianCanvas.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = CinemaAmber, strokeWidth = 3.dp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Updating keyframe…",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }
            }
        }

        // Top HUD bar (Camera & live status)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ObsidianCanvas.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(color = if (isPlaying) SignalCrimson else CinemaAmber)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "SC${shot.sceneNumber}·SH${shot.shotNumber}  ${shot.cameraShotType}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ObsidianCanvas.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = TelemetryCyan,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${shot.cameraMovement.uppercase(Locale.US)} · 60 FPS",
                    style = MaterialTheme.typography.labelSmall,
                    color = TelemetryCyan,
                )
            }
        }

        // Bottom synchronized subtitle banner
        val sub = shot.subtitleText.ifBlank { shot.dialogueText }.trim()
        AnimatedVisibility(
            visible = showSubtitles && sub.isNotEmpty() && (imageBitmap != null || isPlaying),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianCanvas.copy(alpha = 0.78f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = if (shot.dialogueSpeaker.isNotBlank() && !sub.startsWith(shot.dialogueSpeaker)) {
                        "${shot.dialogueSpeaker}: $sub"
                    } else {
                        sub
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = 1f },
                )
            }
        }
    }
}

private fun DrawScope.drawParallaxStoryboardBackdrop(
    w: Float,
    h: Float,
    progress: Float,
    weather: String,
) {
    val accent = when {
        "fire" in weather -> Color(0x55F5A623)
        "magic" in weather -> Color(0x5522D3EE)
        "rain" in weather || "fog" in weather -> Color(0x441E4E68)
        else -> Color(0x44F5A623)
    }

    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0A0F18), Color(0xFF141E2E), Color(0xFF0B0E14))
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(accent, Color.Transparent),
            center = Offset(w * (0.28f + progress * 0.44f), h * 0.36f),
            radius = w * 0.55f,
        )
    )

    // Back & foreground parallax mountain planes
    for (layer in 0..1) {
        val shift = (progress - 0.5f) * w * (0.04f + layer * 0.055f)
        val baseY = h * (0.64f + layer * 0.13f)
        val path = Path().apply {
            moveTo(-w * 0.2f, h)
            var x = -w * 0.2f
            while (x <= w * 1.25f) {
                val peak = sin((x / w) * 6.5 + layer * 2.3).toFloat() * h * (0.11f - layer * 0.025f)
                lineTo(x + shift, baseY + peak)
                x += w * 0.16f
            }
            lineTo(w * 1.3f, h)
            close()
        }
        drawPath(
            path = path,
            color = if (layer == 0) Color(0xAA172133) else Color(0xDD0E141F),
        )
    }

    // Subtle perspective grid floor
    val horizonY = h * 0.72f
    val gridColor = TelemetryCyan.copy(alpha = 0.09f)
    for (i in 0..4) {
        val y = horizonY + (h - horizonY) * (i / 4f)
        drawLine(gridColor, Offset(0f, y), Offset(w, y), 1f)
    }
    drawCircle(
        color = CinemaAmber.copy(alpha = 0.16f),
        radius = min(w, h) * 0.12f,
        center = Offset(w * (0.72f - progress * 0.08f), h * 0.28f),
        style = Stroke(width = 1.5f),
    )
}

private fun DrawScope.drawAtmosphereParticles(
    w: Float,
    h: Float,
    weather: String,
    timeSec: Float,
) {
    when {
        "rain" in weather -> {
            val streakColor = Color(0x88B4E1FF)
            for (i in 0 until 60) {
                val x = ((i * 197.3f + timeSec * w * 0.24f) % (w + 100f)) - 50f
                val y = ((i * 89.7f + timeSec * h * 1.55f) % (h + 80f)) - 40f
                drawLine(
                    color = streakColor,
                    start = Offset(x, y),
                    end = Offset(x - h * 0.022f, y + h * 0.07f),
                    strokeWidth = 1.6f,
                )
            }
        }
        "snow" in weather -> {
            val flake = Color(0xCCF0F7FF)
            for (i in 0 until 48) {
                val x = ((i * 131.5f + sin(timeSec + i).toFloat() * w * 0.04f) % w + w) % w
                val y = (i * 73.9f + timeSec * h * 0.26f) % h
                val r = (min(w, h) * 0.0055f) * (0.6f + (i % 3) * 0.35f)
                drawCircle(flake, r, Offset(x, y))
            }
        }
        "fire" in weather || "magic" in weather -> {
            val col = if ("magic" in weather) TelemetryCyan.copy(alpha = 0.78f) else CinemaAmber.copy(alpha = 0.85f)
            for (i in 0 until 36) {
                val x = ((i * 211.7f + sin(timeSec * 1.4f + i).toFloat() * w * 0.05f) % w + w) % w
                val y = h - ((i * 97.1f + timeSec * h * 0.30f) % h)
                val r = (min(w, h) * 0.0065f) * (0.55f + (i % 4) * 0.3f)
                drawCircle(col, r, Offset(x, y))
            }
        }
        "fog" in weather || "smoke" in weather -> {
            val mist = Color(0x24B4CDE6)
            for (i in 0 until 4) {
                val cx = ((i * w * 0.34f + timeSec * w * 0.05f) % (w * 1.4f)) - w * 0.2f
                val cy = h * (0.60f + (i % 2) * 0.14f)
                drawOval(
                    color = mist,
                    topLeft = Offset(cx - w * 0.32f, cy - h * 0.14f),
                    size = Size(w * 0.64f, h * 0.28f),
                )
            }
        }
        else -> {
            val dust = Color(0x66FFE2B0)
            for (i in 0 until 26) {
                val x = (i * 179.3f + timeSec * w * 0.025f) % w
                val y = ((i * 113.1f + sin(timeSec * 0.6f + i).toFloat() * h * 0.03f) % h + h) % h
                val r = (min(w, h) * 0.004f) * (0.6f + (i % 3) * 0.35f)
                drawCircle(dust, r, Offset(x, y))
            }
        }
    }
}
