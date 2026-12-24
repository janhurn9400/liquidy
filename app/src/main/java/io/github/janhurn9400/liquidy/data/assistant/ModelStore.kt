package io.github.janhurn9400.liquidy.data.assistant

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.data.AppSearch
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The models the on-phone assistant can run (Gemma 4, Apache-2.0). Each is pinned to one revision and checksum, so a
 * download is either exactly this file or it is thrown away.
 */
enum class Model(val label: String, val repo: String, val revision: String, val file: String, val bytes: Long, val sha256: String) {
    Small("Gemma 4 E2B", "gemma-4-E2B-it-litert-lm", "2e12bfd869b2962984f97a1f2a26807316d534cc", "gemma-4-E2B-it.litertlm",
        2_588_147_712, "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c"),
    Large("Gemma 4 E4B", "gemma-4-E4B-it-litert-lm", "80a37bb066c198b9464c839124b8541c33d5463f", "gemma-4-E4B-it.litertlm",
        3_486_040_064, "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d");

    val url get() = "https://huggingface.co/litert-community/$repo/resolve/$revision/$file?download=true"
}

/**
 * Downloads and removes the models. Android's download manager does the transfer, so it goes on while Liquidy is closed
 * and resumes after a lost connection; Wi-Fi only.
 */
object ModelStore {
    sealed interface State {
        data object Absent : State
        data class Loading(val done: Long, val total: Long, val waiting: Boolean) : State
        data object Checking : State
        data class Failed(val space: Boolean) : State
        data object Ready : State
    }

    private var states by mutableStateOf<Map<Model, State>>(emptyMap())

    private val refreshing = mutableSetOf<Model>()

    /** The model needs a 64-bit processor. */
    val supported: Boolean get() = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()

    private fun dir(c: Context) = c.getExternalFilesDir("assistant")
    fun file(c: Context, m: Model): File = File(dir(c), m.file)
    private fun part(c: Context, m: Model): File = File(dir(c), m.file + ".part")

    fun ready(c: Context, m: Model): Boolean = file(c, m).length() == m.bytes
    fun state(c: Context, m: Model): State = states[m] ?: if (ready(c, m)) State.Ready else State.Absent

    private fun set(m: Model, s: State) { states = states + (m to s) }
    private fun prefs(c: Context) = c.getSharedPreferences("assistant", Context.MODE_PRIVATE)
    private fun manager(c: Context) = c.getSystemService(DownloadManager::class.java)
    private fun downloadId(c: Context, m: Model) = prefs(c).getLong("download_${m.name}", -1L)

    fun download(c: Context, m: Model) {
        if (downloadId(c, m) >= 0) return
        val d = dir(c) ?: return set(m, State.Failed(space = false))
        part(c, m).delete()
        if (d.usableSpace < m.bytes + SPARE_BYTES) return set(m, State.Failed(space = true))
        val request = DownloadManager.Request(Uri.parse(m.url))
            .setTitle(m.label)
            .setDestinationInExternalFilesDir(c, "assistant", part(c, m).name)
            .setAllowedOverMetered(false)
            .setAllowedOverRoaming(false)
        runCatching { manager(c).enqueue(request) }
            .onSuccess { prefs(c).edit().putLong("download_${m.name}", it).apply(); set(m, State.Loading(0, m.bytes, false)) }
            .onFailure { android.util.Log.w(TAG, "download", it); set(m, State.Failed(space = false)) }
    }

    /** Cancels a running download, or removes the model. */
    fun delete(c: Context, m: Model) {
        val id = downloadId(c, m)
        if (id >= 0) runCatching { manager(c).remove(id) }
        prefs(c).edit().remove("download_${m.name}").apply()
        part(c, m).delete(); file(c, m).delete()
        set(m, State.Absent)
    }

    /** Looks at a running download. Checks a finished file and takes it over. Main thread. */
    suspend fun refresh(c: Context, m: Model) {
        if (!refreshing.add(m)) return
        try { look(c, m) } finally { refreshing.remove(m) }
    }

    private suspend fun look(c: Context, m: Model) {
        val id = downloadId(c, m)
        if (id < 0) return
        var status = -1; var done = 0L; var reason = 0
        manager(c).query(DownloadManager.Query().setFilterById(id))?.use { q ->
            if (q.moveToFirst()) {
                status = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                done = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                reason = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            }
        }
        when (status) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                set(m, State.Checking)
                val good = withContext(Dispatchers.IO) { sha256(part(c, m)) == m.sha256 && part(c, m).renameTo(file(c, m)) }
                delete(c, m, keepModel = good)
                set(m, if (good) State.Ready else State.Failed(space = false))
                // the first model chosen nothing else for: it answers from now on
                AppSearch.load(c)
                if (good && AppSearch.assistant == null) AppSearch.setAssistant(c, c.packageName)
            }
            DownloadManager.STATUS_FAILED, -1 -> {
                delete(c, m)
                set(m, State.Failed(space = reason == DownloadManager.ERROR_INSUFFICIENT_SPACE))
            }
            else -> set(m, State.Loading(done, m.bytes, waiting = status == DownloadManager.STATUS_PAUSED))
        }
    }

    private fun delete(c: Context, m: Model, keepModel: Boolean) {
        val id = downloadId(c, m)
        // remove() also deletes the downloaded file: the model has been renamed away from it by now
        if (id >= 0) runCatching { manager(c).remove(id) }
        prefs(c).edit().remove("download_${m.name}").apply()
        part(c, m).delete()
        if (!keepModel) file(c, m).delete()
    }

    internal fun sha256(f: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private const val SPARE_BYTES = 500_000_000L
    private const val TAG = "ModelStore"
}
