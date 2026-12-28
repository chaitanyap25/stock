package com.example.stockcmp

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val input = EditText(this).apply {
            hint = "Company name, e.g. Reliance"
            isSingleLine = true
        }
        val search = Button(this).apply { text = "Search" }
        val stop = Button(this).apply { text = "Stop showing price" }
        val status = TextView(this).apply { text = "Search, then tap a stock to show its CMP." }
        val list = ListView(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(32, 32, 32, 32)
            listOf(input, search, stop, status, list).forEach { addView(it) }
        }
        setContentView(root)

        var results = listOf<Stock>()
        search.setOnClickListener {
            val text = input.text.toString().trim()
            if (text.isEmpty()) return@setOnClickListener
            status.text = "Searching…"
            thread {
                val found = runCatching { Yahoo.search(text) }
                runOnUiThread {
                    results = found.getOrDefault(emptyList())
                    status.text = when {
                        found.isFailure -> "Search failed. Check your internet and try again."
                        results.isEmpty() -> "No NSE or BSE stock found. Try another name."
                        else -> "Tap a stock."
                    }
                    list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1,
                        results.map { "${it.name}\n${it.symbol}" })
                }
            }
        }
        list.setOnItemClickListener { _, _, position, _ ->
            val stock = results[position]
            val stockName = stock.name.ifBlank { stock.symbol }
            getSharedPreferences("app", MODE_PRIVATE).edit()
                .putString("symbol", stock.symbol)
                .putString("stock_name", stockName)
                .remove("last_price")
                .remove("last_updated")
                .apply()
            StockWidgetProvider.refreshWidgets(this)
            startForegroundService(Intent(this, PriceService::class.java))
            status.text = "Showing $stockName CMP in the notification."
        }
        stop.setOnClickListener {
            stopService(Intent(this, PriceService::class.java))
            status.text = "Stopped."
        }
    }
}
