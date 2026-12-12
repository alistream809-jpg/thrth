package com.yourai.app.ai

import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

data class Usage(val prompt: Int, val output: Int, val total: Int)

data class ChatRequest(
    val apiKey: String,
    val model: String,
    val system: String,
    val contents: JSONArray,
    val tools: JSONArray?,
    val temperature: Float,
    val maxTokens: Int,
)

data class Chunk(
    val text: String = "",
    val parts: List<JSONObject> = emptyList(),
    val usage: Usage? = null,
    val blockedReason: String? = null,
)

class AiException(message: String, val code: Int = 0) : Exception(message)

/** Yeni sağlayıcılar (OpenAI, Anthropic...) bu arayüzü uygulayarak eklenir. */
interface AiProvider {
    val name: String
    /** Anahtarı doğrular ve kullanılabilir model adlarını döndürür. Hata → AiException. */
    suspend fun validateKey(key: String): List<String>
    fun stream(r: ChatRequest): Flow<Chunk>
    suspend fun generate(key: String, model: String, prompt: String, grounded: Boolean = false): String
    /** Görsel/video gibi ekleriyle birlikte metin üretir (analiz, öneri). */
    suspend fun generateWithMedia(key: String, model: String, prompt: String, media: List<Pair<String, ByteArray>>): String
    /** Üretken görsel düzenleme: (mime, bayt) döner. */
    suspend fun editImage(key: String, prompt: String, mime: String, bytes: ByteArray): Pair<String, ByteArray>
}
