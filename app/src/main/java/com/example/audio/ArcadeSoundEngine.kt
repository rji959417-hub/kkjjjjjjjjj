package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class ArcadeSoundEngine {
    @Volatile
    var enabled: Boolean = true

    private val sampleRate = 22050

    private val jumpPcm: ShortArray by lazy { synthSweep(320.0, 680.0, 0.11) }
    private val doubleJumpPcm: ShortArray by lazy { synthSweep(480.0, 960.0, 0.12) }
    private val slidePcm: ShortArray by lazy { synthSweep(260.0, 120.0, 0.12) }
    private val orbPcm: ShortArray by lazy { synthChime(880.0, 1320.0, 0.09) }
    private val turboPcm: ShortArray by lazy { synthSweep(300.0, 1100.0, 0.22) }
    private val hitPcm: ShortArray by lazy { synthSweep(210.0, 65.0, 0.18) }
    private val victoryPcm: ShortArray by lazy { synthVictory() }

    fun playJump(isDouble: Boolean) {
        if (!enabled) return
        playBuffer(if (isDouble) doubleJumpPcm else jumpPcm)
    }

    fun playSlide() {
        if (!enabled) return
        playBuffer(slidePcm)
    }

    fun playOrb() {
        if (!enabled) return
        playBuffer(orbPcm)
    }

    fun playTurbo() {
        if (!enabled) return
        playBuffer(turboPcm)
    }

    fun playHit() {
        if (!enabled) return
        playBuffer(hitPcm)
    }

    fun playVictory() {
        if (!enabled) return
        playBuffer(victoryPcm)
    }

    private fun playBuffer(pcm: ShortArray) {
        Thread {
            try {
                val byteSize = pcm.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(byteSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                val durationMs = (pcm.size * 1000L) / sampleRate + 60L
                Thread.sleep(durationMs)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Gracefully ignore audio errors on headless/muted environments
            }
        }.start()
    }

    private fun synthSweep(startHz: Double, endHz: Double, durationSec: Double): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 4.2) * (1.0 - t * 0.3)
            out[i] = (sin(phase) * env * 9000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthChime(hz1: Double, hz2: Double, durationSec: Double): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val hz = if (t < 0.45) hz1 else hz2
            val env = exp(-t * 5.0)
            val sample = sin(2.0 * PI * hz * (i.toDouble() / sampleRate))
            out[i] = (sample * env * 8500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthVictory(): ShortArray {
        val notes = listOf(523.25, 659.25, 783.99, 1046.50)
        val segLen = (sampleRate * 0.085).toInt()
        val out = ShortArray(segLen * notes.size)
        notes.forEachIndexed { idx, freq ->
            for (i in 0 until segLen) {
                val t = i.toDouble() / segLen
                val env = exp(-t * 3.2)
                val s = sin(2.0 * PI * freq * (i.toDouble() / sampleRate))
                out[idx * segLen + i] = (s * env * 9500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return out
    }
}
