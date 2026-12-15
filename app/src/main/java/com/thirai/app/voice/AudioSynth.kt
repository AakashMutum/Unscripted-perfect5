package com.thirai.app.voice

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Writes small WAV files from pure maths, so there is always a sound even with no voice and no network. */
object AudioSynth {
    private const val RATE = 22050

    fun twoNote(file: File, low: Double, high: Double): File = write(file, notes(listOf(low to 0.34, high to 0.75)))

    /** Last-resort substitute for speech: three rising or falling groups that still follow the picture order. */
    fun speechSubstitute(file: File, before: Boolean): File {
        val n = listOf(659.25 to 0.5, 659.25 to 0.5, 0.0 to 0.2, 783.99 to 0.35, 0.0 to 0.2, 523.25 to 0.9)
        return write(file, notes(if (before) n else n.reversed()))
    }

    private fun notes(list: List<Pair<Double, Double>>): ShortArray {
        val out = ArrayList<Short>()
        for ((f, d) in list) {
            val n = (RATE * d).toInt()
            for (i in 0 until n) {
                val t = i.toDouble() / RATE
                val env = exp(-3.2 * t / d) * minOf(1.0, i / 120.0) * minOf(1.0, (n - i) / 400.0)
                val v = if (f == 0.0) 0.0 else sin(2 * PI * f * t) + 0.45 * sin(4 * PI * f * t) + 0.18 * sin(6.02 * PI * f * t)
                out += (v * env * 15000).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        return out.toShortArray()
    }

    private fun write(file: File, pcm: ShortArray): File {
        val b = ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + pcm.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.size * 2)
        pcm.forEach { b.putShort(it) }
        file.parentFile?.mkdirs()
        file.writeBytes(b.array())
        return file
    }
}
