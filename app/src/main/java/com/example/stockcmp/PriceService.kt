package com.example.stockcmp

import android.app.*
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.Icon
import android.os.*
import java.time.*
import java.util.Locale
import java.util.concurrent.*

class PriceService : Service() {
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private var task: ScheduledFuture<*>? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("price", "Stock price", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { setSound(null, null) })
        startForeground(1, build("…", "Stock CMP", "Loading price"))
        task?.cancel(false)
        task = worker.schedule({ refresh() }, 0, TimeUnit.SECONDS)
        return START_STICKY
    }

    private fun refresh() {
        val symbol = getSharedPreferences("app", MODE_PRIVATE).getString("symbol", null) ?: return
        val manager = getSystemService(NotificationManager::class.java)
        runCatching { Yahoo.quote(symbol) }.onSuccess { q ->
            val change = q.price - q.previousClose
            val percent = change / q.previousClose * 100
            val time = LocalTime.now().withNano(0)
            manager.notify(1, build(short(q.price),
                "$symbol  ₹%.2f".format(q.price),
                "%+.2f (%+.2f%%), checked %s".format(change, percent, time)))
        }.onFailure {
            manager.notify(1, build("--", symbol, "Price unavailable. Retrying."))
        }
        task = worker.schedule({ refresh() }, if (marketOpen()) 30L else 900L, TimeUnit.SECONDS)
    }

    // Exchange holidays are not handled
    private fun marketOpen(): Boolean {
        val now = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"))
        return now.dayOfWeek.value <= 5 &&
            now.toLocalTime() >= LocalTime.of(9, 15) && now.toLocalTime() <= LocalTime.of(15, 30)
    }

    private fun short(p: Double): String = when {
        p >= 100_000 -> "%.1fL".format(Locale.US, p / 100_000)
        p >= 10_000 -> "%.1fK".format(Locale.US, p / 1000)
        else -> "%.0f".format(Locale.US, p)
    }

    private fun icon(text: String): Icon {
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textSize = 68f
        }
        val width = paint.measureText(text)
        if (width > 94f) paint.textSize = 68f * 94f / width
        Canvas(bitmap).drawText(text, 48f, 48f - (paint.ascent() + paint.descent()) / 2, paint)
        return Icon.createWithBitmap(bitmap)
    }

    private fun build(short: String, title: String, body: String): Notification {
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "price")
            .setSmallIcon(icon(short))
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
