package com.yourai.app.agent

import android.content.Context
import com.yourai.app.media.FileUtil
import com.yourai.app.phone.PhoneController
import org.json.JSONArray
import org.json.JSONObject

data class Param(val type: String, val desc: String, val enum: List<String>? = null, val min: Double? = null, val max: Double? = null, val maxLen: Int = 2000)

data class ToolSpec(
    val name: String,
    val description: String,
    val params: Map<String, Param> = emptyMap(),
    val required: List<String> = emptyList(),
    val confirm: Boolean = false,
    val describe: (JSONObject) -> String,
)

/** Araçların dışarıya bağımlı kısımları (arama, hafıza) çalışma anında verilir. */
class ToolContext(
    val search: suspend (String) -> String,
    val remember: suspend (String) -> String?, // null = başarılı, aksi halde hata mesajı
    val memoryEnabled: Boolean,
)

/** Modelin çağırabileceği TEK işlem kümesi. Rastgele kod / kabuk komutu çalıştırma yoktur. */
class ToolRegistry(private val phone: PhoneController, private val appCtx: Context) {
    private val pages = PhoneController.SETTINGS_PAGES.keys.toList()

    val specs: List<ToolSpec> = listOf(
        ToolSpec("open_app", "Cihazda yüklü bir uygulamayı adıyla açar.",
            mapOf("app_name" to Param("string", "Uygulamanın görünen adı, örn. YouTube")), listOf("app_name"),
            describe = { "'${it.optString("app_name")}' uygulamasını aç" }),
        ToolSpec("list_apps", "Yüklü uygulamaları listeler / arar.",
            mapOf("query" to Param("string", "İsteğe bağlı arama metni")),
            describe = { "Yüklü uygulamalarda ara: '${it.optString("query")}'" }),
        ToolSpec("open_settings", "Bir Android ayar sayfasını açar. Wi-Fi/Bluetooth/uçak modu gibi ayarlar doğrudan değiştirilemez, sayfa açılır.",
            mapOf("page" to Param("string", "Ayar sayfası", pages)), listOf("page"),
            describe = { "Ayarlar'da '${PhoneController.SETTINGS_PAGES[it.optString("page")]?.first ?: it.optString("page")}' sayfasını aç" }),
        ToolSpec("get_battery", "Pil yüzdesi, şarj durumu, sıcaklık ve sağlık bilgisini okur.", describe = { "Pil bilgisini oku" }),
        ToolSpec("get_device_info", "Cihaz üreticisi, modeli ve Android sürümünü okur.", describe = { "Cihaz bilgisini oku" }),
        ToolSpec("get_storage", "Depolama ve RAM kullanımını okur.", describe = { "Depolama bilgisini oku" }),
        ToolSpec("get_connectivity", "Wi-Fi, Bluetooth, uçak modu ve aktif ağ durumunu okur.", describe = { "Bağlantı durumunu oku" }),
        ToolSpec("set_brightness", "Ekran parlaklığını ayarlar (özel izin gerekir).",
            mapOf("percent" to Param("integer", "1-100 arası yüzde", min = 1.0, max = 100.0)), listOf("percent"), confirm = true,
            describe = { "Ekran parlaklığını %${it.optInt("percent")} yap" }),
        ToolSpec("set_volume", "Ses seviyesini ayarlar.",
            mapOf(
                "stream" to Param("string", "Ses türü", listOf("media", "ring", "alarm", "notification")),
                "percent" to Param("integer", "0-100 arası yüzde", min = 0.0, max = 100.0)
            ), listOf("stream", "percent"), confirm = true,
            describe = { "${it.optString("stream")} sesini %${it.optInt("percent")} yap" }),
        ToolSpec("toggle_flashlight", "Arka flaşı (feneri) açar veya kapatır.",
            mapOf("state" to Param("string", "on veya off", listOf("on", "off"))), listOf("state"), confirm = true,
            describe = { "Feneri ${if (it.optString("state") == "on") "aç" else "kapat"}" }),
        ToolSpec("open_url", "Bir http/https bağlantısını tarayıcıda açar.",
            mapOf("url" to Param("string", "Tam URL")), listOf("url"), confirm = true,
            describe = { "Bağlantıyı aç: ${it.optString("url").take(80)}" }),
        ToolSpec("web_search", "Güncel bilgi için web'de araştırma yapar (Google Search ile temellendirilmiş).",
            mapOf("query" to Param("string", "Arama sorusu")), listOf("query"),
            describe = { "Web'de araştır: '${it.optString("query").take(60)}'" }),
        ToolSpec("create_file", "Kullanıcı için bir dosya oluşturur (HTML, metin, kod, CSV, JSON, Markdown vb.). İçerik eksiksiz ve çalışır olmalı; HTML için tek dosya, satır içi CSS/JS kullan. Kullanıcı dosyayı açabilir, önizleyebilir ve paylaşabilir.",
            mapOf(
                "file_name" to Param("string", "Uzantılı dosya adı, örn. sayfa.html, notlar.txt, script.py"),
                "content" to Param("string", "Dosyanın tam içeriği", maxLen = 300_000)
            ), listOf("file_name", "content"),
            describe = { "Dosya oluştur: ${it.optString("file_name").take(60)}" }),
        ToolSpec("remember", "Kullanıcının onayıyla kalıcı bir tercih/bilgiyi hafızaya kaydeder. Şifre, kart no gibi hassas veri ASLA kaydedilmez.",
            mapOf("fact" to Param("string", "Kaydedilecek kısa cümle")), listOf("fact"), confirm = true,
            describe = { "Hafızaya kaydet: \"${it.optString("fact").take(100)}\"" }),
    )

    fun spec(name: String) = specs.firstOrNull { it.name == name }

    fun declarations(memoryEnabled: Boolean): JSONArray {
        val arr = JSONArray()
        specs.filter { memoryEnabled || it.name != "remember" }.forEach { s ->
            val d = JSONObject().put("name", s.name).put("description", s.description)
            if (s.params.isNotEmpty()) {
                val props = JSONObject()
                s.params.forEach { (k, p) ->
                    val o = JSONObject().put("type", p.type).put("description", p.desc)
                    p.enum?.let { o.put("enum", JSONArray(it)) }
                    props.put(k, o)
                }
                d.put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(s.required)))
            }
            arr.put(d)
        }
        return JSONArray().put(JSONObject().put("functionDeclarations", arr))
    }

    /** Katı doğrulama: bilinmeyen/eksik/yanlış tipli argüman → hata metni. */
    fun validate(s: ToolSpec, args: JSONObject): String? {
        for (r in s.required) if (!args.has(r)) return "Eksik argüman: $r"
        for (k in args.keys()) {
            val p = s.params[k] ?: return "Bilinmeyen argüman: $k"
            val v = args.get(k)
            when (p.type) {
                "string" -> {
                    if (v !is String) return "$k metin olmalı"
                    if (v.length > p.maxLen) return "$k çok uzun"
                    if (p.enum != null && v !in p.enum) return "$k geçersiz değer: $v"
                }
                "integer" -> {
                    if (v !is Number) return "$k sayı olmalı"
                    if (p.min != null && v.toDouble() < p.min) return "$k en az ${p.min.toInt()} olmalı"
                    if (p.max != null && v.toDouble() > p.max) return "$k en fazla ${p.max.toInt()} olmalı"
                }
            }
        }
        return null
    }

    suspend fun execute(name: String, a: JSONObject, ctx: ToolContext): JSONObject = when (name) {
        "open_app" -> phone.launchApp(a.getString("app_name"))
        "list_apps" -> phone.appsJson(a.optString("query").ifEmpty { null })
        "open_settings" -> phone.openSettings(a.getString("page"))
        "get_battery" -> phone.batteryJson()
        "get_device_info" -> phone.deviceJson()
        "get_storage" -> phone.storageJson()
        "get_connectivity" -> phone.connectivityJson()
        "set_brightness" -> phone.setBrightness(a.getInt("percent"))
        "set_volume" -> phone.setVolume(a.getString("stream"), a.getInt("percent"))
        "toggle_flashlight" -> phone.setTorch(a.getString("state") == "on")
        "open_url" -> phone.openUrl(a.getString("url"))
        "web_search" -> runCatching { phone.ok("Arama tamamlandı.").put("result", ctx.search(a.getString("query"))) }
            .getOrElse { phone.fail("Web araştırması başarısız: ${it.message}") }
        "create_file" -> FileUtil.create(appCtx, a.getString("file_name"), a.getString("content"))
        "remember" -> {
            if (!ctx.memoryEnabled) phone.fail("Hafıza kapalı.")
            else ctx.remember(a.getString("fact"))?.let { phone.fail(it) } ?: phone.ok("Hafızaya kaydedildi.")
        }
        else -> phone.fail("Bilinmeyen araç: $name")
    }
}
