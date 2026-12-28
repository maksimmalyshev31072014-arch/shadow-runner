package com.shadowrunner.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Tiny procedural sound synthesizer: no external audio assets required. */
class Sfx(context: Context) {
    enum class Type { JUMP, SPIN, SHOT, RING, EXPLODE, BOOST, DEATH, LOOP }

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "shadow-sfx") }
    private val sampleRate = 22050
    private val track: AudioTrack? = try {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(sampleRate * 2)
            .setMode(AudioTrack.MODE_STREAM)
            .build()
            .also { it.play() }
    } catch (_: Throwable) {
        null
    }

    private val presets = mapOf(
        Type.JUMP to render(0.13f) { t, d -> tone(t, d, 240f, 620f, 0.55f, false) },
        Type.SPIN to render(0.22f) { t, d -> tone(t, d, 180f, 880f, 0.5f, true) },
        Type.SHOT to render(0.09f) { t, d -> tone(t, d, 720f, 140f, 0.65f, true) },
        Type.RING to render(0.14f) { t, d -> tone(t, d, 980f, 1480f, 0.45f, false) },
        Type.EXPLODE to render(0.26f) { t, d -> noise(t, d, 0.7f) },
        Type.BOOST to render(0.45f) { t, d -> tone(t, d, 140f, 720f, 0.6f, true) + noise(t, d, 0.25f) },
        Type.DEATH to render(0.5f) { t, d -> tone(t, d, 440f, 60f, 0.7f, true) + noise(t, d, 0.3f) },
        Type.LOOP to render(0.3f) { t, d -> tone(t, d, 420f, 1120f, 0.45f, false) }
    )

    fun play(type: Type) {
        val data = presets[type] ?: return
        val t = track ?: return
        executor.execute {
            try {
                if (t.playState != AudioTrack.PLAYSTATE_PLAYING) t.play()
                t.write(data, 0, data.size)
            } catch (_: Throwable) {
                // Audio output may be unavailable on an emulator.
            }
        }
    }

    fun release() {
        executor.shutdownNow()
        try {
            track?.stop()
            track?.release()
        } catch (_: Throwable) {
        }
    }

    private fun render(durationSec: Float, gen: (Float, Float) -> Float): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i / sampleRate.toFloat()
            val v = gen(t, durationSec).coerceIn(-1f, 1f)
            out[i] = (v * 26000f).toInt().toShort()
        }
        return out
    }

    private fun tone(t: Float, dur: Float, f0: Float, f1: Float, amp: Float, harsh: Boolean): Float {
        val k = t / dur
        val freq = f0 + (f1 - f0) * k
        val phase = 2f * PI.toFloat() * (f0 * t + 0.5f * (f1 - f0) * t * t / dur)
        val base = if (harsh) {
            sin(phase) * 0.6f + sin(phase * 2.03f) * 0.25f + sin(phase * 3.01f) * 0.15f
        } else sin(phase)
        return base * amp * (1f - k) * (1f - k)
    }

    private fun noise(t: Float, dur: Float, amp: Float): Float {
        val k = t / dur
        return (Random.nextFloat() * 2f - 1f) * amp * (1f - k) * (1f - k)
    }
}
