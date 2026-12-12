package com.yourai.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yourai.app.core.K
import com.yourai.app.ui.components.*
import com.yourai.app.ui.theme.YC
import com.yourai.app.vm.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun LogoText(size: Int = 30) {
    Text(
        "YourAI",
        style = TextStyle(
            brush = Brush.horizontalGradient(listOf(YC.VioletLight, YC.Blue, YC.Cyan)),
            fontSize = size.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
        )
    )
}

@Composable
fun SplashScreen(main: MainViewModel, go: (String) -> Unit) {
    LaunchedEffect(Unit) {
        val s = main.c.settings.flow.first()
        delay(1400)
        val needAuth = if (main.c.auth.configured) !main.c.auth.signedIn else !s.authSkipped
        go(if (!s.onboarded) "onboarding" else if (needAuth) "auth" else if (!main.hasKey) "apikey" else "main")
    }
    AppBackground {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            AiOrb(OrbState.THINKING, 0f, Modifier.size(220.dp))
            Spacer(Modifier.height(16.dp))
            LogoText(38)
            Spacer(Modifier.height(6.dp))
            Muted("Kişisel yapay zekâ asistanın")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(main: MainViewModel, done: () -> Unit) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    val pages = listOf(
        Triple(Icons.Rounded.AutoAwesome, "Her şey için asistan", "Soru sor, kod yazdır, HTML sayfa ve dosya hazırlat, araştır, çevir, fotoğraf ve video düzenle."),
        Triple(Icons.Rounded.PhoneAndroid, "Telefonunu da yönet", "Uygulama aç, ayarlara git, pil ve depolamayı oku, parlaklık ve sesi ayarla."),
        Triple(Icons.Rounded.Security, "Kontrol sende", "Hassas işlemlerde önce onayını ister, yapamadığını dürüstçe söyler."),
    )
    AppBackground {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp)); LogoText(26)
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(120.dp).glass(60.dp), contentAlignment = Alignment.Center) {
                        Icon(pages[i].first, null, tint = YC.VioletLight, modifier = Modifier.size(52.dp))
                    }
                    Spacer(Modifier.height(28.dp))
                    Text(pages[i].second, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Muted(pages[i].third, align = TextAlign.Center)
                    if (i == 2) {
                        Spacer(Modifier.height(24.dp))
                        OutlinedTextField(
                            name, { name = it.take(30) }, label = { Text("Sana nasıl hitap edeyim? (isteğe bağlı)") },
                            singleLine = true, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                            colors = yourTextFieldColors(), modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                repeat(3) { Box(Modifier.size(if (it == pager.currentPage) 22.dp else 8.dp, 8.dp).clip(CircleShape).background(if (it == pager.currentPage) YC.Violet else YC.Muted.copy(alpha = 0.4f))) }
            }
            PrimaryButton(if (pager.currentPage < 2) "Devam" else "Başla", {
                if (pager.currentPage < 2) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                else { main.edit { it[K.NAME] = name.trim(); it[K.ONBOARDED] = true }; done() }
            })
        }
    }
}

@Composable
fun ApiKeyScreen(main: MainViewModel, onConnected: () -> Unit, onBack: (() -> Unit)?) {
    var key by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    val conn = main.conn
    LaunchedEffect(conn) { if (conn is Conn.Connected && key.isNotEmpty()) onConnected() }
    ScreenScaffold("API anahtarı", onBack) {
        GlassCard {
            Text("Google Gemini'ye bağlan", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Muted("Google AI Studio'dan (aistudio.google.com/apikey) ücretsiz bir API anahtarı oluşturup buraya yapıştır.")
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                key, { key = it.trim() }, label = { Text("API anahtarı") }, singleLine = true,
                visualTransformation = if (show) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                trailingIcon = { IconButton({ show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Gizle" else "Göster") } },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), colors = yourTextFieldColors(), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Bağlan", { main.connect(key) }, enabled = key.length > 10, loading = conn is Conn.Checking)
            when (conn) {
                is Conn.Error -> { Spacer(Modifier.height(10.dp)); Text(conn.msg, color = YC.Danger, style = MaterialTheme.typography.bodyMedium) }
                is Conn.Checking -> { Spacer(Modifier.height(10.dp)); Muted("Anahtar doğrulanıyor…") }
                else -> {}
            }
        }
        Muted("Anahtar yalnızca bu cihazda, Android Keystore ile şifreli saklanır.")
    }
}

@Composable
fun ConnectionScreen(main: MainViewModel, onContinue: () -> Unit, onReplace: () -> Unit, onBack: (() -> Unit)?) {
    val s by main.settings.collectAsState()
    val conn = main.conn
    ScreenScaffold("Yapay zekâ bağlantısı", onBack) {
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatusDot(when (conn) { is Conn.Connected -> YC.Ok; is Conn.Error -> YC.Danger; else -> YC.Warn }, pulse = conn is Conn.Checking)
                Text(
                    when (conn) { is Conn.Connected -> "Bağlı: Google Gemini"; is Conn.Checking -> "Doğrulanıyor…"; is Conn.Error -> "Bağlantı hatası"; else -> "Bağlı değil" },
                    style = MaterialTheme.typography.titleLarge
                )
            }
            if (conn is Conn.Error) { Spacer(Modifier.height(6.dp)); Text(conn.msg, color = YC.Danger) }
            Spacer(Modifier.height(10.dp)); Muted("Aktif model: ${s.model}")
            Muted("Kullanılabilir model sayısı: ${main.models.size}")
        }
        PrimaryButton("Asistanı aç", onContinue, enabled = conn is Conn.Connected)
        GhostButton("Bağlantıyı yeniden doğrula", { main.refreshModels() })
        GhostButton("Anahtarı değiştir", onReplace)
        GhostButton("Bağlantıyı kes ve anahtarı sil", { main.disconnect(); onReplace() }, color = YC.Danger)
    }
}
