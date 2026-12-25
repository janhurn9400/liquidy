package io.github.janhurn9400.liquidy.ui.home

import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.design.ContinuousRoundedShape
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.glass.LiquidGlass
import io.github.janhurn9400.liquidy.glass.glassCapsule
import io.github.janhurn9400.liquidy.glass.glassRect
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlin.math.roundToInt

/** Two glass capsules at the top (T-EDIT-BTN): left brush ("Customise"), right checkmark ("Done"). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EditButtons(geo: HomeGeometry, wallpaper: ImageBitmap, density: Float, showLeft: Boolean = true, leftPlus: Boolean = false,
                /** Duo: pop-up 0…1 (from ≈ 60 % size, with overshoot) instead of growing from 0. */
                popIn: (() -> Float)? = null, scale: () -> Float) {
    // The buttons sit where the status bar otherwise is: fade in only once it's really gone
    // (follows the system animation; read in the draw phase → no recomposition per frame)
    val statusBar = WindowInsets.statusBars
    val statusBarFull = WindowInsets.statusBarsIgnoringVisibility
    for (left in listOf(true, false)) {
        if (left && !showLeft) continue
        val r = geo.editButtonRect(left)
        LiquidGlass(
            shape = glassCapsule(),
            thickness = DesignTokens.editButtonHeight.value / DesignTokens.dockHeight.value,
            // Frosted glass like IMG_3124: strongly blurred and light, so the dark glyph stays legible
            // Duo [video 4, 1 s]: almost clear glass (the wallpaper colour shines through), light rim, white glyphs
            blur = if (geo.duo) DUO_BTN_BLUR.dp else FROST_BLUR.dp,
            whiteTint = if (geo.duo) DUO_BTN_WHITE else if (DesignTokens.wallpaperIsDark) FROST_WHITE_DARK else FROST_WHITE,
            blackTint = 0f,
            rimAlpha = if (geo.duo) DUO_BTN_RIM else null,
            // ✓ / brush lie on the wallpaper; in edit mode the jiggling icons change the home screen every frame, which made
            // every live-backdrop glass re-record everything each frame → fast wallpaper glass
            onWallpaper = true,
            modifier = Modifier
                .offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
                .size(Dp(r.width / density), Dp(r.height / density))
                .graphicsLayer {
                    val p = popIn?.invoke()
                    val full = statusBarFull.getTop(this).coerceAtLeast(1)
                    val gone = 1f - statusBar.getTop(this).toFloat() / full
                    if (p != null) {
                        val sc = POP_FROM + (1f - POP_FROM) * p; scaleX = sc; scaleY = sc
                        alpha = (p * POP_ALPHA_RATE).coerceIn(0f, 1f) * gone.coerceIn(0f, 1f)
                    } else {
                        val s = scale(); scaleX = s; scaleY = s
                        alpha = s.coerceIn(0f, 1f) * gone.coerceIn(0f, 1f)
                    }
                },
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val gs = if (geo.duo) DUO_GLYPH.dp else DesignTokens.editGlyphSize.dp
                val gc = if (geo.duo) Color.White else DesignTokens.glyphColor
                val sw = if (geo.duo) DUO_GLYPH_STROKE else 0.14f
                if (left) { if (leftPlus) PlusGlyph(gs, gc) else BrushGlyph(gs, gc, sw) } else CheckGlyph(gs, gc, sw)
            }
        }
    }
}

/** Checkmark as a vector (no SF Symbol); proportions after IMG_3124 [ESTIMATED]. */
@Composable
private fun CheckGlyph(size: Dp, color: Color = DesignTokens.glyphColor, stroke: Float = 0.14f) = Canvas(Modifier.size(size)) {
    val s = this.size.width
    val path = Path().apply {
        moveTo(0.08f * s, 0.55f * s)
        lineTo(0.38f * s, 0.88f * s)
        lineTo(0.92f * s, 0.12f * s)
    }
    drawPath(path, color, style = Stroke(width = stroke * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Plus (Edit Stack: add widget). */
@Composable
private fun PlusGlyph(size: Dp, color: Color = DesignTokens.glyphColor) = Canvas(Modifier.size(size)) {
    val s = this.size.width; val w = 0.12f * s
    drawLine(color, Offset(s / 2, 0.08f * s), Offset(s / 2, 0.92f * s), w, StrokeCap.Round)
    drawLine(color, Offset(0.08f * s, s / 2), Offset(0.92f * s, s / 2), w, StrokeCap.Round)
}

/** Brush as a vector (no SF Symbol) [ESTIMATED]. */
@Composable
internal fun BrushGlyph(size: Dp, c: Color = DesignTokens.glyphColor, stroke: Float = 0.14f) = Canvas(Modifier.size(size)) {
    val s = this.size.width
    drawLine(c, Offset(0.85f * s, 0.1f * s), Offset(0.45f * s, 0.55f * s), stroke * s, StrokeCap.Round)
    val tip = Path().apply {
        moveTo(0.42f * s, 0.5f * s)
        cubicTo(0.2f * s, 0.5f * s, 0.25f * s, 0.8f * s, 0.08f * s, 0.92f * s)
        cubicTo(0.35f * s, 0.95f * s, 0.55f * s, 0.85f * s, 0.52f * s, 0.6f * s)
        close()
    }
    drawPath(tip, c)
}

/**
 * iOS dialog "Remove "App"?" (T-ALERT, M-ALERT) with stacked capsule buttons in iOS 26/27 style.
 * "Delete App" opens the system uninstall dialog (Android requires the system's confirmation).
 */
@Composable
fun RemoveAppAlert(
    appName: String,
    canDelete: Boolean,
    wallpaper: ImageBitmap,
    onDelete: () -> Unit,
    onRemoveFromHome: () -> Unit,
    onCancel: () -> Unit,
) = StackedAlert(stringResource(R.string.remove_title, appName), stringResource(R.string.remove_message), onCancel) {
    if (canDelete) AlertButton(stringResource(R.string.delete_app), DesignTokens.destructive, false, onDelete)
    AlertButton(stringResource(R.string.remove_from_home), DesignTokens.alertText, false, onRemoveFromHome)
}

/** "Require Unlock" from an app's menu: lock it, or lock and hide it. */
@Composable
fun LockAppAlert(appName: String, onLock: () -> Unit, onHide: () -> Unit, onCancel: () -> Unit) =
    StackedAlert(stringResource(R.string.lock_title, appName), stringResource(R.string.lock_message), onCancel) {
        AlertButton(stringResource(R.string.lock_require), DesignTokens.alertText, false, onLock)
        AlertButton(stringResource(R.string.lock_hide), DesignTokens.alertText, false, onHide)
    }

/**
 * Shake to undo, worded and laid out like the original's: "Cancel | Undo" side by side while there is one way to go, and
 * stacked capsules once a move can also be redone.
 */
@Composable
fun UndoMoveAlert(canUndo: Boolean, canRedo: Boolean, undoWidget: Boolean, redoWidget: Boolean,
    onUndo: () -> Unit, onRedo: () -> Unit, onCancel: () -> Unit) {
    val redoTitle = stringResource(if (redoWidget) R.string.redo_move_widget else R.string.redo_move_app)
    val title = if (canUndo) stringResource(if (undoWidget) R.string.undo_move_widget else R.string.undo_move_app) else redoTitle
    if (canUndo && canRedo) StackedAlert(title, null, onCancel) {
        AlertButton(stringResource(R.string.undo), DesignTokens.alertText, false, onUndo)
        AlertButton(redoTitle, DesignTokens.alertText, false, onRedo)
    } else TwoButtonAlert(title, null, stringResource(if (canUndo) R.string.undo else R.string.redo), stringResource(R.string.cancel),
        onConfirm = if (canUndo) onUndo else onRedo, onCancel = onCancel, confirmColor = DesignTokens.alertText)
}

/** Alert with capsules one below the other; Cancel is always the last. */
@Composable
private fun StackedAlert(title: String, message: String?, onCancel: () -> Unit, buttons: @Composable () -> Unit) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, Motion.alert.spec()) }
    val noRipple = remember { MutableInteractionSource() }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = DesignTokens.alertScrim.value))
            .clickable(interactionSource = noRipple, indication = null) { onCancel() },
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlass(
            shape = glassRect(DesignTokens.alertCorner.dp),
            thickness = DesignTokens.glassThicknessLarge.value,
            blur = DesignTokens.alertBlur.dp,
            whiteTint = DesignTokens.alertTint.value,
            blackTint = 0f,
            modifier = Modifier
                .width(DesignTokens.alertWidth.dp)
                .graphicsLayer {
                    // iOS alerts zoom in slightly from larger [ESTIMATED]
                    val s = 1f + (1f - appear.value) * ALERT_START_SCALE_DELTA
                    scaleX = s; scaleY = s
                }
                .clickable(interactionSource = noRipple, indication = null) { },
        ) {
            Column(
                Modifier.padding(DesignTokens.alertPadding.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesignTokens.alertButtonGap.dp),
            ) {
                BasicText(
                    title,
                    // a title on its own is plain and sits lower, like on the shake alert
                    modifier = if (message == null) Modifier.padding(top = ALERT_LONE_TITLE_TOP.dp) else Modifier,
                    style = TextStyle(fontFamily = Inter, fontWeight = if (message == null) FontWeight.Normal else FontWeight.SemiBold, fontSize = DesignTokens.alertTitleSize.value.sp,
                        color = DesignTokens.alertText, textAlign = TextAlign.Center),
                )
                if (message != null) BasicText(
                    message,
                    style = TextStyle(fontFamily = Inter, fontSize = DesignTokens.alertBodySize.value.sp,
                        color = DesignTokens.alertSecondaryText, textAlign = TextAlign.Center),
                )
                Spacer(Modifier.height(DesignTokens.alertButtonGap.dp))
                buttons()
                AlertButton(stringResource(R.string.cancel), DesignTokens.alertText, message != null, onCancel)
            }
        }
    }
}

private const val ALERT_START_SCALE_DELTA = 0.1f // [ESTIMATED]
private const val ALERT_LONE_TITLE_TOP = 8f

/** iOS confirmation with two capsules side by side (Cancel | Remove, red) — recording 10-08 10:21, frame 2010. */
@Composable
fun TwoButtonAlert(title: String, message: String?, confirm: String, cancel: String, onConfirm: () -> Unit, onCancel: () -> Unit,
    confirmColor: Color = DesignTokens.destructive) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, Motion.alert.spec()) }
    val noRipple = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = DesignTokens.alertScrim.value))
            .clickable(interactionSource = noRipple, indication = null) { onCancel() },
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlass(
            shape = glassRect(DesignTokens.alertCorner.dp), thickness = DesignTokens.glassThicknessLarge.value,
            blur = DesignTokens.alertBlur.dp, whiteTint = DesignTokens.alertTint.value, blackTint = 0f,
            modifier = Modifier.width(DesignTokens.alertWidth.dp)
                .graphicsLayer { val sc = 1f + (1f - appear.value) * ALERT_START_SCALE_DELTA; scaleX = sc; scaleY = sc }
                .clickable(interactionSource = noRipple, indication = null) { },
        ) {
            Column(Modifier.padding(DesignTokens.alertPadding.dp), verticalArrangement = Arrangement.spacedBy(DesignTokens.alertButtonGap.dp)) {
                // a title on its own is plain, centred and sits lower, like on the shake alert
                BasicText(title, if (message == null) Modifier.fillMaxWidth().padding(top = ALERT_LONE_TITLE_TOP.dp) else Modifier,
                    style = TextStyle(fontFamily = Inter, fontWeight = if (message == null) FontWeight.Normal else FontWeight.SemiBold,
                        fontSize = DesignTokens.alertTitleSize.value.sp, color = DesignTokens.alertText,
                        textAlign = if (message == null) TextAlign.Center else TextAlign.Start))
                if (message != null) BasicText(message, style = TextStyle(fontFamily = Inter, fontSize = DesignTokens.alertBodySize.value.sp, color = DesignTokens.alertSecondaryText))
                Spacer(Modifier.height(DesignTokens.alertButtonGap.dp))
                // like the original: side by side, unless a label doesn't fit into half the width — then stacked, Cancel below
                val measurer = rememberTextMeasurer()
                val labelStyle = TextStyle(fontFamily = Inter, fontSize = DesignTokens.alertTitleSize.value.sp)
                val half = with(LocalDensity.current) {
                    ((DesignTokens.alertWidth.value - 2 * DesignTokens.alertPadding.value - DesignTokens.alertButtonGap.value) / 2 -
                        2 * ALERT_BUTTON_PAD).dp.toPx()
                }
                if (listOf(cancel, confirm).any { measurer.measure(it, labelStyle, maxLines = 1).size.width > half }) {
                    AlertButton(confirm, confirmColor, false, onConfirm)
                    AlertButton(cancel, DesignTokens.alertText, false, onCancel)
                } else androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.alertButtonGap.dp)) {
                    Box(Modifier.weight(1f)) { AlertButton(cancel, DesignTokens.alertText, false, onCancel) }
                    Box(Modifier.weight(1f)) { AlertButton(confirm, confirmColor, false, onConfirm) }
                }
            }
        }
    }
}

@Composable
private fun AlertButton(text: String, color: Color, bold: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.alertButtonHeight.dp) // a long label wraps at large font sizes
            .background(DesignTokens.alertButtonFill, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = ALERT_BUTTON_PAD.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style = TextStyle(fontFamily = Inter, fontSize = DesignTokens.alertTitleSize.value.sp, color = color,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, textAlign = TextAlign.Center),
        )
    }
}

private const val ALERT_BUTTON_PAD = 8f // pt, label to capsule edge

// Duo edit buttons [MEASURED video 4, 1 s]: checkmark ≈ 17 × 13 pt, stroke ≈ 1.5 pt, white
private const val POP_FROM = 0.6f // [MEASURED] first visible frame ≈ 60 % size, pale
private const val POP_ALPHA_RATE = 2.5f
internal const val DUO_GLYPH = 18f
internal const val DUO_GLYPH_STROKE = 0.085f
internal const val DUO_BTN_BLUR = 6f
internal const val DUO_BTN_WHITE = 0.05f
internal const val DUO_BTN_RIM = 0.65f
