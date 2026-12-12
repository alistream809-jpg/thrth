package com.yourai.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.yourai.app.phone.AppEntry
import com.yourai.app.phone.PhoneController
import com.yourai.app.ui.components.*
import com.yourai.app.ui.theme.YC
import com.yourai.app.vm.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun gb(b: Long) = String.format("%.1f GB", b / 1_073_741_824.0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlCenterScreen(main: MainViewModel, onBack: () -> Unit, go: (String) -> Unit) {
    val phone = main.c.phone
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose {} }
    var bat by remember { mutableStateOf(phone.battery()) }
    LaunchedEffect(Unit) { while (true) { bat = phone.battery(); delay(5000) } }
    val st = remember(tick) { phone.storage() }
    val dev = remember { phone.device() }
    val conn = remember(tick) { phone.connectivity() }
    val canWrite = remember(tick) { phone.canWriteSettings() }
    var bright by remember(tick) { mutableFloatStateOf(phone.brightnessPercent().toFloat()) }
    var torch by remember(tick) { mutableStateOf(phone.isTorchOn()) }
    var msg by remember { mutableStateOf<String?>(null) }
    val perms = remember(tick) { phone.permissions() }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var q by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.Default) { phone.apps() } }

    ScreenScaffold("Telefon kontrol merkezi", onBack) {
        msg?.let { Text(it, color = YC.Warn, style = MaterialTheme.typography.bodyMedium) }

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.BatteryFull, null, tint = YC.Ok)
                Column(Modifier.weight(1f)) {
                    Text(bat?.let { "%${it.percent}" } ?: "Okunamadı", style = MaterialTheme.typography.headlineMedium)
                    Muted(bat?.let { "${it.status} · ${it.plugged} · ${it.tempC}°C · Sağlık: ${it.health}" } ?: "Pil bilgisi alınamadı")
                }
            }
            bat?.let { LinearProgressIndicator(progress = { it.percent / 100f }, Modifier.fillMaxWidth().padding(top = 10.dp), color = YC.Ok, trackColor = Color.White.copy(alpha = 0.1f)) }
        }

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Storage, null, tint = YC.VioletLight)
                Column { Text("Depolama", style = MaterialTheme.typography.titleMedium); Muted("${gb(st.used)} kullanılan / ${gb(st.total)} · ${gb(st.free)} boş") }
            }
            LinearProgressIndicator(progress = { st.used.toFloat() / st.total }, Modifier.fillMaxWidth().padding(vertical = 10.dp), color = YC.Violet, trackColor = Color.White.copy(alpha = 0.1f))
            Muted("RAM: ${gb(st.ramTotal - st.ramFree)} kullanılan / ${gb(st.ramTotal)}")
        }

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.PhoneAndroid, null, tint = YC.Blue)
                Column { Text("${dev.manufacturer.replaceFirstChar { it.uppercase() }} ${dev.model}", style = MaterialTheme.typography.titleMedium); Muted("Android ${dev.android} (API ${dev.sdk})") }
            }
        }

        SectionTitle("Ekran ve ses")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Brightness6, null, tint = YC.Warn); Spacer(Modifier.width(10.dp)); Text("Parlaklık", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f)); Muted("%${bright.toInt()}")
            }
            if (canWrite) {
                Slider(bright, { bright = it }, valueRange = 1f..100f, onValueChangeFinished = { msg = phone.setBrightness(bright.toInt()).optString("message").takeIf { m -> !m.contains("doğrulandı") } })
            } else {
                Muted("Parlaklığı değiştirmek için özel izin gerekli.")
                Spacer(Modifier.height(8.dp))
                GhostButton("İzin ekranını aç", { phone.openWriteSettingsScreen() })
            }
            Spacer(Modifier.height(8.dp))
            listOf("media" to "Medya", "ring" to "Zil", "alarm" to "Alarm").forEach { (k, label) ->
                var v by remember(tick, k) { mutableFloatStateOf(phone.volumePercent(k).toFloat()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VolumeUp, null, tint = YC.VioletLight); Spacer(Modifier.width(10.dp)); Text(label, Modifier.width(60.dp))
                    Slider(v, { v = it; phone.setVolume(k, it.toInt()) }, valueRange = 0f..100f, modifier = Modifier.weight(1f))
                }
            }
            SwitchRow("Fener", null, torch, { want ->
                scope.launch { val r = phone.setTorch(want); torch = phone.isTorchOn(); msg = if (r.optBoolean("ok")) null else r.optString("message") }
            })
        }

        SectionTitle("Bağlantılar")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 2) {
            Tile(Icons.Rounded.Wifi, "Wi-Fi", conn["wifi"] ?: "—", Modifier.weight(1f)) { phone.openSettings("wifi") }
            Tile(Icons.Rounded.Bluetooth, "Bluetooth", conn["bluetooth"] ?: "—", Modifier.weight(1f)) { phone.openSettings("bluetooth") }
            Tile(Icons.Rounded.AirplanemodeActive, "Uçak modu", conn["airplane_mode"] ?: "—", Modifier.weight(1f)) { phone.openSettings("airplane") }
            Tile(Icons.Rounded.SignalCellularAlt, "Mobil ağ", conn["active_network"] ?: "—", Modifier.weight(1f)) { phone.openSettings("mobile_network") }
        }

        SectionTitle("Ayar kısayolları")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("display", "sound", "battery", "storage", "apps", "location", "nfc", "wallpaper", "accessibility", "language", "security", "main").forEach { k ->
                AssistChip({ phone.openSettings(k) }, { Text(PhoneController.SETTINGS_PAGES[k]!!.first) },
                    colors = AssistChipDefaults.assistChipColors(labelColor = YC.Text), shape = RoundedCornerShape(50), modifier = Modifier.padding(bottom = 6.dp))
            }
        }

        SectionTitle("Uygulama başlatıcı")
        GlassCard {
            OutlinedTextField(q, { q = it }, label = { Text("Uygulama ara") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true,
                shape = RoundedCornerShape(16.dp), colors = yourTextFieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            val list = apps.filter { q.isBlank() || it.label.lowercase().contains(q.lowercase()) }
            if (apps.isEmpty()) Muted("Uygulamalar yükleniyor…")
            LazyColumn(Modifier.height(300.dp)) {
                items(list, key = { it.pkg }) { a ->
                    Row(Modifier.fillMaxWidth().clickable { msg = phone.launchPackage(a.pkg, a.label).optString("message").takeIf { m -> !m.endsWith("açıldı.") } }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Apps, null, tint = YC.VioletLight); Spacer(Modifier.width(12.dp)); Text(a.label)
                    }
                }
            }
        }

        SectionTitle("İzinler")
        NavRow("İzin özeti", "${perms.count { it.granted }}/${perms.size} izin verildi", Icons.Rounded.Lock) { go("permissions") }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Tile(icon: ImageVector, title: String, state: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.glass(20.dp).clickable(onClick = onClick).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, tint = if (state == "Açık" || state == "Wi-Fi" || state == "Mobil veri") YC.Ok else YC.Muted)
        Text(title, style = MaterialTheme.typography.titleMedium); Muted(state)
    }
}
