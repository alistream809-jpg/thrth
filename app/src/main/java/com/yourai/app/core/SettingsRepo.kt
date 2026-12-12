package com.yourai.app.core

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("yourai_settings")

data class AppSettings(
    val userName: String = "",
    val onboarded: Boolean = false,
    val model: String = "gemini-2.5-flash",
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048,
    val memoryEnabled: Boolean = true,
    val ttsEnabled: Boolean = false,
    val ttsRate: Float = 1f,
    val voiceLang: String = "",
    val authSkipped: Boolean = false,
)

object K {
    val NAME = stringPreferencesKey("name")
    val ONBOARDED = booleanPreferencesKey("onboarded")
    val MODEL = stringPreferencesKey("model")
    val TEMP = floatPreferencesKey("temp")
    val MAXTOK = intPreferencesKey("max_tokens")
    val MEMORY = booleanPreferencesKey("memory")
    val TTS = booleanPreferencesKey("tts")
    val TTS_RATE = floatPreferencesKey("tts_rate")
    val LANG = stringPreferencesKey("voice_lang")
    val AUTH_SKIP = booleanPreferencesKey("auth_skip")
}

class SettingsRepo(private val ctx: Context) {
    val flow: Flow<AppSettings> = ctx.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            userName = p[K.NAME] ?: d.userName,
            onboarded = p[K.ONBOARDED] ?: d.onboarded,
            model = p[K.MODEL] ?: d.model,
            temperature = p[K.TEMP] ?: d.temperature,
            maxTokens = p[K.MAXTOK] ?: d.maxTokens,
            memoryEnabled = p[K.MEMORY] ?: d.memoryEnabled,
            ttsEnabled = p[K.TTS] ?: d.ttsEnabled,
            ttsRate = p[K.TTS_RATE] ?: d.ttsRate,
            voiceLang = p[K.LANG] ?: d.voiceLang,
            authSkipped = p[K.AUTH_SKIP] ?: d.authSkipped,
        )
    }

    suspend fun edit(block: (MutablePreferences) -> Unit) { ctx.dataStore.edit { block(it) } }
    suspend fun clearAll() { ctx.dataStore.edit { it.clear() } }
}
