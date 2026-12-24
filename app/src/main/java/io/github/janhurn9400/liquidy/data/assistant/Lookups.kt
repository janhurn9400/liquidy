package io.github.janhurn9400.liquidy.data.assistant

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject

/** Where the assistant's web search goes. */
enum class SearchSource { Off, Brave, SearXng }

/**
 * What the assistant may read from the internet. Only the words it looks up are sent. All calls block; they return the
 * text for the model, or a sentence saying why there is none.
 */
object Lookups {
    private const val TIMEOUT_MS = 8000
    private const val MAX_RESULTS = 4
    private const val MAX_SNIPPET = 400
    private const val MAX_ARTICLE = 900
    private const val FAILED = "The lookup failed. Say that it could not be looked up."

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String, headers: Map<String, String> = emptyMap()): JSONObject? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = TIMEOUT_MS; c.readTimeout = TIMEOUT_MS
        c.setRequestProperty("User-Agent", "Liquidy (Android launcher)")
        // a key in a header must never follow a redirect to another host
        c.instanceFollowRedirects = headers.isEmpty()
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        JSONObject(c.inputStream.bufferedReader().use { it.readText() })
    }.getOrNull()

    fun wikipedia(query: String, language: String): String {
        val lang = language.takeIf { it.matches(Regex("[a-z]{2,3}")) } ?: "en"
        val json = get("https://$lang.wikipedia.org/w/api.php?action=query&format=json&generator=search&gsrlimit=2" +
            "&prop=extracts&exintro=1&explaintext=1&exlimit=2&exchars=$MAX_ARTICLE&gsrsearch=${enc(query)}") ?: return FAILED
        return articles(json) ?: "Wikipedia has nothing on this."
    }

    internal fun articles(json: JSONObject): String? {
        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return null
        return pages.keys().asSequence().map { pages.getJSONObject(it) }.sortedBy { it.optInt("index") }
            .joinToString("\n\n") { "${it.optString("title")}: ${it.optString("extract").take(MAX_ARTICLE)}" }.ifBlank { null }
    }

    /** Current weather and three days, from Open-Meteo (free for non-commercial use, no key). */
    fun weather(place: String, language: String): String {
        val found = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=${enc(language)}&name=${enc(place)}") ?: return FAILED
        val p = found.optJSONArray("results")?.optJSONObject(0) ?: return "No place of that name was found."
        val f = get("https://api.open-meteo.com/v1/forecast?latitude=${p.optDouble("latitude")}&longitude=${p.optDouble("longitude")}" +
            "&current=temperature_2m,weather_code,wind_speed_10m&daily=weather_code,temperature_2m_max,temperature_2m_min," +
            "precipitation_probability_max&forecast_days=3&timezone=auto") ?: return FAILED
        return "Weather for ${p.optString("name")}, ${p.optString("country")}. Temperatures in °C, wind in km/h, " +
            "weather_code is the WMO code.\nNow: ${f.optJSONObject("current")}\nDays: ${f.optJSONObject("daily")}"
    }

    fun search(source: SearchSource, query: String, braveKey: String, searxUrl: String): String {
        val json = when (source) {
            SearchSource.Off -> return "Web search is switched off."
            SearchSource.Brave -> get("https://api.search.brave.com/res/v1/web/search?count=$MAX_RESULTS&q=${enc(query)}",
                mapOf("Accept" to "application/json", "X-Subscription-Token" to braveKey.trim()))?.optJSONObject("web")
            SearchSource.SearXng -> searxBase(searxUrl)?.let { get("$it/search?format=json&q=${enc(query)}") }
        } ?: return FAILED
        return results(json) ?: "The search found nothing."
    }

    /** Both services answer with a "results" list; the text is in "description" (Brave) or "content" (SearXNG). */
    internal fun results(json: JSONObject): String? {
        val list = json.optJSONArray("results") ?: return null
        return (0 until minOf(list.length(), MAX_RESULTS)).map { list.getJSONObject(it) }.joinToString("\n\n") {
            val text = it.optString("description").ifBlank { it.optString("content") }.replace(Regex("<[^>]*>"), "")
            "${it.optString("title")} (${it.optString("url")}): ${text.take(MAX_SNIPPET)}"
        }.ifBlank { null }
    }

    /** The address of the user's own SearXNG, encrypted connections only; null if it is not one. */
    fun searxBase(typed: String): String? {
        val t = typed.trim().trimEnd('/')
        if (t.isEmpty() || t.any { it.isWhitespace() } || t.startsWith("http://", ignoreCase = true)) return null
        return if (t.startsWith("https://", ignoreCase = true)) t else "https://$t"
    }
}
