package com.yourai.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import com.yourai.app.media.FileUtil
import com.yourai.app.media.ImageOps
import com.yourai.app.ui.components.*
import com.yourai.app.ui.theme.YC
import com.yourai.app.vm.ChatViewModel
import com.yourai.app.vm.StudioViewModel
import java.io.File
import androidx.compose.ui.graphics.ColorMatrix as CMatrix

@Composable
fun StudioScreen(onBack: () -> Unit, go: (String) -> Unit) {
    ScreenScaffold("Stüdyo", onBack) {
        NavRow("Fotoğraf düzenle", "Filtreler, ayarlar, yapay zekâ ile düzenleme", Icons.Rounded.Image) { go("photo") }
        NavRow("Video düzenle", "Kırp, sesi kapat, renk ayarla, yapay zekâ önerisi", Icons.Rounded.Movie) { go("video") }
    }
}

@Composable
private fun LSlider(label: String, v: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge); Muted(v.toInt().toString()) }
        Slider(v, onChange, valueRange = range)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PhotoEditorScreen(vm: StudioViewModel, onBack: () -> Unit) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::loadPhoto) }
    var prompt by remember { mutableStateOf("") }
    val b = vm.photo
    ScreenScaffold("Fotoğraf düzenle", onBack, actions = {
        if (vm.canUndo) IconButton({ vm.undo() }) { Icon(Icons.Rounded.Undo, "Geri al") }
    }) {
        PrimaryButton(if (b == null) "Fotoğraf seç" else "Başka fotoğraf seç", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, loading = vm.busy && b == null)
        vm.msg?.let { Text(it, color = YC.Warn, style = MaterialTheme.typography.bodyMedium) }
        if (b != null) {
            val img = remember(b) { b.asImageBitmap() }
            val cm = remember(vm.adj) { ImageOps.matrix(vm.adj).array }
            GlassCard(padding = 8.dp) {
                Image(
                    img, "Düzenlenen fotoğraf", Modifier.fillMaxWidth().heightIn(max = 380.dp)
                        .graphicsLayer { rotationZ = vm.adj.rotate.toFloat(); scaleX = if (vm.adj.flipH) -1f else 1f },
                    contentScale = ContentScale.Fit, colorFilter = ColorFilter.colorMatrix(CMatrix(cm))
                )
            }
            SectionTitle("Yapay zekâ")
            GlassCard {
                Button({ vm.aiEnhance() }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("Otomatik iyileştir")
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(prompt, { prompt = it }, label = { Text("Ne değişsin? (örn. arka planı gün batımı yap)") }, shape = RoundedCornerShape(16.dp), colors = yourTextFieldColors(), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Yapay zekâ ile düzenle", { vm.aiEdit(prompt) }, enabled = prompt.isNotBlank(), loading = vm.busy)
            }
            SectionTitle("Filtreler")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ImageOps.PRESETS.forEach { (k, label) ->
                    FilterChip(vm.adj.preset == k, { vm.adj = vm.adj.copy(preset = k) }, { Text(label) }, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            GlassCard {
                LSlider("Parlaklık", vm.adj.brightness, -100f..100f) { vm.adj = vm.adj.copy(brightness = it) }
                LSlider("Kontrast", vm.adj.contrast, -100f..100f) { vm.adj = vm.adj.copy(contrast = it) }
                LSlider("Doygunluk", vm.adj.saturation, -100f..100f) { vm.adj = vm.adj.copy(saturation = it) }
                LSlider("Sıcaklık", vm.adj.warmth, -100f..100f) { vm.adj = vm.adj.copy(warmth = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ vm.adj = vm.adj.copy(rotate = (vm.adj.rotate + 90) % 360) }, Modifier.weight(1f)) { Icon(Icons.Rounded.RotateRight, null); Text(" Döndür") }
                    OutlinedButton({ vm.adj = vm.adj.copy(flipH = !vm.adj.flipH) }, Modifier.weight(1f)) { Icon(Icons.Rounded.Flip, null); Text(" Çevir") }
                    OutlinedButton({ vm.adj = ImageOps.Adj() }, Modifier.weight(1f)) { Text("Sıfırla") }
                }
            }
            PrimaryButton("Galeriye kaydet", { vm.savePhoto() }, enabled = !vm.busy)
            GhostButton("Paylaş", { vm.sharePhoto() })
        }
    }
}

private fun fmt(ms: Long) = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)

@OptIn(UnstableApi::class)
@Composable
fun VideoEditorScreen(vm: StudioViewModel, onBack: () -> Unit) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::loadVideo) }
    val uri = vm.video
    val ref = remember { mutableListOf<VideoView>() }
    ScreenScaffold("Video düzenle", onBack) {
        PrimaryButton(if (uri == null) "Video seç" else "Başka video seç", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }, enabled = !vm.busy)
        vm.msg?.let { Text(it, color = YC.Warn, style = MaterialTheme.typography.bodyMedium) }
        if (uri != null) {
            key(uri) {
                GlassCard(padding = 8.dp) {
                    AndroidView(factory = { c -> VideoView(c).apply { setVideoURI(uri); setOnPreparedListener { it.isLooping = true; seekTo(1) }; ref.clear(); ref.add(this) } }, modifier = Modifier.fillMaxWidth().height(240.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedButton({ ref.firstOrNull()?.start() }, Modifier.weight(1f)) { Icon(Icons.Rounded.PlayArrow, null); Text(" Oynat") }
                        OutlinedButton({ ref.firstOrNull()?.pause() }, Modifier.weight(1f)) { Icon(Icons.Rounded.Pause, null); Text(" Duraklat") }
                    }
                }
            }
            val s = vm.vs; val d = vm.durationMs.toFloat()
            SectionTitle("Yapay zekâ")
            GlassCard {
                Button({ vm.aiAnalyzeVideo() }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("Videoyu analiz et ve kurgu öner")
                }
            }
            SectionTitle("Kırp")
            GlassCard {
                Row { Text("Başlangıç", Modifier.weight(1f)); Muted(fmt(s.startMs)) }
                Slider(s.startMs.toFloat(), { v -> vm.vs = s.copy(startMs = v.toLong().coerceAtMost(s.endMs - 500).coerceAtLeast(0)) }, valueRange = 0f..d)
                Row { Text("Bitiş", Modifier.weight(1f)); Muted(fmt(s.endMs)) }
                Slider(s.endMs.toFloat(), { v -> vm.vs = s.copy(endMs = v.toLong().coerceAtLeast(s.startMs + 500).coerceAtMost(vm.durationMs)) }, valueRange = 0f..d)
            }
            GlassCard {
                SwitchRow("Sesi kapat", null, s.mute, { vm.vs = s.copy(mute = it) })
                LSlider("Parlaklık", s.brightness, -100f..100f) { vm.vs = s.copy(brightness = it) }
                LSlider("Kontrast", s.contrast, -100f..100f) { vm.vs = s.copy(contrast = it) }
                LSlider("Doygunluk", s.saturation, -100f..100f) { vm.vs = s.copy(saturation = it) }
                OutlinedButton({ vm.vs = s.copy(rotate = (s.rotate + 90) % 360) }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.RotateRight, null); Text(" Döndür (${s.rotate}°)") }
                Muted("Renk ve döndürme ayarları dışa aktarılan videoya uygulanır.")
            }
            if (vm.busy) { PrimaryButton("İşleniyor…", {}, loading = true); GhostButton("İptal", { vm.cancelExport() }) }
            else {
                PrimaryButton("Dışa aktar ve galeriye kaydet", { vm.exportVideo() })
                GhostButton("Paylaş", { vm.shareVideo() })
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPreviewScreen(chat: ChatViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val path = chat.previewPath
    val html = remember(path) { path?.let { runCatching { File(it).readText() }.getOrNull() } }
    ScreenScaffold(path?.substringAfterLast('/') ?: "Önizleme", onBack, scroll = false, actions = {
        if (path != null) IconButton({ FileUtil.share(ctx, File(path)) }) { Icon(Icons.Rounded.Share, "Paylaş") }
    }) {
        if (html == null) Muted("Dosya okunamadı.")
        else AndroidView(
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = WebViewClient()
                    loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}
