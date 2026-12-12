package com.yourai.app.agent

import com.yourai.app.ai.*
import org.json.JSONArray
import org.json.JSONObject

data class StepResult(val title: String, val ok: Boolean, val detail: String, val filePath: String? = null)

/** Mesaj → model → (araç çağrısı → doğrulama → onay → yürütme → sonucu modele geri ver) döngüsü. */
class AgentRunner(private val provider: AiProvider, private val tools: ToolRegistry) {

    suspend fun run(
        key: String, model: String, system: String, contents: JSONArray,
        temperature: Float, maxTokens: Int, tctx: ToolContext,
        onText: (String) -> Unit, onStep: (StepResult) -> Unit, onUsage: (Usage) -> Unit,
        confirm: suspend (String) -> Boolean,
    ): String {
        val shown = StringBuilder()
        repeat(MAX_ROUNDS) {
            val roundText = StringBuilder()
            val calls = mutableListOf<JSONObject>()
            var blocked: String? = null
            var sepPending = shown.isNotEmpty()

            provider.stream(
                ChatRequest(key, model, system, contents, tools.declarations(tctx.memoryEnabled), temperature, maxTokens)
            ).collect { ch ->
                if (ch.text.isNotEmpty()) {
                    if (sepPending) { shown.append("\n\n"); sepPending = false }
                    roundText.append(ch.text); shown.append(ch.text); onText(shown.toString())
                }
                ch.parts.filter { it.has("functionCall") }.forEach { calls += it }
                ch.usage?.let(onUsage)
                if (ch.blockedReason != null) blocked = ch.blockedReason
            }

            if (calls.isEmpty()) {
                if (shown.isBlank()) throw AiException(
                    blocked?.let { "Yanıt güvenlik filtresi nedeniyle engellendi ($it)." } ?: "Model boş yanıt döndürdü. Tekrar deneyin."
                )
                return shown.toString()
            }

            val modelParts = JSONArray()
            if (roundText.isNotBlank()) modelParts.put(JSONObject().put("text", roundText.toString()))
            calls.forEach { modelParts.put(it) }
            contents.put(JSONObject().put("role", "model").put("parts", modelParts))

            val responses = JSONArray()
            for (c in calls) {
                val fc = c.getJSONObject("functionCall")
                val name = fc.getString("name")
                val result = runTool(name, fc.optJSONObject("args") ?: JSONObject(), tctx, onStep, confirm)
                responses.put(JSONObject().put("functionResponse", JSONObject().put("name", name).put("response", result)))
            }
            contents.put(JSONObject().put("role", "user").put("parts", responses))
        }
        throw AiException("İşlem çok fazla adım gerektirdi; güvenlik için durduruldu.")
    }

    private suspend fun runTool(
        name: String, args: JSONObject, ctx: ToolContext, onStep: (StepResult) -> Unit, confirm: suspend (String) -> Boolean,
    ): JSONObject {
        val spec = tools.spec(name)
            ?: return JSONObject().put("ok", false).put("message", "Bilinmeyen araç: $name").also { onStep(StepResult(name, false, "Geçersiz araç reddedildi")) }
        val title = spec.describe(args)
        tools.validate(spec, args)?.let { err ->
            onStep(StepResult(title, false, "Doğrulama hatası: $err"))
            return JSONObject().put("ok", false).put("message", "Geçersiz argüman: $err")
        }
        if (spec.confirm && !confirm(title)) {
            onStep(StepResult(title, false, "Kullanıcı reddetti"))
            return JSONObject().put("ok", false).put("message", "Kullanıcı bu işlemi onaylamadı.")
        }
        val result = try { tools.execute(name, args, ctx) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { JSONObject().put("ok", false).put("message", "Araç hatası: ${e.javaClass.simpleName}") }
        onStep(StepResult(title, result.optBoolean("ok"), result.optString("message").take(160), result.optString("file_path").ifEmpty { null }))
        return result
    }

    private companion object { const val MAX_ROUNDS = 6 }
}
