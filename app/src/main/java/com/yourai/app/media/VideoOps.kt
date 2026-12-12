package com.yourai.app.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.*
import java.io.File

@OptIn(UnstableApi::class)
object VideoOps {
    data class Settings(
        val startMs: Long = 0, val endMs: Long = 0, val mute: Boolean = false, val rotate: Int = 0,
        val brightness: Float = 0f, val contrast: Float = 0f, val saturation: Float = 0f,
    )

    fun duration(ctx: Context, uri: Uri): Long = runCatching {
        val r = MediaMetadataRetriever()
        try { r.setDataSource(ctx, uri); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L } finally { r.release() }
    }.getOrDefault(0L)

    /** Ana thread'den çağrılmalı. Sonuç onDone ile döner. */
    fun export(ctx: Context, uri: Uri, s: Settings, onDone: (Result<File>) -> Unit): Transformer {
        val out = File(File(ctx.cacheDir, "export").apply { mkdirs() }, "yourai_${System.currentTimeMillis()}.mp4")
        val item = MediaItem.Builder().setUri(uri).apply {
            if (s.endMs > s.startMs) setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(s.startMs).setEndPositionMs(s.endMs).build()
            )
        }.build()
        val fx = mutableListOf<Effect>()
        if (s.brightness != 0f) fx += Brightness((s.brightness / 100f).coerceIn(-1f, 1f))
        if (s.contrast != 0f) fx += Contrast((s.contrast / 100f).coerceIn(-1f, 1f))
        if (s.saturation != 0f) fx += HslAdjustment.Builder().adjustSaturation(s.saturation.coerceIn(-100f, 100f)).build()
        if (s.rotate != 0) fx += ScaleAndRotateTransformation.Builder().setRotationDegrees(s.rotate.toFloat()).build()
        val edited = EditedMediaItem.Builder(item).setRemoveAudio(s.mute).setEffects(Effects(emptyList(), fx)).build()
        val t = Transformer.Builder(ctx).setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) { onDone(Result.success(out)) }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { onDone(Result.failure(exportException)) }
            }).build()
        t.start(edited, out.absolutePath)
        return t
    }

    fun saveToGallery(ctx: Context, f: File): Uri? = runCatching {
        val v = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "YourAI_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/YourAI")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v) ?: return null
        ctx.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }
        uri
    }.getOrNull()
}
