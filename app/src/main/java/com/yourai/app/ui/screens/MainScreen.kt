package com.yourai.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.yourai.app.ui.components.*
import com.yourai.app.ui.theme.YC
import com.yourai.app.vm.*
import com.yourai.app.media.FileUtil
import java.io.File
import java.util.Calendar

private val QUICK = listOf(
    "HTML sayfa hazırla" to "Bana modern ve şık bir kişisel tanıtım sayfası (HTML) hazırla ve dosya olarak oluştur.",
    "Kod yaz" to "Bana basit bir yapılacaklar listesi uygulamasını Python ile yaz ve dosya olarak oluştur.",
    "Bir konuyu araştır" to "Bugünkü önemli teknoloji haberlerini araştır ve özetle.",
    "Pil durumum" to "Pil durumumu kontrol et ve yorumla.",
    "Wi-Fi ayarları" to "Beni Wi-Fi ayarlarına götür.",
    "Uygulama bul" to "Telefonumdaki uygulamaları listele.",
)

@Composable
fun MainScreen(main: MainViewModel, chat: ChatViewModel, go: (String) -> Unit) {
    val ctx = LocalContext.current
    val s by main.settings.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val empty = chat.messages.isEmpty()

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) chat.startListening() else chat.fail("Sesli komut için mikrofon izni gerekli. İzin Yöneticisi'nden verebilirsin.")
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(chat::attach) }

    LaunchedEffect(chat.messages.size, chat.messages.lastOrNull()?.text?.length) {
        if (chat.messages.isNotEmpty()) listState.animateScrollToItem(chat.messages.lastIndex)
    }

    AppBackground {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            // Üst çubuk
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    LogoText(24)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.clickable { go("connection") }) {
                        StatusDot(when (main.conn) { is Conn.Connected -> YC.Ok; is Conn.Error -> YC.Danger; else -> YC.Warn }, main.conn is Conn.Checking)
                        Text(
                            when (main.conn) { is Conn.Connected -> "Bağlı · ${s.model}"; is Conn.Checking -> "Bağlanıyor…"; is Conn.Error -> "Bağlantı hatası"; else -> "Bağlı değil" },
                            style = MaterialTheme.typography.labelMedium, color = YC.Muted
                        )
                    }
                }
                IconButton({ chat.newChat() }) { Icon(Icons.Rounded.Add, "Yeni sohbet", tint = YC.Text) }
                IconButton({ go("history") }) { Icon(Icons.Rounded.History, "Sohbet geçmişi", tint = YC.Text) }
                IconButton({ go("studio") }) { Icon(Icons.Rounded.AutoFixHigh, "Stüdyo", tint = YC.Text) }
                IconButton({ go("control") }) { Icon(Icons.Rounded.Dashboard, "Telefon kontrol merkezi", tint = YC.Text) }
                IconButton({ go("settings") }) { Icon(Icons.Rounded.Settings, "Ayarlar", tint = YC.Text) }
            }

            val orbSize by animateDpAsState(if (empty) 230.dp else 84.dp, tween(500), label = "orbSize")
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { AiOrb(chat.orb, chat.level, Modifier.size(orbSize)) }

            if (empty) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    val g = when (h) { in 5..11 -> "Günaydın"; in 12..17 -> "İyi günler"; in 18..22 -> "İyi akşamlar"; else -> "İyi geceler" }
                    Text(if (s.userName.isBlank()) g else "$g, ${s.userName}", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Muted("Sana nasıl yardımcı olabilirim?", align = TextAlign.Center)
                    Spacer(Modifier.weight(1f))
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(chat.messages, key = { it.id }) { m -> MessageBubble(m, onPreview = { p -> chat.previewPath = p; go("preview") }) }
                    if (chat.usage != null && !chat.busy) item {
                        val u = chat.usage!!
                        Muted("Token: ${u.prompt} giriş · ${u.output} çıkış · ${u.total} toplam", Modifier.fillMaxWidth(), TextAlign.Center)
                    }
                }
            }

            AnimatedVisibility(chat.error != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(16.dp).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Warning, null, tint = YC.Danger)
                    Text(chat.error.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    IconButton({ chat.error = null }) { Icon(Icons.Rounded.Close, "Kapat") }
                }
            }

            if (empty) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                items(QUICK) { (label, prompt) ->
                    AssistChip(
                        onClick = { chat.send(prompt) }, label = { Text(label) },
                        colors = AssistChipDefaults.assistChipColors(labelColor = YC.Text, containerColor = Color.White.copy(alpha = 0.06f)),
                        border = AssistChipDefaults.assistChipBorder(true, borderColor = Color.White.copy(alpha = 0.18f)),
                        shape = RoundedCornerShape(50),
                    )
                }
            }

            if (chat.listening) Muted(chat.partial.ifBlank { "Dinliyorum…" }, Modifier.fillMaxWidth().padding(horizontal = 24.dp), TextAlign.Center)
            chat.attachment?.let { a ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).glass(14.dp).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AttachFile, null, tint = YC.VioletLight); Spacer(Modifier.width(6.dp))
                    Text(a.name.take(32), style = MaterialTheme.typography.labelMedium)
                    IconButton({ chat.attachment = null }, Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "Eki kaldır", Modifier.size(16.dp)) }
                }
            }

            // Giriş çubuğu
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton({ picker.launch(arrayOf("image/*", "application/pdf", "text/*")) }, Modifier.size(46.dp).glass(23.dp)) { Icon(Icons.Rounded.AttachFile, "Dosya veya görsel ekle", tint = YC.Text) }
                OutlinedTextField(
                    input, { input = it }, Modifier.weight(1f), placeholder = { Text("YourAI'ye yaz…", color = YC.Muted) },
                    maxLines = 4, shape = RoundedCornerShape(26.dp), colors = yourTextFieldColors(),
                )
                val canSend = input.isNotBlank() || chat.attachment != null
                when {
                    chat.busy -> IconButton({ chat.stop() }, Modifier.size(50.dp).clip(CircleShape).background(YC.Danger)) { Icon(Icons.Rounded.Stop, "Durdur", tint = Color.White) }
                    canSend -> IconButton({ chat.send(input); input = "" }, Modifier.size(50.dp).clip(CircleShape).background(Brush.linearGradient(listOf(YC.Violet, YC.Blue)))) { Icon(Icons.AutoMirrored.Rounded.Send, "Gönder", tint = Color.White) }
                    else -> IconButton({
                        if (chat.listening) chat.stopListening()
                        else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) chat.startListening()
                        else micPerm.launch(Manifest.permission.RECORD_AUDIO)
                    }, Modifier.size(50.dp).clip(CircleShape).background(if (chat.listening) YC.Danger else YC.Violet)) {
                        Icon(if (chat.listening) Icons.Rounded.Stop else Icons.Rounded.Mic, if (chat.listening) "Dinlemeyi durdur" else "Sesli komut", tint = Color.White)
                    }
                }
            }
        }

        chat.pending?.let { p ->
            AlertDialog(
                onDismissRequest = { chat.resolve(false) },
                containerColor = Color(0xFF1A1030), titleContentColor = YC.Text, textContentColor = YC.Text,
                icon = { Icon(Icons.Rounded.Security, null, tint = YC.VioletLight) },
                title = { Text("Bu işlemi onaylıyor musun?") },
                text = { Text(p.description, style = MaterialTheme.typography.bodyLarge) },
                confirmButton = { TextButton({ chat.resolve(true) }) { Text("Onayla", color = YC.Ok) } },
                dismissButton = { TextButton({ chat.resolve(false) }) { Text("Reddet", color = YC.Danger) } },
            )
        }
    }
}

@Composable
private fun MessageBubble(m: ChatMsg, onPreview: (String) -> Unit) {
    val isUser = m.role == "user"
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (isUser) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        m.attachment?.let { a ->
            if (a.mime.startsWith("image/")) {
                val bmp = remember(a) { BitmapFactory.decodeByteArray(a.bytes, 0, a.bytes.size, BitmapFactory.Options().apply { inSampleSize = 4 }) }
                bmp?.let { Image(it.asImageBitmap(), a.name, Modifier.widthIn(max = 220.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.FillWidth) }
            } else Row(Modifier.glass(14.dp).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Description, null, tint = YC.VioletLight); Spacer(Modifier.width(6.dp)); Text(a.name.take(30), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (!isUser) m.steps.forEach { st ->
            Row(Modifier.fillMaxWidth(0.92f).glass(14.dp).padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (st.ok) Icons.Rounded.Check else Icons.Rounded.Close, if (st.ok) "Başarılı" else "Başarısız", tint = if (st.ok) YC.Ok else YC.Danger, modifier = Modifier.size(18.dp))
                Column {
                    Text(st.title, style = MaterialTheme.typography.labelLarge); Muted(st.detail)
                    st.filePath?.let { fp ->
                        val ctx = LocalContext.current
                        Row {
                            if (fp.endsWith(".html") || fp.endsWith(".htm")) TextButton({ onPreview(fp) }) { Text("Önizle") }
                            TextButton({ FileUtil.open(ctx, File(fp)) }) { Text("Aç") }
                            TextButton({ FileUtil.share(ctx, File(fp)) }) { Text("Paylaş") }
                        }
                    }
                }
            }
        }
        if (m.text.isNotBlank() || !isUser) {
            val shape = RoundedCornerShape(20.dp)
            Box(
                Modifier.widthIn(max = 330.dp).then(
                    if (isUser) Modifier.clip(shape).background(Brush.linearGradient(listOf(YC.Violet, Color(0xFF5B3FD0)))).padding(14.dp)
                    else Modifier.glass(20.dp).padding(14.dp)
                )
            ) {
                if (m.text.isBlank()) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = YC.VioletLight)
                else SelectionContainer { Text(md(m.text), style = MaterialTheme.typography.bodyLarge, color = Color.White) }
            }
        }
    }
}

/** Küçük biçimlendirici: **kalın**, `kod`, madde işaretleri, başlıklar. */
fun md(src: String): AnnotatedString {
    val t = src.lines().joinToString("\n") { l ->
        val tl = l.trimStart()
        when {
            tl.startsWith("* ") || tl.startsWith("- ") -> "• " + tl.drop(2)
            tl.startsWith("#") -> tl.trimStart('#').trim()
            else -> l
        }
    }
    return buildAnnotatedString {
        var depth = 0; var bold = false; var code = false; var i = 0
        while (i < t.length) {
            if (t.startsWith("**", i)) {
                if (bold) { pop(); depth-- } else { pushStyle(SpanStyle(fontWeight = FontWeight.Bold)); depth++ }
                bold = !bold; i += 2
            } else if (t[i] == '`') {
                if (code) { pop(); depth-- } else { pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color.White.copy(alpha = 0.12f))); depth++ }
                code = !code; i++
            } else { append(t[i]); i++ }
        }
        repeat(depth) { pop() }
    }
}
