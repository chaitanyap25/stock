package com.example.stockcmp

import android.app.*
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.Icon
import android.os.*
import android.widget.RemoteViews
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
        val preferences = getSharedPreferences("app", MODE_PRIVATE)
        val stockName = preferences.getString("stock_name", "Stock") ?: "Stock"
        val symbol = preferences.getString("symbol", stockName) ?: stockName
        val ticker = symbol.substringBefore('.')
        startForeground(1, build(
            "₹",
            "$ticker : Loading",
            "$stockName ($ticker) : CMP",
            "Loading price",
            ""
        ))
        task?.cancel(false)
        task = worker.schedule({ refresh() }, 0, TimeUnit.SECONDS)
        return START_STICKY
    }

    private fun refresh() {
        val preferences = getSharedPreferences("app", MODE_PRIVATE)
        val symbol = preferences.getString("symbol", null) ?: return
        val stockName = preferences.getString("stock_name", symbol) ?: symbol
        val ticker = symbol.substringBefore('.')
        val manager = getSystemService(NotificationManager::class.java)
        runCatching { Yahoo.quote(symbol) }.onSuccess { q ->
            val change = q.price - q.previousClose
            val percent = change / q.previousClose * 100
            val time = LocalTime.now().withNano(0)
            val price = "₹%,.2f".format(Locale.US, q.price)
            manager.notify(1, build(
                "₹",
                "$ticker : $price",
                "$stockName ($ticker) : CMP",
                price,
                "%+.2f (%+.2f%%), checked %s".format(Locale.US, change, percent, time)
            ))
        }.onFailure {
            manager.notify(1, build(
                "₹",
                "$ticker : unavailable",
                "$stockName ($ticker) : CMP",
                "Price unavailable",
                "Retrying shortly."
            ))
        }
        task = worker.schedule({ refresh() }, if (marketOpen()) 30L else 900L, TimeUnit.SECONDS)
    }

    // Exchange holidays are not handled
    private fun marketOpen(): Boolean {
        val now = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"))
        return now.dayOfWeek.value <= 5 &&
            now.toLocalTime() >= LocalTime.of(9, 15) && now.toLocalTime() <= LocalTime.of(15, 30)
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

    private fun build(
        glyph: String,
        compactText: String,
        title: String,
        price: String,
        details: String
    ): Notification {
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val compact = RemoteViews(packageName, R.layout.notification_price_compact).apply {
            setTextViewText(R.id.notification_summary, compactText)
        }
        val expanded = RemoteViews(packageName, R.layout.notification_price_expanded).apply {
            setTextViewText(R.id.notification_title, title)
            setTextViewText(R.id.notification_price, price)
            setTextViewText(R.id.notification_details, details)
        }
        return Notification.Builder(this, "price")
            .setSmallIcon(icon(glyph))
            .setContentTitle(title)
            .setContentText(price)
            .setContentIntent(open)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(compact)
            .setCustomBigContentView(expanded)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
