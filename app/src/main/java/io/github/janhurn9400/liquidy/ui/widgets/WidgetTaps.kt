package io.github.janhurn9400.liquidy.ui.widgets

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import io.github.janhurn9400.liquidy.data.AppLocks
import io.github.janhurn9400.liquidy.data.LockScreen

/**
 * The parts of our own widgets that react to a tap. The home screen's gesture layer lies on top of the widgets, so a plain
 * `clickable` never sees the finger there: the layer asks here instead (like [ReminderTaps] and [AndroidWidgetTaps]).
 */
object WidgetTaps {
    internal class Target { var coordinates: LayoutCoordinates? = null; var action: () -> Unit = {} }
    private val targets = LinkedHashSet<Target>()

    internal fun add(t: Target) { targets += t }
    internal fun remove(t: Target) { targets -= t }

    /** [p] in window coordinates; true = a part of a widget took the tap, false = open the widget's app as usual. */
    fun tap(p: Offset): Boolean {
        // asked for the position only now: pages move by layer transforms, which report nothing
        val t = targets.firstOrNull { it.coordinates?.takeIf { c -> c.isAttached }?.boundsInWindow()?.let { r -> !r.isEmpty && r.contains(p) } == true }
        t?.action?.invoke()
        return t != null
    }
}

/** Tappable part of an own widget, on the home screen and wherever touches arrive normally (StandBy). */
@Composable
internal fun Modifier.widgetTap(onClick: () -> Unit): Modifier {
    val target = remember { WidgetTaps.Target() }
    SideEffect { target.action = onClick }
    DisposableEffect(target) { WidgetTaps.add(target); onDispose { WidgetTaps.remove(target) } }
    return onGloballyPositioned { target.coordinates = it }.clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
}

/** Opens [intent], asking for the unlock first if the app that would take it is locked. */
internal fun openFromWidget(context: Context, intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val start = { runCatching { context.startActivity(intent) }; Unit }
    val app = context.packageManager.resolveActivity(intent, 0)?.activityInfo
    // on the Lock Screen (Today View) the passcode comes first
    LockScreen.unlockThen {
        if (app != null && AppLocks.of(context, app.packageName, Process.myUserHandle()) != AppLocks.State.Open)
            AppLocks.unlock(context, app.loadLabel(context.packageManager).toString(), start)
        else start()
    }
}

internal fun openLink(context: Context, url: String) = openFromWidget(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
