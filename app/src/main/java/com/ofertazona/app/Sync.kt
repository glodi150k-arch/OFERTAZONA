package com.ofertazona.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object Notifier {
    private const val CHANNEL = "ofertas"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Novas ofertas", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Avisos quando uma nova oferta é postada"
                    }
                )
            }
        }
    }

    private fun allowed(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
                ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openIntent(ctx: Context, code: Int, shop: String?): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (shop != null) putExtra("shop", shop)
        }
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Notificação de um produto: mensagem escolhida no ADM + foto grande do produto. */
    fun show(ctx: Context, p: Product) {
        if (!allowed(ctx)) return
        ensureChannel(ctx)
        val label = shopOf(p.shop)?.label ?: ""
        val title = applyTemplate(p.notifTitle.ifBlank { DEFAULT_NOTIF_TITLE }, label, p.title)
        val body = applyTemplate(p.notifBody.ifBlank { DEFAULT_NOTIF_BODY }, label, p.title)

        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(0xFFFF1A1A.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent(ctx, p.id.hashCode(), p.shop))

        val bmp = if (p.image.isNotEmpty()) BitmapFactory.decodeFile(p.image) else null
        if (bmp != null) {
            b.setLargeIcon(bmp)
            b.setStyle(NotificationCompat.BigPictureStyle().bigPicture(bmp).bigLargeIcon(null as Bitmap?))
        } else {
            b.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }
        try {
            NotificationManagerCompat.from(ctx).notify(p.id.hashCode(), b.build())
        } catch (_: SecurityException) {
        }
    }

    /** Notificação de mensagem avulsa (DM) mandada pelo ADM para todo mundo. */
    fun showBroadcast(ctx: Context, id: String, title: String, body: String) {
        if (!allowed(ctx)) return
        ensureChannel(ctx)
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(0xFFFF1A1A.toInt())
            .setContentTitle(title.ifBlank { "✦ OFERTAZONA ✦" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent(ctx, id.hashCode(), null))
        try {
            NotificationManagerCompat.from(ctx).notify(id.hashCode(), b.build())
        } catch (_: SecurityException) {
        }
    }

    fun showSummary(ctx: Context, extra: Int) {
        if (!allowed(ctx)) return
        ensureChannel(ctx)
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(0xFFFF1A1A.toInt())
            .setContentTitle("🔥 Mais ofertas chegaram!")
            .setContentText("Mais $extra ofertas novas esperando por você")
            .setAutoCancel(true)
            .setContentIntent(openIntent(ctx, 1, null))
        try {
            NotificationManagerCompat.from(ctx).notify(1, b.build())
        } catch (_: SecurityException) {
        }
    }
}

/** Roda em segundo plano (mesmo com o app fechado) e avisa quando chega oferta nova. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!Cfg.configured) return Result.success()
        return try {
            val out = withContext(Dispatchers.IO) { ProductRepo(applicationContext).sync() }
            out.fresh.take(4).forEach { Notifier.show(applicationContext, it) }
            if (out.fresh.size > 4) Notifier.showSummary(applicationContext, out.fresh.size - 4)
            out.freshBroadcasts.forEach { Notifier.showBroadcast(applicationContext, it.id, it.title, it.body) }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}

object Scheduler {
    fun schedule(ctx: Context, wifiOnly: Boolean, replace: Boolean = false) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            "ofertas-sync",
            if (replace) ExistingPeriodicWorkPolicy.REPLACE else ExistingPeriodicWorkPolicy.KEEP,
            req
        )
    }
}
