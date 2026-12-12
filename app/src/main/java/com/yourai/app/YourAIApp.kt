package com.yourai.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.yourai.app.agent.ToolRegistry
import com.yourai.app.ai.AiProvider
import com.yourai.app.ai.GeminiProvider
import com.yourai.app.core.SecureStore
import com.yourai.app.core.SettingsRepo
import com.yourai.app.data.AppDb
import com.yourai.app.phone.PhoneController
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(ctx: Context) {
    val secure = SecureStore(ctx)
    val settings = SettingsRepo(ctx)
    val db: AppDb = Room.databaseBuilder(ctx, AppDb::class.java, "yourai.db").fallbackToDestructiveMigration().build()
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()
    val provider: AiProvider = GeminiProvider(http)
    val auth = com.yourai.app.core.AuthManager(ctx)
    val phone = PhoneController(ctx)
    val tools = ToolRegistry(phone, ctx)
}

class YourAIApp : Application() {
    lateinit var container: AppContainer
    override fun onCreate() { super.onCreate(); container = AppContainer(this) }
}
