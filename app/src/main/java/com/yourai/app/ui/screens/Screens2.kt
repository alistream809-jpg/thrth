package com.yourai.app.ui.screens

import android.Manifest
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import com.yourai.app.BuildConfig
import com.yourai.app.core.K
import com.yourai.app.ui.components.*
import com.yourai.app.ui.theme.YC
import com.yourai.app.vm.*

// ---------- Sohbet geçmişi ----------
@Composable
fun HistoryScreen(chat: ChatViewModel, onBack: () -> Unit, onOpen: () -> Unit) {
    val list by chat.conversations.collectAsState()
    var confirmAll by remember { mutableStateOf(false) }
    ScreenScaffold("Sohbet geçmişi", onBack, actions = {
        if (list.isNotEmpty()) IconButton({ confirmAll = true }) { Icon(Icons.Rounded.Delete, "Tümünü sil") }
    }) {
        if (list.isEmpty()) Muted("Henüz kayıtlı sohbet yok.")
        list.forEach { c ->
            GlassCard {
                Column(Modifier.clickable { chat.loadConversation(c.id); onOpen() }) {
                    Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    Muted(DateUtils.getRelativeTimeSpanString(c.updatedAt).toString())
                    c.summary?.let { Spacer(Modifier.height(6.dp)); Text("Özet: $it", style = MaterialTheme.typography.bodyMedium, color = YC.VioletLight) }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ chat.summarize(c.id) }, enabled = chat.summarizing == null) { Text(if (chat.summarizing == c.id) "Özetleniyor…" else "Özetle") }
                    TextButton({ chat.deleteConversation(c.id) }) { Text("Sil", color = YC.Danger) }
                }
            }
        }
        chat.error?.let { Text(it, color = YC.Danger) }
    }
    if (confirmAll) AlertDialog(
        onDismissRequest = { confirmAll = false }, title = { Text("Tüm sohbetler silinsin mi?") }, text = { Text("Bu işlem geri alınamaz.") },
        confirmButton = { TextButton({ chat.deleteAllConversations(); confirmAll = false }) { Text("Sil", color = YC.Danger) } },
        dismissButton = { TextButton({ confirmAll = false }) { Text("Vazgeç") } },
    )
}

// ---------- İzin yöneticisi ----------
@Composable
fun PermissionsScreen(main: MainViewModel, onBack: () -> Unit) {
    val phone = main.c.phone
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose {} }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val perms = remember(tick) { phone.permissions() }
    ScreenScaffold("İzin yöneticisi", onBack) {
        perms.forEach { p ->
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(if (p.granted) Icons.Rounded.CheckCircle else Icons.Rounded.Lock, null, tint = if (p.granted) YC.Ok else YC.Warn)
                    Column(Modifier.weight(1f)) { Text(p.title, style = MaterialTheme.typography.titleMedium); Muted(p.desc) }
                }
                if (!p.granted) {
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("İzin ver", { if (p.runtimePerm != null) launcher.launch(p.runtimePerm) else phone.openWriteSettingsScreen() })
                }
            }
        }
        GhostButton("Android uygulama izin ayarları", { phone.openSettings("yourai_app_info") })
    }
}

// ---------- Hafıza ----------
@Composable
fun MemoryScreen(main: MainViewModel, onBack: () -> Unit) {
    val s by main.settings.collectAsState()
    val mems by main.memories.collectAsState()
    var text by remember { mutableStateOf("") }
    ScreenScaffold("Yapay zekâ hafızası", onBack) {
        GlassCard {
            SwitchRow("Hafıza açık", "Kapalıyken YourAI hiçbir şey hatırlamaz ve kaydetmez.", s.memoryEnabled, { v -> main.edit { it[K.MEMORY] = v } })
        }
        GlassCard {
            OutlinedTextField(text, { text = it }, label = { Text("Elle anı ekle") }, shape = RoundedCornerShape(16.dp), colors = yourTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Ekle", { main.addMemory(text); text = "" }, enabled = text.isNotBlank() && s.memoryEnabled)
        }
        SectionTitle("Kayıtlı anılar (${mems.size})")
        if (mems.isEmpty()) Muted("Henüz anı yok.")
        mems.forEach { m ->
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.text, Modifier.weight(1f))
                    IconButton({ main.deleteMemory(m.id) }) { Icon(Icons.Rounded.Delete, "Anıyı sil", tint = YC.Danger) }
                }
            }
        }
        if (mems.isNotEmpty()) GhostButton("Tüm hafızayı sil", { main.clearMemories() }, color = YC.Danger)
    }
}

// ---------- Ses ayarları ----------
@Composable
fun VoiceSettingsScreen(main: MainViewModel, chat: ChatViewModel, onBack: () -> Unit) {
    val s by main.settings.collectAsState()
    ScreenScaffold("Ses ayarları", onBack) {
        GlassCard { SwitchRow("Yanıtları sesli oku", "Metin okuma (TTS) ile asistan yanıtları sesli verilir.", s.ttsEnabled, { v -> main.edit { it[K.TTS] = v } }) }
        GlassCard {
            Text("Konuşma hızı: ${"%.1f".format(s.ttsRate)}x", style = MaterialTheme.typography.titleMedium)
            Slider(s.ttsRate, { v -> main.edit { it[K.TTS_RATE] = v } }, valueRange = 0.5f..2f)
        }
        GlassCard {
            Text("Dil (konuşma tanıma ve okuma)", style = MaterialTheme.typography.titleMedium)
            listOf("" to "Sistem dili", "tr-TR" to "Türkçe", "en-US" to "English (US)", "de-DE" to "Deutsch", "az-AZ" to "Azərbaycanca").forEach { (tag, label) ->
                Row(Modifier.fillMaxWidth().clickable { main.edit { it[K.LANG] = tag } }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(s.voiceLang == tag, { main.edit { it[K.LANG] = tag } }); Text(label)
                }
            }
        }
        GhostButton("Sesi dene", { chat.testVoice() })
    }
}

// ---------- Model ayarları ----------
@Composable
fun ModelSettingsScreen(main: MainViewModel, chat: ChatViewModel, onBack: () -> Unit) {
    val s by main.settings.collectAsState()
    ScreenScaffold("Yapay zekâ modeli", onBack, actions = { IconButton({ main.refreshModels() }) { Icon(Icons.Rounded.Refresh, "Modelleri yenile") } }) {
        GlassCard {
            Text("Model", style = MaterialTheme.typography.titleMedium)
            val list = main.models.ifEmpty { listOf(s.model) }
            list.forEach { m ->
                Row(Modifier.fillMaxWidth().clickable { main.edit { it[K.MODEL] = m } }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(s.model == m, { main.edit { it[K.MODEL] = m } }); Text(m, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        GlassCard {
            Text("Yaratıcılık (temperature): ${"%.2f".format(s.temperature)}", style = MaterialTheme.typography.titleMedium)
            Slider(s.temperature, { v -> main.edit { it[K.TEMP] = v } }, valueRange = 0f..2f)
            Spacer(Modifier.height(8.dp))
            Text("Maksimum yanıt uzunluğu: ${s.maxTokens} token", style = MaterialTheme.typography.titleMedium)
            Slider(s.maxTokens.toFloat(), { v -> main.edit { it[K.MAXTOK] = (v / 256).toInt() * 256 } }, valueRange = 256f..8192f)
        }
        GlassCard {
            Text("Son kullanım", style = MaterialTheme.typography.titleMedium)
            chat.usage?.let { Muted("Giriş ${it.prompt} · Çıkış ${it.output} · Toplam ${it.total} token") } ?: Muted("Henüz veri yok (API bildirdiğinde gösterilir).")
        }
    }
}

// ---------- Uygulama ayarları ----------
@Composable
fun SettingsScreen(main: MainViewModel, chat: ChatViewModel, onBack: () -> Unit, go: (String) -> Unit, onReset: () -> Unit, onSignedOut: () -> Unit) {
    val scope = rememberCoroutineScope()
    val s by main.settings.collectAsState()
    var name by remember(s.userName) { mutableStateOf(s.userName) }
    var confirmReset by remember { mutableStateOf(false) }
    ScreenScaffold("Ayarlar", onBack) {
        main.c.auth.email?.let { mail ->
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Key, null, tint = YC.VioletLight); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text("Hesap", style = MaterialTheme.typography.titleMedium); Muted(mail) }
                    TextButton({ scope.launch { main.c.auth.signOut(); onSignedOut() } }) { Text("Çıkış yap", color = YC.Danger) }
                }
            }
        }
        GlassCard {
            OutlinedTextField(name, { name = it.take(30) }, label = { Text("Adın") }, singleLine = true, shape = RoundedCornerShape(16.dp), colors = yourTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            TextButton({ main.edit { it[K.NAME] = name.trim() } }) { Text("Kaydet") }
        }
        NavRow("Yapay zekâ bağlantısı", "API anahtarı ve durum", Icons.Rounded.Key) { go("connection") }
        NavRow("Model ayarları", s.model, Icons.Rounded.Tune) { go("model") }
        NavRow("Ses ayarları", if (s.ttsEnabled) "Sesli yanıt açık" else "Sesli yanıt kapalı", Icons.Rounded.RecordVoiceOver) { go("voice") }
        NavRow("Yapay zekâ hafızası", if (s.memoryEnabled) "Açık" else "Kapalı", Icons.Rounded.Psychology) { go("memory") }
        NavRow("İzin yöneticisi", null, Icons.Rounded.Lock) { go("permissions") }
        NavRow("Gizlilik politikası", null, Icons.Rounded.Policy) { go("privacy") }
        NavRow("Kullanım şartları", null, Icons.Rounded.Gavel) { go("terms") }
        NavRow("YourAI hakkında", "Sürüm ${BuildConfig.VERSION_NAME}", Icons.Rounded.Info) { go("about") }
        GhostButton("Tüm sohbetleri sil", { chat.deleteAllConversations() }, color = YC.Danger)
        GhostButton("Tüm verileri sıfırla ve çık", { confirmReset = true }, color = YC.Danger)
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false }, title = { Text("Her şey sıfırlansın mı?") },
        text = { Text("API anahtarı, sohbetler, hafıza ve ayarlar silinir.") },
        confirmButton = { TextButton({ confirmReset = false; main.resetEverything(onReset) }) { Text("Sıfırla", color = YC.Danger) } },
        dismissButton = { TextButton({ confirmReset = false }) { Text("Vazgeç") } },
    )
}

// ---------- Hakkında / Yasal ----------
@Composable
fun AboutScreen(onBack: () -> Unit, go: (String) -> Unit) {
    ScreenScaffold("YourAI hakkında", onBack) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { AiOrb(OrbState.IDLE, 0f, Modifier.size(150.dp)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { LogoText(32) }
        Muted("Sürüm ${BuildConfig.VERSION_NAME}", Modifier.fillMaxWidth(), androidx.compose.ui.text.style.TextAlign.Center)
        Muted("Gemini ile çalışan, her alanda yardımcı yapay zekâ asistanı.", Modifier.fillMaxWidth(), androidx.compose.ui.text.style.TextAlign.Center)
        NavRow("Gizlilik politikası", null, Icons.Rounded.Policy) { go("privacy") }
        NavRow("Kullanım şartları", null, Icons.Rounded.Gavel) { go("terms") }
    }
}

@Composable
fun LegalScreen(title: String, body: String, onBack: () -> Unit) {
    ScreenScaffold(title, onBack) { GlassCard { Text(body, style = MaterialTheme.typography.bodyMedium) } }
}

const val PRIVACY_TEXT = """YourAI Gizlilik Politikası

1. Topladığımız veriler
Giriş, Firebase Authentication üzerinden Google hesabınla yapılır; e-posta adresin ve adın Firebase'de tutulur. YourAI ayrıca kendi sunucusuna veri göndermez. Sohbetler, hafıza kayıtları ve ayarlar yalnızca cihazında saklanır.

2. Üçüncü taraf: Google Gemini
Yazdığın mesajlar, eklediğin görsel/PDF/metin dosyaları ve araç sonuçları (ör. pil yüzdesi), yanıt üretmek için senin API anahtarınla Google'ın Gemini API'sine gönderilir. Google'ın verileri nasıl işlediği Google'ın koşullarına tabidir.

3. API anahtarı
Android Keystore ile şifrelenerek cihazında saklanır; günlüklere yazılmaz ve yedeklenmez. İstediğin zaman silebilirsin.

4. Hafıza
Yalnızca senin onayınla veya elle eklediğin bilgiler saklanır. Hafızayı kapatabilir, tek tek veya toplu silebilirsin. Şifre, kart, kimlik gibi hassas bilgileri kaydetme.

5. İzinler
Mikrofon yalnızca sesli komut için, sistem ayarı izni yalnızca parlaklık için kullanılır. İzinleri Android ayarlarından geri alabilirsin.

6. Silme
Ayarlar > Tüm verileri sıfırla ile tüm yerel verilerin silinir."""

const val TERMS_TEXT = """YourAI Kullanım Şartları

1. YourAI, yapay zekâ destekli bir asistandır; yanıtlar hatalı veya eksik olabilir. Önemli konularda (sağlık, hukuk, finans) doğrulama yapmalısın.
2. Telefon işlemleri senin onayınla ve Android'in izin verdiği ölçüde yapılır. İşlemlerin sonucundan sen sorumlusun.
3. Kendi Gemini API anahtarını kullanırsın; kota ve ücretler Google hesabına aittir.
4. Uygulamayı yasa dışı amaçlarla veya başkalarının haklarını ihlal edecek şekilde kullanamazsın.
5. Hizmet "olduğu gibi" sunulur; kesintisiz çalışma garanti edilmez.
"""
