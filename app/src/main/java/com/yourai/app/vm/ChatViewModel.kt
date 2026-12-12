package com.yourai.app.vm

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yourai.app.YourAIApp
import com.yourai.app.agent.AgentRunner
import com.yourai.app.agent.ToolContext
import com.yourai.app.ai.AiException
import com.yourai.app.ai.Usage
import com.yourai.app.core.AppSettings
import com.yourai.app.data.ConversationEntity
import com.yourai.app.data.MemoryEntity
import com.yourai.app.data.MessageEntity
import com.yourai.app.voice.VoiceController
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

enum class OrbState { IDLE, LISTENING, THINKING, RESPONDING, ERROR }

data class StepUi(val title: String, val ok: Boolean, val detail: String, val filePath: String? = null)
class Attachment(val name: String, val mime: String, val bytes: ByteArray)
data class ChatMsg(
    val id: Long, val role: String, val text: String,
    val steps: List<StepUi> = emptyList(), val attachment: Attachment? = null,
)
class PendingConfirm(val description: String, val deferred: CompletableDeferred<Boolean>)

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as YourAIApp).container
    private val dao = c.db.dao()
    private val runner = AgentRunner(c.provider, c.tools)
    val voice = VoiceController(app)

    val messages = mutableStateListOf<ChatMsg>()
    val conversations = dao.conversations().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var orb by mutableStateOf(OrbState.IDLE); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var pending by mutableStateOf<PendingConfirm?>(null); private set
    var usage by mutableStateOf<Usage?>(null); private set
    var listening by mutableStateOf(false); private set
    var partial by mutableStateOf(""); private set
    var level by mutableFloatStateOf(0f); private set
    var attachment by mutableStateOf<Attachment?>(null)
    var previewPath by mutableStateOf<String?>(null)
    var summarizing by mutableStateOf<Long?>(null); private set

    private var cur = AppSettings()
    private var convId = 0L
    private var nextId = 1L
    private var job: Job? = null

    init { viewModelScope.launch { c.settings.flow.collect { cur = it } } }

    // ---------- Gönderme ----------
    fun send(text: String) {
        val t = text.trim()
        val att = attachment
        if (busy || (t.isEmpty() && att == null)) return
        val key = c.secure.getApiKey()
        if (key == null) { fail("API anahtarı bulunamadı. Ayarlardan yeniden bağlanın."); return }
        attachment = null
        job = viewModelScope.launch {
            busy = true; error = null; orb = OrbState.THINKING
            var idx = -1
            var saved = false
            val steps = mutableListOf<StepUi>()
            try {
                val s = cur
                val mems = if (s.memoryEnabled) dao.memories() else emptyList()
                val sums = dao.recentSummaries().mapNotNull { it.summary }
                if (convId == 0L) {
                    convId = dao.insertConversation(
                        ConversationEntity(title = t.ifEmpty { att?.name ?: "Yeni sohbet" }.take(48), updatedAt = now())
                    )
                }
                val history = messages.filter { it.text.isNotBlank() }.takeLast(30)
                val shownUser = t.ifEmpty { "(ek gönderildi: ${att?.name})" }
                messages += ChatMsg(nextId++, "user", shownUser, attachment = att)
                dao.insertMessage(MessageEntity(convId = convId, role = "user", text = shownUser, ts = now()))
                messages += ChatMsg(nextId++, "assistant", "")
                idx = messages.lastIndex

                val contents = JSONArray()
                history.forEach { contents.put(textContent(if (it.role == "user") "user" else "model", it.text)) }
                contents.put(userContent(t, att))

                val tctx = ToolContext(
                    search = { q -> c.provider.generate(key, s.model, q, grounded = true) },
                    remember = { fact -> rememberFact(fact, s) },
                    memoryEnabled = s.memoryEnabled,
                )
                val answer = runner.run(
                    key, s.model, systemPrompt(s, mems.map { it.text }, sums), contents, s.temperature, s.maxTokens, tctx,
                    onText = { txt -> orb = OrbState.RESPONDING; messages[idx] = messages[idx].copy(text = txt) },
                    onStep = { st ->
                        steps += StepUi(st.title, st.ok, st.detail, st.filePath)
                        messages[idx] = messages[idx].copy(steps = steps.toList())
                    },
                    onUsage = { usage = it },
                    confirm = { askConfirm(it) },
                )
                messages[idx] = messages[idx].copy(text = answer, steps = steps.toList())
                persistAssistant(answer, steps); saved = true
                touchConversation()
                if (s.ttsEnabled) voice.speak(answer, s.ttsRate, s.voiceLang)
                orb = OrbState.IDLE
            } catch (e: CancellationException) {
                orb = OrbState.IDLE; throw e
            } catch (e: AiException) {
                fail(e.message ?: "Bilinmeyen hata")
            } catch (e: Exception) {
                fail("Beklenmeyen hata: ${e.javaClass.simpleName}")
            } finally {
                withContext(NonCancellable) {
                    if (!saved && idx in messages.indices) {
                        val m = messages[idx]
                        if (m.text.isBlank() && m.steps.isEmpty()) messages.removeAt(idx)
                        else persistAssistant(m.text.ifBlank { "(işlem yapıldı)" }, steps)
                    }
                    pending?.deferred?.complete(false); pending = null; busy = false
                }
            }
        }
    }

    fun stop() { job?.cancel(); voice.stopSpeaking(); voice.cancelListening(); listening = false; partial = "" }

    fun resolve(ok: Boolean) { pending?.deferred?.complete(ok) }

    private suspend fun askConfirm(desc: String): Boolean {
        val d = CompletableDeferred<Boolean>()
        pending = PendingConfirm(desc, d)
        return try { d.await() } finally { pending = null }
    }

    private suspend fun rememberFact(fact: String, s: AppSettings): String? {
        val f = fact.trim()
        if (f.isEmpty()) return "Boş bilgi kaydedilemez."
        if (Regex("\\d{13,19}").containsMatchIn(f.replace(" ", "").replace("-", "")) ||
            Regex("(şifre|parola|password|cvv|iban)", RegexOption.IGNORE_CASE).containsMatchIn(f)
        ) return "Hassas görünen bilgi (şifre/kart/IBAN) hafızaya kaydedilmez."
        dao.insertMemory(MemoryEntity(text = f.take(300), ts = now()))
        return null
    }

    // ---------- Sohbet yönetimi ----------
    fun newChat() { stop(); messages.clear(); convId = 0; error = null; usage = null; orb = OrbState.IDLE }

    fun loadConversation(id: Long) {
        stop(); messages.clear(); error = null
        viewModelScope.launch {
            convId = id
            dao.messages(id).forEach { m ->
                messages += ChatMsg(nextId++, m.role, m.text, steps = parseSteps(m.steps))
            }
        }
    }

    fun deleteConversation(id: Long) { viewModelScope.launch { dao.deleteConversation(id); if (id == convId) newChat() } }
    fun deleteAllConversations() { viewModelScope.launch { dao.deleteAllConversations(); newChat() } }

    fun summarize(id: Long) {
        val key = c.secure.getApiKey() ?: return fail("API anahtarı bulunamadı.")
        if (summarizing != null) return
        summarizing = id
        viewModelScope.launch {
            try {
                val msgs = dao.messages(id)
                if (msgs.size < 2) { fail("Özetlemek için sohbet çok kısa."); return@launch }
                val transcript = msgs.joinToString("\n") { "${if (it.role == "user") "Kullanıcı" else "Asistan"}: ${it.text.take(600)}" }.take(12000)
                val sum = c.provider.generate(
                    key, cur.model,
                    "Aşağıdaki sohbeti kullanıcının dilinde 3-4 cümleyle özetle. Şifre, kart numarası gibi hassas verileri dahil etme.\n\n$transcript"
                )
                dao.conversation(id)?.let { dao.updateConversation(it.copy(summary = sum.trim())) }
            } catch (e: CancellationException) { throw e
            } catch (e: AiException) { fail(e.message ?: "Özet oluşturulamadı.")
            } catch (e: Exception) { fail("Özet oluşturulamadı.")
            } finally { summarizing = null }
        }
    }

    private suspend fun persistAssistant(text: String, steps: List<StepUi>) {
        val arr = JSONArray(); steps.forEach { arr.put(JSONObject().put("t", it.title).put("ok", it.ok).put("d", it.detail).put("f", it.filePath ?: "")) }
        dao.insertMessage(MessageEntity(convId = convId, role = "assistant", text = text, steps = if (steps.isEmpty()) null else arr.toString(), ts = now()))
    }

    private suspend fun touchConversation() { dao.conversation(convId)?.let { dao.updateConversation(it.copy(updatedAt = now())) } }

    private fun parseSteps(s: String?): List<StepUi> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).map { val o = a.getJSONObject(it); StepUi(o.getString("t"), o.getBoolean("ok"), o.getString("d"), o.optString("f").ifEmpty { null }) }
    }.getOrDefault(emptyList())

    // ---------- Ek dosya ----------
    fun attach(uri: Uri) {
        viewModelScope.launch {
            try {
                val cr = getApplication<Application>().contentResolver
                val mime = cr.getType(uri) ?: "application/octet-stream"
                if (!(mime.startsWith("image/") || mime == "application/pdf" || mime.startsWith("text/"))) {
                    fail("Desteklenen ekler: resim, PDF, metin dosyası."); return@launch
                }
                val (name, bytes) = withContext(Dispatchers.IO) {
                    var n = "ek"
                    cr.query(uri, null, null, null, null)?.use { cur ->
                        val i = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (cur.moveToFirst() && i >= 0) n = cur.getString(i)
                    }
                    n to (cr.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0))
                }
                if (bytes.isEmpty()) fail("Dosya okunamadı.")
                else if (bytes.size > 15 * 1024 * 1024) fail("Dosya 15 MB sınırını aşıyor.")
                else attachment = Attachment(name, mime, bytes)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { fail("Dosya okunamadı.") }
        }
    }

    // ---------- Ses ----------
    fun startListening() {
        if (busy || listening) return
        voice.stopSpeaking(); listening = true; partial = ""; orb = OrbState.LISTENING
        voice.listen(
            cur.voiceLang,
            onPartial = { partial = it },
            onResult = { listening = false; partial = ""; orb = OrbState.IDLE; send(it) },
            onError = { listening = false; partial = ""; fail(it) },
            onRms = { level = it },
        )
    }
    fun stopListening() { voice.stopListening() }

    fun testVoice() { voice.speak("Merhaba, ben YourAI. Sesli yanıtlar böyle duyulacak.", cur.ttsRate, cur.voiceLang) }

    // ---------- Yardımcılar ----------
    fun fail(msg: String) {
        error = msg; orb = OrbState.ERROR
        viewModelScope.launch { delay(4000); if (orb == OrbState.ERROR) orb = OrbState.IDLE }
    }

    private fun now() = System.currentTimeMillis()

    private fun textContent(role: String, text: String) =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))

    private fun userContent(t: String, att: Attachment?): JSONObject {
        val parts = JSONArray()
        if (att != null) parts.put(
            JSONObject().put("inline_data", JSONObject().put("mime_type", att.mime)
                .put("data", Base64.encodeToString(att.bytes, Base64.NO_WRAP)))
        )
        parts.put(JSONObject().put("text", t.ifEmpty { "Bu ekteki içeriği analiz et ve özetle." }))
        return JSONObject().put("role", "user").put("parts", parts)
    }

    private fun systemPrompt(s: AppSettings, memories: List<String>, summaries: List<String>): String = buildString {
        appendLine("Sen YourAI'sin: her alanda yardımcı, güçlü bir yapay zekâ asistanısın. Kod yazma, HTML/web sayfası ve dosya hazırlama, araştırma, yazı, çeviri, matematik, analiz, fotoğraf/video fikirleri ve telefon yönetimi dahil her konuda yardım edersin. Kullanıcının yazdığı dilde, net ve eksiksiz yanıt ver.")
        if (s.userName.isNotBlank()) appendLine("Kullanıcının adı: ${s.userName}.")
        appendLine("Şu anki tarih/saat: ${DateFormat.getDateTimeInstance().format(Date())}.")
        appendLine()
        appendLine("KURALLAR:")
        appendLine("- Kod veya sayfa istendiğinde tam, çalışır ve düzenli içerik üret. Dosya istenirse create_file aracıyla dosyayı oluştur (HTML için tek dosya, satır içi CSS/JS). Sonra ne yaptığını kısaca açıkla.")
        appendLine("- Güncel bilgi gerektiren sorularda web_search aracını kullan; başarısız olursa internete erişemediğini söyle.")
        appendLine("- Fotoğraf/video düzenleme için kullanıcıyı ana ekrandaki Stüdyo simgesine yönlendir; sohbete eklenen görselleri doğrudan analiz edebilirsin.")
        appendLine("- Telefon işlemleri için YALNIZCA sağlanan araçları kullan. Araç yoksa veya Android izin vermiyorsa bunu açıkça söyle ve en yakın alternatifi sun.")
        appendLine("- Bir işlemin başarılı olduğunu yalnızca araç sonucu ok=true ise söyle. Başarısızsa nedenini dürüstçe aktar. Asla başarı uydurma.")
        appendLine("- Wi-Fi, Bluetooth, uçak modu, mobil veri doğrudan açılıp kapatılamaz; ilgili ayar sayfasını aç. Uygulama kurma/silme ve başka uygulamaların içini kontrol etme yapılamaz.")
        appendLine("- Zararlı yazılım, güvenlik atlatma veya başkalarına zarar verecek içerik üretme.")
        appendLine("- Belirsiz isteklerde tek bir kısa soru sor. Çok adımlı işlerde araçları sırayla çağır, sonunda sonucu açıkla.")
        appendLine("- Kullanıcı kalıcı bir tercih paylaşırsa remember aracıyla kaydetmeyi öner. Şifre, kart, kimlik gibi hassas bilgileri asla kaydetme.")
        if (memories.isNotEmpty()) {
            appendLine(); appendLine("KULLANICI HAFIZASI:")
            memories.take(40).forEach { appendLine("- $it") }
        }
        if (summaries.isNotEmpty()) {
            appendLine(); appendLine("ÖNCEKİ SOHBET ÖZETLERİ:")
            summaries.forEach { appendLine("- $it") }
        }
    }

    override fun onCleared() { voice.release(); super.onCleared() }
}
