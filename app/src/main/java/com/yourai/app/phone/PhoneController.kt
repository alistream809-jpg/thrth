package com.yourai.app.phone

import android.Manifest
import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class BatteryInfo(val percent: Int, val charging: Boolean, val status: String, val plugged: String, val tempC: Double, val health: String)
data class StorageInfo(val total: Long, val free: Long, val ramTotal: Long, val ramFree: Long) { val used get() = total - free }
data class DeviceInfo(val manufacturer: String, val model: String, val android: String, val sdk: Int)
data class AppEntry(val label: String, val pkg: String)
data class PermItem(val title: String, val desc: String, val granted: Boolean, val runtimePerm: String?)

/** Tüm telefon işlemleri yalnızca resmi Android API'leri ile yapılır. Hiçbir işlem "başarılı" varsayılmaz; sonuç okunup doğrulanır. */
class PhoneController(private val ctx: Context) {
    private val pm get() = ctx.packageManager
    @Volatile private var torchOn = false
    private val cam = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    init {
        runCatching {
            cam.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { torchOn = enabled }
            }, null)
        }
    }

    // ---------- Bilgi okuma ----------
    fun battery(): BatteryInfo? {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plug = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)
        return BatteryInfo(
            percent = if (level >= 0 && scale > 0) level * 100 / scale else -1,
            charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL,
            status = when (st) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "Şarj oluyor"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "Şarj olmuyor"
                BatteryManager.BATTERY_STATUS_FULL -> "Dolu"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Şarj edilmiyor"
                else -> "Bilinmiyor"
            },
            plugged = when (plug) {
                BatteryManager.BATTERY_PLUGGED_AC -> "Adaptör"
                BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Kablosuz"
                else -> "Takılı değil"
            },
            tempC = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0,
            health = when (health) {
                BatteryManager.BATTERY_HEALTH_GOOD -> "İyi"
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Aşırı ısınma"
                BatteryManager.BATTERY_HEALTH_DEAD -> "Bozuk"
                BatteryManager.BATTERY_HEALTH_COLD -> "Soğuk"
                else -> "Bilinmiyor"
            }
        )
    }

    fun storage(): StorageInfo {
        val s = StatFs(Environment.getDataDirectory().path)
        val mi = ActivityManager.MemoryInfo()
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        return StorageInfo(s.totalBytes, s.availableBytes, mi.totalMem, mi.availMem)
    }

    fun device() = DeviceInfo(Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE, Build.VERSION.SDK_INT)

    fun connectivity(): Map<String, String> {
        val wifi = runCatching {
            if ((ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled) "Açık" else "Kapalı"
        }.getOrDefault("Bilinmiyor")
        val bt = runCatching {
            val a = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
            when { a == null -> "Desteklenmiyor"; a.isEnabled -> "Açık"; else -> "Kapalı" }
        }.getOrDefault("Bilinmiyor")
        val airplane = if (Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1) "Açık" else "Kapalı"
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val net = when {
            caps == null -> "Bağlantı yok"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobil veri"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Diğer"
        }
        return linkedMapOf("wifi" to wifi, "bluetooth" to bt, "airplane_mode" to airplane, "active_network" to net)
    }

    // ---------- Uygulamalar ----------
    fun apps(): List<AppEntry> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val list = if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(0))
        else pm.queryIntentActivities(i, 0)
        return list.map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
    }

    fun launchApp(query: String): JSONObject {
        val q = query.trim().lowercase()
        val all = apps()
        val exact = all.filter { it.label.lowercase() == q }
        val matches = exact.ifEmpty { all.filter { it.label.lowercase().contains(q) || it.pkg.lowercase() == q } }
        return when {
            matches.isEmpty() -> fail("'$query' adlı uygulama cihazda bulunamadı.")
            matches.size > 1 -> fail("Birden fazla eşleşme var: ${matches.take(6).joinToString { it.label }}. Hangisini açmamı istersiniz?")
            else -> launchPackage(matches[0].pkg, matches[0].label)
        }
    }

    fun launchPackage(pkg: String, label: String = pkg): JSONObject {
        val intent = pm.getLaunchIntentForPackage(pkg) ?: return fail("$label başlatılamıyor.")
        return runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); ok("$label açıldı.") }
            .getOrElse { fail("$label başlatılamadı: ${it.javaClass.simpleName}") }
    }

    // ---------- Ayarlar ----------
    companion object {
        val SETTINGS_PAGES: Map<String, Pair<String, String>> = linkedMapOf(
            "main" to ("Ayarlar" to Settings.ACTION_SETTINGS),
            "wifi" to ("Wi-Fi" to Settings.ACTION_WIFI_SETTINGS),
            "bluetooth" to ("Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS),
            "airplane" to ("Uçak modu" to Settings.ACTION_AIRPLANE_MODE_SETTINGS),
            "mobile_network" to ("Mobil ağ" to Settings.ACTION_WIRELESS_SETTINGS),
            "display" to ("Ekran" to Settings.ACTION_DISPLAY_SETTINGS),
            "sound" to ("Ses" to Settings.ACTION_SOUND_SETTINGS),
            "battery" to ("Pil tasarrufu" to Settings.ACTION_BATTERY_SAVER_SETTINGS),
            "storage" to ("Depolama" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
            "apps" to ("Uygulamalar" to Settings.ACTION_APPLICATION_SETTINGS),
            "location" to ("Konum" to Settings.ACTION_LOCATION_SOURCE_SETTINGS),
            "nfc" to ("NFC" to Settings.ACTION_NFC_SETTINGS),
            "accessibility" to ("Erişilebilirlik" to Settings.ACTION_ACCESSIBILITY_SETTINGS),
            "language" to ("Dil" to Settings.ACTION_LOCALE_SETTINGS),
            "date" to ("Tarih ve saat" to Settings.ACTION_DATE_SETTINGS),
            "security" to ("Güvenlik" to Settings.ACTION_SECURITY_SETTINGS),
            "privacy" to ("Gizlilik" to Settings.ACTION_PRIVACY_SETTINGS),
            "wallpaper" to ("Duvar kâğıdı seçici" to Intent.ACTION_SET_WALLPAPER),
            "yourai_app_info" to ("YourAI uygulama bilgisi" to Settings.ACTION_APPLICATION_DETAILS_SETTINGS),
        )
    }

    fun openSettings(page: String): JSONObject {
        val (label, action) = SETTINGS_PAGES[page] ?: return fail("Bilinmeyen ayar sayfası: $page")
        var intent = Intent(action)
        if (page == "yourai_app_info") intent.data = Uri.parse("package:${ctx.packageName}")
        if (page == "wallpaper") intent = Intent.createChooser(Intent(action), "Duvar kâğıdı")
        return runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); ok("$label sayfası açıldı.") }
            .getOrElse { fail("$label sayfası bu cihazda açılamadı.") }
    }

    fun openUrl(url: String): JSONObject {
        val u = Uri.parse(url)
        if (u.scheme != "https" && u.scheme != "http") return fail("Yalnızca http/https bağlantıları açılabilir.")
        return runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); ok("Bağlantı açıldı.") }
            .getOrElse { fail("Bağlantı açılamadı.") }
    }

    // ---------- Parlaklık / ses / fener ----------
    fun canWriteSettings() = Settings.System.canWrite(ctx)

    fun openWriteSettingsScreen() {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun brightnessPercent(): Int =
        Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) * 100 / 255

    fun setBrightness(percent: Int): JSONObject {
        if (!canWriteSettings()) {
            openWriteSettingsScreen()
            return fail("Parlaklığı değiştirmek için 'Sistem ayarlarını değiştirme' izni gerekli. İzin ekranını açtım; izni verip tekrar isteyin.", "needs_permission")
        }
        val v = (percent.coerceIn(1, 100) * 255 / 100)
        return runCatching {
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
            val now = brightnessPercent()
            if (kotlin.math.abs(now - percent) <= 2) ok("Parlaklık %$now olarak ayarlandı (doğrulandı).")
            else fail("Parlaklık yazıldı ancak doğrulanamadı (okunan: %$now).")
        }.getOrElse { fail("Parlaklık değiştirilemedi: ${it.javaClass.simpleName}") }
    }

    private fun streamOf(name: String) = when (name) {
        "media" -> AudioManager.STREAM_MUSIC
        "ring" -> AudioManager.STREAM_RING
        "alarm" -> AudioManager.STREAM_ALARM
        "notification" -> AudioManager.STREAM_NOTIFICATION
        else -> null
    }

    fun volumePercent(stream: String): Int {
        val s = streamOf(stream) ?: return 0
        val max = audio.getStreamMaxVolume(s).coerceAtLeast(1)
        return audio.getStreamVolume(s) * 100 / max
    }

    fun setVolume(stream: String, percent: Int): JSONObject {
        val s = streamOf(stream) ?: return fail("Bilinmeyen ses türü: $stream")
        val max = audio.getStreamMaxVolume(s)
        val target = (percent.coerceIn(0, 100) * max / 100.0).toInt()
        return try {
            audio.setStreamVolume(s, target, AudioManager.FLAG_SHOW_UI)
            val now = audio.getStreamVolume(s)
            if (now == target) ok("$stream sesi %${volumePercent(stream)} yapıldı (doğrulandı).")
            else fail("Ses isteği gönderildi ancak seviye $now/$max olarak kaldı (Rahatsız Etmeyin modu veya sistem kısıtı olabilir).")
        } catch (e: SecurityException) {
            fail("Android bu ses türünü değiştirmeye izin vermedi (Rahatsız Etmeyin modu aktif olabilir).")
        }
    }

    suspend fun setTorch(on: Boolean): JSONObject {
        val id = runCatching {
            cam.cameraIdList.firstOrNull {
                val c = cam.getCameraCharacteristics(it)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull() ?: return fail("Bu cihazda kullanılabilir bir flaş bulunamadı.")
        return try {
            cam.setTorchMode(id, on)
            delay(300)
            if (torchOn == on) ok(if (on) "Fener açıldı (doğrulandı)." else "Fener kapatıldı (doğrulandı).")
            else fail("Fener komutu gönderildi ancak durum doğrulanamadı.")
        } catch (e: Exception) { fail("Fener kontrol edilemedi (kamera başka bir uygulama tarafından kullanılıyor olabilir).") }
    }

    fun isTorchOn() = torchOn

    // ---------- İzinler ----------
    fun permissions(): List<PermItem> = listOf(
        PermItem("Mikrofon", "Sesli komut ve konuşma tanıma için gerekir.",
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            Manifest.permission.RECORD_AUDIO),
        PermItem("Sistem ayarlarını değiştirme", "Ekran parlaklığını ayarlamak için gerekir. Sistem ekranından verilir.", canWriteSettings(), null),
    )

    // ---------- JSON yardımcıları ----------
    fun ok(msg: String) = JSONObject().put("ok", true).put("message", msg)
    fun fail(msg: String, code: String = "failed") = JSONObject().put("ok", false).put("error", code).put("message", msg)

    fun batteryJson(): JSONObject = battery()?.let {
        ok("Pil %${it.percent}, ${it.status}.").put("percent", it.percent).put("charging", it.charging)
            .put("status", it.status).put("power_source", it.plugged).put("temperature_c", it.tempC).put("health", it.health)
    } ?: fail("Pil bilgisi okunamadı.")

    fun storageJson(): JSONObject {
        val s = storage()
        return ok("Depolama okundu.").put("total_gb", round(s.total)).put("used_gb", round(s.used)).put("free_gb", round(s.free))
            .put("ram_total_gb", round(s.ramTotal)).put("ram_free_gb", round(s.ramFree))
            .put("note", "Uygulama bazında depolama kullanımı Android tarafından üçüncü taraf uygulamalara verilmez; ayrıntı için Ayarlar > Depolama açılabilir.")
    }

    fun deviceJson(): JSONObject = device().let {
        ok("Cihaz bilgisi okundu.").put("manufacturer", it.manufacturer).put("model", it.model).put("android_version", it.android).put("sdk", it.sdk)
    }

    fun connectivityJson(): JSONObject {
        val o = ok("Bağlantı durumu okundu.")
        connectivity().forEach { (k, v) -> o.put(k, v) }
        return o
    }

    fun appsJson(query: String?): JSONObject {
        val q = query?.lowercase().orEmpty()
        val list = apps().filter { q.isEmpty() || it.label.lowercase().contains(q) }
        val arr = JSONArray(); list.take(40).forEach { arr.put(it.label) }
        return ok("${list.size} uygulama bulundu.").put("apps", arr)
    }

    private fun round(b: Long) = Math.round(b / 1_073_741_824.0 * 100) / 100.0
}
