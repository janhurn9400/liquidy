package io.github.janhurn9400.liquidy.data

import android.content.Context
import android.content.Intent
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.assistant.AssistantSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Apps, app shortcuts and the assistant in search, and what the user chose for them (Settings › Home Screen › Search). */
object AppSearch {
    private const val PREFS = "search"

    /** Apps (AppEntry.key) that search neither finds nor suggests. */
    var excluded by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Rows of suggested apps before anything is typed: 0 = don't suggest, 1, 2 ("Show More"). */
    var suggestionRows by mutableStateOf(1)
        private set
    /** Before anything is typed: things the suggested apps can do directly, and the last searches. Both off, like the original. */
    var suggestShortcuts by mutableStateOf(false)
        private set
    var showRecent by mutableStateOf(false)
        private set
    /** Last searches, newest first; only kept while [showRecent] is on. */
    var recent by mutableStateOf<List<String>>(emptyList())
        private set
    private const val MAX_RECENT = 4
    /** Web search engines, the original's choice. [suggest] answers in the OpenSearch format; null = no suggestions. */
    enum class Engine(val label: String, val search: String, val suggest: String?) {
        Google("Google", "https://www.google.com/search?q=", "https://suggestqueries.google.com/complete/search?client=firefox&q="),
        Yahoo("Yahoo", "https://search.yahoo.com/search?p=", null),
        Bing("Bing", "https://www.bing.com/search?q=", "https://api.bing.com/osjson.aspx?query="),
        DuckDuckGo("DuckDuckGo", "https://duckduckgo.com/?q=", "https://duckduckgo.com/ac/?type=list&q="),
        Ecosia("Ecosia", "https://www.ecosia.org/search?q=", "https://ac.ecosia.org/autocomplete?type=list&q="),
    }
    var engine by mutableStateOf(Engine.Google)
        private set

    /** App that answers questions; null = search only. */
    var assistant by mutableStateOf<String?>(null)
        private set

    private var loaded = false
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        excluded = prefs(c).getStringSet("excluded", emptySet()).orEmpty().toSet()
        suggestionRows = prefs(c).getInt("rows", if (prefs(c).getBoolean("moreApps", false)) 2 else 1)
        assistant = prefs(c).getString("assistant", null)
        engine = Engine.entries.firstOrNull { it.name == prefs(c).getString("engine", null) } ?: Engine.Google
        suggestShortcuts = prefs(c).getBoolean("suggestShortcuts", false)
        showRecent = prefs(c).getBoolean("showRecent", false)
        recent = prefs(c).getString("recent", null)?.split('\n').orEmpty()
    }

    fun setShown(c: Context, key: String, shown: Boolean) {
        excluded = if (shown) excluded - key else excluded + key
        prefs(c).edit().putStringSet("excluded", excluded).apply()
    }

    fun setSuggestionRows(c: Context, rows: Int) { suggestionRows = rows; prefs(c).edit().putInt("rows", rows).apply() }
    fun setAssistant(c: Context, pkg: String?) { assistant = pkg; prefs(c).edit().putString("assistant", pkg).apply() }

    fun setEngine(c: Context, e: Engine) { engine = e; prefs(c).edit().putString("engine", e.name).apply() }
    fun setSuggestShortcuts(c: Context, on: Boolean) { suggestShortcuts = on; prefs(c).edit().putBoolean("suggestShortcuts", on).apply() }

    /** Turning it off also forgets what was kept. */
    fun setShowRecent(c: Context, on: Boolean) {
        showRecent = on
        if (!on) recent = emptyList()
        prefs(c).edit().putBoolean("showRecent", on).apply { if (!on) remove("recent") }.apply()
    }

    fun remember(c: Context, query: String) {
        val q = query.trim().replace('\n', ' ')
        if (!showRecent || q.isEmpty()) return
        recent = (listOf(q) + recent.filterNot { it.equals(q, ignoreCase = true) }).take(MAX_RECENT)
        prefs(c).edit().putString("recent", recent.joinToString("\n")).apply()
    }

    // ── Apps ─────────────────────────────────────────────────────────────────────
    fun match(apps: Collection<AppEntry>, query: String, count: Int): List<AppEntry> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return apps.filter { it.key !in excluded && it.label.contains(q, ignoreCase = true) }
            .sortedBy { if (it.label.startsWith(q, ignoreCase = true)) 0 else 1 }
            .take(count)
    }

    // ── App shortcuts ────────────────────────────────────────────────────────────
    /** Something an app offers to do directly ("New message"), with its app. */
    class Hit(val app: AppEntry, val shortcut: AppShortcut)

    private const val MIN_QUERY = 2
    private const val MAX_SHORTCUTS = 4

    /**
     * Which of [all] (app → shortcut label) fit: first those of the app that is being typed, then every shortcut with a word
     * that starts with the text. Locked and hidden apps offer none, their shortcuts name people and places.
     */
    fun <T> matchShortcuts(all: List<Triple<AppEntry, String, T>>, query: String): List<Triple<AppEntry, String, T>> {
        val q = query.trim()
        if (q.length < MIN_QUERY) return emptyList()
        val open = all.filter { (a, label, _) -> label.isNotBlank() && a.key !in excluded && AppLocks.of(a.key) == AppLocks.State.Open }
        val top = open.map { it.first }.filter { it.label.startsWith(q, ignoreCase = true) }.minByOrNull { it.label.length }
        val ofApp = open.filter { it.first.key == top?.key }
        val byName = open.filter { (_, label, _) -> label.startsWith(q, ignoreCase = true) || label.contains(" $q", ignoreCase = true) }
        return (ofApp + byName).distinctBy { it.first.key + it.second }.take(MAX_SHORTCUTS)
    }

    // ── Assistant ────────────────────────────────────────────────────────────────
    /** Assistant apps that take a text; only those installed are offered. */
    private val KNOWN = listOf("com.google.android.apps.bard", "com.openai.chatgpt", "com.anthropic.claude", "com.microsoft.copilot",
        "ai.perplexity.app.android", "ai.mistral.chat", "ai.x.grok", "com.deepseek.chat")

    class Assistant(val pkg: String, val label: String)

    fun assistants(c: Context): List<Assistant> = listOfNotNull(onPhone(c)) + others(c)

    /** The assistant that runs on the phone, once its model is downloaded. It goes by the launcher's own package. */
    private fun onPhone(c: Context): Assistant? =
        AssistantSettings.usable(c)?.let { Assistant(c.packageName, c.getString(R.string.assistant_on_phone)) }

    fun isOnPhone(c: Context, a: Assistant?) = a?.pkg == c.packageName

    /** Installed assistant apps; a question is handed to them, their answer stays with them. */
    fun others(c: Context): List<Assistant> = KNOWN.mapNotNull { p ->
        if (sendIntent(p, "").resolveActivity(c.packageManager) == null) return@mapNotNull null
        runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(p, 0)).toString() }.getOrNull()?.let { Assistant(p, it) }
    }

    /** The chosen assistant if it is still installed. */
    fun current(c: Context): Assistant? = assistant?.let { a -> assistants(c).firstOrNull { it.pkg == a } }

    private fun sendIntent(pkg: String, text: String) = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(pkg).putExtra(Intent.EXTRA_TEXT, text)

    /** Opens the assistant with the question filled in (Android offers no way to send it off as well). */
    fun ask(c: Context, a: Assistant, question: String) {
        runCatching { c.startActivity(sendIntent(a.pkg, question.trim()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { android.util.Log.w("AppSearch", "ask", it) }
    }

    private val ASKING = setOf("who", "what", "when", "where", "why", "how", "which", "whose", "can", "could", "should", "is", "are", "do", "does", "did",
        "will", "would", "tell", "explain", "write", "summarize", "translate",
        "wer", "was", "wann", "wo", "warum", "wieso", "wie", "welche", "welcher", "welches", "kann", "kannst", "soll", "ist", "sind", "erkläre", "schreibe", "übersetze")

    /** Reads like a question or a request rather than the name of something: then Return asks instead of searching. */
    fun isQuestion(text: String): Boolean {
        val t = text.trim()
        if (t.endsWith("?")) return t.length > 1
        val words = t.split(Regex("\\s+"))
        return words.size >= 3 && words.first().lowercase() in ASKING
    }
}
