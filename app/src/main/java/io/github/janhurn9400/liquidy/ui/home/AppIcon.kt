package io.github.janhurn9400.liquidy.ui.home

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.data.AppEntry
import io.github.janhurn9400.liquidy.design.ContinuousRoundedShape
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.glass.GlassSurface
import io.github.janhurn9400.liquidy.glass.iconGlass
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure rendering of an icon (gestures run centrally in HomeScreen).
 * Cell = T-LABEL-W wide, icon top centre, label baseline at T-LABEL-BASELINE.
 * The caller positions it so the icon top-left lies on the grid (see [cellOffsetX]).
 */
@Composable
fun AppIconView(
    app: AppEntry,
    showLabel: Boolean,
    wallpaper: ImageBitmap,
    pressAlpha: () -> Float,
    jiggle: () -> Float,
    clockSeconds: () -> Float,
    badgeScale: () -> Float,
    showBadge: Boolean,
    modifier: Modifier = Modifier,
    /** The minus badge shows what really lies behind it (open folder: panel above the home screen) instead of the wallpaper. */
    badgeOnGlass: Boolean = false,
    labelAlpha: () -> Float = { 1f },
) {
    val iconSize = DesignTokens.iconSize.dp
    IconCell(
        phaseKey = app.key,
        label = if (showLabel) app.label else null,
        wallpaper = wallpaper,
        pressAlpha = pressAlpha,
        jiggle = jiggle,
        clockSeconds = clockSeconds,
        badgeScale = badgeScale,
        showBadge = showBadge,
        modifier = modifier,
        notifications = io.github.janhurn9400.liquidy.data.NotificationBadges.countFor(app),
        badgeOnGlass = badgeOnGlass,
        labelAlpha = labelAlpha,
    ) {
        StyledIcon(app, wallpaper, Modifier.size(iconSize))
    }
}

/** Current wallpaper for glass icon styles (Clear/Tinted) in places without their own wallpaper parameter. */
val LocalWallpaper = androidx.compose.runtime.staticCompositionLocalOf<ImageBitmap?> { null }

/**
 * App icon in the chosen style wherever no wallpaper is passed down (folders, App Library, search).
 * [shape]: the squircle — a plain picture (no symbol computed yet) FILLS it instead of being clipped (a clip path is
 * rasterised into a CPU mask and uploaded every frame while the icon scales, e.g. opening an App Library category:
 * ≈ 10 % of the RenderThread on LineageOS; a convex path filled with an image shader is drawn by the GPU directly).
 * [pressDark]: darkening while held, inside the shape.
 * [glass]: false for the tiny icons inside folders and library tiles, which sit on glass already.
 */
@Composable
fun StyledAppIcon(app: AppEntry, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape? = null, pressDark: () -> Float = { 0f },
    glass: Boolean = true) {
    val wp = LocalWallpaper.current
    val plain = wp == null || io.github.janhurn9400.liquidy.data.IconLayerCache.map[app.key] == null
    if (shape != null && plain) {
        androidx.compose.foundation.layout.Spacer(modifier.drawWithCache {
            val bmp = app.icon.asAndroidBitmap()
            val shader = android.graphics.BitmapShader(bmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply {
                setLocalMatrix(android.graphics.Matrix().apply { setScale(size.width / bmp.width, size.height / bmp.height) })
            }
            val brush = androidx.compose.ui.graphics.ShaderBrush(shader)
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawBehind {
                drawOutline(outline, brush)
                with(io.github.janhurn9400.liquidy.glass.IconGlass) { drawSheen() }
                val d = pressDark(); if (d > 0f) drawOutline(outline, androidx.compose.ui.graphics.Color.Black.copy(alpha = d))
            }
        })
        return
    }
    val m = (if (shape != null) modifier.clip(shape) else modifier).iconGlass()
    if (wp == null) Image(bitmap = app.icon, contentDescription = app.label, modifier = m)
    else StyledIcon(app, wp, m, glass = glass)
}

/**
 * Icon in the chosen iOS style (IconAppearance, recording7): the app's symbol on the same Liquid Glass as the folders.
 *  Default = symbol in its own colours (a white one on glass in its old plate colour) · Dark = the same on darker glass · Clear = one-colour symbol ·
 *  Tinted = tinted symbol, the glass washed in the tint. Light/dark variant depending on the setting.
 */
@Composable
fun StyledIcon(
    app: AppEntry,
    wallpaper: ImageBitmap,
    modifier: Modifier,
    style: io.github.janhurn9400.liquidy.design.IconStyle = io.github.janhurn9400.liquidy.design.IconAppearance.effective,
    dark: Boolean = io.github.janhurn9400.liquidy.design.IconAppearance.dark,
    glass: Boolean = true,
) {
    val layers = io.github.janhurn9400.liquidy.data.IconLayerCache.map[app.key]
    if (layers == null) {
        Image(bitmap = app.icon, contentDescription = app.label, modifier = modifier)
        return
    }
    val ia = io.github.janhurn9400.liquidy.design.IconAppearance
    val tokens = io.github.janhurn9400.liquidy.design.DesignTokens
    Box(modifier) {
        // the plate: the folder's glass, adjusted per style
        val black: Float
        val white: Float
        val wash: androidx.compose.ui.graphics.Brush?
        when (style) {
            io.github.janhurn9400.liquidy.design.IconStyle.Default -> { black = tokens.glassTint.value; white = tokens.glassWhiteTint.value; wash = null }
            io.github.janhurn9400.liquidy.design.IconStyle.Dark -> { black = tokens.GLASS_ICON_DARK; white = 0f; wash = null }
            // Clear is exactly the folder's glass: no extra tint
            io.github.janhurn9400.liquidy.design.IconStyle.Clear -> { black = tokens.glassTint.value; white = tokens.glassWhiteTint.value; wash = null }
            else -> {
                black = tokens.glassTint.value; white = 0f
                wash = androidx.compose.ui.graphics.Brush.verticalGradient(
                    if (dark) ia.tint(tokens.TINT_DARK_BG_V, tokens.TINT_DARK_BG_S).let { listOf(it.copy(alpha = tokens.TINT_GLASS_TOP), it.copy(alpha = tokens.TINT_GLASS_BOTTOM)) }
                    else listOf(ia.tintPlate(top = true).copy(alpha = tokens.GLASS_TINT_WASH), ia.tintPlate(top = false).copy(alpha = tokens.GLASS_TINT_WASH)))
            }
        }
        IconPlate(wallpaper, glass, black, white, Modifier.matchParentSize())
        // a white symbol would lose its app: the glass takes the colour of the plate it came from
        val colouredGlass = if (style == io.github.janhurn9400.liquidy.design.IconStyle.Default || style == io.github.janhurn9400.liquidy.design.IconStyle.Dark)
            remember(layers) { plateColour(app.icon, layers.glyph) } else null
        if (colouredGlass != null) Box(Modifier.matchParentSize().background(colouredGlass.copy(
            alpha = if (style == io.github.janhurn9400.liquidy.design.IconStyle.Dark) tokens.GLASS_PLATE_WASH_DARK else tokens.GLASS_PLATE_WASH)))
        if (wash != null) Box(Modifier.matchParentSize().background(wash))
        // the symbol, floating above it
        Image(layers.shadow, null, Modifier.matchParentSize(), colorFilter = SHADOW_BLACK)
        val filter: androidx.compose.ui.graphics.ColorFilter?
        var symbol = layers.glyph
        when (style) {
            // the symbol's own colours
            io.github.janhurn9400.liquidy.design.IconStyle.Default, io.github.janhurn9400.liquidy.design.IconStyle.Dark -> filter = null
            io.github.janhurn9400.liquidy.design.IconStyle.Clear -> {
                symbol = layers.monoGlass
                filter = androidx.compose.ui.graphics.ColorFilter.tint(if (dark) CLEAR_GLYPH_DARK else CLEAR_GLYPH_LIGHT)
            }
            else -> if (dark) {
                symbol = layers.monoGlass
                filter = androidx.compose.ui.graphics.ColorFilter.tint(ia.tint(1f, tokens.TINT_DARK_FG_S))
            } else {
                // the coloured motif mapped by brightness (not the flat silhouette): inner details stay visible like on iOS
                filter = remember(ia.hue, ia.saturation) {
                    androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(
                        ia.duotone(ia.tintPlate(), ia.tintGlyph(), tokens.TINT_ICON_GAIN, tokens.TINT_ICON_FLOOR)))
                }
            }
        }
        Image(symbol, app.label, Modifier.matchParentSize(), colorFilter = filter)
    }
}

/** The glass under an icon's symbol: exactly the folder's (same lens, light and tint), looking at the wallpaper. */
@Composable
private fun IconPlate(wallpaper: ImageBitmap, glass: Boolean, black: Float, white: Float, modifier: Modifier) {
    if (!glass) {
        Box(modifier.background(Color.White.copy(alpha = DesignTokens.GLASS_MINI_FILL)).background(Color.Black.copy(alpha = black)))
        return
    }
    val wb = io.github.janhurn9400.liquidy.glass.LocalWallpaperBlur.current
    val backdrop = remember(wallpaper, wb) { io.github.janhurn9400.liquidy.glass.WallpaperBackdrop(wallpaper, wb.blurred, wb.amount) }
    androidx.compose.runtime.CompositionLocalProvider(io.github.janhurn9400.liquidy.glass.LocalGlassBackdrop provides backdrop) {
        io.github.janhurn9400.liquidy.glass.LiquidGlass(
            shape = io.github.janhurn9400.liquidy.glass.glassRect(DesignTokens.iconCorner.dp),
            modifier = modifier, blackTint = black, whiteTint = white,
        )
    }
}

/**
 * The plate colour of [icon] if its [symbol] is (almost) all white and the plate is a real colour; null otherwise.
 * A few samples only.
 */
private fun plateColourForWhiteSymbol(icon: ImageBitmap, symbol: ImageBitmap): Color? {
    val s = symbol.asAndroidBitmap()
    var seen = 0
    var white = 0
    for (y in 0 until SAMPLES) for (x in 0 until SAMPLES) {
        val p = s.getPixel(x * (s.width - 1) / (SAMPLES - 1), y * (s.height - 1) / (SAMPLES - 1))
        if ((p ushr 24) < 128) continue
        seen++
        if (minOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF) > 215) white++
    }
    // nothing there, or the "symbol" is the whole picture
    if (seen == 0 || seen > SAMPLES * SAMPLES * 0.8f || white < seen * 0.85f) return null
    val b = icon.asAndroidBitmap()
    val at = listOf(0.5f to 0.08f, 0.08f to 0.5f, 0.92f to 0.5f, 0.5f to 0.92f)
        .map { (x, y) -> b.getPixel((x * (b.width - 1)).toInt(), (y * (b.height - 1)).toInt()) }
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(at.sumOf { (it shr 16) and 0xFF } / at.size, at.sumOf { (it shr 8) and 0xFF } / at.size,
        at.sumOf { it and 0xFF } / at.size, hsv)
    if (hsv[1] < 0.35f || hsv[2] < 0.3f) return null
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private const val SAMPLES = 24

/** [plateColourForWhiteSymbol] once per symbol, not again each time a page or list brings the icon back. Main thread. */
private val plateColours = java.util.WeakHashMap<ImageBitmap, Color?>()

private fun plateColour(icon: ImageBitmap, symbol: ImageBitmap): Color? =
    if (plateColours.containsKey(symbol)) plateColours[symbol] else plateColourForWhiteSymbol(icon, symbol).also { plateColours[symbol] = it }

// Colours/tints [MEASURED roughly] recording7 15.6 / 17.2 / 22.4 s
private val SHADOW_BLACK = androidx.compose.ui.graphics.ColorFilter.tint(Color.Black) // the shadow bitmap is alpha only
private val CLEAR_GLYPH_LIGHT = Color(0xF2FFFFFF)
private val CLEAR_GLYPH_DARK = Color(0xD9FFFFFF)

/**
 * Shared cell for app and folder icons: squircle clip, dimming, label, badge, jiggle.
 * [iconContent] fills the T-ICON square.
 */
@Composable
fun IconCell(
    phaseKey: String,
    label: String?,
    wallpaper: ImageBitmap,
    pressAlpha: () -> Float,
    jiggle: () -> Float,
    clockSeconds: () -> Float,
    badgeScale: () -> Float,
    showBadge: Boolean,
    modifier: Modifier = Modifier,
    clipIcon: Boolean = true,
    /** Unread notifications (red badge top right), 0 = none. */
    notifications: Int = 0,
    badgeOnGlass: Boolean = false,
    /** Opacity of the label (the folder fades it out during the folder hint). */
    labelAlpha: () -> Float = { 1f },
    iconContent: @Composable () -> Unit,
) {
    val iconSize = DesignTokens.iconSize.dp
    val shape = ContinuousRoundedShape(DesignTokens.iconCorner.dp)
    val phases = remember(phaseKey) { jigglePhases(phaseKey) }

    Layout(
        modifier = modifier.graphicsLayer { applyJiggle(jiggle(), clockSeconds(), phases) },
        content = {
            Box(
                Modifier
                    .size(iconSize)
                    .then(if (clipIcon) Modifier.clip(shape) else Modifier)
                    .drawWithContent {
                        drawContent()
                        if (clipIcon) with(io.github.janhurn9400.liquidy.glass.IconGlass) { drawSheen() }
                        val a = pressAlpha()
                        if (a > 0f) {
                            val outline = shape.createOutline(size, layoutDirection, this)
                            drawOutline(outline, Color.Black.copy(alpha = a))
                        }
                    }
            ) { iconContent() }
            if (label != null) {
                io.github.janhurn9400.liquidy.ui.common.FixedTextSize {
                    BasicText(
                        modifier = Modifier.graphicsLayer { alpha = labelAlpha() },
                        text = label,
                        style = TextStyle(
                            fontFamily = Inter,
                            fontSize = DesignTokens.labelFontSize.value.sp,
                            letterSpacing = DesignTokens.labelLetterSpacing.value.sp,
                            color = DesignTokens.labelColor,
                            shadow = DesignTokens.labelShadow,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (showBadge) MinusBadge(wallpaper, Modifier.graphicsLayer {
                val s = badgeScale()
                scaleX = s; scaleY = s
            }, onGlass = badgeOnGlass)
            if (notifications > 0) NotificationBadge(notifications)
        },
    ) { measurables, _ ->
        val cellW = DesignTokens.labelWidth.dp.roundToPx()
        val iconPx = iconSize.roundToPx()
        val icon = measurables[0].measure(Constraints.fixed(iconPx, iconPx))
        val labelP = if (label != null) measurables[1].measure(Constraints(maxWidth = cellW)) else null
        val count = if (notifications > 0) measurables.last().measure(Constraints()) else null
        val badge = if (showBadge) measurables[measurables.size - (if (count != null) 2 else 1)].measure(Constraints()) else null
        val baseline = DesignTokens.labelBaseline.dp.roundToPx()
        val height = if (labelP != null) baseline + (labelP.height - labelP[FirstBaseline]) else iconPx
        val iconX = (cellW - iconPx) / 2
        // Large icons (Customise): no label, the icon grows around its centre and moves down into the label space
        val large = labelP != null && io.github.janhurn9400.liquidy.design.IconAppearance.largeIcons
        val k = io.github.janhurn9400.liquidy.design.DesignTokens.LARGE_ICON_SCALE
        val grow = if (large) ((k - 1f) * iconPx / 2f).let { kotlin.math.round(it).toInt() } else 0
        val drop = if (large) ((height - iconPx) / 2f).let { kotlin.math.round(it).toInt() } else 0
        layout(cellW, height) {
            if (large) icon.placeWithLayer(iconX, drop) { scaleX = k; scaleY = k } else icon.place(iconX, 0)
            if (!large) labelP?.place((cellW - labelP.width) / 2, baseline - labelP[FirstBaseline])
            badge?.place(
                iconX + DesignTokens.badgeOffsetX.dp.roundToPx() - badge.width / 2 - grow,
                DesignTokens.badgeOffsetY.dp.roundToPx() - badge.height / 2 - grow + drop,
                zIndex = 1f,
            )
            // the right edge reaches beyond the icon, centre just below the top; wider numbers grow to the left
            count?.place(
                iconX + iconPx + NOTIF_OVERHANG.dp.roundToPx() - count.width + grow,
                NOTIF_CENTER_Y.dp.roundToPx() - count.height / 2 - grow + drop,
                zIndex = 1f,
            )
        }
    }
}

/**
 * Red notification badge like iOS [MEASURED] screen recording 10-08 02:34, frame 391 (3×): 25 pt tall, one digit = circle,
 * more digits = capsule; number white with thousands separator ("17.882").
 */
@Composable
internal fun NotificationBadge(count: Int, modifier: Modifier = Modifier) {
    val text = remember(count) { java.text.NumberFormat.getIntegerInstance().format(count) }
    Box(
        modifier.height(NOTIF_H.dp).widthIn(min = NOTIF_H.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(NOTIF_RED).padding(horizontal = NOTIF_PAD.dp),
        contentAlignment = Alignment.Center,
    ) {
        io.github.janhurn9400.liquidy.ui.common.FixedTextSize {
            BasicText(text, style = TextStyle(fontFamily = Inter, fontSize = NOTIF_FONT.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
                letterSpacing = (-0.2).sp, color = Color.White))
        }
    }
}

/**
 * An App Library icon with its notification badge, if "Show in App Library" is on. [iconDp] = size of the icon there; the
 * badge keeps its Home Screen proportion to it. [modifier] carries the icon's size, position and effects.
 */
@Composable
fun LibraryBadged(app: AppEntry, iconDp: Float, modifier: Modifier, icon: @Composable (Modifier) -> Unit) {
    Box(modifier) {
        icon(Modifier.matchParentSize())
        val count = if (io.github.janhurn9400.liquidy.data.HomeOptions.badgesInLibrary)
            io.github.janhurn9400.liquidy.data.NotificationBadges.countFor(app) else 0
        if (count > 0) {
            val k = iconDp / DesignTokens.iconSize.value
            NotificationBadge(count, Modifier.align(Alignment.TopEnd)
                .offset((NOTIF_OVERHANG * k).dp, (NOTIF_CENTER_Y * k - NOTIF_H / 2).dp)
                .graphicsLayer { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(1f, 0.5f) })
        }
    }
}

// Frosted glass for the minus badge and edit buttons [ESTIMATED] after IMG_3124
internal const val FROST_BLUR = 18f
internal const val FROST_WHITE = 0.18f
internal const val FROST_WHITE_DARK = 0.28f

private const val NOTIF_H = 25f          // pt
private const val NOTIF_OVERHANG = 11.3f // right edge beyond the icon (pt)
private const val NOTIF_CENTER_Y = 2.3f  // centre below the icon top (pt)
private const val NOTIF_PAD = 7f
private const val NOTIF_FONT = 16.5f
private val NOTIF_RED = Color(0xFFFF3B30)

/** Cell x (px) from icon x (px). */
fun cellOffsetX(iconX: Float, density: Float): Float =
    iconX - (DesignTokens.labelWidth.value - DesignTokens.iconSize.value) * density / 2

/** Glass circle with a black minus (T-BADGE). Without blur — the wallpaper below the badge is smooth. */
@Composable
internal fun MinusBadge(wallpaper: ImageBitmap, modifier: Modifier, onGlass: Boolean = false) {
    val frostWhite = if (DesignTokens.wallpaperIsDark) FROST_WHITE_DARK else FROST_WHITE
    // Open folder: the same frosted glass, but from what really lies behind it (home screen below the panel, dimmed
    // the same as there) — the wallpaper crop looked too dark in front of the lighter panel background (user 10-14)
    if (onGlass && io.github.janhurn9400.liquidy.glass.LocalGlassBackdrop.current != null) {
        io.github.janhurn9400.liquidy.glass.LiquidGlass(
            shape = io.github.janhurn9400.liquidy.glass.glassCapsule(),
            modifier = modifier.size(DesignTokens.badgeSize.dp),
            blur = FROST_BLUR.dp,
            whiteTint = frostWhite,
            blackTint = DesignTokens.folderBgDim.value,
        ) { MinusGlyph() }
        return
    }
    // Frosted glass like IMG_3124 (strongly blurred, light, no refraction) — stays light even over dark widgets
    GlassSurface(
        wallpaper = wallpaper,
        shape = CircleShape,
        blur = FROST_BLUR.dp,
        tint = 0f,
        whiteTint = frostWhite,
        modifier = modifier.size(DesignTokens.badgeSize.dp),
    ) { MinusGlyph() }
}

/** Black minus stroke of the badge (T-BADGE). */
@Composable
private fun MinusGlyph() = Canvas(Modifier.fillMaxSize()) {
    val w = DesignTokens.badgeMinusWidth.dp.toPx()
    val h = DesignTokens.badgeMinusHeight.dp.toPx()
    drawRoundRect(
        color = Color.Black,
        topLeft = Offset((size.width - w) / 2, (size.height - h) / 2),
        size = Size(w, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2),
    )
}

// ── Jiggle (M-JIGGLE) ───────────────────────────────────────────────────────
class JigglePhases(val rot: Float, val x: Float, val y: Float)

internal fun jigglePhases(key: String): JigglePhases {
    val r = Random(key.hashCode())
    val tau = (2 * PI).toFloat()
    return JigglePhases(r.nextFloat() * tau, r.nextFloat() * tau, r.nextFloat() * tau)
}

/** Jiggle values (rotation °, offset x/y px) — one source for the icon AND for counter-steering in the glass. */
internal fun jiggleValues(amount: Float, t: Float, p: JigglePhases, density: Float): Triple<Float, Float, Float> {
    if (amount <= 0f) return Triple(0f, 0f, 0f)
    val tau = (2 * PI).toFloat()
    val tr = Motion.jiggleTranslation.value * density
    return Triple(
        amount * Motion.jiggleRotation.value * sin(tau * t / Motion.jiggleRotationPeriod.value + p.rot),
        amount * tr * sin(tau * t / Motion.jigglePeriodX.value + p.x),
        amount * tr * sin(tau * t / Motion.jigglePeriodY.value + p.y),
    )
}

internal fun GraphicsLayerScope.applyJiggle(amount: Float, t: Float, p: JigglePhases) {
    if (amount <= 0f) {
        rotationZ = 0f; translationX = 0f; translationY = 0f
        return
    }
    // Pivot = icon centre (measured on the icon, not on the cell incl. label)
    val iconPx = DesignTokens.iconSize.value * density
    if (size.height > 0f) transformOrigin = TransformOrigin(0.5f, (iconPx / 2f) / size.height)
    val (r, x, y) = jiggleValues(amount, t, p, density)
    rotationZ = r; translationX = x; translationY = y
}
