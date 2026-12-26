package com.yazan.core.tools

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

/**
 * Downscales and compresses screenshots to lightweight WebP (~120-250 KB)
 * for 3-5x faster Vision API round-trips on constrained mobile networks.
 */
object WebpScreenCapture {
    fun compressForVision(
        source: Bitmap,
        maxDimension: Int = 1080,
        quality: Int = 72,
    ): ByteArray {
        val scaled = scaleDownIfNeeded(source, maxDimension)
        val out = ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        scaled.compress(Bitmap.CompressFormat.WEBP, quality.coerceIn(40, 90), out)
        if (scaled !== source) {
            scaled.recycle()
        }
        return out.toByteArray()
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val largest = maxOf(w, h)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
