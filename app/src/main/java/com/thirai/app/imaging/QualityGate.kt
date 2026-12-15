package com.thirai.app.imaging

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.min

/** Blur and foil-glare gate, run on the phone before any tablet photo is accepted. */
object QualityGate {
    enum class Verdict { OK, BLURRY, GLARE }
    data class Result(val verdict: Verdict, val sharpness: Double, val glare: Double)

    /** Variance of the Laplacian on a 320 px grey image. Tune here if a phone's camera reads soft. */
    const val MIN_SHARPNESS = 28.0
    /** Share of reticle pixels that are fully blown out. White tablets stay under this; foil flash does not. */
    const val MAX_GLARE = 0.06
    const val MAX_ATTEMPTS = 3
    const val RETICLE = 0.62f
    private const val N = 320

    /** The square around the on-screen reticle. Every later step sees only this crop. */
    fun reticleCrop(photo: Bitmap): Bitmap {
        val side = (min(photo.width, photo.height) * RETICLE * 1.2f).toInt().coerceIn(1, min(photo.width, photo.height))
        val r = Rect((photo.width - side) / 2, (photo.height - side) / 2, 0, 0)
        return Bitmap.createBitmap(photo, r.left, r.top, side, side)
    }

    fun check(crop: Bitmap): Result {
        val s = Bitmap.createScaledBitmap(crop, N, N, true)
        val px = IntArray(N * N)
        s.getPixels(px, 0, N, 0, 0, N, N)
        val g = DoubleArray(px.size) { 0.299 * Color.red(px[it]) + 0.587 * Color.green(px[it]) + 0.114 * Color.blue(px[it]) }
        var sum = 0.0; var sq = 0.0; var n = 0; var blown = 0; var inside = 0
        for (y in 1 until N - 1) for (x in 1 until N - 1) {
            val i = y * N + x
            val lap = 4 * g[i] - g[i - 1] - g[i + 1] - g[i - N] - g[i + N]
            sum += lap; sq += lap * lap; n++
            val dx = (x - N / 2.0) / (N * 0.42); val dy = (y - N / 2.0) / (N * 0.42)
            if (dx * dx + dy * dy <= 1) {
                inside++
                val c = px[i]
                if (Color.red(c) >= 252 && Color.green(c) >= 252 && Color.blue(c) >= 252) blown++
            }
        }
        val mean = sum / n
        val sharp = sq / n - mean * mean
        val glare = blown.toDouble() / inside
        val verdict = when {
            glare > MAX_GLARE -> Verdict.GLARE
            sharp < MIN_SHARPNESS -> Verdict.BLURRY
            else -> Verdict.OK
        }
        return Result(verdict, sharp, glare)
    }
}
