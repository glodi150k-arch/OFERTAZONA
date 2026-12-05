package com.ofertazona.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

private const val NEW_WINDOW_MS = 48L * 60 * 60 * 1000

@Composable
fun StoreScreen(shop: Shop, state: AppState, onClose: () -> Unit) {
    val products = state.products.filter { it.shop == shop.name }
    Column(Modifier.fillMaxSize().background(shop.pageBg)) {
        StoreHeader(shop, products.size, onClose)
        if (state.syncing && products.isNotEmpty()) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth().height(2.dp), color = shop.accent, trackColor = Color.Transparent
            )
        }
        if (products.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        state.syncing -> {
                            CircularProgressIndicator(color = shop.accent)
                            Spacer(Modifier.height(14.dp))
                            Text("Carregando ofertas…", color = Color(0xFF555555), fontSize = 16.sp)
                        }
                        state.net.kind == NetMonitor.Kind.NONE -> {
                            Icon(Icons.Filled.WifiOff, null, tint = shop.accent, modifier = Modifier.size(56.dp))
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Sem conexão", fontWeight = FontWeight.Bold,
                                color = Color(0xFF444444), fontSize = 18.sp
                            )
                            Text(
                                "Conecte-se ao Wi-Fi para carregar as ofertas.",
                                color = Color(0xFF777777), textAlign = TextAlign.Center
                            )
                        }
                        else -> {
                            Icon(Icons.Filled.ShoppingBag, null, tint = shop.accent, modifier = Modifier.size(56.dp))
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Nenhuma oferta por aqui ainda", fontWeight = FontWeight.Bold,
                                color = Color(0xFF444444), fontSize = 18.sp
                            )
                            Text("Volte em breve!", color = Color(0xFF777777), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().navigationBarsPadding()
            ) {
                items(products, key = { it.id }) { ProductCard(it, shop) }
            }
        }
    }
}

@Composable
fun StoreHeader(shop: Shop, count: Int, onClose: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .background(shop.headerBg)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painterResource(shop.icon), null,
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(shop.label, color = shop.headerFg, fontSize = 21.sp, fontWeight = FontWeight.Black)
                Text(
                    if (count == 1) "1 oferta" else "$count ofertas",
                    color = shop.headerFg.copy(alpha = 0.7f), fontSize = 12.sp
                )
            }
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(shop.xBg)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, "Sair", tint = shop.xFg)
            }
        }
        if (shop == Shop.SHEIN) HorizontalDivider(color = Color(0xFFDDDDDD))
    }
}

@Composable
fun ProductCard(p: Product, shop: Shop) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(shop.radius.dp)
    val isNew = p.createdAt > 0 && System.currentTimeMillis() - p.createdAt < NEW_WINDOW_MS
    Column(
        Modifier
            .clip(shape)
            .background(Color.White)
            .then(if (shop == Shop.SHEIN) Modifier.border(1.dp, Color(0xFFE5E5E5), shape) else Modifier)
            .clickable { openUrl(ctx, p.link) }
    ) {
        Box {
            if (p.image.isNotEmpty() && File(p.image).exists()) {
                AsyncImage(
                    model = ImageRequest.Builder(ctx).data(File(p.image)).crossfade(250).build(),
                    contentDescription = p.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                )
            } else {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFFEEEEEE)),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.ShoppingBag, null, tint = Color(0xFFBBBBBB), modifier = Modifier.size(48.dp)) }
            }
            if (isNew) {
                Text(
                    "NOVO", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFE53935))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Column(Modifier.padding(10.dp)) {
            Text(
                if (shop == Shop.SHEIN) p.title.uppercase() else p.title,
                color = Color(0xFF222222), fontWeight = FontWeight.Bold, fontSize = 14.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (p.desc.isNotBlank()) {
                Text(
                    p.desc, color = Color(0xFF666666), fontSize = 12.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { openUrl(ctx, p.link) },
                shape = RoundedCornerShape(shop.radius.dp),
                colors = ButtonDefaults.buttonColors(containerColor = shop.accent, contentColor = shop.accentFg),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Ver oferta", fontWeight = FontWeight.Bold) }
        }
    }
}
