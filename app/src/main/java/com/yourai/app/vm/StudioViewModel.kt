package com.yourai.app.vm

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Transformer
import com.yourai.app.YourAIApp
import com.yourai.app.ai.AiException
import com.yourai.app.media.FileUtil
import com.yourai.app.media.ImageOps
import com.yourai.app.media.VideoOps
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.File

@OptIn(UnstableApi::class)
class StudioViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as YourAIApp).container
    private val ctx get() = getApplication<Application>()

    var photo by mutableStateOf<Bitmap?>(null); private set
    var adj by mutableStateOf(ImageOps.Adj())
    private val history = mutableStateListOf<Bitmap>()
    val canUndo get() = history.isNotEmpty()

    var video by mutableStateOf<Uri?>(null); private set
    var durationMs by mutableLongStateOf(0L); private set
    var vs by mutableStateOf(VideoOps.Settings())
    private var exported: File? = null
    private var transformer: Transformer? = null

    var busy by mutableStateOf(false); private set
    var msg by mutableStateOf<String?>(null)

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true; msg = null
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: AiException) { msg = e.message }
            catch (e: Exception) { msg = "İşlem başarısız: ${e.javaClass.simpleName}" }
            finally { busy = false }
        }
    }

    private fun key() = c.secure.getApiKey() ?: throw AiException("API anahtarı bulunamadı. Ayarlar > Yapay zekâ bağlantısı.")
    private suspend fun model() = c.settings.flow.first().model
    private fun json(raw: String): JSONObject {
        val s = raw.indexOf('{'); val e = raw.lastIndexOf('}')
        if (s < 0 || e <= s) throw AiException("Yapay zekâ yanıtı anlaşılamadı, tekrar dene.")
        return JSONObject(raw.substring(s, e + 1))
    }
    private fun JSONObject.f(k: String, lo: Float, hi: Float) = optDouble(k, 0.0).toFloat().coerceIn(lo, hi)

    // ---------- Fotoğraf ----------
    fun loadPhoto(uri: Uri) = work {
        val b = withContext(Dispatchers.IO) { ImageOps.decode(ctx, uri) } ?: throw AiException("Görsel açılamadı.")
        photo = b; history.clear(); adj = ImageOps.Adj()
    }

    fun aiEnhance() {
        val b = photo ?: return
        work {
            val k = key()
            val jpeg = withContext(Dispatchers.IO) { ImageOps.toJpeg(ImageOps.scaleDown(b, 1024), 85) }
            val prompt = "Bu fotoğrafı profesyonel bir editör gibi analiz et ve en iyi görünümü veren düzeltmeleri öner. SADECE şu JSON'u döndür: " +
                "{\"brightness\":-60..60,\"contrast\":-60..60,\"saturation\":-60..60,\"warmth\":-40..40,\"preset\":\"none|mono|sepia|vivid|cool|warm|fade\",\"summary\":\"Türkçe tek cümle\"}"
            val j = json(c.provider.generateWithMedia(k, model(), prompt, listOf("image/jpeg" to jpeg)))
            adj = ImageOps.Adj(
                brightness = j.f("brightness", -60f, 60f), contrast = j.f("contrast", -60f, 60f),
                saturation = j.f("saturation", -60f, 60f), warmth = j.f("warmth", -40f, 40f),
                preset = j.optString("preset", "none").takeIf { it in ImageOps.PRESETS } ?: "none",
            )
            msg = "Yapay zekâ önerisi uygulandı: ${j.optString("summary")}"
        }
    }

    fun aiEdit(prompt: String) {
        val b = photo ?: return
        if (prompt.isBlank()) return
        work {
            val k = key()
            val jpeg = withContext(Dispatchers.IO) { ImageOps.toJpeg(ImageOps.scaleDown(ImageOps.render(b, adj), 1536), 90) }
            val (_, bytes) = c.provider.editImage(k, prompt, "image/jpeg", jpeg)
            val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } ?: throw AiException("Dönen görsel okunamadı.")
            history.add(b); if (history.size > 5) history.removeAt(0)
            photo = bmp; adj = ImageOps.Adj(); msg = "Yapay zekâ düzenlemesi uygulandı. Beğenmezsen Geri al."
        }
    }

    fun undo() { if (history.isNotEmpty()) { photo = history.removeAt(history.lastIndex); adj = ImageOps.Adj() } }

    fun savePhoto() {
        val b = photo ?: return
        work {
            val u = withContext(Dispatchers.IO) { ImageOps.saveToGallery(ctx, ImageOps.render(b, adj), "YourAI_foto") }
            msg = if (u != null) "Galeriye kaydedildi (Pictures/YourAI)." else "Kaydedilemedi."
        }
    }

    fun sharePhoto() {
        val b = photo ?: return
        work {
            val f = withContext(Dispatchers.IO) {
                File(File(ctx.cacheDir, "export").apply { mkdirs() }, "yourai_${System.currentTimeMillis()}.jpg").also { f ->
                    f.outputStream().use { ImageOps.render(b, adj).compress(Bitmap.CompressFormat.JPEG, 95, it) }
                }
            }
            FileUtil.share(ctx, f, "image/jpeg")
        }
    }

    // ---------- Video ----------
    fun loadVideo(uri: Uri) = work {
        val d = withContext(Dispatchers.IO) { VideoOps.duration(ctx, uri) }
        if (d <= 0) throw AiException("Video okunamadı.")
        video = uri; durationMs = d; vs = VideoOps.Settings(endMs = d); exported = null
    }

    fun exportVideo() {
        val u = video ?: return
        if (busy) return
        busy = true; msg = null
        try {
            transformer = VideoOps.export(ctx, u, vs) { res ->
                viewModelScope.launch {
                    res.onSuccess { f ->
                        exported = f
                        val saved = withContext(Dispatchers.IO) { VideoOps.saveToGallery(ctx, f) }
                        msg = if (saved != null) "Video galeriye kaydedildi (Movies/YourAI)." else "Video işlendi ama galeriye kaydedilemedi. Paylaş'ı dene."
                    }.onFailure { msg = "Video işlenemedi: ${it.message?.take(120)}" }
                    busy = false
                }
            }
        } catch (e: Exception) { busy = false; msg = "Video işlenemedi." }
    }

    fun cancelExport() { transformer?.cancel(); busy = false; msg = "İptal edildi." }
    fun shareVideo() { exported?.let { FileUtil.share(ctx, it, "video/mp4") } ?: run { msg = "Önce videoyu dışa aktar." } }

    fun aiAnalyzeVideo() {
        val u = video ?: return
        work {
            val k = key(); val cr = ctx.contentResolver
            val size = withContext(Dispatchers.IO) { cr.openAssetFileDescriptor(u, "r")?.use { it.length } ?: -1L }
            if (size <= 0 || size > 18L * 1024 * 1024) throw AiException("Yapay zekâ analizi için video en fazla 18 MB olmalı. Daha kısa bir video seç.")
            val bytes = withContext(Dispatchers.IO) { cr.openInputStream(u)?.use { it.readBytes() } } ?: throw AiException("Video okunamadı.")
            val dur = durationMs / 1000.0
            val prompt = "Bu videoyu ($dur sn) izle ve en iyi kısa kurguyu öner: sıkıcı baş/son kısımları kes, gerekirse sesi kapat, renkleri iyileştir. SADECE şu JSON'u döndür: " +
                "{\"start_s\":0,\"end_s\":$dur,\"mute\":false,\"brightness\":-50..50,\"contrast\":-50..50,\"saturation\":-50..50,\"summary\":\"Türkçe 1-2 cümle: videoda ne var ve ne önerdin\"}"
            val j = json(c.provider.generateWithMedia(k, model(), prompt, listOf((cr.getType(u) ?: "video/mp4") to bytes)))
            val s = (j.optDouble("start_s", 0.0) * 1000).toLong().coerceIn(0, durationMs)
            val e = (j.optDouble("end_s", dur) * 1000).toLong().coerceIn(0, durationMs)
            vs = vs.copy(
                startMs = if (e - s >= 500) s else 0, endMs = if (e - s >= 500) e else durationMs, mute = j.optBoolean("mute", false),
                brightness = j.f("brightness", -50f, 50f), contrast = j.f("contrast", -50f, 50f), saturation = j.f("saturation", -50f, 50f),
            )
            msg = "Öneri uygulandı: ${j.optString("summary")}"
        }
    }

    override fun onCleared() { transformer?.cancel(); super.onCleared() }
}
