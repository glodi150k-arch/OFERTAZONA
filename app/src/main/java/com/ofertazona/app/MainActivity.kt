package com.ofertazona.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Splash : Screen
    data object Home : Screen
    data class Store(val shop: Shop) : Screen
    data class Admin(val token: String, val code: String) : Screen
}

class MainActivity : ComponentActivity() {
    private lateinit var state: AppState
    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val ctx = applicationContext
        Notifier.ensureChannel(ctx)
        state = AppState(ProductRepo(ctx), NetMonitor(ctx), ctx)
        readIntent(intent)

        // checagem periódica em segundo plano (avisa mesmo com o app fechado)
        Scheduler.schedule(ctx, state.wifiOnly)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)

        // com o app aberto: sincroniza ao entrar, ao voltar a conexão e a cada 30 s
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { snapshotFlow { state.canSync() }.collect { if (it) state.sync() } }
                launch {
                    while (true) {
                        delay(45_000)
                        if (state.canSync()) state.sync()
                    }
                }
            }
        }
        setContent { App(state) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(i: Intent?) {
        val shop = i?.getStringExtra("shop") ?: return
        i.removeExtra("shop")
        state.openShop = shopOf(shop)
    }
}

@Composable
fun App(state: AppState) {
    var screen by remember { mutableStateOf<Screen>(Screen.Splash) }

    // toque na notificação -> abre direto a loja do produto
    LaunchedEffect(state.openShop, screen) {
        val s = state.openShop
        if (s != null && screen !is Screen.Splash) {
            screen = Screen.Store(s)
            state.openShop = null
        }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        BackHandler(enabled = screen is Screen.Store || screen is Screen.Admin) {
            screen = Screen.Home
        }
        AnimatedContent(
            targetState = screen,
            transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) },
            label = "nav"
        ) { s ->
            when (s) {
                Screen.Splash -> SplashScreen { screen = Screen.Home }
                Screen.Home -> HomeScreen(
                    state = state,
                    onShop = { screen = Screen.Store(it) },
                    onAdmin = { token, code -> screen = Screen.Admin(token, code) }
                )
                is Screen.Store -> StoreScreen(shop = s.shop, state = state, onClose = { screen = Screen.Home })
                is Screen.Admin -> AdminScreen(
                    state = state, token0 = s.token, code = s.code, onExit = { screen = Screen.Home }
                )
            }
        }
    }
}
