package io.github.janhurn9400.liquidy.ui.home

import io.github.janhurn9400.liquidy.data.PageEffect
import io.github.janhurn9400.liquidy.data.TweakAction
import io.github.janhurn9400.liquidy.data.TweakGesture
import io.github.janhurn9400.liquidy.data.Tweaks
import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.text.withLink
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import io.github.janhurn9400.liquidy.ui.welcome.pushDecor
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.design.DesignTokens
import io.github.janhurn9400.liquidy.data.FoldableStyle
import io.github.janhurn9400.liquidy.data.Haptics
import io.github.janhurn9400.liquidy.data.OwnStatusBar
import io.github.janhurn9400.liquidy.glass.LocalGlassBackdrop
import io.github.janhurn9400.liquidy.motion.Motion
import io.github.janhurn9400.liquidy.ui.Inter
import io.github.janhurn9400.liquidy.ui.welcome.GlassBackButton
import io.github.janhurn9400.liquidy.ui.welcome.GlassToggle
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Sections of the settings — every setting exactly where you'd look for it. */
private enum class Category { General, Appearance, HomeScreen, Quirks, Tweaks, Plugins, Permissions, Advanced, About }

/**
 * Launcher settings in the style of the iOS Settings app [recording 09:39, Duo]:
 * wide (unfolded/tablet): sidebar on the left (≈ ⅓, max 320 pt) with header card + sections (icon 29 pt, row 52 pt,
 * selection as a grey capsule), on the right the selected section with a small title at the top and round groups (radius 24).
 * Narrow (folded/phone): list with a large title, tapping slides the section in (back button).
 * Duo: the right column stays free for status symbols + round back/close button (like the original).
 */
@Composable
fun LauncherSettingsSheet(model: HomeModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, Motion.wpeSheet.spec()) }
    LaunchedEffect(model.settingsClosing) { if (model.settingsClosing) { appear.animateTo(0f, Motion.wpeSheet.spec()); onClose() } }
    // Permissions/default app can change in Android's settings → re-read the status regularly
    var tick by remember { mutableIntStateOf(0) }
    LaunchedWhileStarted { while (true) { tick++; delay(1000) } }
    val backdrop = rememberLayerBackdrop()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current.density
        val screenW = constraints.maxWidth / density; val screenH = constraints.maxHeight / density
        val duo = FoldableStyle.duoStyle
        val wide = screenW >= WIDE_MIN
        // Duo: keep the right column (dock column) free
        val rightRoom = if (duo) DUO_RIGHT_ROOM else 0f
        var selected by remember { mutableStateOf(if (model.settingsStartPlugins) Category.Plugins else if (wide) Category.General else null) }
        // opened from the "update available" notification (PluginRepo)
        LaunchedEffect(model.settingsStartPlugins) { if (model.settingsStartPlugins) { selected = Category.Plugins; model.settingsStartPlugins = false } }
        androidx.activity.compose.BackHandler(enabled = !wide && selected != null) { selected = null }
        // Back on the top level closes the settings (like leaving an app)
        androidx.activity.compose.BackHandler(enabled = wide || selected == null) { model.closeSettings() }

        Box(
            Modifier.fillMaxSize()
                .offset { IntOffset(0, ((1f - appear.value) * screenH * density).roundToInt()) }
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(DETAIL_BG)) {
                if (wide) {
                    val sideW = minOf(SIDEBAR_MAX, screenW * SIDEBAR_SHARE)
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.width(Dp(sideW)).fillMaxHeight().background(SIDEBAR_BG)) {
                            Sidebar(selected, tick, onSelect = { selected = it })
                        }
                        Box(Modifier.fillMaxHeight().width(Dp(screenW - sideW - rightRoom))) {
                            AnimatedContent(selected, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) }, label = "cat") { c ->
                                Detail(c ?: Category.General, model, tick, inlineTitle = true) { selected = Category.Permissions }
                            }
                        }
                    }
                } else {
                    // same push as the subpages and setup pages (M-PUSH)
                    AnimatedContent(selected, transitionSpec = { io.github.janhurn9400.liquidy.ui.welcome.pushTransform(targetState != null) },
                        label = "nav", modifier = Modifier.width(Dp(screenW - rightRoom))) { c ->
                        Box(Modifier.fillMaxSize().then(pushDecor(selected != null, DETAIL_BG))) {
                            if (c == null) CategoryList(tick, largeTitle = true) { selected = it }
                            else Detail(c, model, tick, inlineTitle = true) { selected = Category.Permissions }
                        }
                    }
                }
            }
            // Duo: status symbols + round glass button in the right column; otherwise button top right
            CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                io.github.janhurn9400.liquidy.plugins.PluginTipBubble(onSetup = { selected = Category.Permissions })
                if (duo && OwnStatusBar.enabled) {
                    val info by io.github.janhurn9400.liquidy.data.rememberStatusInfo()
                    // the Control Center takes over this status column while it is visible (one set of symbols, black → white)
                    // … and so does the Notification Center (HomeScreen draws them above its sheet)
                    if (model.control?.visible != true && !io.github.janhurn9400.liquidy.data.StatusOverlay.isPreviewing &&
                        (model.notifications?.shown ?: 0f) == 0f)
                        DuoStatusSymbols(info, (screenW - DUO_COLUMN_FROM_RIGHT) * density, density, Color.Black)
                }
                val back = !wide && selected != null
                val btnModifier = if (duo) Modifier.offset { IntOffset(((screenW - DUO_COLUMN_FROM_RIGHT - 22f) * density).roundToInt(), ((DUO_BUTTON_Y - 22f) * density).roundToInt()) }
                    else Modifier.align(Alignment.TopEnd).padding(top = 36.dp, end = 16.dp)
                // No ×: you leave the settings like an app with the home gesture (or Back) — user 10-15
                if (back) Box(btnModifier) { GlassBackButton(onClick = { selected = null }) }
            }
            // right after "Activate": how to open it, shown where the gesture starts (plugins/GestureHint)
            // volume: no gesture to show — place the bar beside the buttons instead (plugin-vol)
            val volEditor = model.gestureHint == io.github.janhurn9400.liquidy.plugins.VolPlugin.ID
            // (its card is Liquid Glass over the settings page)
            if (volEditor) CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                (io.github.janhurn9400.liquidy.plugin.Plugins.loaded[io.github.janhurn9400.liquidy.plugins.VolPlugin.ID]
                    as? io.github.janhurn9400.liquidy.plugins.VolPlugin)?.PositionEditor { model.gestureHint = null }
            }
            if (!volEditor) model.gestureHint?.let { id ->
                val opened = if (id == io.github.janhurn9400.liquidy.plugins.CcPlugin.ID) model.control?.visible == true else model.notifications?.open == true
                LaunchedEffect(opened) { if (opened) model.gestureHint = null } // tried it → done
                io.github.janhurn9400.liquidy.plugins.GestureHint(id, screenW, duo, DUO_COLUMN_FROM_RIGHT) { model.gestureHint = null }
            }
        }
    }
}

// ── Sidebar / list ─────────────────────────────────────────────────────────────

@Composable
private fun Sidebar(selected: Category?, tick: Int, onSelect: (Category) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(SIDEBAR_TOP.dp))
        HeaderCard(compact = true)
        Spacer(Modifier.height(18.dp))
        Category.entries.forEach { c ->
            if (!visible(c)) return@forEach
            val sel = c == selected
            Row(
                // narrow sidebar (other foldables): a long title wraps into two lines like on iOS, the row gets taller
                Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).clip(RoundedCornerShape((ROW_H / 2).dp)).background(if (sel) SELECTED else Color.Transparent)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(c) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryIcon(c)
                Spacer(Modifier.width(12.dp))
                BasicText(categoryTitle(c), style = LABEL.copy(fontSize = 16.sp, lineHeight = 19.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun CategoryList(tick: Int, largeTitle: Boolean, onSelect: (Category) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(30.dp))
        if (largeTitle) BasicText(stringResource(R.string.launcher_settings), Modifier.padding(bottom = 18.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Black))
        HeaderCard(compact = false)
        Spacer(Modifier.height(SECTION_GAP.dp))
        val cats = Category.entries.filter { visible(it) }
        Group {
            cats.forEachIndexed { i, c ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = ROW_H.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(c) }
                        .padding(start = 16.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryIcon(c); Spacer(Modifier.width(14.dp))
                    BasicText(categoryTitle(c), Modifier.weight(1f), style = LABEL)
                    Chevron()
                }
                if (i < cats.lastIndex) Divider(start = 59f)
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

/** Header card like "Apple Account": launcher icon, name, version. */
@Composable
private fun HeaderCard(compact: Boolean) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(GROUP_CORNER.dp)).background(if (compact) Color.Transparent else Color.White)
            .padding(horizontal = if (compact) 4.dp else 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidyAppIcon(58f)
        Spacer(Modifier.width(14.dp))
        Column {
            BasicText(stringResource(R.string.settings_app_name), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = Color.Black))
            BasicText(stringResource(R.string.settings_header_sub, version), style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
        }
    }
}

// ── Sections ────────────────────────────────────────────────────────────────────────

@Composable
private fun Detail(c: Category, model: HomeModel, tick: Int, inlineTitle: Boolean, openPermissions: () -> Unit) {
    val context = LocalContext.current
    var subPage by remember { mutableStateOf(SubPage.None) }
    androidx.activity.compose.BackHandler(enabled = subPage != SubPage.None) { subPage = SubPage.None }
    // same push as the original's Settings (M-PUSH): the subpage slides over, the page below moves ⅓ aside and dims
    AnimatedContent(subPage, transitionSpec = { io.github.janhurn9400.liquidy.ui.welcome.pushTransform(targetState != SubPage.None) }, label = "sub") { sub ->
        Box(Modifier.fillMaxSize().then(pushDecor(subPage != SubPage.None, DETAIL_BG))) {
            when (sub) {
                SubPage.IconPacks -> IconPackPage(categoryTitle(c)) { subPage = SubPage.None }
                SubPage.LiveWallpapers -> LiveWallpaperPage(categoryTitle(c)) { subPage = SubPage.None }
                SubPage.Glass -> GlassPage(categoryTitle(c)) { subPage = SubPage.None }
                SubPage.StatusOverApps -> StatusOverAppsPage(categoryTitle(c), model) { subPage = SubPage.None }
                SubPage.Search -> SearchSettingsPage(categoryTitle(c), model, tick) { subPage = SubPage.None }
                SubPage.Notifications -> NotificationsPage(categoryTitle(c), model) { subPage = SubPage.None }
                SubPage.Font -> FontPage(categoryTitle(c), model) { subPage = SubPage.None }
                SubPage.Module -> ModulePage(categoryTitle(c), tick) { subPage = SubPage.None }
                SubPage.Report -> ReportPage(categoryTitle(c), onClose = { subPage = SubPage.None; model.closeSettings() }) { subPage = SubPage.None }
                SubPage.DoubleTap -> GesturePage(TweakGesture.DoubleTap, categoryTitle(c)) { subPage = SubPage.None }
                SubPage.SwipeUp -> GesturePage(TweakGesture.SwipeUp, categoryTitle(c)) { subPage = SubPage.None }
                SubPage.SwipeDown -> GesturePage(TweakGesture.SwipeDown, categoryTitle(c)) { subPage = SubPage.None }
                SubPage.Licenses -> LicensesPage(categoryTitle(c)) { subPage = SubPage.None }
                SubPage.None -> DetailBody(c, model, tick, inlineTitle, openPermissions) { subPage = it }
            }
        }
    }
}

@Composable
private fun DetailBody(c: Category, model: HomeModel, tick: Int, inlineTitle: Boolean, openPermissions: () -> Unit, openSub: (SubPage) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(TOP_PAD.dp))
        // About starts with a full-width banner: keep it below a hole-punch camera
        if (c == Category.About) {
            val cutout = androidx.compose.foundation.layout.WindowInsets.Companion.displayCutout.getTop(LocalDensity.current) / LocalDensity.current.density
            Spacer(Modifier.height((cutout + io.github.janhurn9400.liquidy.design.AboutLayout.CUTOUT_GAP - TOP_PAD).coerceAtLeast(0f).dp))
        }
        // "General" with a large header card like iOS (icon, title, description), otherwise a small title at the top
        if (c == Category.General) {
            Spacer(Modifier.height(HERO_TOP.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(GROUP_CORNER.dp)).background(Color.White).padding(20.dp)) {
                Box(Modifier.size(60.dp)) { CategoryIcon(c, 60f) }
                Spacer(Modifier.height(14.dp))
                BasicText(categoryTitle(c), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Color.Black))
                Spacer(Modifier.height(6.dp))
                BasicText(stringResource(R.string.settings_general_desc), style = TextStyle(fontFamily = Inter, fontSize = 15.sp, color = GREY))
            }
            Spacer(Modifier.height(SECTION_GAP.dp))
        } else if (inlineTitle && c != Category.About) BasicText(categoryTitle(c), Modifier.padding(end = 44.dp, bottom = 18.dp), // clear of the close button
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Color.Black))
        when (c) {
            Category.General -> {
                Section(stringResource(R.string.settings_sec_feedback), footer = stringResource(R.string.settings_haptics_footer)) {
                    ToggleRow(stringResource(R.string.welcome_haptics), Haptics.enabled) { Haptics.set(context, it) }
                }
                UnitSections()
                val isDefault = remember(tick) { isDefaultHome(context) }
                Section(stringResource(R.string.settings_sec_default), footer = stringResource(R.string.settings_default_footer)) {
                    LinkRow(stringResource(R.string.settings_default_home), stringResource(if (isDefault) R.string.settings_yes else R.string.settings_no)) {
                        open(context, android.content.Intent(android.provider.Settings.ACTION_HOME_SETTINGS))
                    }
                }
                // muted from a notification's Options — a muted app has no card left to unmute it from
                val muted = io.github.janhurn9400.liquidy.data.MutedApps
                remember { muted.load(context) }
                val list = remember(tick, muted.entries) { muted.active() }
                if (list.isNotEmpty()) Section(stringResource(R.string.settings_muted), footer = stringResource(R.string.settings_muted_footer)) {
                    val time = remember { android.text.format.DateFormat.getTimeFormat(context) }
                    list.forEachIndexed { i, m ->
                        if (i > 0) Divider()
                        LinkRow(m.label, stringResource(R.string.settings_muted_until, time.format(java.util.Date(m.until)))) { muted.unmute(context, m.key) }
                    }
                }
            }
            Category.Appearance -> {
                Section(stringResource(R.string.settings_sec_icons_wallpaper), footer = stringResource(R.string.video_wallpaper_footer)) {
                    LinkRow(stringResource(R.string.settings_icons)) { model.closeSettings(); model.openCustomise() }
                    Divider()
                    LinkRow(stringResource(R.string.edit_wallpaper)) { model.closeSettings(); model.wallpaperEditorOpen = true }
                    Divider()
                    VideoWallpaperRow(tick)
                    Divider()
                    LinkRow(stringResource(R.string.live_wallpaper)) { openSub(SubPage.LiveWallpapers) }
                    Divider()
                    // Align Glass: only for a readable still wallpaper (a live wallpaper can't be refracted anyway)
                    if (io.github.janhurn9400.liquidy.glass.SystemWallpaper.canRead()) {
                        LinkRow(stringResource(R.string.glass_align_title)) { model.closeSettings(); io.github.janhurn9400.liquidy.glass.GlassAlign.open = true }
                        Divider()
                    }
                    // Icon packs: own subpage with a preview per pack
                    val chosen = io.github.janhurn9400.liquidy.data.IconPacks.selected
                    val label = remember(chosen) { chosen?.let { io.github.janhurn9400.liquidy.data.IconPacks.available(context).firstOrNull { p -> p.packageName == it }?.label } }
                    LinkRow(stringResource(R.string.settings_sec_iconpack), label ?: stringResource(R.string.settings_iconpack_system)) { openSub(SubPage.IconPacks) }
                    Divider()
                    // Font: own page with a live preview and a card per font (Inter, device fonts, added files)
                    val fontKey = io.github.janhurn9400.liquidy.data.FontChoice.key
                    val fontName = remember(fontKey) { io.github.janhurn9400.liquidy.data.FontChoice.nameOf(context, fontKey) }
                    LinkRow(stringResource(R.string.settings_font), fontName) { openSub(SubPage.Font) }
                }
                // like iOS: Settings › Appearance › Liquid Glass (own page with preview + clear ↔ tinted slider)
                Section(null) {
                    val t = io.github.janhurn9400.liquidy.glass.GlassClarity.amount
                    LinkRow(stringResource(R.string.settings_sec_glass), stringResource(when {
                        t < 0.25f -> R.string.settings_glass_clear
                        t > 0.75f -> R.string.settings_glass_tinted
                        else -> R.string.settings_glass_between
                    })) { openSub(SubPage.Glass) }
                }
                Section(stringResource(R.string.settings_sec_statusbar),
                    footer = stringResource(if (FoldableStyle.duoStyle) R.string.settings_statusbar_footer_duo else R.string.settings_statusbar_footer)) {
                    ToggleRow(stringResource(R.string.settings_statusbar), OwnStatusBar.enabled) { OwnStatusBar.set(context, it) }
                    // Duo: the status symbols also float over other apps (accessibility overlay, data/StatusOverlay)
                    // normal style: no symbols, but both panels open over apps — independent of the own status bar
                    if (!FoldableStyle.duoStyle || OwnStatusBar.enabled) {
                        val title = stringResource(if (FoldableStyle.duoStyle) R.string.settings_status_over_apps else R.string.settings_panels_over_apps)
                        Divider()
                        val service = remember(tick) { io.github.janhurn9400.liquidy.data.PowerButtonService.enabled(context) }
                        if (service) LinkRow(title,
                            stringResource(if (io.github.janhurn9400.liquidy.data.StatusOverlay.enabled) R.string.stack_on else R.string.stack_off)) {
                            openSub(SubPage.StatusOverApps)
                        } else LinkRow(title, stringResource(R.string.settings_status_over_apps_service)) {
                            open(context, android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    }
                }
                if (!FoldableStyle.duoStyle) Section(stringResource(R.string.settings_sec_island), footer = stringResource(R.string.settings_island_footer)) {
                    val service = remember(tick) { io.github.janhurn9400.liquidy.data.PowerButtonService.enabled(context) }
                    val access = remember(tick) { io.github.janhurn9400.liquidy.data.NotificationBadges.hasAccess(context) }
                    val island = io.github.janhurn9400.liquidy.ui.island.IslandOverlay
                    val banners = io.github.janhurn9400.liquidy.ui.island.Banners
                    when {
                        !service -> LinkRow(stringResource(R.string.settings_island), stringResource(R.string.settings_status_over_apps_service)) {
                            open(context, android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        !access -> LinkRow(stringResource(R.string.settings_island), stringResource(R.string.settings_island_access)) {
                            open(context, android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                        else -> {
                            ToggleRow(stringResource(R.string.settings_island), island.enabled) { island.set(context, it) }
                            if (island.enabled) ToggleRow(stringResource(R.string.settings_island_wide), island.wideGap) { island.setWide(context, it) }
                            Divider()
                            // needs Android's own pop-ups off, which only works with one of the unlocks
                            if (banners.enabled || banners.possible(context)) ToggleRow(stringResource(R.string.settings_banners), banners.enabled) { banners.set(context, it) }
                            // locked: the row leads to "Unlock once" under Permissions
                            else LinkRow(stringResource(R.string.settings_banners), stringResource(R.string.settings_banners_locked), openPermissions)
                        }
                    }
                }
                Section(null) { LinkRow(stringResource(R.string.settings_notifications)) { openSub(SubPage.Notifications) } }
                if (io.github.janhurn9400.liquidy.plugin.Plugins.loaded.containsKey(io.github.janhurn9400.liquidy.plugins.NcPlugin.ID))
                    Section(stringResource(R.string.settings_sec_lock), footer = stringResource(R.string.settings_lock_footer)) {
                        val service = remember(tick) { io.github.janhurn9400.liquidy.data.PowerButtonService.enabled(context) }
                        val lock = io.github.janhurn9400.liquidy.data.LockScreen
                        remember(tick) { lock.load(context) }
                        if (!service) LinkRow(stringResource(R.string.settings_lock_wake), stringResource(R.string.settings_status_over_apps_service)) {
                            open(context, android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        } else {
                            ToggleRow(stringResource(R.string.settings_lock_wake), lock.enabled) { lock.set(context, it) }
                            if (lock.enabled) listOf(
                                io.github.janhurn9400.liquidy.data.LockScreen.Previews.Always to R.string.settings_previews_always,
                                io.github.janhurn9400.liquidy.data.LockScreen.Previews.WhenUnlocked to R.string.settings_previews_unlocked,
                                io.github.janhurn9400.liquidy.data.LockScreen.Previews.Never to R.string.settings_previews_never,
                            ).forEach { (choice, label) ->
                                Divider()
                                CheckRow(stringResource(label), lock.previews == choice) { lock.setPreviews(context, choice) }
                            }
                        }
                    }
                if (io.github.janhurn9400.liquidy.data.LockScreen.enabled &&
                    io.github.janhurn9400.liquidy.plugin.Plugins.loaded.containsKey(io.github.janhurn9400.liquidy.plugins.NcPlugin.ID))
                    Section(stringResource(R.string.settings_sec_lock_access), footer = stringResource(R.string.settings_lock_access_footer)) {
                        val lock = io.github.janhurn9400.liquidy.data.LockScreen
                        listOf(
                            io.github.janhurn9400.liquidy.data.LockScreen.Access.TodayAndSearch to R.string.settings_access_today,
                            io.github.janhurn9400.liquidy.data.LockScreen.Access.NotificationCenter to R.string.settings_access_nc,
                            io.github.janhurn9400.liquidy.data.LockScreen.Access.ControlCenter to R.string.settings_access_cc,
                            io.github.janhurn9400.liquidy.data.LockScreen.Access.Widgets to R.string.settings_access_widgets,
                            io.github.janhurn9400.liquidy.data.LockScreen.Access.LiveActivities to R.string.settings_access_live,
                        ).forEachIndexed { i, (access, label) ->
                            if (i > 0) Divider()
                            ToggleRow(stringResource(label), lock.switchedOn(access)) { lock.setAccess(context, access, it) }
                        }
                    }
            }
            Category.HomeScreen -> {
                if (FoldableStyle.supportsDuo(context)) Section(stringResource(R.string.settings_sec_layout), footer = stringResource(R.string.settings_duo_footer)) {
                    ToggleRow(stringResource(R.string.settings_duo), FoldableStyle.duoStyle) { FoldableStyle.set(context, it) }
                }
                Section(stringResource(R.string.settings_sec_pages)) {
                    LinkRow(stringResource(R.string.edit_pages)) { model.closeSettings(); model.pagesOverviewRequested = true }
                }
                Section(null, footer = stringResource(R.string.settings_focus_pages_footer)) {
                    ToggleRow(stringResource(R.string.settings_focus_pages), model.focus != null) { model.linkFocus(it) }
                }
                Section(stringResource(R.string.settings_sec_new_apps), footer = stringResource(R.string.settings_new_apps_footer)) {
                    val libraryOnly = io.github.janhurn9400.liquidy.data.HomeOptions.newAppsInLibraryOnly
                    CheckRow(stringResource(R.string.settings_new_apps_home), !libraryOnly) {
                        io.github.janhurn9400.liquidy.data.HomeOptions.setNewAppsInLibraryOnly(context, false)
                    }
                    Divider()
                    CheckRow(stringResource(R.string.settings_new_apps_library), libraryOnly) {
                        io.github.janhurn9400.liquidy.data.HomeOptions.setNewAppsInLibraryOnly(context, true)
                    }
                }
                Section(stringResource(R.string.settings_sec_switcher), footer = stringResource(R.string.settings_switcher_footer)) {
                    val switcher = io.github.janhurn9400.liquidy.data.AppSwitcher
                    val shizuku = io.github.janhurn9400.liquidy.data.ShizukuShell
                    remember(tick) { shizuku.refresh() }
                    ToggleRow(stringResource(R.string.settings_sec_switcher), switcher.enabled) { switcher.set(context, it) }
                    if (switcher.enabled && !shizuku.ready) {
                        Divider()
                        LinkRow(stringResource(R.string.switcher_allow)) {
                            if (!shizuku.requestPermission()) context.packageManager.getLaunchIntentForPackage(shizuku.PACKAGE)
                                ?.let { open(context, it) }
                        }
                    }
                }
                Section(stringResource(R.string.settings_sec_badges)) {
                    ToggleRow(stringResource(R.string.settings_badges_library), io.github.janhurn9400.liquidy.data.HomeOptions.badgesInLibrary) {
                        io.github.janhurn9400.liquidy.data.HomeOptions.setBadgesInLibrary(context, it)
                    }
                }
                Section(null) {
                    LinkRow(stringResource(R.string.reset_home_row)) { model.resetAsk = true }
                }
                Section(stringResource(R.string.settings_sec_search), footer = stringResource(R.string.settings_web_suggest_footer)) {
                    ToggleRow(stringResource(R.string.settings_search_on_home), io.github.janhurn9400.liquidy.data.HomeOptions.searchOnHome) {
                        io.github.janhurn9400.liquidy.data.HomeOptions.setSearchOnHome(context, it)
                    }
                    Divider()
                    ToggleRow(stringResource(R.string.settings_web_suggest), io.github.janhurn9400.liquidy.data.UniversalSearch.WebSuggestions.enabled) {
                        io.github.janhurn9400.liquidy.data.UniversalSearch.WebSuggestions.set(context, it)
                    }
                    Divider()
                    LinkRow(stringResource(R.string.settings_search_page)) { openSub(SubPage.Search) }
                }
            }
            Category.Quirks -> {
                BasicText(stringResource(R.string.settings_quirks_intro), Modifier.padding(start = 20.dp, end = 20.dp, bottom = SECTION_GAP.dp),
                    style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
                Section(stringResource(R.string.settings_sec_grid), footer = stringResource(R.string.settings_free_widget_rows_footer)) {
                    ToggleRow(stringResource(R.string.settings_free_widget_rows), io.github.janhurn9400.liquidy.data.Quirks.freeWidgetRows) {
                        io.github.janhurn9400.liquidy.data.Quirks.setFreeWidgetRows(context, it)
                        model.reflowPages()
                    }
                }
                // clock height handle: the original lets only the first face stretch
                Section(stringResource(R.string.settings_sec_clock), footer = stringResource(R.string.settings_stretch_clocks_footer)) {
                    ToggleRow(stringResource(R.string.settings_stretch_clocks), io.github.janhurn9400.liquidy.data.Quirks.stretchAllClocks) {
                        io.github.janhurn9400.liquidy.data.Quirks.setStretchAllClocks(context, it)
                    }
                }
                // own extension: vertical Duo dock with more than 4 apps; when turned off the extra ones move to the home screen
                if (FoldableStyle.duoStyle) Section(stringResource(R.string.settings_sec_dock), footer = stringResource(R.string.settings_more_dock_footer)) {
                    ToggleRow(stringResource(R.string.settings_more_dock), FoldableStyle.moreDockApps) {
                        FoldableStyle.setMoreDockApps(context, it)
                        if (!it) model.trimDock(io.github.janhurn9400.liquidy.design.DesignTokens.DOCK_SLOTS)
                    }
                }
            }
            Category.Tweaks -> TweaksBody(model, openSub)
            Category.Permissions -> {
                fun granted(p: String) = context.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED
                val cal = remember(tick) { granted(android.Manifest.permission.READ_CALENDAR) }
                // Photos: "selected photos only" (Android 14) counts as allowed too
                val photos = remember(tick) { granted(android.Manifest.permission.READ_MEDIA_IMAGES) || granted(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) }
                val contacts = remember(tick) { granted(android.Manifest.permission.READ_CONTACTS) }
                val location = remember(tick) { granted(android.Manifest.permission.ACCESS_COARSE_LOCATION) }
                val badges = remember(tick) { io.github.janhurn9400.liquidy.data.NotificationBadges.hasAccess(context) }
                val files = remember(tick) { io.github.janhurn9400.liquidy.glass.SystemWallpaper.canRead() }
                val usage = remember(tick) { model.hasUsageAccess() }
                // Every row says what the permission is needed for — nobody should grant anything blindly
                Section(stringResource(R.string.settings_sec_access), footer = stringResource(R.string.settings_perm_footer)) {
                    PermissionRow(stringResource(R.string.welcome_perm_calendar), cal, stringResource(R.string.settings_perm_calendar_why)) { openAppSettings(context) }
                    Divider()
                    PermissionRow(stringResource(R.string.welcome_perm_photos), photos, stringResource(R.string.settings_perm_photos_why)) { openAppSettings(context) }
                    Divider()
                    PermissionRow(stringResource(R.string.settings_perm_contacts), contacts, stringResource(R.string.settings_perm_contacts_why)) { openAppSettings(context) }
                    Divider()
                    PermissionRow(stringResource(R.string.settings_perm_location), location, stringResource(R.string.settings_perm_location_why)) { openAppSettings(context) }
                    Divider()
                    PermissionRow(stringResource(R.string.welcome_perm_badges), badges, stringResource(R.string.settings_perm_badges_why)) {
                        io.github.janhurn9400.liquidy.data.NotificationBadges.requestAccess(context)
                    }
                    Divider()
                    PermissionRow(stringResource(R.string.settings_usage_access), usage, stringResource(R.string.settings_perm_usage_why)) {
                        open(context, android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null)))
                    }
                    Divider()
                    PermissionRow(stringResource(R.string.settings_perm_files), files, stringResource(R.string.settings_perm_files_why)) {
                        open(context, android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            android.net.Uri.fromParts("package", context.packageName, null)))
                    }
                    // in-app updates from GitHub (Settings › About); Play builds update through the store
                    if (io.github.janhurn9400.liquidy.data.AppUpdater.canInstall) {
                        val installs = remember(tick) { io.github.janhurn9400.liquidy.data.AppUpdater.canRequestInstalls(context) }
                        Divider()
                        PermissionRow(stringResource(R.string.settings_perm_install), installs, stringResource(R.string.settings_perm_install_why)) {
                            openInstallSources(context)
                        }
                    }
                }
                            // Control Center switches: who may flip them (root / Shizuku) and the no-root helpers, each with why
                val shz = io.github.janhurn9400.liquidy.data.ShizukuShell.state.value
                val via = remember(tick, shz) { io.github.janhurn9400.liquidy.data.ShizukuShell.refresh(); io.github.janhurn9400.liquidy.data.Privileged.via }
                val write = remember(tick) { android.provider.Settings.System.canWrite(context) }
                val dndAccess = remember(tick) { context.getSystemService(android.app.NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true }
                val power = remember(tick) { io.github.janhurn9400.liquidy.data.PowerButtonService.enabled(context) }
                Section(stringResource(R.string.settings_sec_switches)) {
                    StatusTextRow(stringResource(R.string.settings_switches), stringResource(when {
                        via == io.github.janhurn9400.liquidy.data.Privileged.Via.Root -> R.string.settings_switches_root
                        shz == io.github.janhurn9400.liquidy.data.ShizukuShell.State.Ready -> R.string.settings_switches_shizuku
                        shz == io.github.janhurn9400.liquidy.data.ShizukuShell.State.NoPermission -> R.string.settings_switches_shizuku_allow
                        shz == io.github.janhurn9400.liquidy.data.ShizukuShell.State.NotRunning -> R.string.settings_switches_shizuku_start
                        else -> R.string.settings_switches_get_shizuku
                    }), stringResource(R.string.settings_switches_why)) {
                        when (shz) {
                            io.github.janhurn9400.liquidy.data.ShizukuShell.State.NoPermission -> io.github.janhurn9400.liquidy.data.ShizukuShell.requestPermission()
                            io.github.janhurn9400.liquidy.data.ShizukuShell.State.NotRunning -> context.packageManager.getLaunchIntentForPackage(io.github.janhurn9400.liquidy.data.ShizukuShell.PACKAGE)
                                ?.let { open(context, it) }
                            io.github.janhurn9400.liquidy.data.ShizukuShell.State.NotInstalled -> open(context, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(SHIZUKU_URL)))
                            io.github.janhurn9400.liquidy.data.ShizukuShell.State.Ready -> Unit
                        }
                    }
                    Divider()
                    PermissionRow(stringResource(R.string.settings_write_settings), write, stringResource(R.string.settings_write_settings_why)) {
                        open(context, android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null)))
                    }
                    Divider()
                    PermissionRow(stringResource(R.string.settings_dnd_access), dndAccess, stringResource(R.string.settings_dnd_access_why)) {
                        open(context, android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    }
                    Divider()
                    PermissionRow(stringResource(R.string.settings_power_button), power, stringResource(R.string.settings_power_button_why)) {
                        open(context, android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    Divider()
                    // "Unlock once" (data/SecureSettings): root / Shizuku grant it, else the adb command is copied
                    val secure = remember(tick) { io.github.janhurn9400.liquidy.data.SecureSettings.granted(context) }
                    val cmd = io.github.janhurn9400.liquidy.data.SecureSettings.adbCommand(context)
                    PermissionRow(stringResource(R.string.settings_secure), secure, stringResource(R.string.settings_secure_why, cmd)) {
                        if (via == io.github.janhurn9400.liquidy.data.Privileged.Via.None || !io.github.janhurn9400.liquidy.data.SecureSettings.grant(context)) {
                            context.getSystemService(android.content.ClipboardManager::class.java)
                                ?.setPrimaryClip(android.content.ClipData.newPlainText("adb", cmd))
                            android.widget.Toast.makeText(context, R.string.settings_secure_copied, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
}
            Category.Plugins -> PluginsDetail(model)
            Category.Advanced -> {
                val module = remember(tick) { context.checkSelfPermission("android.permission.CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED }
                // Animation Module: own subpage (explanation, status, instructions) — here only a row with status
                Section(null) {
                    LinkRow(stringResource(R.string.settings_module), stringResource(if (module) R.string.settings_active else R.string.settings_module_missing)) {
                        openSub(SubPage.Module)
                    }
                }
                // Report a Problem: own subpage (explanation, view diagnostics, GitHub issue prefilled with diagnostics)
                Section(null) {
                    LinkRow(stringResource(R.string.settings_report)) { openSub(SubPage.Report) }
                }
                // Run the welcome/setup again (permissions, appearance, Duo style, status bar, module) — nothing is reset
                Section(null) {
                    LinkRow(stringResource(R.string.settings_restart_setup)) {
                        model.closeSettings()
                        io.github.janhurn9400.liquidy.ui.welcome.WelcomeStore.restartRequested = true
                    }
                }
            }
            Category.About -> AboutDetail(tick, openSub)
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun allowed(on: Boolean) = stringResource(if (on) R.string.settings_allowed else R.string.settings_not_allowed)

private fun visible(c: Category) = true

@Composable
private fun categoryTitle(c: Category) = stringResource(when (c) {
    Category.General -> R.string.settings_section_general
    Category.Appearance -> R.string.settings_cat_appearance
    Category.HomeScreen -> R.string.settings_cat_home
    Category.Quirks -> R.string.settings_cat_quirks
    Category.Tweaks -> R.string.settings_cat_tweaks
    Category.Plugins -> R.string.settings_cat_plugins
    Category.Permissions -> R.string.settings_cat_permissions
    Category.Advanced -> R.string.settings_cat_advanced
    Category.About -> R.string.settings_section_about
})

/** The app icon (res/mipmap ic_launcher) as a tile: background + foreground like the adaptive icon (visible 72 of 108). */
@Composable
private fun LiquidyAppIcon(sizePt: Float) {
    Box(Modifier.size(sizePt.dp).clip(io.github.janhurn9400.liquidy.design.ContinuousRoundedShape((sizePt * TILE_CORNER).dp)), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_background), null,
            Modifier.requiredSize((sizePt * ADAPTIVE_SCALE).dp))
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), null,
            Modifier.requiredSize((sizePt * ADAPTIVE_SCALE).dp))
    }
}

/**
 * Category tile like in the iOS 27 settings [MEASURED user screenshot 10-15]: continuous corners (≈ 23 % of the
 * edge), slight gradient downwards (≈ 6 % darker) and a fine light rim at the top/bottom; white glyph.
 * Gear and Appearance drawn ourselves in iOS style, the other glyphs Material Symbols Rounded (Apache-2.0) —
 * no SF Symbols. Colours from the screenshot (blue 2/140/252, grey 155→141, black 9→0), orange/indigo [ESTIMATED].
 */
@Composable
private fun CategoryIcon(c: Category, sizePt: Float = ICON) {
    val bg = when (c) {
        Category.General, Category.About -> Color(0xFF99989E)
        Category.Appearance -> Color(0xFF0A0A0A)
        Category.HomeScreen, Category.Permissions -> Color(0xFF028CFC)
        Category.Quirks -> Color(0xFFFF9500)
        Category.Tweaks -> Color(0xFFAF52DE)
        Category.Plugins -> Color(0xFF34C759)
        Category.Advanced -> Color(0xFF636366)
    }
    val bottom = Color(bg.red * TILE_SHADE, bg.green * TILE_SHADE, bg.blue * TILE_SHADE)
    val shape = io.github.janhurn9400.liquidy.design.ContinuousRoundedShape((sizePt * TILE_CORNER).dp)
    Box(
        Modifier.size(sizePt.dp).clip(shape).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(bg, bottom)))
            .drawWithContent {
                drawContent()
                // Light rim: brighter at the top and bottom, barely at the sides (Liquid Glass)
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(outline, androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.White.copy(alpha = TILE_RIM), 0.25f to Color.Transparent, 0.75f to Color.Transparent, 1f to Color.White.copy(alpha = TILE_RIM * 0.6f)),
                    style = Stroke(TILE_RIM_W.dp.toPx() * 2))
            },
        contentAlignment = Alignment.Center,
    ) {
        when (c) {
            Category.General -> Canvas(Modifier.size((sizePt * GEAR_SIZE).dp)) { iosGear() }
            Category.Appearance -> Canvas(Modifier.size((sizePt * GEAR_SIZE).dp)) { contrastGlyph() }
            else -> androidx.compose.foundation.Image(
                androidx.compose.ui.graphics.vector.rememberVectorPainter(when (c) {
                    Category.HomeScreen -> SettingsGlyphs.GridView
                    Category.Quirks -> SettingsGlyphs.Tune
                    Category.Tweaks -> SettingsGlyphs.Extension
                    Category.Plugins -> SettingsGlyphs.Extension
                    Category.Permissions -> SettingsGlyphs.PanTool
                    Category.Advanced -> SettingsGlyphs.Build
                    else -> SettingsGlyphs.Info
                }), contentDescription = null,
                modifier = Modifier.size((sizePt * TILE_GLYPH).dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White),
            )
        }
    }
}

/** Gear like the iOS settings [screenshot 10-15]: ≈ 26 fine teeth, inner ring, three spokes, hub. */
private fun DrawScope.iosGear() {
    val s = size.minDimension; val c = center
    val teeth = GEAR_TEETH
    val ro = s * 0.5f; val rt = s * 0.43f // tooth tip / tooth root
    val ring = androidx.compose.ui.graphics.Path().apply {
        for (k in 0 until teeth) {
            val a0 = (k.toFloat() / teeth) * 2 * Math.PI.toFloat()
            val step = 2 * Math.PI.toFloat() / teeth
            fun pt(r: Float, a: Float) = Offset(c.x + r * kotlin.math.cos(a), c.y + r * kotlin.math.sin(a))
            val p0 = pt(rt, a0); val p1 = pt(ro, a0 + step * 0.18f); val p2 = pt(ro, a0 + step * 0.48f); val p3 = pt(rt, a0 + step * 0.66f)
            if (k == 0) moveTo(p0.x, p0.y) else lineTo(p0.x, p0.y)
            lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y)
        }
        close()
        // Hole: the inner ring stays as a narrow rim
        addOval(androidx.compose.ui.geometry.Rect(c, s * 0.355f))
        fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
    }
    drawPath(ring, Color.White)
    drawCircle(Color.White, s * 0.30f, c, style = Stroke(s * 0.045f))
    // three spokes (top right, top left, bottom) from the hub to the inner ring
    for (a in listOf(-30f, -150f, 90f)) {
        val r = Math.toRadians(a.toDouble()); val d = Offset(kotlin.math.cos(r).toFloat(), kotlin.math.sin(r).toFloat())
        drawLine(Color.White, c, c + d * (s * 0.30f), s * 0.05f, StrokeCap.Round)
    }
    drawCircle(Color.White, s * 0.06f, c)
}

/** Appearance like iOS [screenshot 10-15]: circle filled white on the left, only outlined on the right; small inner circle the other way round. */
private fun DrawScope.contrastGlyph() {
    val s = size.minDimension; val c = center; val r = s * 0.44f; val w = s * 0.085f
    drawCircle(Color.White, r - w / 2, c, style = Stroke(w))
    drawArc(Color.White, 90f, 180f, true, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r))
    val ri = r * 0.38f
    drawArc(Color.Black, 90f, 180f, true, Offset(c.x - ri, c.y - ri), Size(2 * ri, 2 * ri))
    drawArc(Color.White, -90f, 180f, true, Offset(c.x - ri, c.y - ri), Size(2 * ri, 2 * ri))
}

// ── About ───────────────────────────────────────────────────────────────────────────

/**
 * About: hero card like the iOS settings' Software Update page (large icon, name, version) with two capsule badges —
 * which design generation the look follows and which home screen style is active (read from FoldableStyle.duoStyle,
 * the same switch HomeScreen lays out by) — then Software Update (GitHub Releases, data/AppUpdater), the details and
 * links. Values: design/AboutLayout (T-ABOUT), motion M-ABOUT.
 */
@Composable
private fun AboutDetail(tick: Int, openSub: (SubPage) -> Unit) {
    val context = LocalContext.current
    val info = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull() }
    val version = info?.versionName ?: io.github.janhurn9400.liquidy.BuildConfig.VERSION_NAME
    val build = (info?.longVersionCode ?: io.github.janhurn9400.liquidy.BuildConfig.VERSION_CODE.toLong()).toString()
    val duo = FoldableStyle.duoStyle
    val A = io.github.janhurn9400.liquidy.design.AboutLayout

    // Banner: the current wallpaper, "Liquidy", a large glass "27", version; the active style as a glass capsule
    io.github.janhurn9400.liquidy.ui.common.FixedTextSize { // artwork: its texts keep their places
        AboutBanner(version, build, stringResource(if (duo) R.string.about_style_duo else R.string.about_style_phone), duo)
    }
    Spacer(Modifier.height(SECTION_GAP.dp))

    // Software Update
    UpdateSection(tick)

    // Details
    Section(null) {
        ValueRow(stringResource(R.string.settings_version), version)
        Divider()
        ValueRow(stringResource(R.string.settings_build), build)
        Divider()
        ValueRow(stringResource(R.string.about_design), stringResource(R.string.about_design_value))
        Divider()
        ValueRow(stringResource(R.string.about_style), stringResource(if (duo) R.string.about_style_duo else R.string.about_style_phone))
        Divider()
        ValueRow("Android", android.os.Build.VERSION.RELEASE)
        Divider()
        ValueRow(stringResource(R.string.settings_device), android.os.Build.MODEL)
    }
    Section(null) {
        LinkRow(stringResource(R.string.about_source), "GitHub") { open(context, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(GITHUB_URL))) }
        Divider()
        LinkRow(stringResource(R.string.about_license), "GPL-3.0") { openSub(SubPage.Licenses) }
    }
}

/**
 * About banner (user 2026-11-30, like a system update banner): the wallpaper set right now (LocalWallpaper; a generated
 * one without access), "Liquidy" on top, a large "27" in glass — inside the digits the wallpaper is magnified and soft
 * (lens look), white tint, light falling in from the top, light rim, soft shadow — and the version. The active home
 * screen style sits in a real Liquid Glass capsule at the bottom. Values: AboutLayout (T-ABOUT).
 */
@Composable
private fun AboutBanner(version: String, build: String, style: String, duo: Boolean) {
    val A = io.github.janhurn9400.liquidy.design.AboutLayout
    val context = LocalContext.current
    val wallpaper = LocalWallpaper.current
    val image = remember(wallpaper) { wallpaper ?: io.github.janhurn9400.liquidy.glass.Wallpaper.generateColorful(1200, 800) }
    val typeface = remember {
        val base = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.inter_variable) }.getOrNull() ?: android.graphics.Typeface.DEFAULT
        android.graphics.Typeface.create(base, A.DIGITS_WEIGHT, false)
    }
    val density = LocalDensity.current.density
    val source = rememberLayerBackdrop()
    Box(Modifier.fillMaxWidth().aspectRatio(A.BANNER_ASPECT).clip(RoundedCornerShape(GROUP_CORNER.dp))) {
        Box(Modifier.matchParentSize().layerBackdrop(source).drawWithCache {
            // wallpaper, centre-cropped (ContentScale.Crop)
            val iw = image.width.toFloat(); val ih = image.height.toFloat()
            val k = maxOf(size.width / iw, size.height / ih)
            val cx = (iw - size.width / k) / 2; val cy = (ih - size.height / k) / 2
            val wallShader = android.graphics.BitmapShader(image.asAndroidBitmap(), android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                .apply { setLocalMatrix(android.graphics.Matrix().apply { setScale(k, k); postTranslate(-cx * k, -cy * k) }) }
            // digits as a path, cap height = DIGITS_H of the banner, centred at DIGITS_Y
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface }
            val bounds = android.graphics.Rect()
            paint.textSize = 100f; paint.getTextBounds("27", 0, 2, bounds)
            paint.textSize = 100f * (size.height * A.DIGITS_H) / bounds.height()
            paint.getTextBounds("27", 0, 2, bounds)
            val tx = (size.width - bounds.width()) / 2f - bounds.left
            val ty = size.height * A.DIGITS_Y + bounds.height() / 2f - bounds.bottom
            val digits = android.graphics.Path(); paint.getTextPath("27", 0, 2, tx, ty, digits)
            // Liquid Glass on the digit shape: lens + light rim like the dock, on a real distance field of the digits
            val refraction = minOf(DesignTokens.glassRefraction.value.dp.toPx(), bounds.height() * A.GLASS_EDGE_MAX)
            val glass = io.github.janhurn9400.liquidy.glass.ShapeGlass.shader(digits, size.width.roundToInt(), size.height.roundToInt(),
                wallShader, refraction, A.GLASS_THICKNESS, A.GLASS_WHITE, A.GLASS_RIM_ALPHA, DesignTokens.glassRimWidth.dp.toPx())
            val glassBrush = androidx.compose.ui.graphics.ShaderBrush(glass)
            val shadow = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb((A.GLASS_SHADOW_ALPHA * 255).roundToInt(), 0, 0, 0)
                maskFilter = android.graphics.BlurMaskFilter(A.GLASS_SHADOW * density, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            onDrawBehind {
                drawImage(image, IntOffset(cx.roundToInt(), cy.roundToInt()), androidx.compose.ui.unit.IntSize((size.width / k).roundToInt(), (size.height / k).roundToInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt()))
                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = A.SCRIM)))
                drawIntoCanvas { c ->
                    c.nativeCanvas.save(); c.nativeCanvas.translate(0f, A.GLASS_SHADOW * density * 0.35f)
                    c.nativeCanvas.drawPath(digits, shadow); c.nativeCanvas.restore()
                }
                drawRect(glassBrush)
            }
        })
        val title = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = A.BANNER_TITLE.sp, color = Color.White,
            shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.25f), Offset(0f, 1f), 6f))
        BoxWithConstraints(Modifier.matchParentSize()) {
            val h = maxHeight
            BasicText(stringResource(R.string.settings_app_name), Modifier.align(Alignment.TopCenter).padding(top = h * 0.07f), style = title)
            BasicText(stringResource(R.string.about_version_line, version, build), Modifier.align(Alignment.BottomCenter).padding(bottom = h * 0.07f),
                style = title.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f)))
        }
        // active style: real Liquid Glass capsule over the banner (bottom right)
        CompositionLocalProvider(LocalGlassBackdrop provides source) {
            io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassCapsule(),
                Modifier.align(Alignment.BottomEnd).padding(12.dp).height(A.BADGE_H.dp)) {
                Row(Modifier.padding(start = 6.dp, end = 12.dp).align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    StyleTile(A.BADGE_TILE, duo)
                    Spacer(Modifier.width(7.dp))
                    BasicText(style, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color.White))
                }
            }
        }
    }
}

@Composable
private fun UpdateSection(tick: Int) {
    val context = LocalContext.current
    val A = io.github.janhurn9400.liquidy.design.AboutLayout
    val up = io.github.janhurn9400.liquidy.data.AppUpdater
    val st = up.state
    val allowed = remember(tick) { up.canRequestInstalls(context) }
    val release = when (st) {
        is io.github.janhurn9400.liquidy.data.AppUpdater.State.Available -> st.release
        is io.github.janhurn9400.liquidy.data.AppUpdater.State.Downloading -> st.release
        is io.github.janhurn9400.liquidy.data.AppUpdater.State.Installing -> st.release
        is io.github.janhurn9400.liquidy.data.AppUpdater.State.Failed -> st.release
        else -> null
    }
    val footer = when {
        !up.canInstall -> stringResource(R.string.about_update_footer_play)
        release != null && !allowed -> stringResource(R.string.about_allow_footer)
        else -> stringResource(R.string.about_update_footer)
    }
    Section(stringResource(R.string.about_sec_update), footer = footer) {
        Column(Modifier.fillMaxWidth().animateContentSize(io.github.janhurn9400.liquidy.motion.Motion.aboutReveal.spec())) {
            if (release != null) {
                ReleaseCard(release)
                Divider()
            }
            when (st) {
                io.github.janhurn9400.liquidy.data.AppUpdater.State.Idle -> ActionRow(stringResource(R.string.about_check)) { up.check(context) }
                io.github.janhurn9400.liquidy.data.AppUpdater.State.Checking -> SpinnerRow(stringResource(R.string.about_checking))
                io.github.janhurn9400.liquidy.data.AppUpdater.State.UpToDate -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        CheckBadge()
                        Spacer(Modifier.width(12.dp))
                        Column {
                            BasicText(stringResource(R.string.about_up_to_date), style = LABEL.copy(fontWeight = FontWeight.SemiBold))
                            BasicText(stringResource(R.string.about_up_to_date_sub, io.github.janhurn9400.liquidy.BuildConfig.VERSION_NAME),
                                style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
                        }
                    }
                    Divider()
                    ActionRow(stringResource(R.string.about_check)) { up.check(context) }
                }
                is io.github.janhurn9400.liquidy.data.AppUpdater.State.Available -> when {
                    !up.canInstall || st.release.apkUrl == null -> ActionRow(stringResource(R.string.about_view_release)) {
                        open(context, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(st.release.pageUrl)))
                    }
                    !allowed -> ActionRow(stringResource(R.string.about_allow_installs)) { openInstallSources(context) }
                    else -> ActionRow(stringResource(R.string.about_update_now)) { up.downloadAndInstall(context, st.release) }
                }
                is io.github.janhurn9400.liquidy.data.AppUpdater.State.Downloading -> {
                    val p = remember { Animatable(0f) }
                    LaunchedEffect(st.progress) { p.animateTo(st.progress, io.github.janhurn9400.liquidy.motion.Motion.aboutProgress.spec()) }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                        BasicText(stringResource(R.string.about_downloading, (st.progress * 100).roundToInt()), style = LABEL.copy(color = GREY))
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth().height(A.BAR_H.dp).clip(CircleShape).background(SELECTED)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(p.value.coerceIn(0f, 1f)).clip(CircleShape).background(A.ACCENT))
                        }
                    }
                }
                is io.github.janhurn9400.liquidy.data.AppUpdater.State.Installing -> SpinnerRow(stringResource(R.string.about_installing))
                is io.github.janhurn9400.liquidy.data.AppUpdater.State.Failed -> {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                        BasicText(stringResource(R.string.about_failed), style = LABEL.copy(color = A.RED))
                        BasicText(st.message, Modifier.padding(top = 2.dp), style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Divider()
                    ActionRow(stringResource(R.string.about_try_again)) {
                        if (st.release != null && up.canInstall && allowed) up.downloadAndInstall(context, st.release) else up.check(context)
                    }
                }
            }
        }
    }
}

/** The found release like the system's update card: icon, name + version, source + size, notes (collapsed, "More"). */
@Composable
private fun ReleaseCard(r: io.github.janhurn9400.liquidy.data.AppUpdater.Release) {
    val A = io.github.janhurn9400.liquidy.design.AboutLayout
    var expanded by remember(r.version) { mutableStateOf(false) }
    var overflows by remember(r.version) { mutableStateOf(false) }
    val notes = remember(r.notes) { plainNotes(r.notes) }
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiquidyAppIcon(A.UPDATE_ICON)
            Spacer(Modifier.width(14.dp))
            Column {
                BasicText(stringResource(R.string.about_update_title, r.version), style = LABEL.copy(fontWeight = FontWeight.SemiBold))
                val size = if (r.apkSize > 0) android.text.format.Formatter.formatShortFileSize(LocalContext.current, r.apkSize) else "–"
                BasicText(stringResource(R.string.about_update_sub, size), style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
            }
        }
        if (notes.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            BasicText(notes, style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 20.sp, color = Color(0xFF3A3A3C)),
                maxLines = if (expanded) Int.MAX_VALUE else A.NOTES_LINES, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow })
            if (overflows || expanded) BasicText(stringResource(if (expanded) R.string.about_less else R.string.about_more),
                Modifier.padding(top = 6.dp).clickable(remember { MutableInteractionSource() }, null) { expanded = !expanded },
                style = LABEL.copy(fontSize = 15.sp, color = A.ACCENT))
        }
    }
}

/** GitHub release notes are Markdown — show them as plain text (headings, bold, list markers, links reduced). */
private fun plainNotes(md: String): String = md.lines().joinToString("\n") { line ->
    line.trimEnd()
        .replace(Regex("^#{1,6}\\s*"), "")
        .replace(Regex("^\\s*[-*]\\s+"), "• ")
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        .replace(Regex("`([^`]+)`"), "$1")
        .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
}.replace(Regex("\n{3,}"), "\n\n").trim()

@Composable
private fun ActionRow(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart) {
        BasicText(label, style = LABEL.copy(color = io.github.janhurn9400.liquidy.design.AboutLayout.ACCENT))
    }
}

@Composable
private fun SpinnerRow(label: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Spinner(io.github.janhurn9400.liquidy.design.AboutLayout.SPINNER)
        Spacer(Modifier.width(12.dp))
        BasicText(label, style = LABEL.copy(color = GREY))
    }
}

/** System-style activity indicator: 8 spokes fading round (one turn = M-GET.spin). */
@Composable
private fun Spinner(sizePt: Float) {
    val turn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) { turn.snapTo(0f); turn.animateTo(1f, tween(Motion.getSpinMs.value.toInt(), easing = androidx.compose.animation.core.LinearEasing)) }
    }
    Canvas(Modifier.size(sizePt.dp)) {
        val spokes = 8; val head = (turn.value * spokes).toInt()
        val r = size.minDimension / 2; val w = r * 0.22f
        for (k in 0 until spokes) {
            val a = Math.toRadians((k * 360.0 / spokes) - 90.0)
            val d = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
            val age = ((head - k) % spokes + spokes) % spokes
            drawLine(GREY.copy(alpha = 1f - age * 0.11f), center + d * (r * 0.45f), center + d * (r - w / 2), w, StrokeCap.Round)
        }
    }
}

@Composable
private fun CheckBadge() = Canvas(Modifier.size(28.dp)) {
    drawCircle(io.github.janhurn9400.liquidy.design.AboutLayout.GREEN)
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(size.width * 0.28f, size.height * 0.52f); lineTo(size.width * 0.44f, size.height * 0.67f); lineTo(size.width * 0.73f, size.height * 0.36f)
    }
    drawPath(p, Color.White, style = Stroke(size.width * 0.1f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

/** Active home screen style: one page (phone) or two pages + dock column (Duo), drawn on the category-tile base. */
@Composable
private fun StyleTile(sizePt: Float, duo: Boolean) {
    val A = io.github.janhurn9400.liquidy.design.AboutLayout
    val bg = if (duo) A.DUO_TILE else A.PHONE_TILE
    Box(Modifier.size(sizePt.dp).clip(io.github.janhurn9400.liquidy.design.ContinuousRoundedShape((sizePt * TILE_CORNER).dp))
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(bg, Color(bg.red * TILE_SHADE, bg.green * TILE_SHADE, bg.blue * TILE_SHADE))))) {
        Canvas(Modifier.fillMaxSize()) {
            val s = size.minDimension; val cr = CornerRadius(s * 0.06f)
            if (duo) {
                val h = s * 0.5f; val top = (s - h) / 2; val w = s * 0.27f
                drawRoundRect(Color.White, Offset(s * 0.14f, top), Size(w, h), cr)
                drawRoundRect(Color.White, Offset(s * 0.14f + w + s * 0.05f, top), Size(w, h), cr)
                drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(s * 0.78f, top), Size(s * 0.08f, h), cr)
            } else {
                val w = s * 0.36f; val h = s * 0.6f
                drawRoundRect(Color.White, Offset((s - w) / 2, (s - h) / 2), Size(w, h), CornerRadius(s * 0.08f), style = Stroke(s * 0.07f))
            }
        }
    }
}

// ── Building blocks ───────────────────────────────────────────────────────────────────────

@Composable
internal fun Section(title: String?, footer: String? = null, content: @Composable () -> Unit) {
    if (title != null) BasicText(title, Modifier.padding(start = 20.dp, bottom = 8.dp),
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = GREY))
    Group(content)
    if (footer != null) BasicText(footer, Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
        style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
    Spacer(Modifier.height(SECTION_GAP.dp))
}

@Composable
internal fun Group(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(GROUP_CORNER.dp)).background(Color.White)) { Column(Modifier.fillMaxWidth()) { content() } }
}

@Composable
internal fun Divider(start: Float = 20f) = Box(Modifier.padding(start = start.dp, end = 20.dp).fillMaxWidth().height(0.5.dp).background(SEPARATOR))

@Composable
internal fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(start = 20.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.weight(1f), style = LABEL)
        GlassToggle(checked, onChange)
    }
}

@Composable
internal fun ValueRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.weight(1f), style = LABEL)
        BasicText(value, style = LABEL.copy(color = GREY))
    }
}

/**
 * Plugins (docs/PLUGINS.md): one row per plugin (tile, name, what it does, Get / progress ring / Installed / Update),
 * then installed versions with Remove, then Automatic Updates. Opening the page checks for updates (no notification).
 */
@Composable
private fun PluginsDetail(model: HomeModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { io.github.janhurn9400.liquidy.plugins.PluginRepo.check(context, notify = false) }
    val repo = io.github.janhurn9400.liquidy.plugins.PluginRepo
    val installer = io.github.janhurn9400.liquidy.plugins.PluginInstaller
    val bundled = installer.bundled.containsAll(repo.IDS)
    @Suppress("UNUSED_VARIABLE") val changes = repo.changes
    BasicText(stringResource(R.string.settings_plugins_intro), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 16.dp),
        style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 20.sp, color = GREY))
    repo.IDS.forEach { id ->
        io.github.janhurn9400.liquidy.plugins.PluginShowcase(id, Color.White) { model.gestureHint = id }
        Spacer(Modifier.height(SECTION_GAP.dp))
    }
    if (bundled) BasicText(stringResource(R.string.plugins_builtin_footer), Modifier.padding(start = 20.dp, end = 20.dp),
        style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
    if (bundled) return
    val installed = repo.IDS.mapNotNull { id ->
        installer.installed(context, id)?.takeIf { io.github.janhurn9400.liquidy.plugin.Plugins.loaded[id] != null || repo.pending(context, id) }?.let { id to it }
    }
    installed.forEach { (id, info) ->
        Section(stringResource(repo.nameRes(id))) {
            ValueRow(stringResource(R.string.plugins_version), if (info.revision > 0) "${info.version} (${info.revision})" else info.version)
            Divider()
            Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { repo.remove(context, id) }
                .padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(R.string.plugins_remove), style = LABEL.copy(color = Color(0xFFFF3B30)))
            }
        }
    }
    var auto by remember { mutableStateOf(repo.autoUpdate(context)) }
    val error = repo.lastError
    Section(null, footer = stringResource(R.string.plugins_footer) + (error?.let { "\n\n" + context.getString(R.string.plugins_error, it) } ?: "")) {
        ToggleRow(stringResource(R.string.plugins_auto), auto) { auto = it; repo.setAutoUpdate(context, it) }
    }
}

/**
 * Subpage "Live Wallpaper": every installed live wallpaper, each opening Android's preview, where it is set. Listed
 * here because not every phone's wallpaper app offers a chooser. Our video wallpaper has its own row.
 */
@Composable
private fun LiveWallpaperPage(backLabel: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val noRipple = remember { MutableInteractionSource() }
    val list by androidx.compose.runtime.produceState<List<android.app.WallpaperInfo>?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            context.packageManager.queryIntentServices(
                android.content.Intent(android.service.wallpaper.WallpaperService.SERVICE_INTERFACE), android.content.pm.PackageManager.GET_META_DATA)
                .filter { it.serviceInfo.packageName != context.packageName && !it.serviceInfo.name.endsWith(".ImageWallpaper") }
                .mapNotNull { runCatching { android.app.WallpaperInfo(context, it) }.getOrNull() }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(TOP_PAD.dp))
        BasicText("‹ $backLabel", Modifier.clickable(noRipple, null, onClick = onBack).padding(bottom = 14.dp),
            style = LABEL.copy(color = Color(0xFF007AFF)))
        BasicText(stringResource(R.string.live_wallpaper), Modifier.padding(bottom = 18.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Black))
        val items = list.orEmpty()
        if (items.isNotEmpty()) Group {
            items.forEachIndexed { i, info ->
                if (i > 0) Divider()
                val label = remember(info) { info.loadLabel(context.packageManager).toString() }
                LinkRow(label) {
                    runCatching {
                        context.startActivity(android.content.Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                            .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, info.component))
                    }.onFailure { android.util.Log.w("Settings", "no live wallpaper preview", it) }
                }
            }
        }
        if (list != null) BasicText(stringResource(if (items.isEmpty()) R.string.live_wallpaper_none else R.string.live_wallpaper_footer),
            Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 30.dp),
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
    }
}

/**
 * Subpage "Icon Pack": per pack a card with name, checkmark and a preview row of four default apps
 * (Phone, Messages, Photos, Calendar), as they look with this pack. "‹ Back" at the top like iOS.
 */
@Composable
private fun IconPackPage(backLabel: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val packs = remember { io.github.janhurn9400.liquidy.data.IconPacks.available(context) }
    val sample = remember { previewApps(context) }
    val chosen = io.github.janhurn9400.liquidy.data.IconPacks.selected
    val noRipple = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(TOP_PAD.dp))
        Row(Modifier.clickable(noRipple, null, onClick = onBack).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(10.dp, 17.dp)) {
                val sw = 2.4.dp.toPx(); val c = Color(0xFF007AFF)
                drawLine(c, androidx.compose.ui.geometry.Offset(size.width * 0.9f, size.height * 0.05f), androidx.compose.ui.geometry.Offset(size.width * 0.1f, size.height * 0.5f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(c, androidx.compose.ui.geometry.Offset(size.width * 0.1f, size.height * 0.5f), androidx.compose.ui.geometry.Offset(size.width * 0.9f, size.height * 0.95f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            Spacer(Modifier.width(6.dp))
            BasicText(backLabel, style = LABEL.copy(color = Color(0xFF007AFF)))
        }
        BasicText(stringResource(R.string.settings_sec_iconpack), Modifier.padding(bottom = 18.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Black))
        (listOf<io.github.janhurn9400.liquidy.data.IconPacks.Pack?>(null) + packs).forEach { pack ->
            val selected = chosen == pack?.packageName
            Column(Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(GROUP_CORNER.dp)).background(Color.White)
                .clickable(noRipple, null) { io.github.janhurn9400.liquidy.data.IconPacks.select(context, pack?.packageName) }
                .padding(horizontal = 20.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(pack?.label ?: stringResource(R.string.settings_iconpack_system), Modifier.weight(1f), maxLines = 1,
                        style = LABEL.copy(fontWeight = FontWeight.SemiBold))
                    if (selected) Canvas(Modifier.size(16.dp, 14.dp)) {
                        val sw = 2.4.dp.toPx(); val c = Color(0xFF007AFF)
                        drawLine(c, androidx.compose.ui.geometry.Offset(size.width * 0.05f, size.height * 0.55f), androidx.compose.ui.geometry.Offset(size.width * 0.38f, size.height * 0.92f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(c, androidx.compose.ui.geometry.Offset(size.width * 0.38f, size.height * 0.92f), androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.08f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly) {
                    sample.forEach { (cn, label) -> PreviewIcon(pack?.packageName, cn, label) }
                }
            }
        }
        BasicText(stringResource(if (packs.isEmpty()) R.string.settings_iconpack_none else R.string.settings_iconpack_footer),
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 30.dp), style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
    }
}

@Composable
private fun PreviewIcon(pack: String?, cn: android.content.ComponentName, label: String, labelColor: Color = Color.Black) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val px = (PREVIEW_ICON * density).toInt()
    val img by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, pack, cn) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val orig = context.packageManager.getActivityIcon(cn)
                val themed = pack?.let { io.github.janhurn9400.liquidy.data.IconPacks.iconFrom(context, it, cn, orig, px) }
                io.github.janhurn9400.liquidy.data.IconRenderer.render(themed ?: orig, px, fullBleed = themed != null)
            }.getOrNull()
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width((PREVIEW_ICON + 18f).dp)) {
        Box(Modifier.size(PREVIEW_ICON.dp).clip(io.github.janhurn9400.liquidy.design.ContinuousRoundedShape((PREVIEW_ICON * ICON_CORNER_SHARE).dp))
            .background(Color(0xFFE5E5EA))) {
            img?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize()) }
            // fine rim: white glyphs would otherwise be invisible on the white card
            Box(Modifier.fillMaxSize().border(0.5.dp, Color.Black.copy(alpha = 0.12f), io.github.janhurn9400.liquidy.design.ContinuousRoundedShape((PREVIEW_ICON * ICON_CORNER_SHARE).dp)))
        }
        Spacer(Modifier.height(5.dp))
        BasicText(label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = TextStyle(fontFamily = Inter, fontSize = 12.sp, color = labelColor))
    }
}

/**
 * Subpage "Font": a small copy of the real home screen (wallpaper, the first page's apps with their names, the dock)
 * set in the chosen font, then an inset grouped list like iOS settings — each font's name in itself, checkmark on the
 * chosen one. "Add Font File…" copies a .ttf/.otf into the app; added fonts can be removed again.
 */
@Composable
private fun FontPage(backLabel: String, model: HomeModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val noRipple = remember { MutableInteractionSource() }
    val fc = io.github.janhurn9400.liquidy.data.FontChoice
    var version by remember { androidx.compose.runtime.mutableIntStateOf(0) } // bumps after adding/removing a file
    // device fonts: scanned off the main thread (each family is opened once to check for Latin glyphs)
    val system by androidx.compose.runtime.produceState(emptyList<io.github.janhurn9400.liquidy.data.FontChoice.Option>()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { fc.system(context) }
    }
    val own = remember(version) { fc.own(context) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (fc.add(context, uri)) version++
            else android.widget.Toast.makeText(context, R.string.settings_font_bad_file, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(TOP_PAD.dp))
        Row(Modifier.clickable(noRipple, null, onClick = onBack).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(10.dp, 17.dp)) {
                val sw = 2.4.dp.toPx(); val c = Color(0xFF007AFF)
                drawLine(c, Offset(size.width * 0.9f, size.height * 0.05f), Offset(size.width * 0.1f, size.height * 0.5f), sw, StrokeCap.Round)
                drawLine(c, Offset(size.width * 0.1f, size.height * 0.5f), Offset(size.width * 0.9f, size.height * 0.95f), sw, StrokeCap.Round)
            }
            Spacer(Modifier.width(6.dp))
            BasicText(backLabel, style = LABEL.copy(color = Color(0xFF007AFF)))
        }
        BasicText(stringResource(R.string.settings_font), Modifier.padding(bottom = 18.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Black))
        HomePreview(model)
        Spacer(Modifier.height(SECTION_GAP.dp))
        Section(null) { FontRow(fc.default(), noRipple, last = true) { version++ } }
        // added font files first (what the user picked on purpose), then the fonts on the device
        Section(stringResource(R.string.settings_font_own), footer = stringResource(R.string.settings_font_footer)) {
            own.forEach { o -> FontRow(o, noRipple, last = false) { version++ } }
            Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).clickable(noRipple, null) { picker.launch(FONT_MIME) }.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(R.string.settings_font_add), style = LABEL.copy(color = Color(0xFF007AFF)))
            }
        }
        if (system.isNotEmpty()) Section(stringResource(R.string.settings_font_device)) {
            system.forEachIndexed { i, o -> FontRow(o, noRipple, last = i == system.lastIndex) { version++ } }
        }
    }
}

/** One font in the list: its name set in itself, checkmark when chosen; added files can be swiped away (iOS). */
@Composable
private fun FontRow(o: io.github.janhurn9400.liquidy.data.FontChoice.Option, noRipple: MutableInteractionSource, last: Boolean, changed: () -> Unit) {
    val context = LocalContext.current
    val fc = io.github.janhurn9400.liquidy.data.FontChoice
    val row = @Composable {
        // no own background: SwipeToDelete paints it (white at rest, highlighted card while swiped)
        Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).clickable(noRipple, null) { fc.select(context, o) }
            .padding(start = 20.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(o.name, Modifier.weight(1f), maxLines = 1, style = TextStyle(fontFamily = o.family, fontSize = 17.sp, color = Color.Black))
            if (fc.key == o.key) Canvas(Modifier.size(15.dp, 13.dp)) {
                val sw = 2.2.dp.toPx(); val c = Color(0xFF007AFF)
                drawLine(c, Offset(size.width * 0.05f, size.height * 0.55f), Offset(size.width * 0.38f, size.height * 0.92f), sw, StrokeCap.Round)
                drawLine(c, Offset(size.width * 0.38f, size.height * 0.92f), Offset(size.width * 0.95f, size.height * 0.08f), sw, StrokeCap.Round)
            }
        }
    }
    if (o.removable) io.github.janhurn9400.liquidy.ui.common.SwipeToDelete(onDelete = { fc.remove(context, o); changed() }) {
        Column { row(); if (!last) Divider() }
    } else { row(); if (!last) Divider() }
}

/**
 * The real home screen, drawn from its own recorded layers (pages, dock with its Liquid Glass, pill / magnifier) over the
 * wallpaper Android shows — so it looks exactly like home, and the chosen font shows up at once. Slightly zoomed out to a
 * cut-out that keeps names and the dock: Duo unfolded the right page + dock column, otherwise the lower part with the dock.
 */
@Composable
private fun HomePreview(@Suppress("UNUSED_PARAMETER") model: HomeModel) {
    val snap = LocalHomeSnapshot.current ?: return
    val wide = snap.w > snap.h * 1.1f
    // cut-out of the screen as fractions (left, top, right, bottom)
    val (fl, ft, fr, fb) = if (wide) listOf(HP_DUO_L, HP_DUO_T, 1f, HP_DUO_B) else listOf(HP_PHONE_L, HP_PHONE_T, 1f, HP_PHONE_B)
    val vx = snap.w * fl; val vy = snap.h * ft
    val vw = snap.w * (fr - fl); val vh = snap.h * (fb - ft)
    val fontKey = io.github.janhurn9400.liquidy.data.FontChoice.key
    Canvas(Modifier.fillMaxWidth().aspectRatio(vw / vh).clip(RoundedCornerShape(GROUP_CORNER.dp))) {
        @Suppress("UNUSED_EXPRESSION") fontKey // redraw when the font changes (home re-records its layers in the same frame)
        val k = size.width / vw
        scale(k, k, pivot = Offset.Zero) {
            translate(-vx, -vy) {
                drawImage(snap.wallpaper, dstSize = androidx.compose.ui.unit.IntSize(snap.w.roundToInt(), snap.h.roundToInt()),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
                snap.layers.forEach { drawLayer(it) }
            }
        }
    }
}

/** Four default apps for the preview (Phone, Messages, Photos, Calendar) — each the launcher activity. */
private fun previewApps(c: android.content.Context): List<Pair<android.content.ComponentName, String>> {
    val pm = c.packageManager
    fun launcherOf(i: android.content.Intent): Pair<android.content.ComponentName, String>? {
        val pkg = runCatching { pm.resolveActivity(i, 0)?.activityInfo?.packageName }.getOrNull()?.takeIf { it != "android" } ?: return null
        val cn = pm.getLaunchIntentForPackage(pkg)?.component ?: return null
        val label = runCatching { pm.getActivityInfo(cn, 0).loadLabel(pm).toString() }.getOrDefault(pkg)
        return cn to label
    }
    val main = android.content.Intent.ACTION_MAIN
    return listOfNotNull(
        launcherOf(android.content.Intent(android.content.Intent.ACTION_DIAL)),
        launcherOf(android.content.Intent.makeMainSelectorActivity(main, android.content.Intent.CATEGORY_APP_MESSAGING)),
        launcherOf(android.content.Intent.makeMainSelectorActivity(main, android.content.Intent.CATEGORY_APP_GALLERY)),
        launcherOf(android.content.Intent.makeMainSelectorActivity(main, android.content.Intent.CATEGORY_APP_CALENDAR)),
    ).distinctBy { it.first }.take(4)
}

@Composable
private fun UnitSections() {
    val context = LocalContext.current
    val units = io.github.janhurn9400.liquidy.data.Units
    remember { units.load(context) }
    val automatic = stringResource(R.string.settings_unit_auto)
    Section(stringResource(R.string.settings_sec_temperature)) {
        io.github.janhurn9400.liquidy.data.Units.Temperature.entries.forEachIndexed { i, t ->
            if (i > 0) Divider()
            CheckRow(when (t) {
                io.github.janhurn9400.liquidy.data.Units.Temperature.Auto -> automatic
                io.github.janhurn9400.liquidy.data.Units.Temperature.Celsius -> "°C"
                io.github.janhurn9400.liquidy.data.Units.Temperature.Fahrenheit -> "°F"
            }, units.temperature == t) { units.set(context, t) }
        }
    }
    Section(stringResource(R.string.settings_sec_speed)) {
        io.github.janhurn9400.liquidy.data.Units.Speed.entries.forEachIndexed { i, v ->
            if (i > 0) Divider()
            CheckRow(when (v) {
                io.github.janhurn9400.liquidy.data.Units.Speed.Auto -> automatic
                io.github.janhurn9400.liquidy.data.Units.Speed.KilometresPerHour -> "km/h"
                io.github.janhurn9400.liquidy.data.Units.Speed.MilesPerHour -> "mph"
                io.github.janhurn9400.liquidy.data.Units.Speed.MetresPerSecond -> "m/s"
            }, units.speed == v) { units.set(context, v) }
        }
    }
}

/** One choice of several, with a checkmark on the chosen one. */
@Composable
private fun CheckRow(label: String, checked: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
        .semantics { selected = checked }.padding(start = 20.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.weight(1f), style = LABEL)
        if (checked) Canvas(Modifier.size(15.dp, 13.dp)) {
            val sw = 2.2.dp.toPx(); val c = Color(0xFF007AFF)
            drawLine(c, Offset(size.width * 0.05f, size.height * 0.55f), Offset(size.width * 0.38f, size.height * 0.92f), sw, StrokeCap.Round)
            drawLine(c, Offset(size.width * 0.38f, size.height * 0.92f), Offset(size.width * 0.95f, size.height * 0.08f), sw, StrokeCap.Round)
        }
    }
}

/** Pick a video, then confirm it on Android's live wallpaper preview (Home Screen, or lock screen too). */
@Composable
private fun VideoWallpaperRow(tick: Int) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val video = io.github.janhurn9400.liquidy.data.VideoWallpaper
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            if (video.keep(context, uri)) video.openPreview(context)
            else android.widget.Toast.makeText(context, R.string.video_wallpaper_failed, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val active = remember(tick, video.version) { video.isActive(context) }
    LinkRow(stringResource(R.string.video_wallpaper), if (active) stringResource(R.string.video_wallpaper_on) else null) {
        pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.VideoOnly))
    }
}

@Composable
internal fun LinkRow(label: String, value: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = ROW_H.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(start = 20.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(label, Modifier.weight(1f), style = LABEL)
        if (value != null) { BasicText(value, style = LABEL.copy(color = GREY)); Spacer(Modifier.width(8.dp)) }
        Chevron()
    }
}

private enum class SubPage { None, LiveWallpapers, IconPacks, Glass, Font, Module, Report, StatusOverApps, Search, Notifications, DoubleTap, SwipeUp, SwipeDown, Licenses }

/** Settings › Tweaks: the jailbreak classics, each off until chosen (data/Tweaks). */
@Composable
private fun TweaksBody(model: HomeModel, openSub: (SubPage) -> Unit) {
    val context = LocalContext.current
    BasicText(stringResource(R.string.settings_tweaks_intro), Modifier.padding(start = 20.dp, end = 20.dp, bottom = SECTION_GAP.dp),
        style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
    Section(stringResource(R.string.tweaks_sec_effect)) {
        PageEffect.entries.forEachIndexed { i, effect ->
            if (i > 0) Divider()
            CheckRow(stringResource(effectName(effect)), Tweaks.pageEffect == effect) { Tweaks.setPageEffect(context, effect) }
        }
    }
    // the Duo shows two pages side by side, where going round has no sense yet
    if (!FoldableStyle.duoStyle) Section(null, footer = stringResource(R.string.tweaks_endless_footer)) {
        ToggleRow(stringResource(R.string.tweaks_endless), Tweaks.endlessPages) { Tweaks.setEndlessPages(context, it) }
    }
    // the Duo's two-page layout has its own measured grid
    if (!FoldableStyle.supportsDuo(context)) Section(stringResource(R.string.tweaks_sec_grid), footer = stringResource(R.string.tweaks_grid_footer)) {
        Tweaks.GRIDS.forEachIndexed { i, (columns, rows) ->
            if (i > 0) Divider()
            val selected = Tweaks.gridColumns == columns && Tweaks.gridRows == rows
            CheckRow("$columns × $rows", selected) { if (!selected) model.regrid(columns, rows) }
        }
    }
    Section(stringResource(R.string.tweaks_sec_gestures), footer = stringResource(R.string.tweaks_gestures_footer)) {
        LinkRow(stringResource(R.string.tweaks_double_tap), stringResource(actionName(Tweaks.action(TweakGesture.DoubleTap)))) { openSub(SubPage.DoubleTap) }
        Divider()
        LinkRow(stringResource(R.string.tweaks_swipe_up), stringResource(actionName(Tweaks.action(TweakGesture.SwipeUp)))) { openSub(SubPage.SwipeUp) }
        Divider()
        LinkRow(stringResource(R.string.tweaks_swipe_down), stringResource(actionName(Tweaks.action(TweakGesture.SwipeDown)))) { openSub(SubPage.SwipeDown) }
    }
    Section(stringResource(R.string.tweaks_sec_icons), footer = stringResource(R.string.tweaks_icons_footer)) {
        ToggleRow(stringResource(R.string.tweaks_icon_preview), Tweaks.iconPreview) { Tweaks.setIconPreview(context, it) }
        Divider()
        ToggleRow(stringResource(R.string.tweaks_icon_more), Tweaks.iconMore) { Tweaks.setIconMore(context, it) }
    }
    Section(stringResource(R.string.tweaks_sec_lock), footer = stringResource(R.string.tweaks_lock_apps_footer)) {
        ToggleRow(stringResource(R.string.tweaks_lock_apps), Tweaks.lockApps) { Tweaks.setLockApps(context, it) }
    }
    Section(stringResource(R.string.tweaks_sec_folders), footer = stringResource(R.string.tweaks_nested_footer)) {
        ToggleRow(stringResource(R.string.tweaks_nested), Tweaks.nestedFolders) { Tweaks.setNestedFolders(context, it) }
    }
    // the Duo's vertical dock has "More Apps in Dock" under Quirks instead
    Section(stringResource(R.string.settings_sec_dock), footer = if (FoldableStyle.duoStyle) null else stringResource(R.string.tweaks_scroll_dock_footer)) {
        if (!FoldableStyle.duoStyle) {
            ToggleRow(stringResource(R.string.tweaks_scroll_dock), Tweaks.scrollingDock) {
                Tweaks.setScrollingDock(context, it)
                if (!it) model.trimDock(io.github.janhurn9400.liquidy.design.DesignTokens.DOCK_SLOTS)
            }
            Divider()
        }
        ToggleRow(stringResource(R.string.tweaks_clear_dock), Tweaks.clearDock) { Tweaks.setClearDock(context, it) }
    }
    Section(stringResource(R.string.tweaks_sec_theme)) {
        LinkRow(stringResource(R.string.settings_sec_iconpack)) { openSub(SubPage.IconPacks) }
        Divider()
        ToggleRow(stringResource(R.string.tweaks_hide_labels), Tweaks.hideLabels) { Tweaks.setHideLabels(context, it) }
        Divider()
        ToggleRow(stringResource(R.string.tweaks_hide_badges), Tweaks.hideBadges) { Tweaks.setHideBadges(context, it) }
        Divider()
        ToggleRow(stringResource(R.string.tweaks_hide_pill), Tweaks.hideSearchPill) { Tweaks.setHideSearchPill(context, it) }
    }
    Section(stringResource(R.string.tweaks_sec_carrier), footer = stringResource(R.string.tweaks_carrier_footer)) {
        Box(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
            if (Tweaks.carrier.isEmpty()) BasicText(stringResource(R.string.tweaks_carrier_hint), style = LABEL.copy(color = GREY))
            androidx.compose.foundation.text.BasicTextField(
                value = Tweaks.carrier,
                onValueChange = {
                    Tweaks.setCarrier(context, it.take(CARRIER_MAX))
                    io.github.janhurn9400.liquidy.data.SystemControls.refresh(context)
                },
                modifier = Modifier.fillMaxWidth(), textStyle = LABEL, singleLine = true,
            )
        }
    }
}

private const val CARRIER_MAX = 20

private fun effectName(e: PageEffect) = when (e) {
    PageEffect.None -> R.string.tweaks_effect_none
    PageEffect.Barrel -> R.string.tweaks_effect_barrel
    PageEffect.CubeOut -> R.string.tweaks_effect_cube_out
    PageEffect.CubeIn -> R.string.tweaks_effect_cube_in
    PageEffect.Stack -> R.string.tweaks_effect_stack
    PageEffect.Spin -> R.string.tweaks_effect_spin
    PageEffect.Flip -> R.string.tweaks_effect_flip
}

private fun actionName(a: TweakAction) = when (a) {
    TweakAction.Default -> R.string.tweaks_action_default
    TweakAction.Search -> R.string.tweaks_action_search
    TweakAction.Flashlight -> R.string.tweaks_action_flashlight
    TweakAction.LockScreen -> R.string.tweaks_action_lock
    TweakAction.Screenshot -> R.string.tweaks_action_screenshot
    TweakAction.RecentApps -> R.string.tweaks_action_recents
    TweakAction.Notifications -> R.string.tweaks_action_notifications
    TweakAction.EditHome -> R.string.tweaks_action_edit
}

/** Subpage: what one gesture does. */
@Composable
private fun GesturePage(gesture: TweakGesture, backLabel: String, onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(TOP_PAD.dp))
        BasicText("‹ $backLabel", Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onBack).padding(bottom = 14.dp),
            style = LABEL.copy(color = Color(0xFF007AFF)))
        Section(stringResource(when (gesture) {
            TweakGesture.DoubleTap -> R.string.tweaks_double_tap
            TweakGesture.SwipeUp -> R.string.tweaks_swipe_up
            TweakGesture.SwipeDown -> R.string.tweaks_swipe_down
        }), footer = stringResource(R.string.tweaks_action_footer)) {
            TweakAction.entries.forEachIndexed { i, a ->
                if (i > 0) Divider()
                CheckRow(stringResource(actionName(a)), Tweaks.action(gesture) == a) { Tweaks.setAction(context, gesture, a) }
            }
        }
    }
}

/** Subpage "Search": over apps, who answers questions, which apps search finds. */
@Composable
private fun SearchSettingsPage(backLabel: String, model: HomeModel, tick: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val noRipple = remember { MutableInteractionSource() }
    val over = io.github.janhurn9400.liquidy.ui.search.SearchOverApps
    val search = io.github.janhurn9400.liquidy.data.AppSearch
    val service = remember(tick) { io.github.janhurn9400.liquidy.data.PowerButtonService.enabled(context) }
    val assistants = remember(tick) { search.assistants(context) }
    val apps = remember(model.apps) { model.apps.values.sortedBy { it.label.lowercase() } }
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item {
            Spacer(Modifier.height(TOP_PAD.dp))
            Row(Modifier.clickable(noRipple, null, onClick = onBack).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(10.dp, 17.dp)) {
                    val sw = 2.4.dp.toPx(); val c = Color(0xFF007AFF)
                    drawLine(c, Offset(size.width * 0.9f, size.height * 0.05f), Offset(size.width * 0.1f, size.height * 0.5f), sw, StrokeCap.Round)
                    drawLine(c, Offset(size.width * 0.1f, size.height * 0.5f), Offset(size.width * 0.9f, size.height * 0.95f), sw, StrokeCap.Round)
                }
                Spacer(Modifier.width(6.dp))
                BasicText(backLabel, style = LABEL.copy(color = Color(0xFF007AFF)))
            }
            BasicText(stringResource(R.string.settings_sec_search), Modifier.padding(bottom = 18.dp),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Black))
            if (!FoldableStyle.duoStyle) Section(null, footer = stringResource(R.string.settings_search_over_footer)) {
                if (service) ToggleRow(stringResource(R.string.settings_search_over), over.enabled) { over.set(context, it) }
                else LinkRow(stringResource(R.string.settings_search_over), stringResource(R.string.settings_status_over_apps_service)) {
                    open(context, android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
            Section(stringResource(R.string.settings_search_engine)) {
                io.github.janhurn9400.liquidy.data.AppSearch.Engine.entries.forEachIndexed { i, e ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).clickable(noRipple, null) { search.setEngine(context, e) }.padding(start = 20.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BasicText(e.label, Modifier.weight(1f), style = LABEL)
                        if (search.engine == e) Canvas(Modifier.size(15.dp)) {
                            val sw = 2.2.dp.toPx(); val c = Color(0xFF007AFF)
                            drawLine(c, Offset(size.width * 0.05f, size.height * 0.55f), Offset(size.width * 0.37f, size.height * 0.88f), sw, StrokeCap.Round)
                            drawLine(c, Offset(size.width * 0.37f, size.height * 0.88f), Offset(size.width * 0.95f, size.height * 0.12f), sw, StrokeCap.Round)
                        }
                    }
                }
            }
            Section(stringResource(R.string.settings_search_ask), footer = stringResource(if (assistants.isEmpty()) R.string.settings_search_ask_none else R.string.settings_search_ask_footer)) {
                (listOf(null) + assistants).forEachIndexed { i, a ->
                    if (i > 0) Divider()
                    // a chosen assistant that was uninstalled counts as none
                    val chosen = if (a == null) assistants.none { it.pkg == search.assistant } else search.assistant == a.pkg
                    Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).clickable(noRipple, null) { search.setAssistant(context, a?.pkg) }.padding(start = 20.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BasicText(a?.label ?: stringResource(R.string.settings_search_ask_off), Modifier.weight(1f), style = LABEL)
                        if (chosen) Canvas(Modifier.size(15.dp)) {
                            val sw = 2.2.dp.toPx(); val c = Color(0xFF007AFF)
                            drawLine(c, Offset(size.width * 0.05f, size.height * 0.55f), Offset(size.width * 0.37f, size.height * 0.88f), sw, StrokeCap.Round)
                            drawLine(c, Offset(size.width * 0.37f, size.height * 0.88f), Offset(size.width * 0.95f, size.height * 0.12f), sw, StrokeCap.Round)
                        }
                    }
                }
            }
            AssistantSection()
            Section(stringResource(R.string.settings_search_before)) {
                listOf(1 to R.string.settings_search_four, 2 to R.string.settings_search_eight, 0 to R.string.settings_search_none).forEachIndexed { i, (rows, label) ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).clickable(noRipple, null) { search.setSuggestionRows(context, rows) }.padding(start = 20.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BasicText(stringResource(label), Modifier.weight(1f), style = LABEL)
                        if (search.suggestionRows == rows) Canvas(Modifier.size(15.dp)) {
                            val sw = 2.2.dp.toPx(); val c = Color(0xFF007AFF)
                            drawLine(c, Offset(size.width * 0.05f, size.height * 0.55f), Offset(size.width * 0.37f, size.height * 0.88f), sw, StrokeCap.Round)
                            drawLine(c, Offset(size.width * 0.37f, size.height * 0.88f), Offset(size.width * 0.95f, size.height * 0.12f), sw, StrokeCap.Round)
                        }
                    }
                }
                Divider()
                ToggleRow(stringResource(R.string.settings_search_shortcuts), search.suggestShortcuts) { search.setSuggestShortcuts(context, it) }
                Divider()
                ToggleRow(stringResource(R.string.settings_search_recent), search.showRecent) { search.setShowRecent(context, it) }
            }
            BasicText(stringResource(R.string.settings_search_show), Modifier.padding(start = 20.dp, bottom = 8.dp),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = GREY))
        }
        items(apps.size, key = { apps[it].key }) { i ->
            val a = apps[i]
            val top = if (i == 0) GROUP_CORNER.dp else 0.dp; val end = if (i == apps.lastIndex) GROUP_CORNER.dp else 0.dp
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, end, end)).background(Color.White)) {
                Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(a.icon, null, Modifier.size(APP_ROW_ICON.dp).clip(RoundedCornerShape((APP_ROW_ICON * 0.24f).dp)))
                    Spacer(Modifier.width(12.dp))
                    BasicText(a.label, Modifier.weight(1f), style = LABEL, maxLines = 2)
                    GlassToggle(a.key !in search.excluded, { search.setShown(context, a.key, it) })
                }
                if (i != apps.lastIndex) Divider(start = 16f + APP_ROW_ICON + 12f)
            }
        }
        item {
            BasicText(stringResource(R.string.settings_search_show_footer), Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
                style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
        }
    }
}

/** Subpage "Notifications": Display As and the Scheduled Summary. */
@Composable
private fun NotificationsPage(backLabel: String, model: HomeModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val noRipple = remember { MutableInteractionSource() }
    val options = io.github.janhurn9400.liquidy.data.NotificationOptions
    remember { options.load(context) }
    val apps = remember(model.apps) { model.apps.values.sortedBy { it.label.lowercase() } }
    fun timeText(minutes: Int) = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, minutes / 60); set(java.util.Calendar.MINUTE, minutes % 60)
    }.time)
    fun pickTime(start: Int, set: (Int) -> Unit) = android.app.TimePickerDialog(context, { _, h, m -> set(h * 60 + m) },
        start / 60, start % 60, android.text.format.DateFormat.is24HourFormat(context)).show()
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item {
            Spacer(Modifier.height(TOP_PAD.dp))
            Row(Modifier.clickable(noRipple, null, onClick = onBack).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(10.dp, 17.dp)) {
                    val sw = 2.4.dp.toPx(); val c = Color(0xFF007AFF)
                    drawLine(c, Offset(size.width * 0.9f, size.height * 0.05f), Offset(size.width * 0.1f, size.height * 0.5f), sw, StrokeCap.Round)
                    drawLine(c, Offset(size.width * 0.1f, size.height * 0.5f), Offset(size.width * 0.9f, size.height * 0.95f), sw, StrokeCap.Round)
                }
                Spacer(Modifier.width(6.dp))
                BasicText(backLabel, style = LABEL.copy(color = Color(0xFF007AFF)))
            }
            BasicText(stringResource(R.string.settings_notifications), Modifier.padding(bottom = 18.dp),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Black))
            Section(stringResource(R.string.settings_display_as)) {
                io.github.janhurn9400.liquidy.data.NotificationOptions.DisplayAs.entries.reversed().forEachIndexed { i, d ->
                    if (i > 0) Divider()
                    val name = stringResource(when (d) {
                        io.github.janhurn9400.liquidy.data.NotificationOptions.DisplayAs.Count -> R.string.settings_display_count
                        io.github.janhurn9400.liquidy.data.NotificationOptions.DisplayAs.Stack -> R.string.settings_display_stack
                        io.github.janhurn9400.liquidy.data.NotificationOptions.DisplayAs.List -> R.string.settings_display_list
                    })
                    LinkRow(name, if (options.displayAs == d) "✓" else null) { options.setDisplayAs(context, d) }
                }
            }
            Section(null, footer = stringResource(R.string.settings_summary_footer)) {
                ToggleRow(stringResource(R.string.settings_summary), options.summary) { options.setSummary(context, it) }
            }
            if (options.summary) {
                Section(stringResource(R.string.settings_summary_times)) {
                    options.times.forEachIndexed { i, t ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(start = 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            BasicText(timeText(t), Modifier.weight(1f).clickable(noRipple, null) {
                                pickTime(t) { new -> options.setTimes(context, options.times - t + new) }
                            }, style = LABEL)
                            if (options.times.size > 1) BasicText(stringResource(R.string.settings_summary_remove),
                                Modifier.clickable(noRipple, null) { options.setTimes(context, options.times - t) },
                                style = LABEL.copy(color = Color(0xFFFF3B30)))
                        }
                    }
                    Divider()
                    LinkRow(stringResource(R.string.settings_summary_add)) { pickTime(12 * 60) { options.setTimes(context, options.times + it) } }
                }
                BasicText(stringResource(R.string.settings_summary_apps), Modifier.padding(start = 20.dp, bottom = 8.dp),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = GREY))
            }
        }
        if (options.summary) items(apps.size, key = { apps[it].key }) { i ->
            val a = apps[i]
            val key = io.github.janhurn9400.liquidy.data.NotificationBadges.key(a.component.packageName, a.user)
            val top = if (i == 0) GROUP_CORNER.dp else 0.dp; val end = if (i == apps.lastIndex) GROUP_CORNER.dp else 0.dp
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, end, end)).background(Color.White)) {
                Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(a.icon, null, Modifier.size(APP_ROW_ICON.dp).clip(RoundedCornerShape((APP_ROW_ICON * 0.24f).dp)))
                    Spacer(Modifier.width(12.dp))
                    BasicText(a.label, Modifier.weight(1f), style = LABEL, maxLines = 2)
                    GlassToggle(key in options.apps, { options.setApp(context, key, it) })
                }
                if (i != apps.lastIndex) Divider(start = 16f + APP_ROW_ICON + 12f)
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

/**
 * Subpage "Symbols over Apps" (Duo): on/off, position sliders (the symbols float over this page meanwhile, so the
 * position can be judged live) and a per-app list — where turned off, Android's own status bar shows instead.
 * Normal style: "Control Center over Apps" — the same without symbols, so without a position.
 */
@Composable
private fun StatusOverAppsPage(backLabel: String, model: HomeModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val noRipple = remember { MutableInteractionSource() }
    val so = io.github.janhurn9400.liquidy.data.StatusOverlay
    val lay = io.github.janhurn9400.liquidy.design.StatusOverlayLayout
    val duo = FoldableStyle.duoStyle
    val title = stringResource(if (duo) R.string.settings_status_over_apps else R.string.settings_panels_over_apps)
    androidx.compose.runtime.DisposableEffect(duo) { so.setPreview(duo); onDispose { so.setPreview(false) } }
    // one row per app package (several launcher entries of one app share the setting)
    val apps = remember(model.apps) {
        model.apps.values.filter { it.component.packageName != context.packageName }
            .distinctBy { it.component.packageName }.sortedBy { it.label.lowercase() }
    }
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item {
            Spacer(Modifier.height(TOP_PAD.dp))
            Row(Modifier.clickable(noRipple, null, onClick = onBack).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(10.dp, 17.dp)) {
                    val sw = 2.4.dp.toPx(); val c = Color(0xFF007AFF)
                    drawLine(c, Offset(size.width * 0.9f, size.height * 0.05f), Offset(size.width * 0.1f, size.height * 0.5f), sw, StrokeCap.Round)
                    drawLine(c, Offset(size.width * 0.1f, size.height * 0.5f), Offset(size.width * 0.9f, size.height * 0.95f), sw, StrokeCap.Round)
                }
                Spacer(Modifier.width(6.dp))
                BasicText(backLabel, style = LABEL.copy(color = Color(0xFF007AFF)))
            }
            BasicText(title, Modifier.padding(bottom = 18.dp),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Black))
            Section(null, footer = stringResource(if (duo) R.string.settings_status_over_apps_footer else R.string.settings_panels_over_apps_footer)) {
                ToggleRow(title, so.enabled) { so.set(context, it) }
            }
            if (duo) Section(stringResource(R.string.settings_status_position), footer = stringResource(R.string.settings_status_position_footer)) {
                @Composable fun SliderRow(label: String, value: Float, min: Float, max: Float, set: (Float) -> Unit) {
                    Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(start = 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(label, Modifier.width(SLIDER_LABEL_W.dp), style = LABEL)
                        io.github.janhurn9400.liquidy.ui.welcome.GlassSlider((value - min) / (max - min), { set(min + it * (max - min)) },
                            Modifier.weight(1f))
                    }
                }
                SliderRow(stringResource(R.string.settings_status_horizontal), so.offsetX, lay.OFFSET_X_MIN, lay.OFFSET_X_MAX) {
                    so.setOffset(context, it, so.offsetY)
                }
                Divider()
                SliderRow(stringResource(R.string.settings_status_vertical), so.offsetY, lay.OFFSET_Y_MIN, lay.OFFSET_Y_MAX) {
                    so.setOffset(context, so.offsetX, it)
                }
                Divider()
                LinkRow(stringResource(R.string.settings_status_reset)) { so.setOffset(context, 0f, 0f) }
            }
            BasicText(stringResource(if (duo) R.string.settings_status_show_in else R.string.settings_panels_open_in), Modifier.padding(start = 20.dp, bottom = 8.dp),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = GREY))
        }
        // the app list as one white group, built from rows so it scrolls lazily
        items(apps.size, key = { apps[it].component.packageName }) { i ->
            val a = apps[i]
            val shape = when {
                apps.size == 1 -> RoundedCornerShape(GROUP_CORNER.dp)
                i == 0 -> RoundedCornerShape(topStart = GROUP_CORNER.dp, topEnd = GROUP_CORNER.dp)
                i == apps.lastIndex -> RoundedCornerShape(bottomStart = GROUP_CORNER.dp, bottomEnd = GROUP_CORNER.dp)
                else -> RoundedCornerShape(0.dp)
            }
            Column(Modifier.fillMaxWidth().clip(shape).background(Color.White)) {
                Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(a.icon, null, Modifier.size(APP_ROW_ICON.dp))
                    Spacer(Modifier.width(12.dp))
                    BasicText(a.label, Modifier.weight(1f), style = LABEL, maxLines = 2)
                    GlassToggle(a.component.packageName !in so.excluded, { so.setShownIn(context, a.component.packageName, it) })
                }
                if (i != apps.lastIndex) Divider(start = 16f + APP_ROW_ICON + 12f)
            }
        }
        item {
            BasicText(stringResource(if (duo) R.string.settings_status_show_in_footer else R.string.settings_panels_open_in_footer), Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
                style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
        }
    }
}

/**
 * Subpage "Liquid Glass" like iOS (Settings › Appearance › Liquid Glass, user screenshot 10-14): preview card
 * (image at the top, dark text part, above it a round glass button + glass search field that refract the text below live), below the
 * clear ↔ tinted slider and the explanation. Image = own wallpaper (no Apple images), otherwise a colourful substitute.
 */
@Composable
private fun GlassPage(backLabel: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val noRipple = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(TOP_PAD.dp))
        Row(Modifier.clickable(noRipple, null, onClick = onBack).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(10.dp, 17.dp)) {
                val sw = 2.4.dp.toPx(); val c = Color(0xFF007AFF)
                drawLine(c, Offset(size.width * 0.9f, size.height * 0.05f), Offset(size.width * 0.1f, size.height * 0.5f), sw, StrokeCap.Round)
                drawLine(c, Offset(size.width * 0.1f, size.height * 0.5f), Offset(size.width * 0.9f, size.height * 0.95f), sw, StrokeCap.Round)
            }
            Spacer(Modifier.width(6.dp))
            BasicText(backLabel, style = LABEL.copy(color = Color(0xFF007AFF)))
        }
        BasicText(stringResource(R.string.settings_sec_glass), Modifier.padding(bottom = 18.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Black))
        GlassPreviewCard(Modifier.widthIn(max = PREVIEW_MAX_W.dp).fillMaxWidth().align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(24.dp))
        Group {
            Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassStyleGlyph(filled = false)
                io.github.janhurn9400.liquidy.ui.welcome.GlassSlider(
                    io.github.janhurn9400.liquidy.glass.GlassClarity.amount,
                    { io.github.janhurn9400.liquidy.glass.GlassClarity.set(context, it) },
                    Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                GlassStyleGlyph(filled = true)
            }
        }
        BasicText(stringResource(R.string.settings_glass_footer), Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 30.dp),
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
    }
}

/** Preview card: image + text form the glass source, button and search field above are real LiquidGlass (follows the slider). */
@Composable
private fun GlassPreviewCard(modifier: Modifier) {
    val wallpaper = LocalWallpaper.current
    val fallback = remember { if (wallpaper == null) io.github.janhurn9400.liquidy.glass.Wallpaper.generateColorful(800, 800) else null }
    val image = wallpaper ?: fallback!!
    val source = rememberLayerBackdrop()
    // as on the new system's page: a light card with the text on top and the picture below, the glass lying on the picture
    Column(modifier.clip(RoundedCornerShape(PREVIEW_CORNER.dp)).background(Color.White).padding(PREVIEW_PAD.dp)) {
        BasicText(stringResource(R.string.settings_glass_preview_title), Modifier.padding(top = 6.dp), maxLines = 1,
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Color.Black))
        BasicText(stringResource(R.string.settings_glass_preview_sub), maxLines = 1,
            style = TextStyle(fontFamily = Inter, fontSize = 22.sp, color = GREY))
        BasicText(stringResource(R.string.settings_glass_preview_body), Modifier.padding(top = 8.dp, bottom = 14.dp),
            style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 20.sp, color = Color(0xFF3C3C43)))
        Box(Modifier.fillMaxWidth().height(PREVIEW_IMAGE_H.dp).clip(RoundedCornerShape((PREVIEW_CORNER - PREVIEW_PAD).dp))) {
        androidx.compose.foundation.Image(image, null, Modifier.matchParentSize().layerBackdrop(source),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        // Glass over the picture: round button (filter) + search field
        CompositionLocalProvider(io.github.janhurn9400.liquidy.glass.LocalGlassBackdrop provides source) {
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = PREVIEW_CONTROLS_BOTTOM.dp),
                verticalAlignment = Alignment.CenterVertically) {
                io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassCapsule(), Modifier.size(PREVIEW_CONTROL_H.dp),
                    whiteTint = PREVIEW_GLASS_WHITE, blackTint = 0f) {
                    Canvas(Modifier.matchParentSize()) { // filter glyph: three lines getting shorter
                        val sw = 2.dp.toPx(); val cx = size.width / 2; val cy = size.height / 2
                        listOf(16f, 11f, 6f).forEachIndexed { i, len ->
                            val y = cy + (i - 1) * 6.dp.toPx(); val half = len.dp.toPx() / 2
                            drawLine(Color.White, Offset(cx - half, y), Offset(cx + half, y), sw, StrokeCap.Round)
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                io.github.janhurn9400.liquidy.glass.LiquidGlass(io.github.janhurn9400.liquidy.glass.glassCapsule(), Modifier.weight(1f).height(PREVIEW_CONTROL_H.dp),
                    whiteTint = PREVIEW_GLASS_WHITE, blackTint = 0f) {
                    Row(Modifier.matchParentSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(18.dp)) { // magnifier
                            val sw = 2.dp.toPx(); val r = size.width * 0.33f; val c = Offset(size.width * 0.42f, size.height * 0.42f)
                            drawCircle(Color.White, r, c, style = Stroke(sw))
                            drawLine(Color.White, c + Offset(r * 0.72f, r * 0.72f), Offset(size.width * 0.92f, size.height * 0.92f), sw, StrokeCap.Round)
                        }
                        Spacer(Modifier.width(8.dp))
                        BasicText(stringResource(R.string.search_placeholder_glass), style = TextStyle(fontFamily = Inter, fontSize = 17.sp, color = Color.White.copy(alpha = 0.85f)))
                    }
                }
            }
        }
    }
    }
}

/**
 * Subpage "Animation Module" like an iOS submenu (user screenshot Wi-Fi 10-15): at the top a card with a large icon,
 * bold title, explanation + link, below it in the same card the row with the status (instead of a switch). Below always the
 * installation steps, download (fixed link to the latest release) and "Open Magisk".
 */
@Composable
private fun ModulePage(backLabel: String, tick: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val noRipple = remember { MutableInteractionSource() }
    val active = remember(tick) { context.checkSelfPermission("android.permission.CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED }
    fun view(url: String) = open(context, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(TOP_PAD.dp))
        Row(Modifier.clickable(noRipple, null, onClick = onBack).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(10.dp, 17.dp)) {
                val sw = 2.4.dp.toPx(); val c = Color(0xFF007AFF)
                drawLine(c, Offset(size.width * 0.9f, size.height * 0.05f), Offset(size.width * 0.1f, size.height * 0.5f), sw, StrokeCap.Round)
                drawLine(c, Offset(size.width * 0.1f, size.height * 0.5f), Offset(size.width * 0.9f, size.height * 0.95f), sw, StrokeCap.Round)
            }
            Spacer(Modifier.width(6.dp))
            BasicText(backLabel, style = LABEL.copy(color = Color(0xFF007AFF)))
        }
        // Card: icon, title, explanation + link, status
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(GROUP_CORNER.dp)).background(Color.White)) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp)) {
                ModuleTile(MODULE_HERO)
                Spacer(Modifier.height(14.dp))
                BasicText(stringResource(R.string.settings_module), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Color.Black))
                Spacer(Modifier.height(6.dp))
                val more = stringResource(R.string.settings_module_github)
                val body = stringResource(R.string.settings_module_about)
                BasicText(androidx.compose.ui.text.buildAnnotatedString {
                    append(body); append(" ")
                    withLink(androidx.compose.ui.text.LinkAnnotation.Url(GITHUB_URL,
                        androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(color = Color(0xFF007AFF))))) { append(more) }
                }, style = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 21.sp, color = GREY))
            }
            Divider()
            Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(start = 20.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(R.string.settings_module), Modifier.weight(1f), style = LABEL)
                BasicText(stringResource(if (active) R.string.settings_active else R.string.settings_module_missing),
                    style = LABEL.copy(color = if (active) Color(0xFF34C759) else GREY, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal))
            }
        }
        BasicText(stringResource(R.string.settings_module_footer), Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
        Spacer(Modifier.height(SECTION_GAP.dp))
        // Instructions (always visible)
        BasicText(stringResource(R.string.settings_module_install), Modifier.padding(start = 20.dp, bottom = 8.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = GREY))
        // Welcome has its own card colour → white here like the other groups
        io.github.janhurn9400.liquidy.ui.welcome.RootSteps(active = false, cardColor = Color.White, cardCorner = GROUP_CORNER)
        Spacer(Modifier.height(10.dp))
        Group {
            LinkRow(stringResource(R.string.welcome_root_download)) { view(io.github.janhurn9400.liquidy.ui.welcome.MODULE_URL) }
            val magisk = remember { context.packageManager.getLaunchIntentForPackage("com.topjohnwu.magisk") }
            if (magisk != null) {
                Divider()
                LinkRow(stringResource(R.string.welcome_root_open_magisk)) { open(context, magisk) }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

/**
 * Subpage "Report a Problem" (layout like the Animation Module): card with icon, title, explanation; below it "Report on
 * GitHub" (opens a new issue, template + diagnostics already in the text field) and "Copy Diagnostics", then the diagnostics
 * themselves to read — nothing is sent without the user.
 */
@Composable
private fun ReportPage(backLabel: String, onClose: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val noRipple = remember { MutableInteractionSource() }
    val report = remember { io.github.janhurn9400.liquidy.data.Diagnostics.report(context) }
    val intro = stringResource(R.string.settings_report_template)
    var copied by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(TOP_PAD.dp))
        Row(Modifier.clickable(noRipple, null, onClick = onBack).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(10.dp, 17.dp)) {
                val sw = 2.4.dp.toPx(); val c = Color(0xFF007AFF)
                drawLine(c, Offset(size.width * 0.9f, size.height * 0.05f), Offset(size.width * 0.1f, size.height * 0.5f), sw, StrokeCap.Round)
                drawLine(c, Offset(size.width * 0.1f, size.height * 0.5f), Offset(size.width * 0.9f, size.height * 0.95f), sw, StrokeCap.Round)
            }
            Spacer(Modifier.width(6.dp))
            BasicText(backLabel, style = LABEL.copy(color = Color(0xFF007AFF)))
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(GROUP_CORNER.dp)).background(Color.White).padding(20.dp)) {
            HeroTile(MODULE_HERO, Color(0xFFFF3B30), SettingsGlyphs.BugReport)
            Spacer(Modifier.height(14.dp))
            BasicText(stringResource(R.string.settings_report), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Color.Black))
            Spacer(Modifier.height(6.dp))
            BasicText(stringResource(R.string.settings_report_about), style = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 21.sp, color = GREY))
        }
        Spacer(Modifier.height(SECTION_GAP.dp))
        Group {
            LinkRow(stringResource(R.string.settings_report_github)) {
                open(context, android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(io.github.janhurn9400.liquidy.data.Diagnostics.issueUrl(context, intro))))
            }
            if (io.github.janhurn9400.liquidy.data.Diagnostics.emailEnabled) {
                Divider()
                LinkRow(stringResource(R.string.settings_report_email)) {
                    open(context, io.github.janhurn9400.liquidy.data.Diagnostics.emailIntent(context, intro))
                }
            }
            Divider()
            LinkRow(stringResource(R.string.settings_diagnostics_copy), if (copied) stringResource(R.string.settings_diagnostics_copied) else null) {
                io.github.janhurn9400.liquidy.data.Diagnostics.copy(context); copied = true
            }
        }
        BasicText(stringResource(R.string.settings_diagnostics_footer), Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
        Spacer(Modifier.height(SECTION_GAP.dp))
        // Screen recording for the report: consent (system dialog) → recording with a Stop notification → issue opens
        val bugRec = io.github.janhurn9400.liquidy.data.BugRecorder
        val capture = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
            if (r.resultCode == android.app.Activity.RESULT_OK && r.data != null) {
                bugRec.start(context, r.resultCode, r.data!!)
                onClose() // close the settings: the user shows the problem right away on the home screen
            }
        }
        val askCapture = {
            val mpm = context.getSystemService(android.media.projection.MediaProjectionManager::class.java)
            // whole screen, not "share one app": the bug can be anywhere (Android 14+ can preselect this)
            capture.launch(if (android.os.Build.VERSION.SDK_INT >= 34)
                mpm.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay())
            else mpm.createScreenCaptureIntent())
        }
        val notifications = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { askCapture() } // Stop lives in the notification
        Group {
            if (bugRec.recording) LinkRow(stringResource(R.string.settings_report_recording)) { }
            else LinkRow(stringResource(R.string.settings_report_record)) {
                if (context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                else askCapture()
            }
        }
        BasicText(stringResource(R.string.settings_report_record_footer), Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, color = GREY))
        Spacer(Modifier.height(SECTION_GAP.dp))
        BasicText(stringResource(R.string.settings_report_included), Modifier.padding(start = 20.dp, bottom = 8.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = GREY))
        BasicText(report, Modifier.fillMaxWidth().clip(RoundedCornerShape(GROUP_CORNER.dp)).background(Color.White).padding(16.dp),
            style = TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp, color = Color(0xFF3A3A3C)))
        Spacer(Modifier.height(40.dp))
    }
}

/** Large tile at the top of subpages (category style: gradient, continuous corners, white glyph). */
@Composable
private fun HeroTile(sizePt: Float, bg: Color, glyph: androidx.compose.ui.graphics.vector.ImageVector) {
    val shape = io.github.janhurn9400.liquidy.design.ContinuousRoundedShape((sizePt * TILE_CORNER).dp)
    Box(Modifier.size(sizePt.dp).clip(shape).background(androidx.compose.ui.graphics.Brush.verticalGradient(
        listOf(bg, Color(bg.red * TILE_SHADE, bg.green * TILE_SHADE, bg.blue * TILE_SHADE)))), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(glyph), null,
            Modifier.size((sizePt * TILE_GLYPH).dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White))
    }
}

/** Tile of the Animation Module (sparkle on indigo) in the style of the category tiles. */
@Composable
private fun ModuleTile(sizePt: Float) {
    val bg = Color(0xFF5856D6)
    val shape = io.github.janhurn9400.liquidy.design.ContinuousRoundedShape((sizePt * TILE_CORNER).dp)
    Box(Modifier.size(sizePt.dp).clip(shape).background(androidx.compose.ui.graphics.Brush.verticalGradient(
        listOf(bg, Color(bg.red * TILE_SHADE, bg.green * TILE_SHADE, bg.blue * TILE_SHADE)))), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(SettingsGlyphs.AutoAwesome), null,
            Modifier.size((sizePt * TILE_GLYPH).dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White))
    }
}

/** Glyph on the glass slider (iOS): two offset rounded shapes — left only outlined (clear), right filled (tinted). */
@Composable
private fun GlassStyleGlyph(filled: Boolean) = Canvas(Modifier.size(26.dp, 22.dp)) {
    val w = 18.dp.toPx(); val h = 13.dp.toPx(); val r = CornerRadius(4.dp.toPx()); val sw = 1.6.dp.toPx()
    val back = Offset(size.width - w, 0f); val front = Offset(0f, size.height - h)
    if (filled) {
        drawRoundRect(GREY.copy(alpha = 0.55f), back, Size(w, h), r)
        drawRoundRect(GREY, front, Size(w, h), r)
    } else {
        drawRoundRect(GREY, back, Size(w, h), r, style = Stroke(sw))
        drawRoundRect(Color.White, front, Size(w, h), r)
        drawRoundRect(GREY, front, Size(w, h), r, style = Stroke(sw))
    }
}

/** Permission: name + status, below it in grey what it's needed for. */
/** Like [PermissionRow], with a status text instead of allowed / not allowed. */
@Composable
private fun StatusTextRow(label: String, value: String, why: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = ROW_H.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(start = 20.dp, end = 18.dp, top = 11.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(label, style = LABEL)
            BasicText(why, Modifier.padding(top = 3.dp, end = 12.dp), style = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 17.sp, color = GREY))
        }
        BasicText(value, style = LABEL.copy(color = GREY)); Spacer(Modifier.width(8.dp))
        Chevron()
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, why: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = ROW_H.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(start = 20.dp, end = 18.dp, top = 11.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(label, style = LABEL)
            BasicText(why, Modifier.padding(top = 3.dp, end = 12.dp), style = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 17.sp, color = GREY))
        }
        BasicText(allowed(granted), style = LABEL.copy(color = GREY)); Spacer(Modifier.width(8.dp))
        Chevron()
    }
}

@Composable
private fun Chevron() = Canvas(Modifier.size(8.dp, 14.dp)) {
    val sw = 2.dp.toPx()
    drawLine(CHEVRON, Offset(0f, 0f), Offset(size.width, size.height / 2), sw, StrokeCap.Round)
    drawLine(CHEVRON, Offset(size.width, size.height / 2), Offset(0f, size.height), sw, StrokeCap.Round)
}

private fun isDefaultHome(c: android.content.Context): Boolean {
    val h = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
    return c.packageManager.resolveActivity(h, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == c.packageName
}

/** A settings page this Android doesn't have (or refuses to show) falls back to Liquidy's App info. */
private fun open(c: android.content.Context, i: android.content.Intent) {
    if (runCatching { c.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    if (i.action != android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS) openAppSettings(c)
}
private fun openInstallSources(c: android.content.Context) = open(c, android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
    android.net.Uri.fromParts("package", c.packageName, null)))
private fun openAppSettings(c: android.content.Context) = open(c, android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    android.net.Uri.fromParts("package", c.packageName, null)))

// Dimensions [MEASURED recording 09:39, 0.729 pt/px] or iOS default
private const val WIDE_MIN = 700f
private const val SIDEBAR_MAX = 320f
private const val SIDEBAR_SHARE = 0.34f
private const val DUO_RIGHT_ROOM = 85f        // content ends 85 pt before the right edge (866 of 951)
private const val DUO_COLUMN_FROM_RIGHT = 47f
private const val SLIDER_LABEL_W = 96f   // label column in the position slider rows
private const val APP_ROW_ICON = 30f     // app icon in the per-app list
private const val DUO_BUTTON_Y = 190f
internal const val TOP_PAD = 34f
private const val SHIZUKU_URL = "https://shizuku.rikka.app/download/"
// Font page home preview cut-out (fractions of the screen), zoomed in so the names are large: Duo unfolded the right
// page's first rows (cut off on the left) + the top of the dock column; phone the last rows + part of the dock
private const val HP_DUO_L = 0.55f
private const val HP_DUO_T = 0.04f
private const val HP_DUO_B = 0.58f
private const val HP_PHONE_L = 0.2f
private const val HP_PHONE_T = 0.62f
private const val HP_PHONE_B = 0.93f
private val FONT_MIME = arrayOf("font/ttf", "font/otf", "font/sfnt", "application/x-font-ttf", "application/x-font-otf",
    "application/vnd.ms-opentype", "application/font-sfnt", "application/octet-stream")
private const val SIDEBAR_TOP = 86f   // header card ≈ 100 pt [MEASURED]
private const val HERO_TOP = 46f
// Liquid Glass preview [MEASURED] user screenshot 10-14 (920 px = 402 pt): card ≈ 370 × 370 pt, corners ≈ 26 pt, image ≈ 55 %,
// button/search field 46 pt tall, bottom edge ≈ 44 pt above the card edge
private const val PREVIEW_MAX_W = 420f
private const val PREVIEW_CORNER = 26f
private const val PREVIEW_PAD = 14f
private const val PREVIEW_IMAGE_H = 170f
private const val PREVIEW_CONTROL_H = 40f
private const val PREVIEW_CONTROLS_BOTTOM = 14f
private const val PREVIEW_GLASS_WHITE = 0.1f
internal const val ROW_H = 52f
private const val ICON = 29f
private const val TILE_CORNER = 0.225f // corners of the category tile relative to the edge (iOS settings)
private const val TILE_GLYPH = 0.62f   // glyph relative to the tile
private const val TILE_SHADE = 0.94f   // tile ≈ 6 % darker at the bottom [MEASURED] iOS 27 settings
private const val TILE_RIM = 0.22f     // light rim at the top (bottom 60 %) [MEASURED qualitatively]
private const val TILE_RIM_W = 0.6f    // dp width of the light rim
private const val GEAR_SIZE = 0.72f    // gear/Appearance relative to the tile [MEASURED]
private const val GEAR_TEETH = 26
private const val MODULE_HERO = 60f    // pt icon at the top of the module page (iOS submenu header)
private const val GITHUB_URL = "https://github.com/janhurn9400/liquidy"
private const val ADAPTIVE_SCALE = 1.5f // adaptive icon: 108 dp layer, 72 of it visible
private const val GROUP_CORNER = 24f
private const val SECTION_GAP = 26f
private val SIDEBAR_BG = Color.White
private val DETAIL_BG = Color(0xFFF2F2F7)
private val SELECTED = Color(0xFFE5E5EA)
internal val GREY = Color(0xFF8E8E93)
internal val SEPARATOR = Color(0xFFD1D1D6)
private val CHEVRON = Color(0xFFC4C4C7)
private const val PREVIEW_ICON = 54f
/** T-ICON-R / icon size (16.33 / 60). */
private const val ICON_CORNER_SHARE = 16.33f / 60f
internal val LABEL get() = TextStyle(fontFamily = Inter, fontSize = 17.sp, color = Color.Black)

