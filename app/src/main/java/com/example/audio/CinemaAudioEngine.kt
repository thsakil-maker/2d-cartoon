package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.data.CinematicShot
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "CinemaAudioEngine"

class CinemaAudioEngine(context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var ambientJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var muted = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (!ttsReady) {
                Log.w(TAG, "TextToSpeech init returned status=$status")
            }
        }
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (muted) {
            stopAll()
        }
    }

    fun speakShot(shot: CinematicShot, languageName: String, voiceGender: String) {
        if (muted) return
        val text = shot.dialogueText.ifBlank { shot.subtitleText }.trim()
        if (text.isEmpty() || !ttsReady) return
        val engine = tts ?: return

        val locale = when (languageName.lowercase(Locale.US)) {
            "japanese" -> Locale.JAPANESE
            "spanish" -> Locale("es", "ES")
            "hindi" -> Locale("hi", "IN")
            "bengali" -> Locale("bn", "BD")
            "french" -> Locale.FRENCH
            "korean" -> Locale.KOREAN
            "german" -> Locale.GERMAN
            else -> Locale.US
        }
        val langResult = engine.isLanguageAvailable(locale)
        if (langResult >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = locale
        } else {
            engine.language = Locale.US
        }

        val emotion = shot.emotion.lowercase(Locale.US)
        val speakerHash = shot.dialogueSpeaker.hashCode()
        val basePitch = when (voiceGender.lowercase(Locale.US)) {
            "female" -> 1.15f
            "male" -> 0.86f
            "narrator" -> 0.90f
            else -> if (speakerHash % 2 == 0) 1.08f else 0.88f
        }
        val pitchOffset = when {
            "fear" in emotion || "panic" in emotion || "excited" in emotion -> 0.08f
            "sad" in emotion || "whisper" in emotion || "somber" in emotion -> -0.08f
            "angry" in emotion || "determined" in emotion -> -0.04f
            else -> 0f
        }
        val speechRate = when {
            "whisper" in emotion || "awed" in emotion || "sad" in emotion -> 0.84f
            "urgent" in emotion || "action" in emotion || "panic" in emotion -> 1.12f
            "tense" in emotion -> 0.92f
            else -> 0.98f
        }

        engine.setPitch((basePitch + pitchOffset).coerceIn(0.65f, 1.45f))
        engine.setSpeechRate(speechRate)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "shot_${shot.id}")
    }

    fun startAmbientBed(musicMood: String, weatherFx: String) {
        if (muted) return
        stopAmbient()
        ambientJob = scope.launch {
            val sampleRate = 22050
            val chunkSamples = 2048
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(chunkSamples * 2)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack unavailable: ${e.message}")
                return@launch
            }
            audioTrack = track
            val mood = musicMood.lowercase(Locale.US)
            val freqs = when {
                "synthwave" in mood -> floatArrayOf(110f, 164.8f, 220f)
                "suspense" in mood -> floatArrayOf(92.5f, 130.8f, 138.6f)
                "piano" in mood -> floatArrayOf(146.8f, 220f, 261.6f)
                "action" in mood -> floatArrayOf(82.4f, 123.5f, 164.8f)
                "lo-fi" in mood -> floatArrayOf(130.8f, 196f, 246.9f)
                else -> floatArrayOf(98f, 146.8f, 196f)
            }
            val addRain = "rain" in weatherFx.lowercase(Locale.US)
            val addWind = "wind" in weatherFx.lowercase(Locale.US) || "snow" in weatherFx.lowercase(Locale.US) || "fog" in weatherFx.lowercase(Locale.US)
            val buffer = ShortArray(chunkSamples)
            var phase = 0L
            var prevNoise = 0f

            try {
                track.play()
                while (isActive && !muted) {
                    for (i in 0 until chunkSamples) {
                        val t = (phase + i).toDouble() / sampleRate
                        val swell = 0.65 + 0.35 * sin(2.0 * PI * 0.14 * t)
                        var sample = 0.0
                        for (f in freqs) {
                            sample += sin(2.0 * PI * f * t) * 0.022
                        }
                        sample *= swell
                        if (addRain) {
                            val n = (Random.nextFloat() * 2f - 1f) * 0.022f
                            sample += n
                        } else if (addWind) {
                            val n = (Random.nextFloat() * 2f - 1f)
                            prevNoise = prevNoise * 0.94f + n * 0.06f
                            sample += prevNoise * 0.055f * (0.6 + 0.4 * sin(2.0 * PI * 0.25 * t))
                        }
                        val clamped = (sample * Short.MAX_VALUE).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        buffer[i] = clamped.toShort()
                    }
                    phase += chunkSamples
                    track.write(buffer, 0, chunkSamples)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {
                }
                if (audioTrack === track) audioTrack = null
            }
        }
    }

    fun stopSpeech() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun stopAmbient() {
        ambientJob?.cancel()
        ambientJob = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
    }

    fun stopAll() {
        stopSpeech()
        stopAmbient()
    }

    fun release() {
        stopAll()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        scope.cancel()
    }
}
