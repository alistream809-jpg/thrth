package com.yourai.app.vm

import android.app.Application
import androidx.compose.runtime.*
import androidx.datastore.preferences.core.MutablePreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yourai.app.YourAIApp
import com.yourai.app.ai.AiException
import com.yourai.app.core.AppSettings
import com.yourai.app.core.K
import com.yourai.app.data.MemoryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface Conn {
    data object Disconnected : Conn
    data object Checking : Conn
    data object Connected : Conn
    data class Error(val msg: String) : Conn
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val c = (app as YourAIApp).container
    private val dao = c.db.dao()

    val settings = c.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val memories = dao.memoriesFlow().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var conn by mutableStateOf<Conn>(Conn.Disconnected); private set
    var models by mutableStateOf<List<String>>(emptyList()); private set
    var hasKey by mutableStateOf(c.secure.hasKey()); private set

    init { c.secure.getApiKey()?.let { validate(it, save = false) } }

    fun connect(key: String) = validate(key.trim(), save = true)

    private fun validate(key: String, save: Boolean) {
        if (key.isBlank()) { conn = Conn.Error("API anahtarını girin."); return }
        conn = Conn.Checking
        viewModelScope.launch {
            try {
                val list = c.provider.validateKey(key)
                if (list.isEmpty()) { conn = Conn.Error("Bu anahtarla kullanılabilir Gemini modeli bulunamadı."); return@launch }
                if (save) { c.secure.saveApiKey(key); hasKey = true }
                models = list
                val cur = settings.value.model
                if (cur !in list) c.settings.edit { it[K.MODEL] = list.first() }
                conn = Conn.Connected
            } catch (e: CancellationException) { throw e
            } catch (e: AiException) { conn = Conn.Error(e.message ?: "Doğrulama başarısız.")
            } catch (e: Exception) { conn = Conn.Error("Doğrulama sırasında beklenmeyen hata.") }
        }
    }

    fun refreshModels() { c.secure.getApiKey()?.let { validate(it, save = false) } }

    fun disconnect() { c.secure.clear(); hasKey = false; models = emptyList(); conn = Conn.Disconnected }

    fun edit(block: (MutablePreferences) -> Unit) { viewModelScope.launch { c.settings.edit(block) } }

    fun addMemory(text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        viewModelScope.launch {
            dao.insertMemory(MemoryEntity(text = t.take(300), ts = System.currentTimeMillis()))
        }
    }
    fun deleteMemory(id: Long) { viewModelScope.launch { dao.deleteMemory(id) } }
    fun clearMemories() { viewModelScope.launch { dao.deleteAllMemories() } }

    fun resetEverything(onDone: () -> Unit) {
        viewModelScope.launch {
            dao.deleteAllConversations(); dao.deleteAllMemories(); c.settings.clearAll(); c.auth.signOut(); disconnect(); onDone()
        }
    }
}
