package com.ofertazona.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Acompanha se o aparelho está no Wi-Fi, em dados móveis ou sem conexão. */
class NetMonitor(ctx: Context) {
    enum class Kind { NONE, WIFI, MOBILE }

    private val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private fun kindOf(c: NetworkCapabilities?): Kind = when {
        c == null || !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> Kind.NONE
        c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Kind.WIFI
        else -> Kind.MOBILE
    }

    var kind by mutableStateOf(
        try {
            kindOf(cm.getNetworkCapabilities(cm.activeNetwork))
        } catch (_: Exception) {
            Kind.MOBILE
        }
    )
        private set

    init {
        try {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    kind = kindOf(caps)
                }

                override fun onLost(network: Network) {
                    kind = Kind.NONE
                }
            })
        } catch (_: Exception) {
        }
    }
}

/** Estado único do app: lista de produtos, conexão e sincronização. */
class AppState(val repo: ProductRepo, val net: NetMonitor, private val appCtx: Context) {
    val products = mutableStateListOf<Product>().apply { addAll(repo.load()) }

    var syncing by mutableStateOf(false)
        private set
    var syncFailed by mutableStateOf(false)
        private set
    var wifiOnly by mutableStateOf(repo.wifiOnly)
        private set

    /** Loja que deve ser aberta (vem do toque na notificação). */
    var openShop by mutableStateOf<Shop?>(null)

    fun canSync(): Boolean =
        Cfg.configured && net.kind != NetMonitor.Kind.NONE &&
                (!wifiOnly || net.kind == NetMonitor.Kind.WIFI)

    fun setProducts(list: List<Product>) {
        if (products.toList() == list) return
        products.clear()
        products.addAll(list)
    }

    fun updateWifiOnly(v: Boolean) {
        wifiOnly = v
        repo.wifiOnly = v
        Scheduler.schedule(appCtx, v, replace = true)
    }

    suspend fun sync() {
        if (syncing || !Cfg.configured) return
        syncing = true
        try {
            val out = withContext(Dispatchers.IO) { repo.sync() }
            setProducts(out.list)
            out.freshBroadcasts.forEach { Notifier.showBroadcast(appCtx, it.id, it.title, it.body) }
            syncFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            syncFailed = true
        } finally {
            syncing = false
        }
    }
}
