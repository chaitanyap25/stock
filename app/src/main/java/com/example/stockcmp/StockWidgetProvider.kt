package com.example.stockcmp

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.Locale

class StockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        fun refreshWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val provider = ComponentName(context, StockWidgetProvider::class.java)
            updateWidgets(context, manager, manager.getAppWidgetIds(provider))
        }

        private fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray
        ) {
            if (widgetIds.isEmpty()) return

            val preferences = context.getSharedPreferences("app", Context.MODE_PRIVATE)
            val symbol = preferences.getString("symbol", null)
            val stockName = preferences.getString("stock_name", null)
            val price = preferences.getString("last_price", null)?.toDoubleOrNull()
            val updated = preferences.getString("last_updated", null)
            val views = RemoteViews(context.packageName, R.layout.widget_stock_cmp)

            if (symbol == null) {
                views.setTextViewText(R.id.widget_quote, "Search for a stock")
                views.setTextViewText(R.id.widget_details, "Tap to choose a company")
            } else {
                val ticker = symbol.substringBeforeLast('.')
                val quote = price?.let { "₹%,.2f".format(Locale.US, it) } ?: "Loading CMP"
                views.setTextViewText(R.id.widget_quote, "$ticker : $quote")
                views.setTextViewText(
                    R.id.widget_details,
                    listOfNotNull(stockName, updated?.let { "Updated $it" }).joinToString(" | ")
                )
            }

            val openApp = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            manager.updateAppWidget(widgetIds, views)
        }
    }
}
