package io.github.janhurn9400.liquidy.data

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.design.DesignTokens

/** How a home screen page looks while it is swiped away or in (the jailbreak classics, "Barrel" and friends). */
enum class PageEffect { None, Barrel, CubeOut, CubeIn, Stack, Spin, Flip }

/** Gestures the user can give an action of their own (the "Activator" idea). */
enum class TweakGesture { DoubleTap, SwipeUp, SwipeDown }

/**
 * What a gesture does. [Default] leaves the gesture as the launcher has it (swipe down: search; the others: nothing).
 * [systemAction] is set where Android only offers it to an accessibility service.
 */
enum class TweakAction(val systemAction: Int? = null) {
    Default,
    Search,
    Flashlight,
    LockScreen(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN),
    Screenshot(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT),
    RecentApps(AccessibilityService.GLOBAL_ACTION_RECENTS),
    Notifications,
    EditHome,
}

/**
 * Settings › Tweaks: customizations iPhone jailbreaks were known for, as far as a launcher can do them without root.
 * Everything is off by default, so the home screen looks and behaves like the original until the user asks otherwise.
 */
object Tweaks {
    private const val PREFS = "tweaks"

    /** Most icons the scrolling dock holds (the layout store keeps as many). */
    const val SCROLL_DOCK_SLOTS = 8

    var pageEffect by mutableStateOf(PageEffect.None)
        private set
    var endlessPages by mutableStateOf(false)
        private set
    var nestedFolders by mutableStateOf(false)
        private set
    var lockApps by mutableStateOf(false)
        private set
    var iconPreview by mutableStateOf(false)
        private set
    var iconMore by mutableStateOf(false)
        private set
    /** Home screen grid (normal style). Changing it goes through HomeModel.regrid, which moves the icons along. */
    var gridColumns by mutableStateOf(DesignTokens.GRID_COLUMNS)
        private set
    var gridRows by mutableStateOf(DesignTokens.GRID_ROWS)
        private set
    val GRIDS = listOf(4 to 6, 4 to 7, 5 to 6, 5 to 7)

    var scrollingDock by mutableStateOf(false)
        private set
    var clearDock by mutableStateOf(false)
        private set
    var hideLabels by mutableStateOf(false)
        private set
    var hideBadges by mutableStateOf(false)
        private set
    var hideSearchPill by mutableStateOf(false)
        private set

    /** Shown instead of the network's name; blank = the network's name. */
    var carrier by mutableStateOf("")
        private set

    /** Apps kept under an app's icon (icon key → icon keys). */
    private var hiddenUnder by mutableStateOf(emptyMap<String, List<String>>())

    fun under(key: String): List<String> = hiddenUnder[key].orEmpty()

    fun setUnder(c: Context, key: String, apps: List<String>) {
        hiddenUnder = hiddenUnder + (key to apps)
        prefs(c).edit().putString("under.$key", apps.joinToString("\n")).apply()
    }

    private var actions by mutableStateOf(emptyMap<TweakGesture, TweakAction>())

    fun action(g: TweakGesture): TweakAction = actions[g] ?: TweakAction.Default

    private fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The grid is stored with the layout it belongs to: a restored backup must not reflow a 5-column layout into 4. */
    private fun gridPrefs(c: Context): SharedPreferences = c.getSharedPreferences("layout", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        pageEffect = PageEffect.entries.firstOrNull { it.name == p.getString("pageEffect", null) } ?: PageEffect.None
        endlessPages = p.getBoolean("endlessPages", false)
        nestedFolders = p.getBoolean("nestedFolders", false)
        lockApps = p.getBoolean("lockApps", false)
        iconPreview = p.getBoolean("iconPreview", false)
        iconMore = p.getBoolean("iconMore", false)
        hiddenUnder = p.all.entries.filter { it.key.startsWith("under.") }
            .associate { it.key.removePrefix("under.") to (it.value as? String).orEmpty().split('\n').filter(String::isNotBlank) }
        val grid = gridPrefs(c).takeIf { it.contains("gridColumns") } ?: p // first builds with grids kept it with the tweaks
        // foldables and tablets have no grid setting (the Duo layout is fixed), so a grid restored from a phone is ignored
        val phone = !FoldableStyle.supportsDuo(c)
        gridColumns = if (phone) grid.getInt("gridColumns", DesignTokens.GRID_COLUMNS) else DesignTokens.GRID_COLUMNS
        gridRows = if (phone) grid.getInt("gridRows", DesignTokens.GRID_ROWS) else DesignTokens.GRID_ROWS
        scrollingDock = p.getBoolean("scrollingDock", false)
        clearDock = p.getBoolean("clearDock", false)
        hideLabels = p.getBoolean("hideLabels", false)
        hideBadges = p.getBoolean("hideBadges", false)
        hideSearchPill = p.getBoolean("hideSearchPill", false)
        carrier = p.getString("carrier", "").orEmpty()
        actions = TweakGesture.entries.associateWith { g ->
            TweakAction.entries.firstOrNull { it.name == p.getString("gesture.${g.name}", null) } ?: TweakAction.Default
        }
    }

    fun setPageEffect(c: Context, e: PageEffect) { pageEffect = e; prefs(c).edit().putString("pageEffect", e.name).apply() }
    fun setEndlessPages(c: Context, on: Boolean) { endlessPages = on; put(c, "endlessPages", on) }
    fun setIconPreview(c: Context, on: Boolean) { iconPreview = on; put(c, "iconPreview", on) }
    fun setNestedFolders(c: Context, on: Boolean) { nestedFolders = on; put(c, "nestedFolders", on) }
    fun setLockApps(c: Context, on: Boolean) { lockApps = on; put(c, "lockApps", on) }
    fun setIconMore(c: Context, on: Boolean) { iconMore = on; put(c, "iconMore", on) }
    fun setGrid(c: Context, columns: Int, rows: Int) {
        gridColumns = columns
        gridRows = rows
        gridPrefs(c).edit().putInt("gridColumns", columns).putInt("gridRows", rows).apply()
    }
    fun setScrollingDock(c: Context, on: Boolean) { scrollingDock = on; put(c, "scrollingDock", on) }
    fun setClearDock(c: Context, on: Boolean) { clearDock = on; put(c, "clearDock", on) }
    fun setHideLabels(c: Context, on: Boolean) { hideLabels = on; put(c, "hideLabels", on) }
    fun setHideBadges(c: Context, on: Boolean) { hideBadges = on; put(c, "hideBadges", on) }
    fun setHideSearchPill(c: Context, on: Boolean) { hideSearchPill = on; put(c, "hideSearchPill", on) }
    fun setCarrier(c: Context, name: String) { carrier = name; prefs(c).edit().putString("carrier", name).apply() }

    fun setAction(c: Context, g: TweakGesture, a: TweakAction) {
        actions = actions + (g to a)
        prefs(c).edit().putString("gesture.${g.name}", a.name).apply()
    }

    private fun put(c: Context, key: String, on: Boolean) = prefs(c).edit().putBoolean(key, on).apply()
}
