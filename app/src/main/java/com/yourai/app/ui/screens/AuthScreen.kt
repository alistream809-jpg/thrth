package com.yourai.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yourai.app.core.AuthResult
import com.yourai.app.core.K
import com.yourai.app.ui.components.*
import com.yourai.app.ui.theme.YC
import com.yourai.app.vm.MainViewModel
import com.yourai.app.vm.OrbState
import kotlinx.coroutines.launch

private fun Context.findActivity(): Activity? { var c = this; while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }; return null }

@Composable
fun AuthScreen(main: MainViewModel, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val auth = main.c.auth
    val s by main.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var register by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = true }

    AppBackground {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            AnimatedVisibility(show, enter = fadeIn(tween(800)) + scaleIn(tween(800), initialScale = 0.6f)) {
                AiOrb(if (error != null) OrbState.ERROR else if (busy) OrbState.THINKING else OrbState.IDLE, 0f, Modifier.size(190.dp))
            }
            AnimatedVisibility(show, enter = fadeIn(tween(700, 250)) + slideInVertically(tween(700, 250)) { it / 3 }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LogoText(34)
                    Spacer(Modifier.height(8.dp))
                    AnimatedContent(register, transitionSpec = { (fadeIn(tween(300)) + slideInVertically { it / 3 }) togetherWith fadeOut(tween(150)) }, label = "title") { r ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (r) "Hesap oluştur" else "Tekrar hoş geldin", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                            Muted(if (r) "Google hesabınla saniyeler içinde kayıt ol." else "Mevcut Google hesabınla giriş yap.", align = TextAlign.Center)
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            AnimatedVisibility(show, enter = fadeIn(tween(700, 500)) + slideInVertically(tween(700, 500)) { it / 2 }) {
                GlassCard {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.06f)).padding(4.dp)) {
                        listOf(true to "Kayıt ol", false to "Giriş yap").forEach { (mode, label) ->
                            val bg by animateColorAsState(if (register == mode) YC.Violet else Color.Transparent, tween(300), label = "tab")
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(bg).clickable(enabled = !busy) { register = mode; error = null }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                Text(label, color = if (register == mode) Color.White else YC.Muted, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Box(
                        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp)).background(Color.White)
                            .clickable(enabled = !busy) {
                                val act = ctx.findActivity() ?: return@clickable
                                busy = true; error = null
                                scope.launch {
                                    when (val r = auth.googleSignIn(act, register)) {
                                        is AuthResult.Success -> {
                                            main.edit { p -> if (p[K.NAME].isNullOrBlank()) p[K.NAME] = r.name.substringBefore(' ').take(30) }
                                            busy = false; onDone()
                                        }
                                        is AuthResult.Error -> { busy = false; error = r.msg }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color(0xFF4285F4))
                        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("G", color = Color(0xFF4285F4), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text(if (register) "Google ile kayıt ol" else "Google ile giriş yap", color = Color(0xFF1F1F1F), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    AnimatedVisibility(error != null) { Text(error.orEmpty(), color = YC.Danger, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp)) }
                    if (!auth.configured) {
                        Spacer(Modifier.height(12.dp))
                        Muted("Firebase henüz bağlı değil. Kurulumu tamamlayana kadar geçici olarak atlayabilirsin.")
                        TextButton({ main.edit { it[K.AUTH_SKIP] = true }; onDone() }) { Text("Şimdilik atla") }
                    }
                }
            }
        }
    }
}
