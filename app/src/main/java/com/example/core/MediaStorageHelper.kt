package com.example.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.MovieProject
import com.example.data.flattenedShots
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

object MediaStorageHelper {

    private fun mediaDir(context: Context, projectId: String): File {
        val safeId = projectId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "draft" }
        return File(context.filesDir, "animax_media/$safeId").apply { mkdirs() }
    }

    fun exportsDir(context: Context): File =
        File(context.filesDir, "exports").apply { mkdirs() }

    fun saveBitmap(context: Context, projectId: String, key: String, bitmap: Bitmap): String {
        val safeKey = key.replace(Regex("[^a-zA-Z0-9_.-]"), "_")
        val fileName = if (safeKey.endsWith(".jpg")) safeKey else "$safeKey.jpg"
        val outFile = File(mediaDir(context, projectId), fileName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        return outFile.name
    }

    fun loadBitmap(context: Context, projectId: String, key: String): Bitmap? {
        if (key.isBlank()) return null
        val file = File(mediaDir(context, projectId), key)
        if (!file.exists()) return null
        return try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    fun getMediaFile(context: Context, projectId: String, key: String): File? {
        if (key.isBlank()) return null
        val file = File(mediaDir(context, projectId), key)
        return if (file.exists()) file else null
    }

    fun decodeScaledBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sampleSize = 1
            val largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun saveMp4ToMediaStore(context: Context, sourceFile: File, displayName: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                sourceFile
            )
        }
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/AnimaxAI")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            val finishValues = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(uri, finishValues, null, null)
            uri
        } catch (_: Exception) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
            null
        }
    }

    fun buildSrtContent(project: MovieProject): String {
        val shots = project.flattenedShots()
        val sb = StringBuilder()
        var cursorMs = 0L
        var index = 1
        for (shot in shots) {
            val durMs = (shot.durationSec.coerceAtLeast(2) * 1000L)
            val text = shot.subtitleText.ifBlank { shot.dialogueText }.trim()
            if (text.isNotEmpty()) {
                sb.append(index++).append('\n')
                sb.append(formatSrtTime(cursorMs)).append(" --> ").append(formatSrtTime(cursorMs + durMs - 150L)).append('\n')
                if (shot.dialogueSpeaker.isNotBlank() && !text.startsWith(shot.dialogueSpeaker)) {
                    sb.append(shot.dialogueSpeaker).append(": ").append(text).append("\n\n")
                } else {
                    sb.append(text).append("\n\n")
                }
            }
            cursorMs += durMs
        }
        return sb.toString().ifBlank { "1\n00:00:00,000 --> 00:00:04,000\n${project.title}\n" }
    }

    private fun formatSrtTime(ms: Long): String {
        val totalSec = ms / 1000L
        val millis = ms % 1000L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    fun buildProjectJson(project: MovieProject): String {
        val root = JSONObject().apply {
            put("title", project.title)
            put("logline", project.logline)
            put("genre", project.genre)
            put("artStyle", project.artStyle)
            put("voiceLanguage", project.voiceLanguage)
            put("voiceGender", project.voiceGender)
            put("musicMood", project.musicMood)
            put("resolution", project.resolution)
            put("fps", project.fps)
            put("codec", project.codec)
            put("characters", JSONArray().apply {
                project.characters.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("role", c.role)
                        put("age", c.age)
                        put("height", c.height)
                        put("bodyShape", c.bodyShape)
                        put("face", c.face)
                        put("hair", c.hair)
                        put("clothes", c.clothes)
                        put("accessories", c.accessories)
                        put("voiceTone", c.voiceTone)
                        put("expressionProfile", c.expressionProfile)
                        put("movementProfile", c.movementProfile)
                        put("lipSyncStyle", c.lipSyncStyle)
                    })
                }
            })
            put("environments", JSONArray().apply {
                project.environments.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("name", e.name)
                        put("description", e.description)
                        put("lighting", e.lighting)
                        put("weather", e.weather)
                    })
                }
            })
            put("scenes", JSONArray().apply {
                project.scenes.forEach { s ->
                    put(JSONObject().apply {
                        put("sceneNumber", s.sceneNumber)
                        put("title", s.title)
                        put("summary", s.summary)
                        put("mood", s.mood)
                        put("transitionOut", s.transitionOut)
                        put("shots", JSONArray().apply {
                            s.shots.forEach { sh ->
                                put(JSONObject().apply {
                                    put("shotNumber", sh.shotNumber)
                                    put("title", sh.title)
                                    put("durationSec", sh.durationSec)
                                    put("cameraShotType", sh.cameraShotType)
                                    put("cameraMovement", sh.cameraMovement)
                                    put("parallaxDepth", sh.parallaxDepth)
                                    put("lighting", sh.lighting)
                                    put("weatherFx", sh.weatherFx)
                                    put("particles", sh.particles)
                                    put("clothHairPhysics", sh.clothHairPhysics)
                                    put("actionDirection", sh.actionDirection)
                                    put("facialExpression", sh.facialExpression)
                                    put("eyeMovement", sh.eyeMovement)
                                    put("handGesture", sh.handGesture)
                                    put("locomotion", sh.locomotion)
                                    put("dialogueSpeaker", sh.dialogueSpeaker)
                                    put("dialogueText", sh.dialogueText)
                                    put("emotion", sh.emotion)
                                    put("subtitleText", sh.subtitleText)
                                    put("sfxTags", JSONArray(sh.sfxTags))
                                    put("musicCue", sh.musicCue)
                                    put("imagePrompt", sh.imagePrompt)
                                })
                            }
                        })
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun writeTextAndShare(context: Context, fileName: String, content: String, mimeType: String) {
        val file = File(exportsDir(context), fileName)
        file.writeText(content)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share $fileName"))
    }

    fun shareUri(context: Context, uriString: String, mimeType: String, title: String) {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun openVideoUri(context: Context, uriString: String) {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Play MP4"))
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatTimecode(secondsFloat: Float, fps: Int = 60): String {
        val totalMs = (secondsFloat.coerceAtLeast(0f) * 1000f).roundToInt()
        val mins = (totalMs / 60000)
        val secs = (totalMs % 60000) / 1000
        val frames = (((totalMs % 1000) / 1000f) * fps).toInt().coerceIn(0, fps - 1)
        return String.format(Locale.US, "%02d:%02d:%02d", mins, secs, frames)
    }

    fun sanitizeFileName(title: String): String =
        title.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(48)
            .ifBlank { "animax_movie" }
}
