package com.apkbuilder.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import java.io.ByteArrayOutputStream

/**
 * V1.4: generates launcher-icon PNGs from the user's own logo bitmap, in
 * exactly the sizes the template APK ships, keyed for [IconPatch]
 * ("mdpi/ic_launcher.png" etc.).
 *
 *  - ic_launcher.png: centre-cropped square, scaled per density
 *    (mdpi 48, hdpi 72, xhdpi 96, xxhdpi 144, xxxhdpi 192).
 *  - ic_launcher_round.png: the same image masked to a circle.
 *  - ic_launcher_foreground.png: adaptive-icon foreground — canvas is the
 *    108dp grid (density size x 2.25, so 432px at xxxhdpi), transparent,
 *    with the image centred inside the ~66% safe zone.
 */
object IconFactory {

    private val DENSITY_SIZES = listOf(
        "mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192
    )

    fun generateIcons(source: Bitmap): Map<String, ByteArray> {
        val square = centreCropSquare(source)
        val out = HashMap<String, ByteArray>()
        for ((density, size) in DENSITY_SIZES) {
            val scaled = Bitmap.createScaledBitmap(square, size, size, true)
            out[IconPatch.key(density, "ic_launcher.png")] = png(scaled)
            out[IconPatch.key(density, "ic_launcher_round.png")] = png(circleMask(scaled, size))
            val canvasSize = (size * 2.25).toInt() // 108dp grid: 108..432
            out[IconPatch.key(density, "ic_launcher_foreground.png")] =
                png(foreground(square, canvasSize))
        }
        return out
    }

    private fun centreCropSquare(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height)
        if (source.width == side && source.height == side) return source
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        return Bitmap.createBitmap(source, x, y, side, side)
    }

    private fun circleMask(square: Bitmap, size: Int): Bitmap {
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(square, 0f, 0f, paint)
        return result
    }

    private fun foreground(square: Bitmap, canvasSize: Int): Bitmap {
        val result = Bitmap.createBitmap(canvasSize, canvasSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val inner = (canvasSize * 0.66).toInt()
        val scaled = Bitmap.createScaledBitmap(square, inner, inner, true)
        val at = (canvasSize - inner) / 2f
        canvas.drawBitmap(scaled, at, at, null)
        return result
    }

    private fun png(bitmap: Bitmap): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        return stream.toByteArray()
    }
}
