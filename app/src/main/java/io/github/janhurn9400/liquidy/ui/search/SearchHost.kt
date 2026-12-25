package io.github.janhurn9400.liquidy.ui.search

import android.content.Context
import androidx.compose.ui.geometry.Rect
import io.github.janhurn9400.liquidy.data.AppEntry
import io.github.janhurn9400.liquidy.data.AppRepository
import io.github.janhurn9400.liquidy.data.AppSearch
import io.github.janhurn9400.liquidy.data.UniversalSearch

/** What the search page needs from where it is shown: the home screen (HomeModel) or over an app ([SearchOverApps]). */
interface SearchHost {
    var query: String
    val searchOpen: Boolean
    /** Offset of the suggestions block (pt), its visibility and blur 0…1 (M-SEARCH-BLOCK). */
    val blockOffset: Float
    fun searchBlockAlpha(): Float
    fun searchBlockBlurFraction(): Float
    fun searchSuggestions(count: Int): List<AppEntry>
    fun searchResults(count: Int): List<AppEntry>
    fun closeSearch(animated: Boolean = true)
    val searchRepository: AppRepository
    /** Apps whose shortcuts are searched. */
    val searchableApps: Collection<AppEntry>
    /** Shown by an activity (which can ask for permissions). */
    val inActivity: Boolean
    /** On the Lock Screen: apps and the calculator only, nothing from contacts, files or other apps. */
    val appsOnly: Boolean get() = false
    /** Hands the question to the assistant on the phone; false where its answer cannot be shown (over another app). */
    fun askOnPhone(c: Context, question: String): Boolean = false
    /** The host is showing "Search or Ask". */
    val askShown: Boolean get() = false
}

/** Return key: a question goes to the assistant, otherwise the app that is being typed opens, otherwise the web search. */
internal fun submitSearch(c: Context, host: SearchHost, onLaunch: (AppEntry, Rect) -> Unit) {
    val q = host.query
    if (q.isBlank()) { host.closeSearch(); return }
    if (host.appsOnly) {
        host.searchResults(1).firstOrNull()?.takeIf { it.label.startsWith(q.trim(), ignoreCase = true) }?.let { onLaunch(it, Rect.Zero) }
        return
    }
    AppSearch.remember(c, q)
    val assistant = AppSearch.current(c)
    val app = host.searchResults(1).firstOrNull()?.takeIf { it.label.startsWith(q.trim(), ignoreCase = true) }
    when {
        app != null -> onLaunch(app, Rect.Zero)
        // in "Search or Ask" everything that is not an app goes to the assistant on the phone ("set a timer" is no question)
        AppSearch.isOnPhone(c, assistant) && (host.askShown || AppSearch.isQuestion(q)) && host.askOnPhone(c, q) -> return
        assistant != null && !AppSearch.isOnPhone(c, assistant) && AppSearch.isQuestion(q) -> AppSearch.ask(c, assistant, q)
        else -> UniversalSearch.searchWeb(c, q)
    }
    host.closeSearch(animated = false)
}
