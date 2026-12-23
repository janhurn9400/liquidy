package io.github.janhurn9400.liquidy.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Top stories for the News widget from Google News' public RSS feed, in the device's language and country. */
object NewsRepository {
    data class Story(val title: String, val source: String, val link: String, val published: Long)

    var stories by mutableStateOf<List<Story>>(emptyList())
        private set
    private var fetched = 0L
    private var feed = ""
    private val lock = Mutex()

    fun url(locale: Locale = Locale.getDefault()): String {
        val language = locale.language.ifBlank { "en" }
        val country = locale.country.takeIf { it.length == 2 } ?: "US"
        return "https://news.google.com/rss?hl=$language-$country&gl=$country&ceid=$country:$language"
    }

    suspend fun refresh(context: Context, maxAgeMs: Long = 30 * 60_000L) = lock.withLock {
        val prefs = context.applicationContext.getSharedPreferences("news", Context.MODE_PRIVATE)
        val url = url()
        if (feed != url) { // first run, or the language changed
            feed = url; fetched = 0L
            stories = prefs.getString(url, null)?.let { parse(it) }.orEmpty()
        }
        if (System.currentTimeMillis() - fetched < maxAgeMs) return@withLock
        val body = withContext(Dispatchers.IO) { httpGet(url) } ?: return@withLock
        val new = withContext(Dispatchers.Default) { parse(body) }
        if (new.isEmpty()) return@withLock
        stories = new; fetched = System.currentTimeMillis()
        prefs.edit().clear().putString(url, body).apply()
    }

    fun parse(body: String, limit: Int = 12): List<Story> = runCatching {
        val factory = DocumentBuilderFactory.newInstance()
        val items = factory.newDocumentBuilder().parse(body.byteInputStream()).getElementsByTagName("item")
        (0 until minOf(items.length, limit)).mapNotNull { i ->
            val item = items.item(i) as Element
            fun text(tag: String) = item.getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()
            val source = text("source")
            // the feed appends " - Source" to every headline
            val title = text("title").removeSuffix(" - $source")
            val time = runCatching { ZonedDateTime.parse(text("pubDate"), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrDefault(0L)
            val link = text("link")
            if (title.isBlank() || !link.startsWith("https://")) null else Story(title, source, link, time)
        }
    }.getOrDefault(emptyList())
}
