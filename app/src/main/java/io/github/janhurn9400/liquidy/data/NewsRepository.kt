package io.github.janhurn9400.liquidy.data

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Stories for the News widget. The default is Global Voices, whose text is free to reuse with credit (CC BY), in the
 * device's language where it has an edition; a widget can also show any RSS or Atom feed the user enters.
 */
object NewsRepository {
    data class Story(val title: String, val source: String, val link: String, val published: Long)

    const val DEFAULT_SITE = "https://globalvoices.org/"
    const val DEFAULT_NAME = "Global Voices"
    private const val DEFAULT_CREDIT = "$DEFAULT_NAME · CC BY"
    private const val ENGLISH = "https://globalvoices.org/feed/"
    private val EDITIONS = setOf("ar", "de", "es", "fr", "it", "pt", "ru")

    // by widget setting: "" is the default feed
    private val feeds = mutableStateMapOf<String, List<Story>>()
    private val fetched = HashMap<String, Long>()
    private val lock = Mutex()

    fun stories(config: String?): List<Story> = feeds[key(config)].orEmpty()

    private fun key(config: String?) = config?.let { feedAddress(it) }.orEmpty()

    fun defaultUrl(locale: Locale = Locale.getDefault()): String =
        if (locale.language in EDITIONS) "https://${locale.language}.globalvoices.org/feed/" else ENGLISH

    /** What the user typed as a feed address, or null if it is not one. Only https is fetched. */
    fun feedAddress(typed: String): String? {
        val t = typed.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        val url = when {
            t.startsWith("https://", true) -> "https://" + t.substring(8)
            "://" in t -> return null
            else -> "https://$t"
        }
        val host = runCatching { java.net.URI(url).host }.getOrNull() ?: return null
        return url.takeIf { '.' in host }
    }

    suspend fun refresh(context: Context, config: String? = null, maxAgeMs: Long = 30 * 60_000L) = lock.withLock {
        val prefs = context.applicationContext.getSharedPreferences("news", Context.MODE_PRIVATE)
        val key = key(config)
        val url = key.ifEmpty { defaultUrl() }
        val credit = if (key.isEmpty()) DEFAULT_CREDIT else null
        if (key !in feeds) prefs.getString(url, null)?.let { feeds[key] = parse(it, credit) }
        if (System.currentTimeMillis() - (fetched[url] ?: 0L) < maxAgeMs) return@withLock
        var body = withContext(Dispatchers.IO) { httpGet(url) }
        var new = body?.let { withContext(Dispatchers.Default) { parse(it, credit) } }.orEmpty()
        // a language edition that doesn't answer: the English one
        if (new.isEmpty() && key.isEmpty() && url != ENGLISH) {
            body = withContext(Dispatchers.IO) { httpGet(ENGLISH) }
            new = body?.let { withContext(Dispatchers.Default) { parse(it, credit) } }.orEmpty()
        }
        if (new.isEmpty()) return@withLock
        feeds[key] = new; fetched[url] = System.currentTimeMillis()
        prefs.edit().putString(url, body).apply()
    }

    /** RSS or Atom. [credit] names the source of every story; without it the story's own source or the feed's title. */
    fun parse(body: String, credit: String? = null, limit: Int = 12): List<Story> = runCatching {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(body.byteInputStream())
        var items = document.getElementsByTagName("item")
        if (items.length == 0) items = document.getElementsByTagName("entry")
        val feedTitle = document.getElementsByTagName("title").item(0)?.textContent?.trim().orEmpty()
        (0 until minOf(items.length, limit)).mapNotNull { i ->
            val item = items.item(i) as Element
            fun text(tag: String) = item.getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()
            val own = text("source").takeIf { item.tagName == "item" }.orEmpty()
            // aggregators append " - Source" to every headline
            val title = if (own.isEmpty()) text("title") else text("title").removeSuffix(" - $own")
            val author = text("dc:creator")
            val source = when {
                credit != null -> listOf(credit, author).filter { it.isNotEmpty() }.joinToString(" · ")
                else -> own.ifEmpty { feedTitle }
            }
            val link = text("link").ifEmpty { atomLink(item) }
            val date = text("pubDate")
            val time = runCatching {
                if (date.isNotEmpty()) ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
                else ZonedDateTime.parse(text("updated"), DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant().toEpochMilli()
            }.getOrDefault(0L)
            if (title.isBlank() || !link.startsWith("https://")) null else Story(title, source, link, time)
        }
    }.getOrDefault(emptyList())

    private fun atomLink(entry: Element): String {
        val links = entry.getElementsByTagName("link")
        return (0 until links.length).map { links.item(it) as Element }
            .firstOrNull { it.getAttribute("rel").let { rel -> rel.isEmpty() || rel == "alternate" } }?.getAttribute("href").orEmpty()
    }
}
