package com.yourai.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yourai.app.ui.screens.*
import com.yourai.app.ui.theme.YourAITheme
import com.yourai.app.vm.ChatViewModel
import com.yourai.app.vm.MainViewModel
import com.yourai.app.vm.StudioViewModel
import androidx.media3.common.util.UnstableApi

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { YourAITheme { AppNav() } }
    }
}

private fun NavHostController.go(route: String) = navigate(route) { launchSingleTop = true }

@OptIn(UnstableApi::class)
@Composable
fun AppNav() {
    val nav = rememberNavController()
    val main: MainViewModel = viewModel()
    val chat: ChatViewModel = viewModel()
    val studio: StudioViewModel = viewModel()
    val back: () -> Unit = { nav.popBackStack() }
    fun toMain() { nav.navigate("main") { popUpTo(0) { inclusive = true } } }

    NavHost(
        nav, startDestination = "splash",
        enterTransition = { fadeIn(tween(280)) + slideInHorizontally(tween(280)) { it / 14 } },
        exitTransition = { fadeOut(tween(200)) },
        popEnterTransition = { fadeIn(tween(280)) },
        popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(280)) { it / 14 } },
    ) {
        composable("splash") { SplashScreen(main) { dest -> nav.navigate(dest) { popUpTo("splash") { inclusive = true } } } }
        composable("onboarding") { OnboardingScreen(main) { nav.navigate("auth") { popUpTo("onboarding") { inclusive = true } } } }
        composable("auth") { AuthScreen(main) { nav.navigate(if (main.hasKey) "main" else "apikey") { popUpTo("auth") { inclusive = true } } } }
        composable("apikey") { ApiKeyScreen(main, onConnected = { nav.navigate("connection") { popUpTo("apikey") { inclusive = true } } }, onBack = if (nav.previousBackStackEntry != null) back else null) }
        composable("connection") { ConnectionScreen(main, onContinue = { toMain() }, onReplace = { nav.navigate("apikey") { popUpTo("connection") { inclusive = true } } }, onBack = if (nav.previousBackStackEntry != null) back else null) }
        composable("main") { MainScreen(main, chat) { nav.go(it) } }
        composable("history") { HistoryScreen(chat, back, onOpen = { nav.popBackStack() }) }
        composable("control") { ControlCenterScreen(main, back) { nav.go(it) } }
        composable("permissions") { PermissionsScreen(main, back) }
        composable("memory") { MemoryScreen(main, back) }
        composable("voice") { VoiceSettingsScreen(main, chat, back) }
        composable("model") { ModelSettingsScreen(main, chat, back) }
        composable("settings") { SettingsScreen(main, chat, back, { nav.go(it) }, onReset = { nav.navigate("onboarding") { popUpTo(0) { inclusive = true } } }, onSignedOut = { nav.navigate("auth") { popUpTo(0) { inclusive = true } } }) }
        composable("studio") { StudioScreen(back) { nav.go(it) } }
        composable("photo") { PhotoEditorScreen(studio, back) }
        composable("video") { VideoEditorScreen(studio, back) }
        composable("preview") { HtmlPreviewScreen(chat, back) }
        composable("about") { AboutScreen(back) { nav.go(it) } }
        composable("privacy") { LegalScreen("Gizlilik politikası", PRIVACY_TEXT, back) }
        composable("terms") { LegalScreen("Kullanım şartları", TERMS_TEXT, back) }
    }
}
