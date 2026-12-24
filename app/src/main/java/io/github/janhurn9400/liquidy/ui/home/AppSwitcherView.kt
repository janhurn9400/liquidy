package io.github.janhurn9400.liquidy.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.AppLocks
import io.github.janhurn9400.liquidy.data.AppSwitcher
import io.github.janhurn9400.liquidy.data.PowerButtonService
import io.github.janhurn9400.liquidy.data.ShizukuShell
import io.github.janhurn9400.liquidy.design.SwitcherLayout
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.launch

/**
 * The switcher (iPhone User Guide, "Switch between open apps" and "Quit and reopen an app"): the most recent app first,
 * swipe right for older ones, tap to return, swipe an app up to quit it. Card size, spacing, the name above the card
 * and the motion are estimates.
 */
@Composable
fun AppSwitcherView(model: HomeModel, wallpaper: ImageBitmap) {
    if (!AppSwitcher.open) return
    val context = LocalContext.current
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, Motion.switcherOpen.spec()) }
    BackHandler { AppSwitcher.close() }
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.tapAway { AppSwitcher.close() }) {
        Image(wallpaper, null, Modifier.fillMaxSize().blur(SwitcherLayout.BLUR.dp), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = SwitcherLayout.DIM)))
        val tasks = AppSwitcher.tasks
        when {
            !ShizukuShell.ready -> NoAccess()
            tasks == null -> Unit
            tasks.isEmpty() -> Message(stringResource(R.string.switcher_empty), Modifier.align(Alignment.Center))
            else -> {
                val cardW = maxWidth * SwitcherLayout.CARD_SCALE
                val cardH = maxHeight * SwitcherLayout.CARD_SCALE
                LazyRow(Modifier.align(Alignment.Center).fillMaxWidth().graphicsLayer {
                    val s = SwitcherLayout.FROM_SCALE + (1f - SwitcherLayout.FROM_SCALE) * shown.value
                    scaleX = s; scaleY = s
                }, reverseLayout = true, contentPadding = PaddingValues(horizontal = (maxWidth - cardW) / 2),
                    horizontalArrangement = Arrangement.spacedBy(SwitcherLayout.GAP.dp)) {
                    items(tasks, key = { it.id }) { task -> Card(model, task, cardW, cardH, Modifier.animateItem()) }
                }
            }
        }
    }
}

/** A tap beside the cards leaves the switcher; nothing below gets the touch. */
@Composable
private fun Modifier.tapAway(onTap: () -> Unit): Modifier =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap)

@Composable
private fun Card(model: HomeModel, task: AppSwitcher.Task, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val context = LocalContext.current
    val pkg = task.component.packageName
    val app = model.apps.values.firstOrNull { it.component.packageName == pkg && it.user == task.user }
    val state = AppLocks.of(context, pkg, task.user)
    if (state == AppLocks.State.Hidden) return
    val label = app?.label ?: remember(pkg) {
        runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    }
    val locked = state == AppLocks.State.Locked
    val lift = remember(task.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val quitAt = with(LocalDensity.current) { height.toPx() } * SwitcherLayout.QUIT_AT
    Column(modifier.width(width).graphicsLayer { translationY = lift.value }
        .draggable(rememberDraggableState { d -> scope.launch { lift.snapTo((lift.value + d).coerceAtMost(0f)) } }, Orientation.Vertical,
            onDragStopped = { velocity ->
                if (lift.value < -quitAt || velocity < -SwitcherLayout.QUIT_FLING.dp.value * context.resources.displayMetrics.density) {
                    lift.animateTo(-quitAt / SwitcherLayout.QUIT_AT * 1.5f, Motion.switcherQuit.spec(), velocity)
                    AppSwitcher.quit(task)
                } else lift.animateTo(0f, Motion.switcherQuit.spec(), velocity)
            })) {
        Row(Modifier.height(SwitcherLayout.HEADER.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            app?.let { Image(it.icon, null, Modifier.size(SwitcherLayout.ICON.dp)); Spacer(Modifier.width(8.dp)) }
            BasicText(label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color.White))
        }
        Box(Modifier.width(width).height(height).clip(RoundedCornerShape(SwitcherLayout.CORNER.dp)).background(Color(0xFF1C1C1E))
            .tapAway {
                if (locked) { AppSwitcher.close(); AppLocks.unlock(context, label) { AppSwitcher.resume(task) } }
                else AppSwitcher.resume(task)
            }, contentAlignment = Alignment.Center) {
            val picture = AppSwitcher.pictures[task.id].takeIf { !locked }
            if (picture != null) Image(picture, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else app?.let { Image(it.icon, label, Modifier.size(SwitcherLayout.BIG_ICON.dp)) }
        }
    }
}

/** No Shizuku: say what it would be for and offer Android's own switcher instead. */
@Composable
private fun androidx.compose.foundation.layout.BoxWithConstraintsScope.NoAccess() {
    val context = LocalContext.current
    Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Message(stringResource(R.string.switcher_no_access), Modifier)
        Spacer(Modifier.height(20.dp))
        Choice(stringResource(R.string.switcher_allow)) {
            if (!ShizukuShell.requestPermission()) context.packageManager.getLaunchIntentForPackage(ShizukuShell.PACKAGE)
                ?.let { context.startActivity(it) }
            AppSwitcher.close()
        }
        if (PowerButtonService.enabled(context)) {
            Spacer(Modifier.height(12.dp))
            Choice(stringResource(R.string.switcher_android)) { AppSwitcher.close(); openAndroidSwitcher() }
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier) = BasicText(text, modifier,
    style = TextStyle(fontFamily = Inter, fontSize = 15.sp, color = Color.White, textAlign = TextAlign.Center))

@Composable
private fun Choice(label: String, onTap: () -> Unit) = Box(Modifier.clip(RoundedCornerShape(22.dp))
    .background(Color.White.copy(alpha = 0.18f)).tapAway(onTap).padding(horizontal = 24.dp, vertical = 12.dp)) {
    BasicText(label, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color.White))
}

private fun openAndroidSwitcher() =
    PowerButtonService.perform(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS)

/** The gesture or action: Liquidy's switcher with Shizuku, else Android's, else the explanation. */
fun openAppSwitcher(context: android.content.Context) {
    ShizukuShell.refresh()
    if (!ShizukuShell.ready && openAndroidSwitcher()) return
    AppSwitcher.show(context)
}
