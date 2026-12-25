package io.github.janhurn9400.liquidy.data

import java.net.HttpURLConnection
import java.net.URL

/** One GET for the widgets that read from the web; null on any error. Blocking, call it off the main thread. */
internal fun httpGet(url: String): String? = runCatching {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 8000
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Liquidy")
    c.inputStream.bufferedReader().use { it.readText() }
}.getOrNull()
