package com.yourai.app.media

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream

object ImageOps {
    data class Adj(
        val brightness: Float = 0f, val contrast: Float = 0f, val saturation: Float = 0f, val warmth: Float = 0f,
        val rotate: Int = 0, val flipH: Boolean = false, val preset: String = "none",
    )

    val PRESETS = linkedMapOf("none" to "Orijinal", "mono" to "Siyah-beyaz", "sepia" to "Sepya", "vivid" to "Canlı", "cool" to "Soğuk", "warm" to "Sıcak", "fade" to "Soluk")

    fun matrix(a: Adj): ColorMatrix {
        var sat = a.saturation; var con = a.contrast; var br = a.brightness; var wm = a.warmth
        when (a.preset) { "mono" -> sat = -100f; "vivid" -> { sat += 30f; con += 10f }; "cool" -> wm -= 25f; "warm" -> wm += 25f; "fade" -> { con -= 15f; br += 8f } }
        val cm = ColorMatrix()
        cm.setSaturation((1f + sat.coerceIn(-100f, 100f) / 100f).coerceAtLeast(0f))
        val c = 1f + con.coerceIn(-100f, 100f) / 100f
        val t = (1f - c) * 128f + br * 2.55f
        cm.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f)))
        if (wm != 0f) cm.postConcat(ColorMatrix(floatArrayOf(1f + wm / 250f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f - wm / 250f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
        if (a.preset == "sepia") cm.postConcat(ColorMatrix(floatArrayOf(.393f, .769f, .189f, 0f, 0f, .349f, .686f, .168f, 0f, 0f, .272f, .534f, .131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
        return cm
    }

    fun decode(ctx: Context, uri: Uri, maxSide: Int = 2048): Bitmap? {
        val cr = ctx.contentResolver
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var sample = 1
        while (o.outWidth / sample > maxSide * 2 || o.outHeight / sample > maxSide * 2) sample *= 2
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val orient = runCatching { cr.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrNull() ?: 1
        val m = Matrix()
        when (orient) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
        }
        val rotated = if (m.isIdentity) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        return scaleDown(rotated, maxSide)
    }

    fun scaleDown(b: Bitmap, maxSide: Int): Bitmap {
        val s = maxSide.toFloat() / maxOf(b.width, b.height)
        return if (s >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }

    fun toJpeg(b: Bitmap, q: Int = 88): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()

    fun render(src: Bitmap, a: Adj): Bitmap {
        val m = Matrix().apply { postRotate(a.rotate.toFloat()); if (a.flipH) postScale(-1f, 1f) }
        val t = if (m.isIdentity) src else Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        val out = Bitmap.createBitmap(t.width, t.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(t, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix(a)) })
        return out
    }

    fun saveToGallery(ctx: Context, bmp: Bitmap, prefix: String): Uri? = runCatching {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${prefix}_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/YourAI")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return null
        ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        uri
    }.getOrNull()
}
