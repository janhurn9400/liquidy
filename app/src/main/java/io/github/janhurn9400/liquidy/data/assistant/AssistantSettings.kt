package io.github.janhurn9400.liquidy.data.assistant

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What the user chose for the on-phone assistant. Everything that goes online starts switched off. Kept in its own
 * preferences file, which is not part of the cloud backup (it can hold a key).
 */
object AssistantSettings {
    var model by mutableStateOf(Model.Small)
        private set
    /** Wikipedia and weather. */
    var facts by mutableStateOf(false)
        private set
    var search by mutableStateOf(SearchSource.Off)
        private set
    var braveKey by mutableStateOf("")
        private set
    var searxUrl by mutableStateOf("")
        private set

    private var loaded = false
    private fun prefs(c: Context) = c.getSharedPreferences("assistant", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(c)
        model = Model.entries.firstOrNull { it.name == p.getString("model", null) } ?: Model.Small
        facts = p.getBoolean("facts", false)
        search = SearchSource.entries.firstOrNull { it.name == p.getString("search", null) } ?: SearchSource.Off
        braveKey = p.getString("braveKey", "").orEmpty()
        searxUrl = p.getString("searxUrl", "").orEmpty()
    }

    fun setModel(c: Context, m: Model) { model = m; prefs(c).edit().putString("model", m.name).apply() }
    fun setFacts(c: Context, on: Boolean) { facts = on; prefs(c).edit().putBoolean("facts", on).apply() }
    fun setSearch(c: Context, s: SearchSource) { search = s; prefs(c).edit().putString("search", s.name).apply() }
    fun setBraveKey(c: Context, key: String) { braveKey = key; prefs(c).edit().putString("braveKey", key).apply() }
    fun setSearxUrl(c: Context, url: String) { searxUrl = url; prefs(c).edit().putString("searxUrl", url).apply() }

    /** The model that answers: the chosen one if it is downloaded, else any that is. */
    fun usable(c: Context): Model? {
        load(c)
        if (!ModelStore.supported) return null
        return model.takeIf { ModelStore.ready(c, it) } ?: Model.entries.firstOrNull { ModelStore.ready(c, it) }
    }
}
