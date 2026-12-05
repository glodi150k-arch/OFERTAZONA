package com.ofertazona.app

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private val CardBg = Color(0xFF141414)
private val CardBorder = Color(0xFF2A2A2A)

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardBg)
            .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        content()
    }
}

@Composable
fun AdminScreen(state: AppState, token0: String, code: String, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val repo = state.repo
    val scope = rememberCoroutineScope()

    var token by remember { mutableStateOf(token0) }
    var shop by remember { mutableStateOf(Shop.SHOPEE) }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var nTitle by remember { mutableStateOf("") }
    var nBody by remember { mutableStateOf("") }
    var tplTitle by remember { mutableStateOf(repo.templateTitle) }
    var tplBody by remember { mutableStateOf(repo.templateBody) }
    var publishing by remember { mutableStateOf(false) }
    var savingTpl by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Product?>(null) }
    var dmTitle by remember { mutableStateOf("") }
    var dmBody by remember { mutableStateOf("") }
    var sendingDm by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) imageUri = uri
    }

    // busca a mensagem padrão que está salva no servidor
    LaunchedEffect(Unit) {
        try {
            val (t, b) = withContext(Dispatchers.IO) { Api.getTemplates() }
            tplTitle = t; tplBody = b
            repo.cacheTemplates(t, b)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

    /** Roda uma chamada autenticada; se o token expirou, entra de novo com o código e repete. */
    suspend fun <T> auth(block: (String) -> T): T = withContext(Dispatchers.IO) {
        try {
            block(token)
        } catch (e: ApiException) {
            if (e.code == 401 || e.code == 403) {
                token = Api.signIn(code)
                block(token)
            } else throw e
        }
    }

    fun fail(e: Exception, what: String) {
        toast(
            if (e is IOException) "Sem internet. Conecte-se e tente de novo."
            else if (e is ApiException && e.code == 403) "Sem permissão no servidor. Confira as regras (LEIA-ME)."
            else "Não foi possível $what."
        )
    }

    // pré-visualização da notificação que vai chegar nos aparelhos
    val previewTitle = applyTemplate(nTitle.ifBlank { tplTitle }, shop.label, title.ifBlank { "Nome do produto" })
    val previewBody = applyTemplate(nBody.ifBlank { tplBody }, shop.label, title.ifBlank { "Nome do produto" })

    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF2A0000), Color.Black)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MODO ADM", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text("✦ OFERTAZONA ✦", color = Color(0xFFFF6666), fontSize = 13.sp, letterSpacing = 2.sp)
                }
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(Color(0xFFFF1A1A)).clickable(onClick = onExit),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Close, "Sair do ADM", tint = Color.White) }
            }
        }

        item {
            SectionCard("1. Escolha a loja") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Shop.values().forEach { s ->
                        val selected = s == shop
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) s.led.copy(alpha = 0.22f) else Color(0xFF1B1B1B))
                                .border(2.dp, if (selected) s.led else Color(0xFF333333), RoundedCornerShape(16.dp))
                                .clickable { shop = s }
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(painterResource(s.icon), null, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
                            Text(
                                s.label, color = Color.White, fontSize = 11.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard("2. Dados do produto") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1B1B1B))
                        .border(2.dp, shop.led.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .clickable {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (imageUri != null) {
                        AsyncImage(
                            model = imageUri, contentDescription = null,
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.AddPhotoAlternate, null, tint = shop.led, modifier = Modifier.size(44.dp))
                            Text("Toque para escolher a imagem", color = Color(0xFFAAAAAA), fontSize = 13.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = title, onValueChange = { title = it }, label = { Text("Título") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc, onValueChange = { desc = it }, label = { Text("Descrição") },
                    minLines = 3, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = link, onValueChange = { link = it }, label = { Text("Link do produto") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            SectionCard("3. Mensagem da notificação") {
                Text(
                    "Deixe em branco para usar a mensagem padrão. Use {loja} e {titulo} para preencher sozinho.",
                    color = Color(0xFF9A9A9A), fontSize = 12.sp
                )
                OutlinedTextField(
                    value = nTitle, onValueChange = { nTitle = it },
                    label = { Text("Título do aviso") }, placeholder = { Text(tplTitle) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nBody, onValueChange = { nBody = it },
                    label = { Text("Texto do aviso") }, placeholder = { Text(tplBody) },
                    minLines = 2, modifier = Modifier.fillMaxWidth()
                )
                // prévia
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF222222))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Notifications, null, tint = Color(0xFFFF4D4D), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(previewTitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2)
                        Text(previewBody, color = Color(0xFFCCCCCC), fontSize = 13.sp, maxLines = 3)
                    }
                    if (imageUri != null) {
                        AsyncImage(
                            model = imageUri, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.padding(start = 10.dp).size(48.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    if (title.isBlank() || link.isBlank()) {
                        toast("Preencha título e link")
                    } else if (state.net.kind == NetMonitor.Kind.NONE) {
                        toast("Sem internet. Conecte-se para publicar.")
                    } else {
                        publishing = true
                        scope.launch {
                            try {
                                val t = title.trim()
                                val finalTitle = applyTemplate(nTitle.ifBlank { tplTitle }, shop.label, t)
                                val finalBody = applyTemplate(nBody.ifBlank { tplBody }, shop.label, t)
                                val uri = imageUri
                                val s = shop
                                val d = desc.trim()
                                val l = link.trim()
                                val list = auth { tk -> repo.publish(tk, s, t, d, l, uri, finalTitle, finalBody) }
                                state.setProducts(list)
                                title = ""; desc = ""; link = ""; imageUri = null; nTitle = ""; nBody = ""
                                toast("Oferta publicada na ${s.label}! Os aparelhos serão avisados.")
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                fail(e, "publicar")
                            }
                            publishing = false
                        }
                    }
                },
                enabled = !publishing,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF1A1A), contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                if (publishing) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                } else {
                    Text("PUBLICAR NA ${shop.label.uppercase()}", fontWeight = FontWeight.Black)
                }
            }
        }

        item {
            SectionCard("Mensagem padrão das notificações") {
                Text(
                    "Vale para toda oferta nova quando você não escrever uma mensagem própria. " +
                            "Use {loja} e {titulo}.",
                    color = Color(0xFF9A9A9A), fontSize = 12.sp
                )
                OutlinedTextField(
                    value = tplTitle, onValueChange = { tplTitle = it },
                    label = { Text("Título padrão") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tplBody, onValueChange = { tplBody = it },
                    label = { Text("Texto padrão") }, minLines = 2, modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        savingTpl = true
                        scope.launch {
                            try {
                                val t = tplTitle.ifBlank { DEFAULT_NOTIF_TITLE }
                                val b = tplBody.ifBlank { DEFAULT_NOTIF_BODY }
                                auth { tk -> Api.saveTemplates(tk, t, b) }
                                tplTitle = t; tplBody = b
                                repo.cacheTemplates(t, b)
                                toast("Mensagem padrão salva!")
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                fail(e, "salvar")
                            }
                            savingTpl = false
                        }
                    },
                    enabled = !savingTpl,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (savingTpl) "Salvando…" else "Salvar mensagem padrão") }
            }
        }

        item {
            SectionCard("📣 Mandar aviso para todo mundo") {
                Text(
                    "Vai chegar como notificação em todos os celulares que já tiverem o app aberto pelo menos uma vez.",
                    color = Color(0xFF9A9A9A), fontSize = 12.sp
                )
                OutlinedTextField(
                    value = dmTitle, onValueChange = { dmTitle = it },
                    label = { Text("Título do aviso") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dmBody, onValueChange = { dmBody = it },
                    label = { Text("Mensagem") }, minLines = 2, modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (dmBody.isBlank()) {
                            toast("Escreva a mensagem")
                        } else if (state.net.kind == NetMonitor.Kind.NONE) {
                            toast("Sem internet. Conecte-se para enviar.")
                        } else {
                            sendingDm = true
                            scope.launch {
                                try {
                                    val t = dmTitle.ifBlank { "✦ OFERTAZONA ✦" }
                                    val b = dmBody.trim()
                                    auth { tk -> repo.sendBroadcast(tk, t, b) }
                                    dmTitle = ""; dmBody = ""
                                    toast("Mensagem enviada para todos!")
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    fail(e, "enviar a mensagem")
                                }
                                sendingDm = false
                            }
                        }
                    },
                    enabled = !sendingDm,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700), contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (sendingDm) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.5.dp)
                    } else {
                        Text("ENVIAR PARA TODOS", fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        item {
            HorizontalDivider(color = Color(0xFF333333))
            Spacer(Modifier.height(10.dp))
            Text("Ofertas da ${shop.label}", color = Color.White, fontWeight = FontWeight.Bold)
        }
        val list = state.products.filter { it.shop == shop.name }
        if (list.isEmpty()) {
            item { Text("Nenhuma oferta cadastrada.", color = Color(0xFF888888)) }
        }
        items(list, key = { it.id }) { p ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardBg)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (p.image.isNotEmpty() && File(p.image).exists()) {
                    AsyncImage(
                        model = File(p.image), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF333333)))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    p.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { toDelete = p }) {
                    Icon(Icons.Filled.Delete, "Apagar", tint = Color(0xFFFF5555))
                }
            }
        }
    }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Apagar oferta?") },
            text = { Text("\"${p.title}\" vai sair do app de todo mundo.") },
            confirmButton = {
                TextButton(onClick = {
                    toDelete = null
                    scope.launch {
                        try {
                            val list = auth { tk -> repo.remove(tk, p) }
                            state.setProducts(list)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            fail(e, "apagar")
                        }
                    }
                }) { Text("Apagar", color = Color(0xFFFF5555)) }
            },
            dismissButton = { TextButton({ toDelete = null }) { Text("Cancelar") } }
        )
    }
}
