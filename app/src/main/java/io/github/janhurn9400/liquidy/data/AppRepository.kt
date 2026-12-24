package io.github.janhurn9400.liquidy.data

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.Collator

/** App shortcut from Android (LauncherApps) — in the iOS menu as a monochrome glyph + text. */
class AppShortcut(val label: String, val glyph: ImageBitmap?, val info: android.content.pm.ShortcutInfo)

data class AppEntry(
    val key: String,
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    val icon: ImageBitmap,
    /** ApplicationInfo.category (for folder names + App Library). */
    val category: Int = android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED,
    val installTime: Long = 0L,
)

/**
 * Layers for Dark/Clear/Tinted — computed only when needed (≈ 2 bitmaps per app) and stored as Compose state,
 * so the icons redraw as soon as their layers are done.
 */
object IconLayerCache {
    val map = androidx.compose.runtime.mutableStateMapOf<String, IconLayers>()
}

/**
 * App list via LauncherApps (like Launcher3), incl. a callback on install/uninstall.
 * The layout (pages/dock/folders) is managed by HomeModel + LayoutStore.
 */
class AppRepository(val context: Context, private val iconSizePx: Int) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _apps = MutableStateFlow<List<AppEntry>?>(null)
    /** null = not loaded yet. Order: alphabetical. */
    val apps: StateFlow<List<AppEntry>?> = _apps

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = changed(listOfNotNull(packageName))
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = changed(listOfNotNull(packageName))
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = changed(listOfNotNull(packageName))
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = changed(packageNames.orEmpty().asList())
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = changed(packageNames.orEmpty().asList())
    }

    /** Rendered icons by app key: a package event then only draws the icons of that package again. */
    private val icons = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()
    private var loading: Job? = null

    /** Main thread (LauncherApps callback). */
    private fun changed(packages: List<String>) {
        fun of(key: String) = packages.any { key.startsWith("$it/") }
        icons.keys.removeAll(::of)
        IconLayerCache.map.keys.filter(::of).forEach { IconLayerCache.map.remove(it) } // else an updated app keeps its old styled icon
        load(EVENT_SETTLE_MS)
    }

    fun start() {
        IconPacks.load(context)
        IconPacks.onChanged = { IconLayerCache.map.clear(); reload() }
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        reload()
    }

    fun stop() = launcherApps.unregisterCallback(callback)

    /** Everything from scratch, icons included (start, another icon pack or icon choice). */
    fun reload() {
        icons.clear()
        load(0)
    }

    /** Only the newest load publishes: an older, slower one must not overwrite it. Call on the main thread. */
    private fun load(delayMs: Long) {
        loading?.cancel()
        loading = scope.launch {
            delay(delayMs) // an app update sends several events in a row
            val own = context.packageName
            val apps = userManager.userProfiles.flatMap { user ->
                launcherApps.getActivityList(null, user)
                    .filter { it.componentName.packageName != own }
                    .map { info ->
                        ensureActive()
                        val key = info.componentName.flattenToShortString() + "#" + userManager.getSerialNumberForUser(user)
                        AppEntry(
                            key = key,
                            label = info.label.toString(),
                            component = info.componentName,
                            user = user,
                            icon = icons[key] ?: info.getIcon(0).let { orig ->
                                val pack = runCatching { IconPacks.icon(context, info.componentName, orig, iconSizePx) }.getOrNull()
                                IconRenderer.render(pack ?: orig, iconSizePx, fullBleed = pack != null)
                            }.also { ensureActive(); icons[key] = it },
                            category = info.applicationInfo.category,
                            installTime = runCatching { context.packageManager.getPackageInfo(info.componentName.packageName, 0).firstInstallTime }.getOrDefault(0L),
                        )
                    }
            }
            val collator = Collator.getInstance()
            ensureActive()
            _apps.value = apps.sortedWith { a, b -> collator.compare(a.label, b.label) }.also { latest = it }
        }
    }

    /** Package name heuristic for an iOS-like default dock: phone, messages, browser, music/camera. */
    fun defaultDock(apps: List<AppEntry>): List<AppEntry> {
        val dock = mutableListOf<AppEntry>()
        listOf("dialer", "messaging", "chrome", "music", "camera").forEach { hint ->
            if (dock.size < 4) apps.firstOrNull { it.component.packageName.contains(hint) && it !in dock }?.let { dock += it }
        }
        return dock
    }

    /**
     * Folder name like on iOS from the app category (iOS: App Store category, Android: ApplicationInfo.category).
     * Both apps of the same category → its name, otherwise that of the target icon; without a category "Folder".
     */
    fun folderName(target: AppEntry?, dragged: AppEntry?): String {
        val undefined = android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED
        val c = target?.category?.takeIf { it != undefined } ?: dragged?.category ?: undefined
        return categoryName(c)
    }

    fun categoryName(c: Int): String {
        val res = when (c) {
            android.content.pm.ApplicationInfo.CATEGORY_GAME -> io.github.janhurn9400.liquidy.R.string.folder_games
            android.content.pm.ApplicationInfo.CATEGORY_AUDIO -> io.github.janhurn9400.liquidy.R.string.folder_music
            android.content.pm.ApplicationInfo.CATEGORY_VIDEO -> io.github.janhurn9400.liquidy.R.string.folder_entertainment
            android.content.pm.ApplicationInfo.CATEGORY_IMAGE -> io.github.janhurn9400.liquidy.R.string.folder_photo
            android.content.pm.ApplicationInfo.CATEGORY_SOCIAL -> io.github.janhurn9400.liquidy.R.string.folder_social
            android.content.pm.ApplicationInfo.CATEGORY_NEWS -> io.github.janhurn9400.liquidy.R.string.folder_news
            android.content.pm.ApplicationInfo.CATEGORY_MAPS -> io.github.janhurn9400.liquidy.R.string.folder_navigation
            android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY -> io.github.janhurn9400.liquidy.R.string.folder_productivity
            android.content.pm.ApplicationInfo.CATEGORY_ACCESSIBILITY -> io.github.janhurn9400.liquidy.R.string.folder_utilities
            else -> io.github.janhurn9400.liquidy.R.string.folder_default
        }
        return context.getString(res)
    }

    fun uninstall(app: AppEntry) {
        val intent = android.content.Intent(android.content.Intent.ACTION_DELETE, android.net.Uri.fromParts("package", app.component.packageName, null))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun isSystemApp(app: AppEntry): Boolean = runCatching {
        val ai = context.packageManager.getApplicationInfo(app.component.packageName, 0)
        (ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
    }.getOrDefault(true)

    /**
     * Computes missing style layers in the background (at display size, not at the 1.5× icon resolution)
     * and stores them piece by piece in the cache. Called only when a style other than Default is active.
     */
    suspend fun ensureLayers(apps: Collection<AppEntry>) = kotlinx.coroutines.withContext(Dispatchers.Default) {
        val px = (iconSizePx / ICON_OVERSAMPLE).toInt()
        for (app in apps) {
            if (IconLayerCache.map.containsKey(app.key)) continue
            val info = runCatching {
                launcherApps.resolveActivity(android.content.Intent().setComponent(app.component), app.user)
            }.getOrNull() ?: continue
            // computing a glyph (plate removal at 4× supersampling) is slow → cached on disk per app version, pack and size
            val version = runCatching { context.packageManager.getPackageInfo(app.component.packageName, 0).longVersionCode }.getOrDefault(0L)
            val name = (app.key + "|" + version + "|" + (IconPacks.selected ?: "") + "|" + (IconPacks.overrideOf(app.component) ?: "") + "|" + px + "|" + LAYER_CACHE_VERSION).hashCode().toUInt().toString(16)
            val dir = java.io.File(context.cacheDir, "iconlayers").apply { mkdirs() }
            val gf = java.io.File(dir, "${name}_g.png"); val mf = java.io.File(dir, "${name}_m.png")
            val cached = if (gf.exists() && mf.exists()) runCatching {
                IconLayers(android.graphics.BitmapFactory.decodeFile(gf.path).frozen().asImageBitmap(), android.graphics.BitmapFactory.decodeFile(mf.path).frozen().asImageBitmap())
            }.getOrNull() else null
            val layers = cached ?: runCatching {
                val orig = info.getIcon(0)
                val pack = IconPacks.icon(context, info.componentName, orig, px)
                val (glyph, mono) = IconRenderer.layers(pack ?: orig, px, fullBleed = pack != null)
                runCatching {
                    gf.outputStream().use { glyph.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    mf.outputStream().use { mono.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                }
                IconLayers(glyph, mono)
            }.getOrNull() ?: continue
            kotlinx.coroutines.withContext(Dispatchers.Main) { IconLayerCache.map[app.key] = layers }
        }
    }

    /**
     * The native app shortcuts (manifest + dynamic), as Launcher3 shows them on long press: by rank, max. [MAX_SHORTCUTS].
     * Only available if we're the default launcher (hasShortcutHostPermission).
     */
    fun shortcuts(app: AppEntry, glyphPx: Int): List<AppShortcut> {
        if (!runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)) return emptyList()
        val q = LauncherApps.ShortcutQuery()
            .setPackage(app.component.packageName)
            .setActivity(app.component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC)
        val list = runCatching { launcherApps.getShortcuts(q, app.user) }.getOrNull().orEmpty()
            .filter { it.isEnabled }
            .sortedWith(compareBy({ if (it.isDeclaredInManifest) 0 else 1 }, { it.rank }))
            .take(MAX_SHORTCUTS)
        return list.map { s ->
            val label = (s.shortLabel ?: s.longLabel ?: "").toString()
            val glyph = runCatching { launcherApps.getShortcutIconDrawable(s, context.resources.displayMetrics.densityDpi) }
                .getOrNull()?.let { IconRenderer.glyph(it, glyphPx) }
            AppShortcut(label, glyph, s)
        }
    }

    fun startShortcut(s: AppShortcut, sourceBounds: Rect) {
        runCatching { launcherApps.startShortcut(s.info, sourceBounds, null) }
    }

    fun showAppInfo(app: AppEntry, sourceBounds: Rect) {
        launcherApps.startAppDetailsActivity(app.component, app.user, sourceBounds, null)
    }

    fun launch(app: AppEntry, sourceBounds: Rect, options: Bundle?) {
        launcherApps.startMainActivity(app.component, app.user, sourceBounds, options)
    }

    /** Labels of every shortcut of [apps], for the search (glyphs only for what is shown: [shortcut]). */
    fun shortcutIndex(apps: Collection<AppEntry>): List<Triple<AppEntry, String, android.content.pm.ShortcutInfo>> {
        if (!runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)) return emptyList()
        val q = LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC)
        return apps.groupBy { it.user }.flatMap { (user, own) ->
            val byComponent = own.associateBy { it.component }
            runCatching { launcherApps.getShortcuts(q, user) }.getOrNull().orEmpty().filter { it.isEnabled }.sortedBy { it.rank }
                .mapNotNull { s -> byComponent[s.activity]?.let { Triple(it, (s.shortLabel ?: s.longLabel ?: "").toString(), s) } }
        }
    }

    fun shortcut(label: String, s: android.content.pm.ShortcutInfo, glyphPx: Int): AppShortcut =
        AppShortcut(label, runCatching { launcherApps.getShortcutIconDrawable(s, context.resources.displayMetrics.densityDpi) }
            .getOrNull()?.let { IconRenderer.glyph(it, glyphPx) }, s)

    companion object {
        /** Last loaded list in this process, for the search over apps. */
        var latest by androidx.compose.runtime.mutableStateOf<List<AppEntry>?>(null)
            private set
        const val MAX_SHORTCUTS = 4
        private const val EVENT_SETTLE_MS = 200L
        /** MainActivity renders icons at 1.5× size (for enlarging); style layers are fine at display size. */
        const val ICON_OVERSAMPLE = 1.5f
    } // Launcher3: at most 4 shortcuts in the popup
}

/** Bump when the glyph computation changes, so old cached layers are recomputed. */
private const val LAYER_CACHE_VERSION = 4
