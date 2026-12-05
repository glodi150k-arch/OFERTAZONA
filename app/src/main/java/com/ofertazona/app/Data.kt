package com.ofertazona.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.exifinterface.media.ExifInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID

const val WHATSAPP_LINK = "https://chat.whatsapp.com/H1lxACztaj6BluRJea7Ohi?s=cl&p=a&iam=2"

enum class Shop(
    val label: String,
    val icon: Int,
    val led: Color,
    val pageBg: Color,
    val headerBg: Color,
    val headerFg: Color,
    val xBg: Color,
    val xFg: Color,
    val accent: Color,
    val accentFg: Color,
    val radius: Int
) {
    SHOPEE(
        "Shopee", R.drawable.ic_shopee, Color(0xFFFF5A2C), Color(0xFFF5F5F5),
        Color(0xFFEE4D2D), Color.White, Color.White, Color(0xFFEE4D2D),
        Color(0xFFEE4D2D), Color.White, 4
    ),
    MERCADO_LIVRE(
        "Mercado Livre", R.drawable.ic_ml, Color(0xFFFFE600), Color(0xFFEBEBEB),
        Color(0xFFFFE600), Color(0xFF333333), Color(0xFF2D3277), Color.White,
        Color(0xFF3483FA), Color.White, 8
    ),
    SHEIN(
        "SHEIN", R.drawable.ic_shein, Color.White, Color.White,
        Color.White, Color.Black, Color.Black, Color.White,
        Color.Black, Color.White, 0
    )
}

data class Product(
    val id: String,
    val shop: String,
    val title: String,
    val desc: String,
    val link: String,
    /** Caminho do arquivo da imagem já baixada no aparelho ("" se não tem). */
    val image: String,
    val createdAt: Long = 0L,
    val notifTitle: String = "",
    val notifBody: String = ""
)

const val DEFAULT_NOTIF_TITLE = "🔥 Nova oferta na {loja}!"
const val DEFAULT_NOTIF_BODY = "{titulo}"

fun applyTemplate(template: String, shopLabel: String, title: String): String =
    template.replace("{loja}", shopLabel).replace("{titulo}", title)

fun shopOf(name: String): Shop? = Shop.values().firstOrNull { it.name == name }

data class SyncOut(
    val list: List<Product>,
    val fresh: List<Product>,
    val freshBroadcasts: List<RemoteBroadcast> = emptyList()
)

/**
 * Os produtos moram no servidor (Firestore). Aqui fica só uma cópia no aparelho
 * (cache) para o app abrir rápido e funcionar mesmo sem internet.
 */
class ProductRepo(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("ofertazona", Context.MODE_PRIVATE)

    companion object {
        private val lock = Any()
    }

    var wifiOnly: Boolean
        get() = prefs.getBoolean("wifi_only", false)
        set(v) = prefs.edit().putBoolean("wifi_only", v).apply()

    var templateTitle: String
        get() = prefs.getString("tpl_title", DEFAULT_NOTIF_TITLE) ?: DEFAULT_NOTIF_TITLE
        private set(v) = prefs.edit().putString("tpl_title", v).apply()

    var templateBody: String
        get() = prefs.getString("tpl_body", DEFAULT_NOTIF_BODY) ?: DEFAULT_NOTIF_BODY
        private set(v) = prefs.edit().putString("tpl_body", v).apply()

    fun cacheTemplates(title: String, body: String) {
        templateTitle = title
        templateBody = body
    }

    private fun imgFile(id: String) = File(ctx.filesDir, "img_$id.jpg")
    private fun imgPath(id: String): String = imgFile(id).let { if (it.exists()) it.absolutePath else "" }

    // ---------- cache local ----------

    fun load(): List<Product> = try {
        val arr = JSONArray(prefs.getString("products", "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val id = o.getString("id")
            Product(
                id, o.getString("shop"), o.getString("title"), o.optString("desc"),
                o.getString("link"), imgPath(id), o.optLong("createdAt", 0L),
                o.optString("notifTitle"), o.optString("notifBody")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun saveCache(list: List<Product>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id); put("shop", it.shop); put("title", it.title)
                put("desc", it.desc); put("link", it.link); put("createdAt", it.createdAt)
                put("notifTitle", it.notifTitle); put("notifBody", it.notifBody)
            })
        }
        prefs.edit().putString("products", arr.toString()).apply()
    }

    private fun toProduct(r: RemoteProduct) = Product(
        r.id, r.shop, r.title, r.desc, r.link, imgPath(r.id), r.createdAt, r.notifTitle, r.notifBody
    )

    // ---------- sincronização ----------

    /**
     * Baixa tudo do servidor (produtos novos + imagens que faltam), atualiza o cache e
     * diz quais produtos são "novos" desde a última vez (para a notificação).
     * Bloqueante: chamar fora da thread principal.
     */
    fun sync(): SyncOut {
        val remote = Api.listProducts()
        val ids = remote.map { it.id }.toSet()

        remote.forEach { r ->
            if (r.hasImage && !imgFile(r.id).exists()) {
                try {
                    Api.getImage(r.id)?.let { imgFile(r.id).writeBytes(it) }
                } catch (_: Exception) {
                }
            }
        }
        // apaga imagens de produtos que foram removidos no servidor
        ctx.filesDir.listFiles()?.forEach { f ->
            if (f.name.startsWith("img_") && f.name.endsWith(".jpg") &&
                f.name.removePrefix("img_").removeSuffix(".jpg") !in ids
            ) f.delete()
        }

        val list = remote.map { toProduct(it) }

        // mensagens enviadas pelo ADM para todo mundo que tem o app
        val broadcasts = try { Api.listBroadcasts() } catch (_: Exception) { emptyList() }
        val bIds = broadcasts.map { it.id }.toSet()

        val fresh: List<Product>
        val freshB: List<RemoteBroadcast>
        synchronized(lock) {
            val seenInit = prefs.getBoolean("seen_init", false)
            val seen = HashSet(prefs.getStringSet("seen", emptySet()) ?: emptySet())
            val seenB = HashSet(prefs.getStringSet("seen_b", emptySet()) ?: emptySet())
            // 1ª sincronização de um aparelho novo: não notifica o que já existia
            fresh = if (seenInit) list.filter { it.id !in seen } else emptyList()
            freshB = if (seenInit) broadcasts.filter { it.id !in seenB } else emptyList()
            prefs.edit()
                .putStringSet("seen", ids)
                .putStringSet("seen_b", bIds)
                .putBoolean("seen_init", true)
                .apply()
            saveCache(list)
        }
        return SyncOut(list, fresh, freshB)
    }

    private fun markSeen(id: String) = synchronized(lock) {
        val seen = HashSet(prefs.getStringSet("seen", emptySet()) ?: emptySet())
        seen.add(id)
        prefs.edit().putStringSet("seen", seen).apply()
    }

    // ---------- ADM ----------

    fun publish(
        token: String, shop: Shop, title: String, desc: String, link: String,
        imageUri: Uri?, notifTitle: String, notifBody: String
    ): List<Product> {
        val id = UUID.randomUUID().toString()
        var hasImage = false
        if (imageUri != null) {
            val bytes = compress(imageUri)
            Api.putImage(token, id, bytes)
            imgFile(id).writeBytes(bytes)
            hasImage = true
        }
        val now = System.currentTimeMillis()
        try {
            Api.createProduct(
                token, RemoteProduct(id, shop.name, title, desc, link, now, hasImage, notifTitle, notifBody)
            )
        } catch (e: Exception) {
            if (hasImage) {
                imgFile(id).delete()
                try { Api.deleteProduct(token, id) } catch (_: Exception) {}
            }
            throw e
        }
        markSeen(id)
        val p = Product(id, shop.name, title, desc, link, imgPath(id), now, notifTitle, notifBody)
        val list = listOf(p) + load().filter { it.id != id }
        saveCache(list)
        return list
    }

    /** Manda uma mensagem (notificação) para todo celular que tiver o app instalado. */
    fun sendBroadcast(token: String, title: String, body: String) {
        Api.createBroadcast(token, title, body)
    }

    fun remove(token: String, p: Product): List<Product> {
        Api.deleteProduct(token, p.id)
        imgFile(p.id).delete()
        val list = load().filter { it.id != p.id }
        saveCache(list)
        return list
    }

    /** Reduz a foto (máx. 900 px, JPEG) para caber no servidor gratuito e carregar rápido. */
    private fun compress(uri: Uri): ByteArray {
        val resolver = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IOException("Imagem inválida")

        val orientation = try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val k = minOf(1f, 900f / maxOf(bmp.width, bmp.height))
        val m = Matrix().apply {
            postScale(k, k)
            if (deg != 0f) postRotate(deg)
        }
        val scaled = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        // fundo branco (PNG transparente viraria preto em JPEG)
        val flat = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(scaled, 0f, 0f, null) }

        var q = 85
        var bytes: ByteArray
        do {
            val bo = ByteArrayOutputStream()
            flat.compress(Bitmap.CompressFormat.JPEG, q, bo)
            bytes = bo.toByteArray()
            q -= 10
        } while (bytes.size > 600_000 && q > 30)
        return bytes
    }
}

fun openUrl(ctx: Context, url: String) {
    val u = if (url.startsWith("http", ignoreCase = true)) url.trim() else "https://${url.trim()}"
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}
