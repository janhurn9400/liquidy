package io.github.janhurn9400.liquidy.ui.widgets

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.AppLocks
import io.github.janhurn9400.liquidy.design.ShortcutsWidgetLayout as L
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal class ShortcutTile(val label: String, val icon: ImageBitmap?, val open: () -> Unit)

/**
 * The order of the tiles: the apps you use most first, and one shortcut of each before any app gets a second one.
 * [items] are (package, rank inside the app); returns their indices.
 */
internal fun shortcutOrder(items: List<Pair<String, Int>>, usage: Map<String, Long>, count: Int): List<Int> {
    val byApp = items.indices.groupBy { items[it].first }.toSortedMap(compareByDescending<String> { usage[it] ?: 0L }.thenBy { it })
        .values.map { list -> list.sortedBy { items[it].second } }
    val out = ArrayList<Int>()
    var round = 0
    while (out.size < count && byApp.any { it.size > round }) {
        byApp.forEach { if (it.size > round && out.size < count) out += it[round] }
        round++
    }
    return out
}

/** One colour or nothing where the glyph belongs (the middle of the icon). */
internal fun isBlank(icon: android.graphics.Bitmap): Boolean {
    val from = icon.width / 5; val to = icon.width - from
    val first = icon.getPixel(icon.width / 2, icon.height / 2)
    for (y in from until to) for (x in from until to) {
        val p = icon.getPixel(x, y)
        if (kotlin.math.abs((p ushr 24) - (first ushr 24)) > 24 || kotlin.math.abs((p shr 16 and 255) - (first shr 16 and 255)) > 24 ||
            kotlin.math.abs((p shr 8 and 255) - (first shr 8 and 255)) > 24 || kotlin.math.abs((p and 255) - (first and 255)) > 24) return false
    }
    return true
}

/** null = not the default home app, so Android does not hand out other apps' shortcuts. */
private fun loadTiles(context: Context, count: Int): List<ShortcutTile>? {
    val launcher = context.getSystemService(LauncherApps::class.java) ?: return null
    if (!runCatching { launcher.hasShortcutHostPermission() }.getOrDefault(false)) return null
    val me = Process.myUserHandle()
    val query = LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC)
    // hidden apps give nothing away here either
    val all: List<ShortcutInfo> = runCatching { launcher.getShortcuts(query, me) }.getOrNull().orEmpty()
        .filter { it.isEnabled && AppLocks.of(context, it.`package`, me) != AppLocks.State.Hidden }
    val now = System.currentTimeMillis()
    // empty without "Usage access": then the apps go by name
    val usage = runCatching { context.getSystemService(UsageStatsManager::class.java)!!.queryAndAggregateUsageStats(now - L.usageWindowMs, now)
        .mapValues { it.value.totalTimeInForeground } }.getOrDefault(emptyMap())
    return shortcutOrder(all.map { it.`package` to (if (it.isDeclaredInManifest) 0 else 100) + it.rank }, usage, count).map { i ->
        val s = all[i]
        val px = (L.icon * context.resources.displayMetrics.density).toInt()
        fun picture(d: android.graphics.drawable.Drawable?) = d?.let {
            val b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
            it.setBounds(0, 0, px, px); it.draw(android.graphics.Canvas(b)); b
        }
        // some shortcut icons come out as an empty disc: the app's own icon then
        val icon = (runCatching { picture(launcher.getShortcutIconDrawable(s, context.resources.displayMetrics.densityDpi)) }.getOrNull()?.takeUnless { isBlank(it) }
            ?: runCatching { picture(context.packageManager.getApplicationIcon(s.`package`)) }.getOrNull())?.asImageBitmap()
        ShortcutTile((s.shortLabel ?: s.longLabel ?: "").toString(), icon) {
            val start = { runCatching { launcher.startShortcut(s, null, null) }; Unit }
            io.github.janhurn9400.liquidy.data.LockScreen.unlockThen {
                if (AppLocks.of(context, s.`package`, me) == AppLocks.State.Open) start() else AppLocks.unlock(context, (s.shortLabel ?: "").toString(), start)
            }
        }
    }
}

/** App shortcuts as coloured tiles (the original's Shortcuts widget): 4 small, 8 wide, 16 large. */
@Composable
internal fun ShortcutsWidget(cols: Int, rows: Int, modifier: Modifier) {
    val context = LocalContext.current
    val columns = if (cols >= 4) 4 else 2
    val lines = if (rows >= 4) 4 else 2
    var tiles by remember(columns, lines) { mutableStateOf<List<ShortcutTile>?>(emptyList()) }
    LaunchedWhileStarted(columns, lines) {
        while (true) { tiles = withContext(Dispatchers.IO) { loadTiles(context, columns * lines) }; delay(L.refreshMs) }
    }
    ShortcutGrid(tiles, columns, lines, modifier)
}

@Composable
internal fun ShortcutGrid(tiles: List<ShortcutTile>?, columns: Int, lines: Int, modifier: Modifier) {
    Box(modifier.background(widgetBackground(L.background)).padding(L.pad.dp), contentAlignment = Alignment.Center) {
        if (tiles.isNullOrEmpty()) {
            BasicText(stringResource(if (tiles == null) R.string.widget_shortcuts_default else R.string.widget_shortcuts_empty),
                style = TextStyle(fontFamily = Inter, fontSize = L.textSize.sp, color = Color.White.copy(alpha = L.hintAlpha), textAlign = TextAlign.Center))
            return@Box
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(L.gap.dp)) {
            repeat(lines) { line ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(L.gap.dp)) {
                    repeat(columns) { column ->
                        val i = line * columns + column
                        val tile = tiles.getOrNull(i)
                        if (tile == null) Spacer(Modifier.weight(1f).fillMaxSize())
                        else {
                            // on glass (Clear, Tinted) coloured tiles turn near white under the style and swallow their white
                            // labels: a faint pane there instead
                            val colours = if (LocalWidgetTinted.current) L.glassTile to L.glassTile else L.tiles[i % L.tiles.size]
                            Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(L.corner.dp))
                                .background(Brush.verticalGradient(listOf(colours.first, colours.second))).widgetTap(tile.open).padding(L.tilePad.dp)) {
                                tile.icon?.let { Image(it, null, Modifier.size(L.icon.dp).clip(CircleShape)) }
                                BasicText(tile.label, Modifier.align(Alignment.BottomStart),
                                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = L.textSize.sp, color = Color.White),
                                    overflow = TextOverflow.Ellipsis,
                                    // a single word gets one line and shrinks to it, rather than breaking in the middle
                                    maxLines = if (' ' in tile.label.trim()) 2 else 1,
                                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = L.minTextSize.sp, maxFontSize = L.textSize.sp))
                            }
                        }
                    }
                }
            }
        }
    }
}
