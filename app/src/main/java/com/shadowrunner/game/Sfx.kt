package com.shadowrunner.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import android.os.Build
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

object Sfx {
    @Volatile private var soundPool: SoundPool? = null
    @Volatile private var shotId: Int = 0
    @Volatile private var popId: Int = 0
    @Volatile private var loaded = false
    private val lock = Any()

    fun init(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val sp = SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(attrs)
                .build()
            soundPool = sp
            try {
                shotId = sp.load(context, synthToWav(context, "shot.wav", makeShot()), 1)
                popId = sp.load(context, synthToWav(context, "pop.wav", makePop()), 1)
                loaded = true
            } catch (_: Throwable) {
                // Fallback: we'll use AudioTrack on demand
                loaded = true
            }
        }
    }

    fun playShot(context: Context) {
        init(context)
        val sp = soundPool
        if (sp != null && shotId != 0) {
            sp.play(shotId, 1f, 1f, 1, 0, 1f)
        } else {
            playTone(makeShot())
        }
    }

    fun playPop(context: Context) {
        init(context)
        val sp = soundPool
        if (sp != null && popId != 0) {
            sp.play(popId, 0.9f, 0.9f, 1, 0, 1.0f)
        } else {
            playTone(makePop())
        }
    }

    fun release() {
        synchronized(lock) {
            soundPool?.release()
            soundPool = null
            shotId = 0
            popId = 0
            loaded = false
        }
    }

    private fun makeShot(): ShortArray {
        val sr = 22050
        val dur = 0.18f
        val n = (sr * dur).toInt()
        val out = ShortArray(n)
        val rnd = Random(7)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = exp(-t * 28.0).toFloat()
            val noise = (rnd.nextFloat() * 2f - 1f) * 0.65f
            val freq = 120.0 - t * 250.0
            phase += 2.0 * PI * freq / sr
            val thump = sin(phase).toFloat() * 0.8f
            val crack = if (t < 0.015f) (1f - t / 0.015f) * 0.8f else 0f
            val v = (noise * env + thump * env + crack) * 0.9f
            out[i] = (max(-1f, min(1f, v)) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun makePop(): ShortArray {
        val sr = 22050
        val dur = 0.16f
        val n = (sr * dur).toInt()
        val out = ShortArray(n)
        val rnd = Random(99)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = exp(-t * 22.0).toFloat()
            val noise = (rnd.nextFloat() * 2f - 1f) * 0.5f
            val freq = 520.0 - t * 900.0
            phase += 2.0 * PI * freq / sr
            val tone = sin(phase).toFloat() * 0.6f
            val v = (noise * 0.6f + tone) * env
            out[i] = (max(-1f, min(1f, v)) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun playTone(samples: ShortArray) {
        try {
            val sr = 22050
            val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val buf = max(minBuf, samples.size * 2)
            val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buf)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                AudioTrack(
                    AudioManager.STREAM_MUSIC, sr, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, buf, AudioTrack.MODE_STATIC
                )
            }
            track.write(samples, 0, samples.size)
            track.notificationMarkerPosition = samples.size
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack?) { try { t?.release() } catch (_: Throwable) {} }
                override fun onPeriodicNotification(t: AudioTrack?) {}
            })
            track.play()
        } catch (_: Throwable) { }
    }

    // Write a tiny WAV file to cache so SoundPool can load it
    private fun synthToWav(context: Context, name: String, samples: ShortArray): String {
        val file = java.io.File(context.cacheDir, name)
        if (file.exists() && file.length() > 44) return file.absolutePath
        val sr = 22050
        val dataSize = samples.size * 2
        val total = 36 + dataSize
        java.io.FileOutputStream(file).use { fos ->
            fun w32(v: Int) {
                fos.write(v and 0xff)
                fos.write((v shr 8) and 0xff)
                fos.write((v shr 16) and 0xff)
                fos.write((v shr 24) and 0xff)
            }
            fun w16(v: Int) {
                fos.write(v and 0xff)
                fos.write((v shr 8) and 0xff)
            }
            fos.write(byteArrayOf('R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte()))
            w32(total)
            fos.write(byteArrayOf('W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte()))
            fos.write(byteArrayOf('f'.code.toByte(), 'm'.code.toByte(), 't'.code.toByte(), ' '.code.toByte()))
            w32(16) // pcm chunk size
            w16(1)  // pcm
            w16(1)  // mono
            w32(sr)
            w32(sr * 2) // byte rate
            w16(2) // block align
            w16(16) // bits
            fos.write(byteArrayOf('d'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte()))
            w32(dataSize)
            val buf = ByteArray(dataSize)
            var j = 0
            for (s in samples) {
                val v = s.toInt()
                buf[j++] = (v and 0xff).toByte()
                buf[j++] = ((v shr 8) and 0xff).toByte()
            }
            fos.write(buf)
        }
        return file.absolutePath
    }
}
