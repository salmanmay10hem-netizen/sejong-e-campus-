package kr.ecampus.agent.data.ai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.*
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class SoundscapeMode(val label: String) {
    SILENT("Silent"),
    BROWN_NOISE("Brown Noise"),
    LIBRARY_RAIN("Library Rain"),
    SOFT_LOFI("Soft Lo-Fi")
}

/**
 * Zero-dependency procedural ambient audio synthesizer for ADHD Focus Sprint Studio.
 * Generates warm Brown Noise, Library Rain, and Soft Lo-Fi binaural drones natively via AudioTrack.
 */
class SoundscapeEngine {
    private var job: Job? = null
    private var track: AudioTrack? = null
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    fun setMode(mode: SoundscapeMode) {
        stop()
        if (mode == SoundscapeMode.SILENT) return

        val sampleRate = 22050
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val audioTrack = runCatching {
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
        }.getOrNull() ?: return

        track = audioTrack
        runCatching { audioTrack.play() }

        job = scope.launch {
            val buf = ShortArray(2048)
            var lastOut = 0.0
            var phase1 = 0.0
            var phase2 = 0.0
            var lfoPhase = 0.0
            var rainEnv = 0.0

            while (isActive) {
                for (i in buf.indices) {
                    val sample = when (mode) {
                        SoundscapeMode.BROWN_NOISE -> {
                            val white = Random.nextDouble(-1.0, 1.0)
                            lastOut = (lastOut + 0.025 * white) / 1.025
                            (lastOut * 2.6).coerceIn(-0.45, 0.45)
                        }
                        SoundscapeMode.LIBRARY_RAIN -> {
                            val white = Random.nextDouble(-1.0, 1.0)
                            lastOut = lastOut * 0.88 + white * 0.12
                            // Occasional soft raindrop ripple
                            if (Random.nextFloat() < 0.0008f) rainEnv = 0.25
                            rainEnv *= 0.996
                            val drop = sin(phase1) * rainEnv
                            phase1 += 2.0 * PI * 920.0 / sampleRate
                            (lastOut * 0.55 + drop * 0.35).coerceIn(-0.45, 0.45)
                        }
                        SoundscapeMode.SOFT_LOFI -> {
                            // Warm Rhodes-like fifth chord + gentle vinyl hush
                            lfoPhase += 2.0 * PI * 0.18 / sampleRate
                            val breathe = 0.72 + 0.28 * sin(lfoPhase)
                            phase1 += 2.0 * PI * 174.61 / sampleRate // F3
                            phase2 += 2.0 * PI * 261.63 / sampleRate // C4
                            val chord = (sin(phase1) * 0.55 + sin(phase2) * 0.35 + sin(phase1 * 1.5) * 0.1) * 0.14 * breathe
                            val hush = Random.nextDouble(-0.015, 0.015)
                            (chord + hush).coerceIn(-0.4, 0.4)
                        }
                        SoundscapeMode.SILENT -> 0.0
                    }
                    buf[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                }
                val written = runCatching { audioTrack.write(buf, 0, buf.size) }.getOrDefault(-1)
                if (written < 0) break
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        track?.let { t ->
            runCatching {
                t.pause()
                t.flush()
                t.stop()
                t.release()
            }
        }
        track = null
    }
}
