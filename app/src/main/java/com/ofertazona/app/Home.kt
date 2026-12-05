package com.ofertazona.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private val Red = Color(0xFFFF1A1A)
private val DarkRed = Color(0xFF4A0000)
private val Gold = Color(0xFFD4AF37)

@Composable
fun SplashScreen(onDone: () -> Unit) {
    val sc = remember { Animatable(0.7f) }
    val alpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val inf = rememberInfiniteTransition(label = "pulse")
    val pulse by inf.animateFloat(
        initialValue = 0.95f, targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseValue"
    )

    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(600)) }
        launch { sc.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow)) }
        delay(600)
        textAlpha.animateTo(1f, tween(600))
        delay(900)
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(DarkRed, Color.Black))),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(340.dp)
                .scale(pulse)
                .alpha(alpha.value * 0.4f)
                .background(Brush.radialGradient(listOf(Red, Color.Transparent)), CircleShape)
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painterResource(R.drawable.logo_app), null,
                Modifier
                    .size(230.dp)
                    .scale(sc.value)
                    .alpha(alpha.value)
            )
            Spacer(Modifier.height(22.dp))
            Text(
                "✦ OFERTAZONA ✦",
                color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black,
                letterSpacing = 3.sp, modifier = Modifier.alpha(textAlpha.value)
            )
        }
    }
}

@Composable
fun HomeScreen(state: AppState, onShop: (Shop) -> Unit, onAdmin: (token: String, code: String) -> Unit) {
    val ctx = LocalContext.current
    var showCode by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF2A0000), Color.Black, Color(0xFF1A0000))))
            // toque duplo com 4 dedos = abre o campo do código (não consome o evento)
            .pointerInput(Unit) {
                var lastTap = 0L
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var maxPointers = 1
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        maxPointers = maxOf(maxPointers, ev.changes.count { it.pressed })
                    } while (ev.changes.any { it.pressed })
                    if (maxPointers >= 4) {
                        val now = System.currentTimeMillis()
                        if (now - lastTap < 900) {
                            lastTap = 0L
                            showCode = true
                        } else lastTap = now
                    }
                }
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
                NetPill(state.net.kind, state.syncing) { showSettings = true }
            }
            AnimatedVisibility(visible, enter = fadeIn(tween(600))) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(140.dp)
                            .border(1.5.dp, Brush.sweepGradient(listOf(Gold, Color.Transparent, Gold, Color.Transparent, Gold)), CircleShape)
                    )
                    Image(painterResource(R.drawable.logo_app), null, Modifier.size(126.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "✦ OFERTAZONA ✦", color = Color.White, fontSize = 24.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 2.sp
                )
            }
            Text(
                "VIP", color = Color(0xFF1A1A1A), fontSize = 10.sp, fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .background(Brush.horizontalGradient(listOf(Gold, Color(0xFFFFF2B0), Gold)), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 3.dp)
            )
            Text(
                "Escolha a loja e aproveite as melhores ofertas",
                color = Color(0xFFFFB3B3), fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp, bottom = 24.dp)
            )
            Shop.values().forEachIndexed { i, shop ->
                AnimatedVisibility(
                    visible,
                    enter = slideInVertically(tween(500, delayMillis = 150 + i * 120)) { it / 3 } +
                            fadeIn(tween(500, delayMillis = 150 + i * 120))
                ) {
                    ShopButton(shop, state.products.count { it.shop == shop.name }) { onShop(shop) }
                }
                Spacer(Modifier.height(14.dp))
            }
        }

        // botão do WhatsApp: redondo, pequeno, no canto inferior direito
        WhatsAppButton(
            Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp)
        ) { openUrl(ctx, WHATSAPP_LINK) }
    }

    if (showSettings) SettingsDialog(state) { showSettings = false }
    if (showCode) {
        CodeDialog(onDismiss = { showCode = false }) { token, code ->
            showCode = false
            onAdmin(token, code)
        }
    }
}

/** Indicador de conexão (Wi-Fi / dados / sem conexão). Toque abre os ajustes. */
@Composable
fun NetPill(kind: NetMonitor.Kind, syncing: Boolean, onClick: () -> Unit) {
    val (label, color, icon) = when (kind) {
        NetMonitor.Kind.WIFI -> Triple("Wi-Fi", Color(0xFF3DDC84), Icons.Filled.Wifi)
        NetMonitor.Kind.MOBILE -> Triple("Dados móveis", Color(0xFFFFB84D), Icons.Filled.SignalCellularAlt)
        NetMonitor.Kind.NONE -> Triple("Sem conexão", Color(0xFFFF6B6B), Icons.Filled.WifiOff)
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x26FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (syncing) {
            CircularProgressIndicator(Modifier.size(14.dp), color = color, strokeWidth = 2.dp)
        } else {
            Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(if (syncing) "Atualizando…" else label, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
fun SettingsDialog(state: AppState, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val kind = state.net.kind
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Conexão e avisos") },
        text = {
            Column {
                Text(
                    when (kind) {
                        NetMonitor.Kind.WIFI -> "Conectado via Wi-Fi"
                        NetMonitor.Kind.MOBILE -> "Conectado via dados móveis"
                        NetMonitor.Kind.NONE -> "Sem conexão. Você vê as últimas ofertas salvas."
                    },
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Atualizar só no Wi-Fi", fontWeight = FontWeight.Bold)
                        Text("Economiza seu plano de dados", fontSize = 12.sp, color = Color(0xFFAAAAAA))
                    }
                    Switch(checked = state.wifiOnly, onCheckedChange = { state.updateWifiOnly(it) })
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { scope.launch { state.sync() } },
                    enabled = state.canSync() && !state.syncing,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (state.syncing) "Atualizando…" else "Atualizar ofertas agora") }
                if (state.syncFailed) {
                    Text(
                        "Não deu para atualizar agora. Tentaremos de novo.",
                        color = Color(0xFFFF8A8A), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Fechar") } }
    )
}

/**
 * Botão da loja. Animação suave: ao tocar ele afunda de leve (mola) e a borda
 * acende devagar na cor da loja; ao soltar volta ao normal e abre a loja.
 */
@Composable
fun ShopButton(shop: Shop, count: Int, onDone: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val sc by animateFloatAsState(
        if (pressed) 0.97f else 1f, spring(dampingRatio = 0.8f, stiffness = 380f), label = "shopScale"
    )
    val glow by animateFloatAsState(if (pressed) 1f else 0f, tween(260), label = "shopGlow")
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(22.dp)
    val led = shop.led

    Row(
        Modifier
            .fillMaxWidth()
            .height(90.dp)
            .scale(sc)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(led.copy(alpha = 0.20f + 0.12f * glow), Color(0xFF141414))))
            .border(1.5.dp, led.copy(alpha = 0.30f + 0.55f * glow), shape)
            .clickable(interactionSource = source, indication = null) {
                scope.launch {
                    delay(140)
                    onDone()
                }
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painterResource(shop.icon), shop.label,
            Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(16.dp))
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(shop.label, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(
                when (count) {
                    0 -> "Nenhuma oferta ainda"
                    1 -> "1 oferta"
                    else -> "$count ofertas"
                },
                color = Color(0xFFAAAAAA), fontSize = 13.sp
            )
        }
        Icon(Icons.Filled.ChevronRight, null, tint = led, modifier = Modifier.size(30.dp))
    }
}

@Composable
fun WhatsAppButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Image(
        painterResource(R.drawable.ic_whatsapp), "Grupo do WhatsApp",
        modifier
            .size(46.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    )
}

@Composable
fun CodeDialog(onDismiss: () -> Unit, onSuccess: (token: String, code: String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (code.isBlank() || loading) return
        if (!Cfg.configured) {
            error = "Servidor não configurado. Veja o LEIA-ME."
            return
        }
        loading = true
        scope.launch {
            try {
                val token = withContext(Dispatchers.IO) { Api.signIn(code) }
                onSuccess(token, code)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                error = if (e.message?.contains("TOO_MANY") == true) "Muitas tentativas. Aguarde um pouco."
                else "Código incorreto"
            } catch (_: IOException) {
                error = "Sem internet. Conecte-se e tente de novo."
            } catch (_: Exception) {
                error = "Não foi possível entrar."
            }
            loading = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Acesso restrito") },
        text = {
            Column {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; error = null },
                    singleLine = true,
                    label = { Text("Código") },
                    isError = error != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = !loading) { Text(if (loading) "Entrando…" else "Entrar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } }
    )
}
