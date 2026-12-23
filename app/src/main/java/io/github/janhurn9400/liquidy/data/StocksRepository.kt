package io.github.janhurn9400.liquidy.data

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Quotes for the Stocks widget from Yahoo Finance's public chart endpoint (no key; unofficial, so it can change).
 * The last answer per symbol stays in the preferences and is shown until a new one arrives.
 */
object StocksRepository {
    data class Quote(val symbol: String, val name: String, val price: Double, val previous: Double, val points: List<Float>) {
        val change get() = price - previous
        val percent get() = if (previous == 0.0) 0.0 else change / previous * 100
        /** The index symbols carry a caret that nobody wants to read. */
        val shown get() = label(symbol)
    }

    data class Match(val symbol: String, val name: String)

    /** How a symbol is written: the big indices by the name everyone uses, without the caret of the others. */
    fun label(symbol: String) = INDICES[symbol] ?: symbol.removePrefix("^")
    private val INDICES = mapOf("^GSPC" to "S&P 500", "^DJI" to "Dow Jones", "^IXIC" to "Nasdaq")

    val DEFAULT = listOf("^GSPC", "^DJI", "^IXIC", "MSFT", "GOOGL", "AMZN")

    fun symbols(config: String?): List<String> = config?.split(',')?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: DEFAULT

    val quotes = mutableStateMapOf<String, Quote>()
    private val fetched = HashMap<String, Long>()
    private val lock = Mutex()

    suspend fun refresh(context: Context, symbols: List<String>, maxAgeMs: Long = 5 * 60_000L) = lock.withLock {
        val prefs = context.applicationContext.getSharedPreferences("stocks", Context.MODE_PRIVATE)
        symbols.forEach { s ->
            if (s !in quotes) prefs.getString(s, null)?.let { parseChart(it) }?.let { quotes[s] = it }
        }
        val now = System.currentTimeMillis()
        symbols.filter { now - (fetched[it] ?: 0L) >= maxAgeMs }.forEach { s ->
            val body = withContext(Dispatchers.IO) {
                httpGet("https://query1.finance.yahoo.com/v8/finance/chart/${URLEncoder.encode(s, "UTF-8")}?range=1d&interval=5m")
            }
            val quote = body?.let { parseChart(it) } ?: return@forEach
            quotes[s] = quote; fetched[s] = now
            prefs.edit().putString(s, body).apply()
        }
    }

    fun parseChart(body: String): Quote? = runCatching {
        val r = JSONObject(body).getJSONObject("chart").getJSONArray("result").getJSONObject(0)
        val m = r.getJSONObject("meta")
        val closes = r.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)?.optJSONArray("close")
        val points = closes?.let { a -> (0 until a.length()).mapNotNull { if (a.isNull(it)) null else a.getDouble(it).toFloat() } }.orEmpty()
        val previous = m.optDouble("chartPreviousClose").takeUnless { it.isNaN() } ?: m.getDouble("previousClose")
        val symbol = m.getString("symbol")
        Quote(symbol, m.optString("shortName").ifBlank { m.optString("longName") }.ifBlank { symbol },
            m.getDouble("regularMarketPrice"), previous, points)
    }.getOrNull()

    /** Blocking. */
    fun search(query: String): List<Match> = if (query.isBlank()) emptyList() else
        httpGet("https://query1.finance.yahoo.com/v1/finance/search?quotesCount=12&newsCount=0&q=${URLEncoder.encode(query.trim(), "UTF-8")}")
            ?.let { parseSearch(it) }.orEmpty()

    fun parseSearch(body: String): List<Match> = runCatching {
        val a = JSONObject(body).getJSONArray("quotes")
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val s = o.optString("symbol")
            if (s.isBlank()) null else Match(s, o.optString("shortname").ifBlank { o.optString("longname") }.ifBlank { s })
        }
    }.getOrDefault(emptyList())
}
