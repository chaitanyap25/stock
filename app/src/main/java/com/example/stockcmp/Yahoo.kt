package com.example.stockcmp

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Stock(val symbol: String, val name: String)
data class Quote(val price: Double, val previousClose: Double)

/** Unofficial Yahoo Finance endpoints. Replace this file to use a broker API. */
object Yahoo {
    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        try {
            return JSONObject(c.inputStream.bufferedReader().readText())
        } finally {
            c.disconnect()
        }
    }

    fun search(text: String): List<Stock> {
        val q = URLEncoder.encode(text, "UTF-8")
        val items = get("https://query1.finance.yahoo.com/v1/finance/search?q=$q&quotesCount=20&newsCount=0")
            .getJSONArray("quotes")
        return (0 until items.length()).map { items.getJSONObject(it) }
            .filter { it.optString("symbol").let { s -> s.endsWith(".NS") || s.endsWith(".BO") } }
            .map { Stock(it.getString("symbol"), it.optString("shortname", it.getString("symbol"))) }
    }

    fun quote(symbol: String): Quote {
        val s = URLEncoder.encode(symbol, "UTF-8")
        val meta = get("https://query1.finance.yahoo.com/v8/finance/chart/$s?interval=1d&range=1d")
            .getJSONObject("chart").getJSONArray("result").getJSONObject(0).getJSONObject("meta")
        return Quote(meta.getDouble("regularMarketPrice"), meta.getDouble("chartPreviousClose"))
    }
}
