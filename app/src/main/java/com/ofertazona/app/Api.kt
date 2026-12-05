package com.ofertazona.app

import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Erro HTTP devolvido pelo servidor (400 = código errado, 401/403 = sem permissão...). */
class ApiException(val code: Int, message: String) : RuntimeException(message)

data class RemoteProduct(
    val id: String,
    val shop: String,
    val title: String,
    val desc: String,
    val link: String,
    val createdAt: Long,
    val hasImage: Boolean,
    val notifTitle: String,
    val notifBody: String
)

/**
 * Fala com o Firestore e o Firebase Auth direto por REST, sem SDK.
 * Leitura é pública (qualquer pessoa com o app vê os produtos);
 * escrita só passa para o usuário ADM (veja firestore.rules).
 */
object Api {
    private const val DB =
        "https://firestore.googleapis.com/v1/projects/${Cfg.PROJECT_ID}/databases/(default)/documents"
    private const val KEY = "key=${Cfg.API_KEY}"

    private fun call(method: String, url: String, body: String? = null, token: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000
            c.readTimeout = 30000
            try {
                c.requestMethod = method
            } catch (_: java.net.ProtocolException) {
                // aparelho que não aceita PATCH direto: usa o override padrão do Google
                c.requestMethod = "POST"
                c.setRequestProperty("X-HTTP-Method-Override", method)
            }
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw ApiException(code, text)
            return text
        } finally {
            c.disconnect()
        }
    }

    private fun s(v: String) = JSONObject().put("stringValue", v)
    private fun n(v: Long) = JSONObject().put("integerValue", v.toString())
    private fun b(v: Boolean) = JSONObject().put("booleanValue", v)

    private fun JSONObject.fStr(k: String): String =
        optJSONObject("fields")?.optJSONObject(k)?.optString("stringValue", "") ?: ""

    private fun JSONObject.fLong(k: String): Long =
        optJSONObject("fields")?.optJSONObject(k)?.optString("integerValue", "0")?.toLongOrNull() ?: 0L

    private fun JSONObject.fBool(k: String): Boolean =
        optJSONObject("fields")?.optJSONObject(k)?.optBoolean("booleanValue", false) ?: false

    // ---------- Login do ADM ----------

    /** Entra como ADM. A senha é o "código". Devolve o idToken. */
    fun signIn(password: String): String {
        val body = JSONObject()
            .put("email", Cfg.ADMIN_EMAIL)
            .put("password", password)
            .put("returnSecureToken", true)
            .toString()
        val res = call("POST", "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?$KEY", body)
        return JSONObject(res).getString("idToken")
    }

    // ---------- Produtos ----------

    fun listProducts(): List<RemoteProduct> {
        val out = ArrayList<RemoteProduct>()
        var page: String? = null
        do {
            val url = "$DB/products?pageSize=300&$KEY" +
                    (page?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") } ?: "")
            val j = JSONObject(call("GET", url))
            val docs = j.optJSONArray("documents")
            if (docs != null) {
                for (i in 0 until docs.length()) {
                    val d = docs.getJSONObject(i)
                    out.add(
                        RemoteProduct(
                            id = d.optString("name").substringAfterLast('/'),
                            shop = d.fStr("shop"),
                            title = d.fStr("title"),
                            desc = d.fStr("desc"),
                            link = d.fStr("link"),
                            createdAt = d.fLong("createdAt"),
                            hasImage = d.fBool("hasImage"),
                            notifTitle = d.fStr("notifTitle"),
                            notifBody = d.fStr("notifBody")
                        )
                    )
                }
            }
            page = j.optString("nextPageToken", "").ifEmpty { null }
        } while (page != null)
        return out.sortedByDescending { it.createdAt }
    }

    fun createProduct(token: String, p: RemoteProduct) {
        val fields = JSONObject()
            .put("shop", s(p.shop)).put("title", s(p.title)).put("desc", s(p.desc))
            .put("link", s(p.link)).put("createdAt", n(p.createdAt)).put("hasImage", b(p.hasImage))
            .put("notifTitle", s(p.notifTitle)).put("notifBody", s(p.notifBody))
        call("POST", "$DB/products?documentId=${p.id}&$KEY", JSONObject().put("fields", fields).toString(), token)
    }

    fun deleteProduct(token: String, id: String) {
        call("DELETE", "$DB/products/$id?$KEY", token = token)
        try {
            call("DELETE", "$DB/images/$id?$KEY", token = token)
        } catch (_: ApiException) {
        }
    }

    // ---------- Imagens (guardadas como texto base64 numa coleção separada) ----------

    fun putImage(token: String, id: String, bytes: ByteArray) {
        val data = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val fields = JSONObject().put("data", s(data))
        call("POST", "$DB/images?documentId=$id&$KEY", JSONObject().put("fields", fields).toString(), token)
    }

    fun getImage(id: String): ByteArray? = try {
        val d = JSONObject(call("GET", "$DB/images/$id?$KEY"))
        val data = d.fStr("data")
        if (data.isEmpty()) null else Base64.decode(data, Base64.DEFAULT)
    } catch (e: ApiException) {
        if (e.code == 404) null else throw e
    }

    // ---------- Mensagem padrão da notificação ----------

    fun getTemplates(): Pair<String, String> = try {
        val d = JSONObject(call("GET", "$DB/config/notification?$KEY"))
        Pair(
            d.fStr("title").ifBlank { DEFAULT_NOTIF_TITLE },
            d.fStr("body").ifBlank { DEFAULT_NOTIF_BODY }
        )
    } catch (e: ApiException) {
        if (e.code == 404) Pair(DEFAULT_NOTIF_TITLE, DEFAULT_NOTIF_BODY) else throw e
    }

    fun saveTemplates(token: String, title: String, body: String) {
        val fields = JSONObject().put("title", s(title)).put("body", s(body))
        call("PATCH", "$DB/config/notification?$KEY", JSONObject().put("fields", fields).toString(), token)
    }

    // ---------- Mensagens (DM / avisos para todos que têm o app) ----------

    fun listBroadcasts(): List<RemoteBroadcast> {
        val j = JSONObject(call("GET", "$DB/broadcasts?pageSize=50&$KEY"))
        val docs = j.optJSONArray("documents") ?: return emptyList()
        return (0 until docs.length()).map { i ->
            val d = docs.getJSONObject(i)
            RemoteBroadcast(
                id = d.optString("name").substringAfterLast('/'),
                title = d.fStr("title"),
                body = d.fStr("body"),
                createdAt = d.fLong("createdAt")
            )
        }.sortedByDescending { it.createdAt }
    }

    fun createBroadcast(token: String, title: String, body: String) {
        val id = java.util.UUID.randomUUID().toString()
        val fields = JSONObject()
            .put("title", s(title)).put("body", s(body))
            .put("createdAt", n(System.currentTimeMillis()))
        call("POST", "$DB/broadcasts?documentId=$id&$KEY", JSONObject().put("fields", fields).toString(), token)
    }
}

data class RemoteBroadcast(val id: String, val title: String, val body: String, val createdAt: Long)
