package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import com.example.core.MediaStorageHelper
import com.example.data.CinematicShot
import com.example.data.MovieProject
import com.example.data.flattenedShots
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val TAG = "Mp4MovieExporter"

data class ExportResult(
    val outputFile: File,
    val mediaStoreUri: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val durationSec: Int,
    val fileSizeBytes: Long,
    val encoderNote: String,
)

object Mp4MovieExporter {

    suspend fun exportProjectToMp4(
        context: Context,
        project: MovieProject,
        requestedResolution: String,
        requestedFps: Int,
        onProgress: (Float, String) -> Unit,
    ): ExportResult = withContext(Dispatchers.Default) {
        val shots = project.flattenedShots()
        require(shots.isNotEmpty()) { "This movie has no shots to export." }

        val targetW = if (requestedResolution == "4k") 3840 else 1920
        val targetH = if (requestedResolution == "4k") 2160 else 1080
        val (encW, encH, encFps, note) = negotiateAvcCapabilities(targetW, targetH, requestedFps)

        val safeTitle = MediaStorageHelper.sanitizeFileName(project.title)
        val fileName = "${safeTitle}_${encH}p_${encFps}fps.mp4"
        val outFile = File(MediaStorageHelper.exportsDir(context), fileName)
        if (outFile.exists()) outFile.delete()

        val totalSec = shots.sumOf { it.durationSec.coerceIn(2L, 12L) }.toInt()
        val totalFrames = (totalSec * encFps).coerceAtLeast(encFps)
        val bitRate = when {
            encW >= 3840 -> 18_000_000
            encW >= 1920 -> 8_000_000
            else -> 4_500_000
        }

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW, encH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, encFps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val frameBitmaps = shots.associate { shot ->
                shot.id to MediaStorageHelper.loadBitmap(context, project.id, shot.localFrameKey)
            }

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                while (true) {
                    val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        check(!muxerStarted) { "Muxer format changed twice." }
                        trackIndex = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    } else if (outputIndex >= 0) {
                        val encodedData = encoder.getOutputBuffer(outputIndex)
                            ?: error("Encoder returned null output buffer.")
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                            bufferInfo.size = 0
                        }
                        if (bufferInfo.size > 0 && muxerStarted) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outputIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            break
                        }
                    }
                }
            }

            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(34, 211, 238)
                typeface = Typeface.MONOSPACE
            }

            var renderedFrames = 0
            for ((idx, shot) in shots.withIndex()) {
                val shotDuration = shot.durationSec.coerceIn(2L, 12L).toInt()
                val shotFrames = (shotDuration * encFps).coerceAtLeast(1)
                val bmp = frameBitmaps[shot.id]
                val label = "Rendering Shot ${idx + 1}/${shots.size} · ${shot.cameraShotType}"

                for (f in 0 until shotFrames) {
                    coroutineContext.ensureActive()
                    val t = if (shotFrames > 1) f.toFloat() / (shotFrames - 1).toFloat() else 0f
                    val canvas = inputSurface.lockHardwareCanvas()
                    try {
                        drawCinematicFrame(
                            canvas = canvas,
                            width = encW,
                            height = encH,
                            project = project,
                            shot = shot,
                            shotBitmap = bmp,
                            progress = t,
                            globalTimeSec = renderedFrames.toFloat() / encFps.toFloat(),
                            paint = paint,
                            textPaint = textPaint,
                            monoPaint = monoPaint,
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drainEncoder(false)
                    renderedFrames++
                    if (f % 6 == 0 || f == shotFrames - 1) {
                        val pct = renderedFrames.toFloat() / totalFrames.toFloat()
                        onProgress(pct.coerceIn(0f, 0.98f), label)
                    }
                }
            }

            onProgress(0.99f, "Finalizing H.264 MP4 container...")
            drainEncoder(true)
            inputSurface.release()
        } finally {
            try {
                encoder.stop()
            } catch (_: Exception) {
            }
            try {
                encoder.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) muxer.stop()
            } catch (e: Exception) {
                Log.w(TAG, "Muxer stop warning: ${e.message}")
            }
            try {
                muxer.release()
            } catch (_: Exception) {
            }
        }

        val mediaUri = MediaStorageHelper.saveMp4ToMediaStore(context, outFile, fileName)
        val uriString = mediaUri?.toString() ?: ""
        onProgress(1f, "Export complete!")

        ExportResult(
            outputFile = outFile,
            mediaStoreUri = uriString,
            width = encW,
            height = encH,
            fps = encFps,
            durationSec = totalSec,
            fileSizeBytes = outFile.length(),
            encoderNote = note,
        )
    }

    private fun negotiateAvcCapabilities(
        reqW: Int,
        reqH: Int,
        reqFps: Int,
    ): Quad<Int, Int, Int, String> {
        val candidates = if (reqW >= 3840) {
            listOf(Triple(3840, 2160, reqFps), Triple(1920, 1080, reqFps), Triple(1280, 720, 30))
        } else {
            listOf(Triple(1920, 1080, reqFps), Triple(1280, 720, 30), Triple(960, 540, 30))
        }
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            if (!info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }) continue
            val caps = try {
                info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
            } catch (_: Exception) {
                continue
            }
            val vc = caps.videoCapabilities ?: continue
            for ((w, h, fps) in candidates) {
                if (vc.areSizeAndRateSupported(w, h, fps.toDouble())) {
                    val note = if (w == reqW && h == reqH && fps == reqFps) {
                        "Hardware AVC ${w}×${h} @ ${fps} FPS"
                    } else {
                        "Adapted to ${w}×${h} @ ${fps} FPS (device encoder limit)"
                    }
                    return Quad(w, h, fps, note)
                }
            }
        }
        return Quad(1280, 720, 30, "Fallback AVC 1280×720 @ 30 FPS")
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private fun drawCinematicFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        project: MovieProject,
        shot: CinematicShot,
        shotBitmap: Bitmap?,
        progress: Float,
        globalTimeSec: Float,
        paint: Paint,
        textPaint: TextPaint,
        monoPaint: Paint,
    ) {
        val w = width.toFloat()
        val h = height.toFloat()

        // Smooth 2.5D camera transform matching shot.cameraMovement
        val move = shot.cameraMovement.lowercase(Locale.US)
        val scale = when {
            "zoom" in move || "dolly" in move -> 1.04f + 0.14f * progress
            "crane" in move || "drone" in move -> 1.16f - 0.10f * progress
            else -> 1.08f + 0.04f * sin(progress * PI).toFloat()
        }
        val panX = when {
            "pan" in move || "tracking" in move -> (progress - 0.5f) * w * 0.09f
            "orbit" in move -> sin(progress * PI * 0.8).toFloat() * w * 0.07f
            else -> (progress - 0.5f) * w * 0.025f
        }
        val panY = when {
            "crane" in move -> (0.5f - progress) * h * 0.08f
            "drone" in move -> (progress - 0.5f) * h * 0.06f
            else -> cos(progress * PI).toFloat() * h * 0.015f
        }

        // Background base
        paint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(Color.rgb(9, 12, 18), Color.rgb(18, 28, 44), Color.rgb(12, 16, 24)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        if (shotBitmap != null) {
            canvas.save()
            canvas.translate(w / 2f + panX, h / 2f + panY)
            canvas.scale(scale, scale)
            val src = Rect(0, 0, shotBitmap.width, shotBitmap.height)
            val bmpRatio = shotBitmap.width.toFloat() / shotBitmap.height.toFloat()
            val canvasRatio = w / h
            val drawW: Float
            val drawH: Float
            if (bmpRatio > canvasRatio) {
                drawH = h
                drawW = h * bmpRatio
            } else {
                drawW = w
                drawH = w / bmpRatio
            }
            val dst = RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)
            canvas.drawBitmap(shotBitmap, src, dst, paint)
            canvas.restore()
        } else {
            // Atmospheric parallax slate planes if user hasn't generated AI keyframe yet
            drawParallaxSlate(canvas, w, h, progress, shot, project.title, paint, textPaint, monoPaint)
        }

        // Atmospheric weather particles
        drawWeatherParticles(canvas, w, h, shot.weatherFx, globalTimeSec, paint)

        // Cinematic letterbox vignette
        paint.shader = RadialGradient(
            w / 2f, h / 2f, w * 0.65f,
            intArrayOf(Color.TRANSPARENT, Color.argb(150, 5, 7, 11)),
            floatArrayOf(0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Subtle scene transition fade in/out
        val fadeAlpha = when {
            progress < 0.08f -> ((1f - progress / 0.08f) * 220f).toInt()
            progress > 0.93f -> (((progress - 0.93f) / 0.07f) * 200f).toInt()
            else -> 0
        }
        if (fadeAlpha > 0) {
            paint.color = Color.argb(fadeAlpha.coerceIn(0, 255), 5, 7, 11)
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        // Burned-in synchronized subtitle
        val sub = shot.subtitleText.ifBlank { shot.dialogueText }.trim()
        if (sub.isNotEmpty()) {
            val fullLine = if (shot.dialogueSpeaker.isNotBlank() && !sub.startsWith(shot.dialogueSpeaker)) {
                "${shot.dialogueSpeaker}: $sub"
            } else {
                sub
            }
            textPaint.textSize = (h * 0.042f).coerceIn(22f, 96f)
            val maxTextW = (w * 0.80f).toInt().coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(fullLine, 0, fullLine.length, textPaint, maxTextW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .build()
            val padX = w * 0.025f
            val padY = h * 0.015f
            val boxW = maxTextW + padX * 2f
            val boxH = layout.height + padY * 2f
            val left = (w - boxW) / 2f
            val top = h - boxH - h * 0.065f
            paint.color = Color.argb(175, 9, 11, 14)
            canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), 16f, 16f, paint)
            canvas.save()
            canvas.translate((w - maxTextW) / 2f, top + padY)
            layout.draw(canvas)
            canvas.restore()
        }

        // Subtle corner camera HUD badge
        monoPaint.textSize = (h * 0.022f).coerceIn(14f, 44f)
        val badge = "SC ${shot.sceneNumber} · SH ${shot.shotNumber}  |  ${shot.cameraShotType.uppercase(Locale.US)} · ${shot.cameraMovement.uppercase(Locale.US)}"
        canvas.drawText(badge, w * 0.04f, h * 0.06f, monoPaint)
    }

    private fun drawParallaxSlate(
        canvas: Canvas,
        w: Float,
        h: Float,
        progress: Float,
        shot: CinematicShot,
        movieTitle: String,
        paint: Paint,
        textPaint: TextPaint,
        monoPaint: Paint,
    ) {
        // Back horizon glow
        paint.shader = RadialGradient(
            w * (0.35f + progress * 0.3f), h * 0.38f, w * 0.45f,
            intArrayOf(Color.argb(95, 245, 166, 35), Color.argb(40, 34, 211, 238), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Parallax mountain silhouettes (2 planes)
        for (layer in 0..1) {
            val shift = (progress - 0.5f) * w * (0.04f + layer * 0.05f)
            val baseY = h * (0.64f + layer * 0.12f)
            val path = Path().apply {
                moveTo(-w * 0.2f, h)
                var x = -w * 0.2f
                while (x <= w * 1.25f) {
                    val peak = sin((x / w) * 6.0 + layer * 2.1).toFloat() * h * (0.10f - layer * 0.02f)
                    lineTo(x + shift, baseY + peak)
                    x += w * 0.18f
                }
                lineTo(w * 1.3f, h)
                close()
            }
            paint.color = if (layer == 0) Color.argb(170, 20, 28, 42) else Color.argb(220, 12, 16, 24)
            canvas.drawPath(path, paint)
        }

        // Center storyboard slate typography
        monoPaint.color = Color.argb(220, 245, 166, 35)
        monoPaint.textSize = (h * 0.026f).coerceIn(16f, 52f)
        val header = "$movieTitle · SCENE ${shot.sceneNumber}"
        canvas.drawText(header.uppercase(Locale.US), w * 0.07f, h * 0.35f, monoPaint)

        textPaint.color = Color.WHITE
        textPaint.textSize = (h * 0.068f).coerceIn(28f, 128f)
        val titleLine = shot.title.ifBlank { "Shot ${shot.shotNumber}" }
        canvas.drawText(titleLine, w * 0.07f, h * 0.44f, textPaint)

        textPaint.color = Color.rgb(185, 198, 220)
        textPaint.textSize = (h * 0.032f).coerceIn(18f, 64f)
        val action = shot.actionDirection.take(96)
        canvas.drawText(action, w * 0.07f, h * 0.51f, textPaint)
        monoPaint.color = Color.rgb(34, 211, 238)
    }

    private fun drawWeatherParticles(
        canvas: Canvas,
        w: Float,
        h: Float,
        weatherFx: String,
        timeSec: Float,
        paint: Paint,
    ) {
        val fx = weatherFx.lowercase(Locale.US)
        when {
            "rain" in fx -> {
                paint.color = Color.argb(115, 175, 225, 255)
                paint.strokeWidth = (w / 640f).coerceIn(1.5f, 4f)
                for (i in 0 until 75) {
                    val x = ((i * 197.3f + timeSec * w * 0.22f) % (w + 120f)) - 60f
                    val y = ((i * 89.7f + timeSec * h * 1.45f) % (h + 100f)) - 50f
                    canvas.drawLine(x, y, x - h * 0.018f, y + h * 0.055f, paint)
                }
            }
            "snow" in fx -> {
                paint.color = Color.argb(180, 235, 245, 255)
                for (i in 0 until 60) {
                    val x = ((i * 131.5f + sin(timeSec + i).toFloat() * w * 0.04f) % w + w) % w
                    val y = ((i * 73.9f + timeSec * h * 0.28f) % h)
                    val r = (min(w, h) * 0.004f) * (0.7f + (i % 3) * 0.35f)
                    canvas.drawCircle(x, y, r, paint)
                }
            }
            "fire" in fx || "magic" in fx -> {
                val color = if ("magic" in fx) Color.argb(180, 34, 211, 238) else Color.argb(190, 245, 166, 35)
                paint.color = color
                for (i in 0 until 45) {
                    val x = ((i * 211.7f + sin(timeSec * 1.4f + i).toFloat() * w * 0.05f) % w + w) % w
                    val y = h - ((i * 97.1f + timeSec * h * 0.32f) % h)
                    val r = (min(w, h) * 0.005f) * (0.6f + (i % 4) * 0.3f)
                    canvas.drawCircle(x, y, r, paint)
                }
            }
            "fog" in fx || "smoke" in fx -> {
                paint.color = Color.argb(38, 175, 200, 225)
                for (i in 0 until 5) {
                    val cx = ((i * w * 0.3f + timeSec * w * 0.04f) % (w * 1.4f)) - w * 0.2f
                    val cy = h * (0.65f + (i % 3) * 0.1f)
                    canvas.drawOval(RectF(cx - w * 0.35f, cy - h * 0.14f, cx + w * 0.35f, cy + h * 0.14f), paint)
                }
            }
            else -> {
                paint.color = Color.argb(95, 255, 225, 175)
                for (i in 0 until 32) {
                    val x = ((i * 179.3f + timeSec * w * 0.025f) % w)
                    val y = ((i * 113.1f + sin(timeSec * 0.6f + i).toFloat() * h * 0.03f) % h + h) % h
                    val r = (min(w, h) * 0.0028f) * (0.7f + (i % 3) * 0.35f)
                    canvas.drawCircle(x, y, r, paint)
                }
            }
        }
    }
}
