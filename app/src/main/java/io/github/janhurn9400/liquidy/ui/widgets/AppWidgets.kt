package io.github.janhurn9400.liquidy.ui.widgets

import android.app.Activity
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.janhurn9400.liquidy.data.AppEntry
import io.github.janhurn9400.liquidy.data.WidgetSpec
import io.github.janhurn9400.liquidy.ui.home.WIDGET_SIZES
import io.github.janhurn9400.liquidy.ui.home.WIDGET_XL

/**
 * Which widget an app's icon turns into (size bar in its menu): our own for the calendar, clock and photos app, otherwise
 * the app's own Android widget that suits the size best.
 */
class AppWidgets(private val context: Context, private val host: AndroidWidgetHost) {

    /** Our widget type → the app it opens (same rules as [openWidgetApp]). */
    private val own: Map<String, String> by lazy {
        fun pkg(i: Intent) = context.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName?.takeIf { it != "android" }
        listOf(
            IosWidgetTypes.CALENDAR to pkg(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)),
            IosWidgetTypes.CLOCK to pkg(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)),
            IosWidgetTypes.PHOTOS to pkg(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)),
        ).mapNotNull { (t, p) -> p?.let { t to it } }.toMap()
    }

    private fun ownType(app: AppEntry) = own.entries.firstOrNull { it.value == app.component.packageName }?.key

    private fun providers(app: AppEntry): List<AppWidgetProviderInfo> =
        runCatching { host.manager.getInstalledProvidersForPackage(app.component.packageName, app.user) }.getOrDefault(emptyList())
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }

    fun sizes(app: AppEntry): List<Pair<Int, Int>> {
        val type = ownType(app)
        val offered = if (type != null) WIDGET_SIZES + (if (type in IosWidgetTypes.extraLarge) listOf(WIDGET_XL) else emptyList())
            else providers(app).flatMap(host::iosSizes)
        return (WIDGET_SIZES + WIDGET_XL).filter { it in offered }
    }

    fun create(activity: Activity, app: AppEntry, size: Pair<Int, Int>, done: (WidgetSpec?) -> Unit) {
        ownType(app)?.let { done(WidgetSpec(it, size.first, size.second)); return }
        val fitting = providers(app).filter { size in host.iosSizes(it) }
        // the one made for this size, else the first that can take it
        val p = fitting.firstOrNull { host.iosSize(it) == size } ?: fitting.firstOrNull() ?: return done(null)
        host.add(activity, p, size, done)
    }

    fun packageOf(w: WidgetSpec): String? = if (w.type == "android") w.provider?.let(ComponentName::unflattenFromString)?.packageName else own[w.type]
}
