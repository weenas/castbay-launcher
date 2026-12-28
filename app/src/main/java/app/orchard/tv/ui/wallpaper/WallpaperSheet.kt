package app.orchard.tv.ui.wallpaper

import android.os.Build
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.orchard.tv.Licenses
import app.orchard.tv.BuildConfig
import app.orchard.tv.WallpaperFocus
import app.orchard.tv.R
import app.orchard.tv.appleremote.AppleRemoteCard
import app.orchard.tv.appleremote.AppleRemoteEdge
import app.orchard.tv.system.HomeStatus
import app.orchard.tv.telemetry.Telemetry
import app.orchard.tv.update.Updates
import app.orchard.tv.guard.HomeGuardService
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.Restricted
import app.orchard.tv.settings.RestrictedKind
import app.orchard.tv.settings.UiSounds
import app.orchard.tv.system.Sounds
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.dismissOnTap
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.components.smoothBackground
import app.orchard.tv.ui.components.smoothBorder
import app.orchard.tv.ui.components.smoothCut
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.wallpaper.PhoneServer
import app.orchard.tv.wallpaper.ScreensaverMode
import app.orchard.tv.system.SystemScreensaver
import app.orchard.tv.wallpaper.Wallpaper
import app.orchard.tv.wallpaper.WallpaperKind
import app.orchard.tv.wallpaper.Wallpapers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Size

/**
 * Personalization settings are split into sections in a fixed sidebar. The phone QR code is shown
 * only in its own section, keeping the other settings pages focused on their controls.
 */
@Composable
fun WallpaperSheet(
    visible: Boolean,
    focusTarget: WallpaperFocus = WallpaperFocus.Default,
    onDismiss: () -> Unit,
    hiddenCount: Int,
    onHiddenApps: () -> Unit,
    onHomeLock: (on: Boolean) -> Unit,
    onStartScreensaver: () -> Unit,
    onPin: (on: Boolean) -> Unit,
    /** Kids and Elders mode's setup (behind the PIN). */
    onKids: () -> Unit,
    /** Whether Aerial is the home screen or guarded, for the About group. */
    homeStatus: HomeStatus,
    /** Control Center's update page, for a new version. */
    onUpdate: () -> Unit,
    /** The sheet is all the way in (true) or not: Home need not draw under it then ([SheetCovers]). */
    onSettled: (Boolean) -> Unit = {},
    /** Draw the closed sheet once, nearly clear, so that its first opening is not its first draw (HomeScreen). */
    warm: Boolean = false,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val hiddenAppsFocus = remember { FocusRequester() }
    var phoneUrl by remember { mutableStateOf<String?>(null) }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }
    // Legal documents replace the settings pane and return focus to the button that opened them.
    var legalPage by remember { mutableStateOf<LegalPage?>(null) }
    var restoreLegalFocus by remember { mutableStateOf<LegalPage?>(null) }
    val agreementFocus = remember { FocusRequester() }
    val privacyFocus = remember { FocusRequester() }
    var selectedSection by remember { mutableStateOf(SettingsSection.Wallpaper) }
    var sidebarHasFocus by remember { mutableStateOf(false) }
    var initialSidebarFocusPending by remember { mutableStateOf(true) }
    val sectionFocusers = remember { SettingsSection.entries.associateWith { FocusRequester() } }
    val sectionFirstFocusers = remember { SettingsSection.entries.associateWith { FocusRequester() } }
    val sectionLastFocusers = remember { SettingsSection.entries.associateWith { FocusRequester() } }
    val aboutFirstFocusable = resolveAboutFirstFocusable(
        selfUpdaterEnabled = BuildConfig.SELF_UPDATER_ENABLED,
        telemetryEnabled = true,
    )
    val sidebarFirstFocusers = aboutSidebarFirstFocusers(sectionFirstFocusers, aboutFirstFocusable, agreementFocus)
    val licensesFocus = sectionLastFocusers.getValue(SettingsSection.About)
    var pendingSectionEdge by remember { mutableStateOf<SectionEdge?>(null) }
    var boundaryKeyInFlight by remember { mutableStateOf<Key?>(null) }
    val wallpaperOptionsFocus = remember { FocusRequester() }
    val wallpaperRowsState = rememberLazyListState()
    var wallpaperColumnCount by remember { mutableStateOf(0) }
    val handleSectionBoundaryKey: (androidx.compose.ui.input.key.KeyEvent, Set<SectionEdge>) -> Boolean = { event, focusedEdges ->
        val key = event.key
        if (key != Key.DirectionUp && key != Key.DirectionDown) {
            false
        } else if (event.type == KeyEventType.KeyUp && boundaryKeyInFlight == key) {
            boundaryKeyInFlight = null
            true
        } else if (boundaryKeyInFlight == key || pendingSectionEdge != null) {
            true
        } else if (event.type != KeyEventType.KeyDown) {
            false
        } else {
            val sections = SettingsSection.entries
            val index = sections.indexOf(selectedSection)
            val destination = when {
                key == Key.DirectionUp && SectionEdge.First in focusedEdges -> sections.getOrNull(index - 1)
                key == Key.DirectionDown && SectionEdge.Last in focusedEdges -> sections.getOrNull(index + 1)
                else -> null
            }
            val atBoundary = (key == Key.DirectionUp && SectionEdge.First in focusedEdges) ||
                (key == Key.DirectionDown && SectionEdge.Last in focusedEdges)
            if (destination != null || atBoundary) {
                boundaryKeyInFlight = key
                if (destination != null) {
                    pendingSectionEdge = if (key == Key.DirectionUp) SectionEdge.Last else SectionEdge.First
                    // Move focus into the destination section before its current controls are
                    // removed. Otherwise Compose falls back to the first sidebar item (Wallpaper).
                    runCatching { sectionFocusers.getValue(destination).requestFocus() }
                    selectedSection = destination
                }
                true
            } else false
        }
    }

    BackHandler(enabled = visible) {
        if (legalPage != null) {
            restoreLegalFocus = legalPage
            legalPage = null
        } else if (sidebarHasFocus) {
            onDismiss()
        } else {
            val moved = runCatching { sectionFocusers.getValue(selectedSection).requestFocus() }.getOrDefault(false)
            if (!moved && !runCatching { focusManager.moveFocus(FocusDirection.Left) }.getOrDefault(false)) {
                onDismiss()
            }
        }
    }
    // Restore focus to the legal button that opened the full-screen document.
    LaunchedEffect(legalPage) {
        val destination = restoreLegalFocus ?: return@LaunchedEffect
        if (legalPage != null) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        val requester = when (destination) {
            LegalPage.Agreement -> agreementFocus
            LegalPage.Privacy -> privacyFocus
            LegalPage.Licenses -> licensesFocus
        }
        val moved = runCatching { requester.requestFocus() }.getOrDefault(false)
        if (!moved) {
            runCatching { sectionFocusers.getValue(SettingsSection.About).requestFocus() }
            withFrameNanos { }
            runCatching { requester.requestFocus() }
        }
        restoreLegalFocus = null
    }

    // The phone page listens all along (PhoneServer.listen); the address is read again each time,
    // as the TV's may have changed.
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        val url = withContext(Dispatchers.IO) { PhoneServer.start(context) }
        phoneUrl = url
        qr = url?.let { withContext(Dispatchers.Default) { PhoneServer.qr(it).asImageBitmap() } }
    }

    val shown = remember { MutableTransitionState(false) }
    shown.targetState = visible
    val settled = shown.isIdle && shown.currentState
    LaunchedEffect(settled) { onSettled(settled) }

    LaunchedEffect(visible) {
        if (!visible) {
            initialSidebarFocusPending = true
            sidebarHasFocus = false
        }
    }
    // Focus the selected sidebar section only after the sheet has entered. This keeps the
    // settings controls from stealing initial focus before the two-level Back path is ready.
    LaunchedEffect(visible, focusTarget, settled, legalPage, restoreLegalFocus) {
        if (!visible || !settled || legalPage != null || restoreLegalFocus != null) return@LaunchedEffect
        withFrameNanos { }
        if (focusTarget == WallpaperFocus.HiddenApps) {
            runCatching { hiddenAppsFocus.requestFocus() }
        } else if (initialSidebarFocusPending) {
            if (runCatching { sectionFocusers.getValue(selectedSection).requestFocus() }.getOrDefault(false)) {
                sidebarHasFocus = true
                initialSidebarFocusPending = false
            }
        }
    }
    LaunchedEffect(selectedSection, pendingSectionEdge, settled, legalPage) {
        val edge = pendingSectionEdge ?: return@LaunchedEffect
        if (!visible || !settled || legalPage != null) return@LaunchedEffect
        // The destination section is composed after selectedSection changes. Give lazy children
        // (notably the wallpaper row and phone card) time to attach their focus targets.
        repeat(2) { withFrameNanos { } }
        // Wallpaper choices are lazy. When entering the Wallpaper section from below, its
        // bottom-row target may not be composed until the row is scrolled to the end. Scroll
        // first so sectionLastFocusers can focus the actual second-row card instead of falling
        // back to the first visible card.
        if (selectedSection == SettingsSection.Wallpaper && edge == SectionEdge.Last && wallpaperColumnCount > 0) {
            wallpaperRowsState.animateScrollToItem(wallpaperColumnCount - 1)
            withFrameNanos { }
        }
        val requester = if (edge == SectionEdge.First) sectionFirstFocusers else sectionLastFocusers
        val target = requester.getValue(selectedSection)
        var moved = runCatching { target.requestFocus() }.getOrDefault(false)
        if (!moved) {
            // Lazy children may not be attached yet. Focus the section in the sidebar, then
            // follow its explicit RIGHT route into the newly composed section controls.
            moved = runCatching { sectionFocusers.getValue(selectedSection).requestFocus() }.getOrDefault(false)
            if (moved) {
                withFrameNanos { }
                moved = runCatching { focusManager.moveFocus(FocusDirection.Right) }.getOrDefault(false)
            }
        }
        pendingSectionEdge = null
    }

    AnimatedVisibility(visible = visible, enter = fadeIn(tween(220, easing = Motion.EaseOut)), exit = fadeOut(tween(180, easing = Motion.EaseOut)), modifier = Modifier.fillMaxSize()) {
        // A tap above the sheet closes it, back to Control Center as Back does. Once the sheet is
        // in, the dimming stops where it starts: the sheet is opaque.
        Box(
            Modifier.fillMaxSize().dismissOnTap(onDismiss).drawBehind {
                val h = if (settled) size.height - SheetCovers.toPx() else size.height
                drawRect(Color.Black.copy(alpha = 0.25f), size = Size(size.width, h))
            },
        )
    }

    // The sheet as it opens, or drawn once nearly clear for the warm-up.
    val sheet: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .height(SheetHeight)
                .onPreviewKeyEvent { event ->
                    val key = event.key
                    if ((key == Key.DirectionUp || key == Key.DirectionDown) && event.type == KeyEventType.KeyUp && boundaryKeyInFlight == key) {
                        boundaryKeyInFlight = null
                        true
                    } else boundaryKeyInFlight == key || pendingSectionEdge != null
                }
                .consumeTaps()
                // Glass made from the wallpaper itself, opaque: Home is not blurred behind
                // this sheet, so the wallpaper above it stays sharp while you choose, and the
                // app grid must not show through.
                .liquidGlass(SheetCorner, bottomCorners = false)
                .padding(start = 40.dp, end = 32.dp, top = 24.dp),
        ) {
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            LaunchedEffect(selectedSection) { scroll.scrollTo(0) }
            if (legalPage != null) {
                when (legalPage) {
                    LegalPage.Licenses -> LicensesContent(Modifier.weight(1f).fillMaxHeight(), onBack = { restoreLegalFocus = legalPage; legalPage = null })
                    LegalPage.Agreement, LegalPage.Privacy -> LegalDocumentContent(
                        Modifier.weight(1f).fillMaxHeight(),
                        document = remember(legalPage, context) { LegalDocuments.load(context, legalPage!!) },
                        onBack = { restoreLegalFocus = legalPage; legalPage = null },
                    )
                    else -> Unit
                }
            } else {
                SettingsSidebar(
                    selected = selectedSection,
                    focusers = sectionFocusers,
                    firstFocusers = sidebarFirstFocusers,
                    onFocusChanged = { sidebarHasFocus = it },
                    onSelect = {
                        if (selectedSection != it) {
                            selectedSection = it
                        }
                    },
                    modifier = Modifier.width(168.dp).fillMaxHeight().focusGroup(),
                )
                Spacer(Modifier.width(24.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onFocusChanged { if (it.hasFocus) sidebarHasFocus = false }
                        .verticalScroll(scroll)
                        .latestBringIntoView(scroll)
                        // Keep vertical focus search inside the settings pane before considering
                        // the visually adjacent sidebar. Horizontal transitions remain explicit
                        // through each row's leftTarget and the sidebar's right route.
                        .focusGroup(),
                ) {
                    val sectionFocus = sectionFocusers.getValue(selectedSection)
                    val firstFocus = sectionFirstFocusers.getValue(selectedSection)
                    val lastFocus = sectionLastFocusers.getValue(selectedSection)
                    val markBoundary: (Set<SectionEdge>) -> Unit = { }
                    SectionTitle(selectedSection.title)
                    when (selectedSection) {
                        SettingsSection.Wallpaper -> {
                            val hasWallpaperOptions = Wallpapers.isVideo() || Wallpapers.selectedId == Wallpapers.ROTATE_PHOTOS
                            WallpaperRows(
                                leftTarget = sectionFocus,
                                downTarget = wallpaperOptionsFocus.takeIf { hasWallpaperOptions },
                                listState = wallpaperRowsState,
                                onColumnCount = { wallpaperColumnCount = it },
                                firstFocusRequester = firstFocus,
                                lastFocusRequester = lastFocus.takeIf { !hasWallpaperOptions },
                                onBoundaryFocus = markBoundary,
                                onBoundaryKey = handleSectionBoundaryKey,
                            )
                            if (Wallpapers.isVideo()) Group(leftTarget = sectionFocus) { note ->
                                Choices(
                                    R.string.st_play, stringResource(R.string.st_play_hint), note,
                                    listOf(false to R.string.st_play_still, true to R.string.st_play_always),
                                    AerialSettings.wallpaperAlwaysMoves, AerialSettings::chooseWallpaperAlwaysMoves, first = true,
                                    leftTarget = sectionFocus, firstFocusRequester = wallpaperOptionsFocus,
                                    lastFocusRequester = lastFocus, sectionLast = true, onBoundaryFocus = markBoundary,
                                    onBoundaryKey = handleSectionBoundaryKey,
                                )
                            }
                            if (Wallpapers.selectedId == Wallpapers.ROTATE_PHOTOS) Group(leftTarget = sectionFocus) { note ->
                                Choices(
                                    R.string.st_photo_every, stringResource(R.string.st_photo_every_hint), note,
                                    AerialSettings.PHOTO_MINUTES.map { m ->
                                        m to when {
                                            m >= AerialSettings.DAY_MINUTES -> stringResource(R.string.st_photo_every_day)
                                            m >= 60 -> stringResource(R.string.kids_h, m / 60)
                                            else -> stringResource(R.string.kids_m, m)
                                        }
                                    },
                                    AerialSettings.photoMinutes, { AerialSettings.choosePhotoMinutes(it); Wallpapers.rotateIfDue() }, first = true,
                                    leftTarget = sectionFocus, firstFocusRequester = wallpaperOptionsFocus,
                                    lastFocusRequester = lastFocus, sectionLast = true, onBoundaryFocus = markBoundary,
                                    onBoundaryKey = handleSectionBoundaryKey,
                                )
                            }
                            SectionFootnote(R.string.wp_upload_note)
                        }
                        SettingsSection.Home -> Group(leftTarget = sectionFocus) { note ->
                            Choices(
                                R.string.st_layout, stringResource(R.string.st_home_layout_hint), note,
                                listOf(true to R.string.st_home_one_row, false to R.string.st_home_standard),
                                AerialSettings.oneRowHome, AerialSettings::chooseOneRowHome, first = true, leftTarget = sectionFocus,
                                firstFocusRequester = firstFocus, sectionFirst = true, onBoundaryFocus = markBoundary,
                                onBoundaryKey = handleSectionBoundaryKey,
                            )
                            Choices(
                                R.string.st_columns, stringResource(R.string.st_columns_hint), note,
                                AerialSettings.HOME_COLUMNS.map { it to it.toString() },
                                AerialSettings.homeColumns, AerialSettings::chooseHomeColumns, leftTarget = sectionFocus,
                            )
                            Choices(
                                R.string.st_names, stringResource(R.string.st_names_hint), note,
                                listOf(false to R.string.st_names_focused, true to R.string.st_names_all),
                                AerialSettings.showAllNames, AerialSettings::chooseShowAllNames, leftTarget = sectionFocus,
                            )
                            SettingRow(R.string.st_hidden_apps, stringResource(R.string.st_hidden_apps_hint), note) {
                                ActionChip(
                                    if (hiddenCount == 0) stringResource(R.string.st_hidden_none) else stringResource(R.string.st_hidden_count, hiddenCount),
                                    Glyph.ChevronRight, onHiddenApps, focusRequester = hiddenAppsFocus, leftTarget = sectionFocus,
                                )
                            }
                            Choices(
                                R.string.st_home_lock, stringResource(R.string.st_home_lock_hint), note,
                                listOf(false to R.string.st_off, true to R.string.st_on),
                                AerialSettings.homeLocked, onHomeLock, leftTarget = sectionFocus,
                            )
                            Choices(
                                R.string.st_sounds,
                                stringResource(if (AerialSettings.uiSounds == UiSounds.Tv) R.string.st_sounds_tv_hint else R.string.st_sounds_hint),
                                note,
                                listOf(UiSounds.Tv to R.string.st_sounds_tv, UiSounds.Aerial to R.string.st_sounds_aerial, UiSounds.Off to R.string.st_off),
                                AerialSettings.uiSounds, { AerialSettings.chooseUiSounds(it); Sounds.prepare() }, leftTarget = sectionFocus,
                                lastFocusRequester = lastFocus, sectionLast = true, onBoundaryFocus = markBoundary,
                                onBoundaryKey = handleSectionBoundaryKey,
                            )
                        }
                        SettingsSection.Screensaver -> Group(leftTarget = sectionFocus) { note ->
                            SettingRow(
                                R.string.ss_kind,
                                when {
                                    Wallpapers.screensaver == ScreensaverMode.Videos -> stringResource(R.string.ss_videos_hint)
                                    Wallpapers.screensaver == ScreensaverMode.System -> stringResource(R.string.ss_system_hint)
                                    Wallpapers.screensaver == ScreensaverMode.Sleep -> stringResource(R.string.ss_sleep_hint)
                                    Wallpapers.screensaverFollows -> stringResource(R.string.ss_follow_hint)
                                    AerialSettings.backStartsScreensaver -> stringResource(R.string.ss_back_hint)
                                    else -> null
                                },
                                note, first = true,
                            ) { ScreensaverChoice(onStartScreensaver, sectionFocus, firstFocus, lastFocus, markBoundary, handleSectionBoundaryKey) }
                            // The clock screensaver is its clock, and the others show none.
                            if (Wallpapers.screensaver == ScreensaverMode.Photos) Choices(
                                R.string.ss_show_time, stringResource(R.string.ss_show_time_hint), note,
                                listOf(true to R.string.st_on, false to R.string.st_off),
                                AerialSettings.screensaverClock, AerialSettings::chooseScreensaverClock, leftTarget = sectionFocus,
                            )
                            if (Wallpapers.screensaver == ScreensaverMode.Photos) Choices(
                                R.string.ss_show_caption, stringResource(R.string.ss_show_caption_hint), note,
                                listOf(true to R.string.st_on, false to R.string.st_off),
                                AerialSettings.screensaverCaption, AerialSettings::chooseScreensaverCaption, leftTarget = sectionFocus,
                            )
                            // The firmware's screensaver starts on the firmware's timer: Aerial's delay
                            // did nothing there, and Xiaomi's 1 minute came before the 5 chosen (issue #675).
                            if (Wallpapers.screensaver == ScreensaverMode.System) SettingRow(R.string.ss_delay, null, note) {
                                val delay = remember { SystemScreensaver.firmwareDelayMs(context) }
                                BasicText(
                                    when {
                                        delay == null -> stringResource(R.string.ss_delay_system)
                                        delay == 0L -> stringResource(R.string.ss_delay_system_off)
                                        else -> stringResource(R.string.ss_delay_system_minutes, ((delay + 30_000) / 60_000).coerceAtLeast(1).toInt())
                                    },
                                    style = Type.Body.copy(color = Palette.SecondaryLabel),
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            } else Choices(
                                R.string.ss_delay, null, note,
                                AerialSettings.screensaverChoices.map {
                                    it to if (it == AerialSettings.NEVER) stringResource(R.string.ss_never) else stringResource(R.string.ss_minutes, it)
                                },
                                AerialSettings.screensaverMinutes, AerialSettings::chooseScreensaverMinutes, leftTarget = sectionFocus,
                            )
                            Choices(
                                R.string.ss_back, stringResource(R.string.ss_back_choice_hint), note,
                                listOf(true to R.string.ss_back_on, false to R.string.ss_back_off),
                                AerialSettings.backStartsScreensaver, AerialSettings::chooseBackStartsScreensaver, leftTarget = sectionFocus,
                                lastFocusRequester = lastFocus, sectionLast = true, onBoundaryFocus = markBoundary,
                                onBoundaryKey = handleSectionBoundaryKey,
                            )
                            SectionFootnote(R.string.ss_upload_note)
                        }
                        SettingsSection.Parental -> Group(stringResource(R.string.st_pin_hint), leftTarget = sectionFocus) { note ->
                            SettingRow(R.string.st_pin, null, note, first = true) { PinChoice(onPin, sectionFocus, firstFocus, markBoundary, handleSectionBoundaryKey) }
                            SettingRow(R.string.st_kids, stringResource(R.string.st_kids_hint), note) {
                                ActionChip(
                                    when {
                                        !Restricted.enabled -> stringResource(R.string.st_off)
                                        Restricted.kind == RestrictedKind.Kids -> stringResource(R.string.kids_kind_kids)
                                        else -> stringResource(R.string.kids_kind_elders)
                                    },
                                    Glyph.ChevronRight, onKids, leftTarget = sectionFocus,
                                    focusRequester = lastFocus,
                                    blockDown = true,
                                    onFocused = { markBoundary(setOf(SectionEdge.Last)) },
                                    onBoundaryKey = { event -> handleSectionBoundaryKey(event, setOf(SectionEdge.Last)) },
                                )
                            }
                        }
                        SettingsSection.Phone -> Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            AppleRemoteCard(
                                leftTarget = sectionFocus,
                                firstFocusRequester = firstFocus,
                                lastFocusRequester = lastFocus,
                                onBoundaryFocus = { edges -> markBoundary(edges.map { if (it == AppleRemoteEdge.First) SectionEdge.First else SectionEdge.Last }.toSet()) },
                                onBoundaryKey = { event, edges ->
                                    handleSectionBoundaryKey(event, edges.map { if (it == AppleRemoteEdge.First) SectionEdge.First else SectionEdge.Last }.toSet())
                                },
                                modifier = Modifier.weight(1f),
                            )
                            PhoneCard(phoneUrl, qr, modifier = Modifier.weight(1f))
                        }
                        SettingsSection.About -> Group(leftTarget = sectionFocus, showNote = false) { note ->
                            val latest = Updates.available
                            if (BuildConfig.SELF_UPDATER_ENABLED) SettingRow(
                                R.string.cc_about_update, null, note, first = true,
                                labelText = stringResource(R.string.cc_about_version, Updates.current),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    latest?.let { BasicText(it, style = Type.Caption.copy(color = Palette.Label), maxLines = 1) }
                                    ActionChip(
                                        if (latest != null) stringResource(R.string.cc_update_now) else stringResource(R.string.cc_check_updates),
                                        Glyph.ChevronRight,
                                        onClick = { if (latest != null) onUpdate() else Updates.checkIfStale(force = true) }, leftTarget = sectionFocus,
                                        focusRequester = firstFocus,
                                        blockUp = true,
                                        onFocused = { markBoundary(setOf(SectionEdge.First)) },
                                        onBoundaryKey = { event -> handleSectionBoundaryKey(event, setOf(SectionEdge.First)) },
                                    )
                                }
                            } else SettingRow(
                                R.string.cc_about_update, null, note, first = true,
                                labelText = stringResource(R.string.cc_about_version, Updates.current),
                            ) { }
                            val telemetryContext = LocalContext.current.applicationContext
                            val collectionEnabled = remember { mutableStateOf(Telemetry.isEnabled(telemetryContext)) }
                            Choices(
                                label = R.string.privacy_setting_title,
                                hint = stringResource(R.string.privacy_setting_summary),
                                note = note,
                                options = listOf(true to R.string.privacy_setting_on, false to R.string.privacy_setting_off),
                                current = collectionEnabled.value,
                                leftTarget = sectionFocus,
                                firstFocusRequester = firstFocus.takeIf { aboutFirstFocusable == AboutFirstFocusable.Telemetry },
                                sectionFirst = aboutFirstFocusable == AboutFirstFocusable.Telemetry,
                                onBoundaryFocus = markBoundary,
                                onBoundaryKey = { event, edges -> handleSectionBoundaryKey(event, edges) },
                                choose = { enabled ->
                                    if (enabled != collectionEnabled.value) {
                                        collectionEnabled.value = enabled
                                        Telemetry.setEnabled(telemetryContext, enabled)
                                        if (enabled) scope.launch(Dispatchers.IO) {
                                            Telemetry.reportAfterConsent(telemetryContext)
                                            Telemetry.uploadPendingCrash(telemetryContext)
                                        }
                                    }
                                },
                            )
                            var confirmUpload by remember { mutableStateOf(false) }
                            var uploading by remember { mutableStateOf(false) }
                            var uploadedId by remember { mutableStateOf<String?>(null) }
                            var uploadFailed by remember { mutableStateOf(false) }
                            val uploadContext = LocalContext.current.applicationContext
                            val uploadHint = when {
                                uploadedId != null -> stringResource(R.string.log_upload_success, uploadedId!!)
                                uploadFailed -> stringResource(R.string.log_upload_failed)
                                confirmUpload -> stringResource(R.string.log_upload_consent)
                                else -> null
                            }
                            SettingRow(R.string.log_upload_title, null, note) {
                                ActionChip(
                                    stringResource(if (uploading) R.string.log_upload_busy else if (confirmUpload) R.string.log_upload_confirm else R.string.log_upload_title),
                                    Glyph.ChevronRight,
                                    onClick = {
                                        if (!uploading) {
                                            if (!confirmUpload) confirmUpload = true
                                            else {
                                                uploading = true
                                                uploadFailed = false
                                                uploadedId = null
                                                scope.launch {
                                                    runCatching { app.orchard.tv.system.LogUpload.send(uploadContext) }
                                                        .onSuccess { uploadedId = it }
                                                        .onFailure {
                                                            android.util.Log.w("TVLogUpload", "Diagnostic upload failed", it)
                                                            uploadFailed = true
                                                        }
                                                    uploading = false
                                                    confirmUpload = false
                                                }
                                            }
                                        }
                                    }, leftTarget = sectionFocus,
                                )
                            }
                            uploadHint?.let {
                                BasicText(
                                    it,
                                    style = Type.Caption.copy(color = Palette.SecondaryLabel),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                                )
                            }
                            val (dot, label) = when (homeStatus) {
                                HomeStatus.Default -> Palette.Green to R.string.cc_home_default
                                HomeStatus.Guarded -> Palette.Green to R.string.cc_home_guarded
                                HomeStatus.NotDefault -> Palette.Orange to R.string.cc_home_not_default
                            }
                            Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(1.dp).background(Palette.Hairline))
                            Row(Modifier.fillMaxWidth().height(58.dp).padding(start = 18.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                                BasicText(stringResource(label), style = Type.Body, modifier = Modifier.weight(1f), maxLines = 1)
                                Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                            }
                            Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(1.dp).background(Palette.Hairline))
                            Box(Modifier.onFocusChanged { if (it.hasFocus) scope.launch { scroll.animateScrollTo(scroll.maxValue) } }) {
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Chip(
                                        stringResource(R.string.privacy_user_agreement), on = false,
                                        rowStart = true, leftTarget = sectionFocus, focusRequester = agreementFocus,
                                        blockUp = aboutFirstFocusable == AboutFirstFocusable.UserAgreement,
                                        onFocused = { if (aboutFirstFocusable == AboutFirstFocusable.UserAgreement) markBoundary(setOf(SectionEdge.First)) },
                                        onBoundaryKey = { event -> handleSectionBoundaryKey(event, setOf(SectionEdge.First)) },
                                        onClick = { legalPage = LegalPage.Agreement },
                                    )
                                    Chip(
                                        stringResource(R.string.privacy_policy), on = false,
                                        focusRequester = privacyFocus,
                                        onClick = { legalPage = LegalPage.Privacy },
                                    )
                                    Chip(
                                        stringResource(R.string.cc_licenses), on = false,
                                        rowEnd = true, focusRequester = licensesFocus, blockDown = true,
                                        onFocused = { markBoundary(setOf(SectionEdge.Last)) },
                                        onBoundaryKey = { event -> handleSectionBoundaryKey(event, setOf(SectionEdge.Last)) },
                                        onClick = { legalPage = LegalPage.Licenses },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        // The first opening composed the sheet and gave the GPU its pictures, glyphs and shaders
        // for the first time: frames of 250 and 316 ms, 1.16 s for the slide-in, against about
        // 140 ms at worst on later openings (Xiaomi MiTV-MFTR0). Drawn once at 1% while Home is
        // idle, without focus (HomeScreen, as Control Center), the first opening is like the next.
        if (warm && !visible) Box(Modifier.graphicsLayer { alpha = 0.01f }) { sheet() }
        AnimatedVisibility(
            visibleState = shown,
            enter = fadeIn(tween(200, easing = Motion.EaseOut)) + slideInVertically(tween(380, easing = Motion.Drawer)) { it / 3 },
            exit = fadeOut(tween(160, easing = Motion.EaseOut)) + slideOutVertically(tween(200, easing = Motion.EaseOut)) { it / 4 },
        ) {
            sheet()
        }
    }
}

/**
 * The open source licenses 映湾桌面 is built on, shown in place of the settings when opened
 * from About. MIT (Aerial), Apache 2.0, BSD and OFL all require their texts to travel with the
 * software, so every text is shown in full (Licenses.kt). D-pad Up/Down scrolls a few lines
 * at a time, and a bar on the right shows how much more there is.
 */
@Composable
private fun LicensesContent(modifier: Modifier, onBack: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }
    val step = with(LocalDensity.current) { 64.dp.toPx() }
    val scrollable = scroll.maxValue > 0
    val glow by animateFloatAsState(if (focused) 1f else 0f, tween(140, easing = Motion.EaseOut), label = "licenses-focus")
    Column(modifier) {
        Pressable(onClick = onBack, focusRequester = first, focusedScale = 1.06f) { state ->
            Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlyphIcon(Glyph.ChevronLeft, if (state.focused) Palette.OnFocus else Palette.Label, 18.dp)
                BasicText(stringResource(R.string.cc_licenses), style = Type.Body.copy(color = if (state.focused) Palette.OnFocus else Palette.Label))
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = glow }.smoothBackground(Palette.Fill, 12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .onFocusChanged { focused = it.isFocused }
                    .onKeyEvent { e ->
                        val down = when (e.nativeKeyEvent.keyCode) {
                            NativeKeyEvent.KEYCODE_DPAD_DOWN -> true
                            NativeKeyEvent.KEYCODE_DPAD_UP -> false
                            else -> return@onKeyEvent false
                        }
                        if (if (down) scroll.value >= scroll.maxValue else scroll.value <= 0) return@onKeyEvent false
                        if (e.type == KeyEventType.KeyDown) {
                            Sounds.step()
                            scope.launch { scroll.animateScrollBy(if (down) step else -step, spring(dampingRatio = 1f, stiffness = 500f)) }
                        }
                        true
                    }
                    .focusProperties { canFocus = scrollable }
                    .focusable()
                    .drawWithContent {
                        drawContent()
                        if (scroll.maxValue <= 0) return@drawWithContent
                        // The scroll bar, inside the right padding.
                        val track = size.height - 16.dp.toPx()
                        val thumb = (track * size.height / (size.height + scroll.maxValue)).coerceAtLeast(12.dp.toPx())
                        val top = 8.dp.toPx() + (track - thumb) * scroll.value / scroll.maxValue
                        drawRoundRect(
                            if (focused) Palette.SecondaryLabel else Palette.TertiaryLabel,
                            topLeft = Offset(size.width - 6.dp.toPx(), top),
                            size = Size(2.5.dp.toPx(), thumb),
                            cornerRadius = CornerRadius(1.25.dp.toPx()),
                        )
                    }
                    .verticalScroll(scroll)
                    .padding(start = 14.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Licenses.entries.forEach { entry ->
                    Spacer(Modifier.height(16.dp))
                    BasicText(entry.name, style = Type.Callout.copy(color = Palette.Label))
                    BasicText("${entry.copyright} · ${entry.license}", style = Type.Caption)
                    Spacer(Modifier.height(6.dp))
                    BasicText(entry.text, style = Type.Caption)
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** A bilingual legal document bundled with the app and rendered as selectable TV text. */
@Composable
private fun LegalDocumentContent(modifier: Modifier, document: LegalDocument, onBack: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    val scroll = remember(document.title) { androidx.compose.foundation.ScrollState(0) }
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }
    val step = with(LocalDensity.current) { 64.dp.toPx() }
    val scrollable = scroll.maxValue > 0
    val glow by animateFloatAsState(if (focused) 1f else 0f, tween(140, easing = Motion.EaseOut), label = "legal-focus")
    Column(modifier) {
        Pressable(onClick = onBack, focusRequester = first, focusedScale = 1.06f) { state ->
            Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlyphIcon(Glyph.ChevronLeft, if (state.focused) Palette.OnFocus else Palette.Label, 18.dp)
                BasicText(document.title, style = Type.Body.copy(color = if (state.focused) Palette.OnFocus else Palette.Label))
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = glow }.smoothBackground(Palette.Fill, 12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .onFocusChanged { focused = it.isFocused }
                    .onKeyEvent { event ->
                        val down = when (event.nativeKeyEvent.keyCode) {
                            NativeKeyEvent.KEYCODE_DPAD_DOWN -> true
                            NativeKeyEvent.KEYCODE_DPAD_UP -> false
                            else -> return@onKeyEvent false
                        }
                        if (if (down) scroll.value >= scroll.maxValue else scroll.value <= 0) return@onKeyEvent false
                        if (event.type == KeyEventType.KeyDown) {
                            Sounds.step()
                            scope.launch { scroll.animateScrollBy(if (down) step else -step, spring(dampingRatio = 1f, stiffness = 500f)) }
                        }
                        true
                    }
                    .focusProperties { canFocus = scrollable }
                    .focusable()
                    .drawWithContent {
                        drawContent()
                        if (scroll.maxValue <= 0) return@drawWithContent
                        val track = size.height - 16.dp.toPx()
                        val thumb = (track * size.height / (size.height + scroll.maxValue)).coerceAtLeast(12.dp.toPx())
                        val top = 8.dp.toPx() + (track - thumb) * scroll.value / scroll.maxValue
                        drawRoundRect(
                            if (focused) Palette.SecondaryLabel else Palette.TertiaryLabel,
                            topLeft = Offset(size.width - 6.dp.toPx(), top),
                            size = Size(2.5.dp.toPx(), thumb),
                            cornerRadius = CornerRadius(1.25.dp.toPx()),
                        )
                    }
                    .verticalScroll(scroll)
                    .padding(start = 14.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            ) {
                document.sections.forEach { section ->
                    Spacer(Modifier.height(16.dp))
                    BasicText(section.heading, style = Type.Callout.copy(color = Palette.Label))
                    Spacer(Modifier.height(6.dp))
                    section.paragraphs.forEach { paragraph ->
                        BasicText(paragraph, style = Type.Caption)
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

internal enum class SettingsSection(val title: Int) {
    Wallpaper(R.string.wp_wallpaper),
    Home(R.string.st_home_layout),
    Screensaver(R.string.wp_screensaver),
    Parental(R.string.settings_parental),
    Phone(R.string.settings_phone_control),
    About(R.string.settings_about),
}

private enum class SectionEdge { First, Last }

internal enum class AboutFirstFocusable { UpdateAction, Telemetry, UserAgreement }

internal fun resolveAboutFirstFocusable(selfUpdaterEnabled: Boolean, telemetryEnabled: Boolean): AboutFirstFocusable = when {
    selfUpdaterEnabled -> AboutFirstFocusable.UpdateAction
    telemetryEnabled -> AboutFirstFocusable.Telemetry
    else -> AboutFirstFocusable.UserAgreement
}

internal fun aboutSidebarFirstFocusers(
    firstFocusers: Map<SettingsSection, FocusRequester>,
    target: AboutFirstFocusable,
    agreementFocus: FocusRequester,
): Map<SettingsSection, FocusRequester> = if (target == AboutFirstFocusable.UserAgreement) {
    firstFocusers + (SettingsSection.About to agreementFocus)
} else {
    firstFocusers
}

@Composable
internal fun SettingsSidebar(
    selected: SettingsSection,
    focusers: Map<SettingsSection, FocusRequester>,
    firstFocusers: Map<SettingsSection, FocusRequester>,
    onFocusChanged: (Boolean) -> Unit,
    onSelect: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(end = 8.dp).onFocusChanged { onFocusChanged(it.hasFocus) }) {
        BasicText(stringResource(R.string.wp_settings_title), style = Type.Headline)
        Spacer(Modifier.height(12.dp))
        SettingsSection.entries.forEach { section ->
            var focused by remember(section) { mutableStateOf(false) }
            val background by animateColorAsState(
                when {
                    focused -> Palette.Focus
                    section == selected -> Palette.FillStrong
                    else -> Color.Transparent
                },
                tween(140, easing = Motion.EaseOut),
                label = "settings-section-bg",
            )
            Pressable(
                onClick = { onSelect(section) },
                focusRequester = focusers[section],
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .focusProperties {
                        right = firstFocusers[section] ?: FocusRequester.Cancel
                    }
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) onSelect(section)
                    }
                    .smoothBackground(background, 12.dp)
                    .smoothBorder(
                        if (section == selected && !focused) 1.5.dp else 0.dp,
                        if (section == selected && !focused) Palette.Focus.copy(alpha = 0.72f) else Color.Transparent,
                        12.dp,
                    )
                    .padding(horizontal = 12.dp),
                focusedScale = 1.03f,
            ) { state ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    BasicText(
                        stringResource(section.title),
                        style = Type.Callout.copy(
                            color = when {
                                state.focused -> Palette.OnFocus
                                section == selected -> Palette.Label
                                else -> Palette.SecondaryLabel
                            },
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
        }
    }
}

/**
 * Wallpaper choices form two aligned rows in one horizontally scrolling grid. Up/Down moves within
 * a column; only the top and bottom edges can leave this section.
 */
@Composable
private fun WallpaperRows(
    leftTarget: FocusRequester,
    downTarget: FocusRequester?,
    listState: LazyListState,
    onColumnCount: (Int) -> Unit,
    firstFocusRequester: FocusRequester,
    lastFocusRequester: FocusRequester?,
    onBoundaryFocus: (Set<SectionEdge>) -> Unit,
    onBoundaryKey: (androidx.compose.ui.input.key.KeyEvent, Set<SectionEdge>) -> Boolean = { _, _ -> false },
) {
    val items = Wallpapers.items
    val selected = Wallpapers.selectedId
    val dailyTitle = stringResource(R.string.wp_daily_latest)
    val rotateTitle = stringResource(R.string.wp_photos_rotate)
    val videosTitle = stringResource(R.string.wp_videos_rotate)
    val hasOptionsBelow = downTarget != null
    val list = remember(items, selected, dailyTitle, rotateTitle, videosTitle) {
        buildList {
            // Each video on its own, and with two or more one card that plays them in turn (#762).
            val videos = items.filter { it.kind == WallpaperKind.Video && it.id != Wallpapers.VIDEOS }
            if (videos.size > 1 || selected == Wallpapers.VIDEOS) add(Wallpaper(Wallpapers.VIDEOS, WallpaperKind.Video, videosTitle))
            addAll(videos)
            if (items.any { it.kind == WallpaperKind.Daily }) add(Wallpaper(Wallpapers.LATEST_DAILY, WallpaperKind.Daily, dailyTitle))
            addAll(items.filter { it.kind == WallpaperKind.Daily && it.id == selected })
            val photos = items.filter { it.kind == WallpaperKind.Photo }
            // With two or more, one card takes turns through all of them, one a day (#27).
            if (photos.size > 1) add(Wallpaper(Wallpapers.ROTATE_PHOTOS, WallpaperKind.Photo, rotateTitle))
            addAll(photos)
            addAll(items.filter { it.kind == WallpaperKind.Builtin && (it.id in Wallpapers.FEATURED_BUILTINS || it.id == selected) })
            addAll(items.filter { it.kind == WallpaperKind.Auto })
            // The inputs' pictures last: a choice for a home with a set-top box, not the usual one.
            addAll(items.filter { it.kind == WallpaperKind.Source })
        }
    }
    val rowSize = (list.size + 1) / 2
    val rows = list.chunked(rowSize.coerceAtLeast(1))
    val columns = List(rowSize) { columnIndex ->
        rows.first()[columnIndex] to rows.getOrNull(1)?.getOrNull(columnIndex)
    }
    SideEffect { onColumnCount(columns.size) }

    LazyRow(
        state = listState,
        modifier = Modifier
            .offset(x = (-10).dp)
            .drawWithContent {
                // Keep the cards out of the phone column on old GPUs (#557), independently
                // of the scroll layer's clip. Leave room for the focused card's 8% zoom.
                val focusRoom = 16.dp.toPx()
                clipRect(top = -focusRoom, bottom = size.height + focusRoom) {
                    this@drawWithContent.drawContent()
                }
            },
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(start = 14.dp, end = 24.dp, top = 6.dp, bottom = 4.dp),
    ) {
        itemsIndexed(columns, key = { _, column -> column.first.id }) { columnIndex, (top, bottom) ->
            Column(
                Modifier.width(168.dp).focusGroup(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val topIsFirst = top.id == list.firstOrNull()?.id
                val topIsLast = top.id == list.lastOrNull()?.id
                val topHasNoPair = bottom == null
                val topEdges = buildSet {
                    add(SectionEdge.First)
                    if (topHasNoPair && !hasOptionsBelow) add(SectionEdge.Last)
                }
                WallpaperCard(
                    wp = top,
                    focusRequester = firstFocusRequester.takeIf { topIsFirst },
                    lastFocusRequester = lastFocusRequester.takeIf { topIsLast && !hasOptionsBelow },
                    leftTarget = leftTarget.takeIf { topIsFirst || columnIndex == 0 },
                    downTarget = downTarget.takeIf { topHasNoPair && hasOptionsBelow },
                    blockUp = true,
                    blockDown = topHasNoPair && !hasOptionsBelow,
                    onBoundaryKey = { event -> onBoundaryKey(event, topEdges) },
                    onFocused = {
                        onBoundaryFocus(topEdges)
                    },
                )
                if (bottom != null) {
                    val bottomIsLast = bottom.id == list.lastOrNull()?.id
                    val bottomEdges = if (hasOptionsBelow) emptySet() else setOf(SectionEdge.Last)
                    WallpaperCard(
                        wp = bottom,
                        focusRequester = null,
                        lastFocusRequester = lastFocusRequester.takeIf { bottomIsLast && !hasOptionsBelow },
                        leftTarget = leftTarget.takeIf { columnIndex == 0 },
                        downTarget = downTarget.takeIf { hasOptionsBelow },
                        blockDown = !hasOptionsBelow,
                        onBoundaryKey = { event -> onBoundaryKey(event, bottomEdges) },
                        onFocused = {
                            onBoundaryFocus(bottomEdges)
                        },
                    )
                } else {
                    // Keep the two row baselines aligned in the final, unpaired column.
                    Spacer(Modifier.size(168.dp, 124.dp))
                }
            }
        }
    }
}

private val CardCorner = 12.dp

@Composable
private fun WallpaperCard(
    wp: Wallpaper,
    focusRequester: FocusRequester?,
    leftTarget: FocusRequester?,
    lastFocusRequester: FocusRequester? = null,
    downTarget: FocusRequester? = null,
    blockUp: Boolean = false,
    blockDown: Boolean = false,
    onBoundaryKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { false },
    onFocused: () -> Unit,
) {
    val selected = Wallpapers.selectedId == wp.id
    // A moving wallpaper's card is made again when the frame it stopped on changes, also while the
    // sheet is open: the film stopped as the sheet opened is decoded seconds later (Xiaomi MiTV-MFTR0).
    val picture = if (wp.kind == WallpaperKind.Video) Wallpapers.pictureVersion else 0
    // The picture is cut to the card's continuous outline once, at the size it is drawn, so the
    // card is one image draw and nothing is clipped (see SmoothCorners.kt).
    val density = LocalDensity.current
    val cardW = with(density) { 168.dp.roundToPx() }
    val cardH = with(density) { 94.dp.roundToPx() }
    val corner = with(density) { CardCorner.toPx() }
    val thumb by produceState<ImageBitmap?>(null, wp.id, Wallpapers.items, picture, cardW, cardH) {
        value = withContext(Dispatchers.Default) {
            Wallpapers.thumbnail(wp.id)?.let { smoothCut(it, cardW, cardH, corner).asImageBitmap() }
        }
    }
    Pressable(
        onClick = { Wallpapers.select(wp.id) },
        focusRequester = focusRequester ?: lastFocusRequester,
        focusedScale = 1.08f,
        modifier = Modifier
            .then(if (lastFocusRequester != null) Modifier.focusRequester(lastFocusRequester) else Modifier)
            .focusProperties {
                if (leftTarget != null) left = leftTarget
                if (downTarget != null) down = downTarget
                if (blockUp) up = FocusRequester.Cancel
                if (blockDown) down = FocusRequester.Cancel
            }.onPreviewKeyEvent { event ->
                onBoundaryKey(event)
            },
    ) { state ->
        LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        Column(Modifier.width(168.dp)) {
            Box(
                Modifier
                    .size(168.dp, 94.dp)
                    .smoothBackground(if (thumb == null) Palette.Fill else Color.Transparent, CardCorner)
                    .smoothBorder(
                        if (state.focused || selected) 3.dp else 1.dp,
                        when {
                            state.focused -> Palette.Focus
                            selected -> Palette.Focus.copy(alpha = 0.55f)
                            else -> Palette.Hairline
                        },
                        CardCorner,
                    ),
            ) {
                thumb?.let {
                    Canvas(Modifier.fillMaxSize()) {
                        drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                    }
                }
                if (selected) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(7.dp).size(22.dp).clip(CircleShape).background(Palette.Focus),
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.Check, Palette.OnFocus, 13.dp) }
                }
                // The aerial wallpaper moves; its card shows the last frame it stopped on.
                if (wp.kind == WallpaperKind.Video) {
                    GlyphIcon(Glyph.Play, Color.White, 22.dp, Modifier.align(Alignment.BottomStart).padding(7.dp))
                }
                // An input's picture cannot be copied for a card: its mark over the dark picture.
                if (wp.kind == WallpaperKind.Source) {
                    GlyphIcon(Glyph.Hdmi, Color.White, 34.dp, Modifier.align(Alignment.Center))
                }
            }
            Spacer(Modifier.height(6.dp))
            BasicText(
                wp.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = Type.Caption.copy(color = if (state.focused) Palette.Label else Palette.SecondaryLabel),
            )
        }
    }
}

@Composable
private fun SectionTitle(title: Int) {
    BasicText(stringResource(title), style = Type.Headline, modifier = Modifier.padding(start = 4.dp))
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun SectionFootnote(text: Int) {
    BasicText(
        stringResource(text),
        style = Type.Caption.copy(color = Palette.SecondaryLabel),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 8.dp),
    )
}

/**
 * A card of setting rows, as in tvOS Settings, with one note under it: the focused row's, or
 * [note] when the row has none or focus is elsewhere. The note keeps two lines of room so the
 * sheet does not shift as focus moves.
 */
@Composable
private fun Group(
    note: String? = null,
    leftTarget: FocusRequester,
    showNote: Boolean = false,
    rows: @Composable ColumnScope.(note: (String?) -> Unit) -> Unit,
) {
    var focusedNote by remember { mutableStateOf<String?>(null) }
    var inside by remember { mutableStateOf(false) }
    var height by remember { mutableStateOf(0f) }
    // A focused row asks the sheet to show it from its top down to the group's note: the
    // screensaver's group sits at the sheet's bottom, and showing the row alone (on TV, Compose
    // keeps a focused row about a third down) left the quality's note below the screen. One
    // request, so the sheet scrolls once; a second scroll after the focus's own made the sheet
    // jump back and forth on every press (TCL MT5879).
    val withNote = remember {
        @OptIn(ExperimentalFoundationApi::class)
        object : BringIntoViewResponder {
            override fun calculateRectForParent(localRect: Rect) =
                Rect(localRect.left, localRect.top, localRect.right, maxOf(localRect.bottom, height))
            override suspend fun bringChildIntoView(localRect: () -> Rect?) {}
        }
    }
    @OptIn(ExperimentalFoundationApi::class)
    Column(Modifier.fillMaxWidth().onSizeChanged { height = it.height.toFloat() }.bringIntoViewResponder(withNote)) {
        Column(
            Modifier
                .fillMaxWidth()
                .smoothBackground(Color.White.copy(alpha = 0.05f), 16.dp)
                .onFocusChanged { inside = it.hasFocus },
        ) { rows { focusedNote = it } }
        if (showNote) {
            Box(Modifier.height(38.dp).padding(start = 16.dp, top = 7.dp)) {
                (if (inside) focusedNote ?: note else note)?.let {
                    BasicText(it, style = Type.Caption.copy(color = Palette.TertiaryLabel), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** One row: the setting's name on the left, its control on the right, a hairline above all but the first. */
@Composable
private fun SettingRow(
    label: Int,
    hint: String?,
    note: (String?) -> Unit,
    first: Boolean = false,
    labelText: String? = null,
    control: @Composable () -> Unit,
) {
    if (!first) Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(1.dp).background(Palette.Hairline))
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(start = 18.dp, end = 10.dp)
            .onFocusChanged {
                if (it.hasFocus) {
                    note(hint)
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(labelText ?: stringResource(label), style = Type.Body, modifier = Modifier.weight(1f), maxLines = 1)
        control()
    }
}

/** A row of chips for one of a few values. */
@Composable
private fun <T> Choices(
    label: Int,
    hint: String?,
    note: (String?) -> Unit,
    options: List<Pair<T, Any>>,
    current: T,
    choose: (T) -> Unit,
    first: Boolean = false,
    leftTarget: FocusRequester,
    firstFocusRequester: FocusRequester? = null,
    lastFocusRequester: FocusRequester? = null,
    sectionFirst: Boolean = false,
    sectionLast: Boolean = false,
    onBoundaryFocus: (Set<SectionEdge>) -> Unit = {},
    onBoundaryKey: (androidx.compose.ui.input.key.KeyEvent, Set<SectionEdge>) -> Boolean = { _, _ -> false },
) {
    SettingRow(label, hint, note, first) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEachIndexed { index, (value, text) ->
                Chip(
                    if (text is Int) stringResource(text) else text.toString(),
                    on = current == value,
                    rowStart = index == 0,
                    rowEnd = index == options.lastIndex,
                    leftTarget = if (index == 0) leftTarget else null,
                    focusRequester = if (index == 0) firstFocusRequester else null,
                    extraFocusRequester = if (index == options.lastIndex) lastFocusRequester else null,
                    blockUp = sectionFirst,
                    blockDown = sectionLast,
                    onBoundaryKey = { event -> onBoundaryKey(event, buildSet {
                        if (sectionFirst) add(SectionEdge.First)
                        if (sectionLast) add(SectionEdge.Last)
                    }) },
                    onFocused = {
                        onBoundaryFocus(buildSet {
                            if (sectionFirst) add(SectionEdge.First)
                            if (sectionLast) add(SectionEdge.Last)
                        })
                    },
                ) { choose(value) }
            }
        }
    }
}

/** Parental PIN on or off; either way goes through the PIN pad (issue #10). */
@Composable
private fun PinChoice(
    onPin: (on: Boolean) -> Unit,
    leftTarget: FocusRequester,
    firstFocusRequester: FocusRequester? = null,
    onBoundaryFocus: (Set<SectionEdge>) -> Unit = {},
    onBoundaryKey: (androidx.compose.ui.input.key.KeyEvent, Set<SectionEdge>) -> Boolean = { _, _ -> false },
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false to R.string.st_pin_off, true to R.string.st_pin_on).forEachIndexed { index, (on, label) ->
            Chip(
                stringResource(label), on = AerialSettings.pinSet == on,
                rowStart = index == 0, rowEnd = index == 1,
                leftTarget = if (index == 0) leftTarget else null,
                focusRequester = if (index == 0) firstFocusRequester else null,
                blockUp = true,
                onBoundaryKey = { event -> onBoundaryKey(event, setOf(SectionEdge.First)) },
                onFocused = { onBoundaryFocus(setOf(SectionEdge.First)) },
            ) {
                if (AerialSettings.pinSet != on) onPin(on)
            }
        }
    }
}

/** A pill to pick one of a few options: a check on the chosen one, white when focused. */
@Composable
private fun Chip(
    label: String,
    on: Boolean,
    onFocused: (() -> Unit)? = null,
    compact: Boolean = false,
    rowStart: Boolean = false,
    rowEnd: Boolean = false,
    leftTarget: FocusRequester? = null,
    focusRequester: FocusRequester? = null,
    extraFocusRequester: FocusRequester? = null,
    onLastFocused: (() -> Unit)? = null,
    blockUp: Boolean = false,
    blockDown: Boolean = false,
    onBoundaryKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { false },
    onClick: () -> Unit,
) {
    Pressable(
        onClick = onClick, focusedScale = 1.06f, focusRequester = focusRequester ?: extraFocusRequester,
        modifier = Modifier.focusProperties {
            if (rowStart) left = leftTarget ?: FocusRequester.Cancel
            if (rowEnd) right = FocusRequester.Cancel
            if (blockUp) up = FocusRequester.Cancel
            if (blockDown) down = FocusRequester.Cancel
        }.onPreviewKeyEvent { event ->
            onBoundaryKey(event)
        }.onFocusChanged { if (it.isFocused) onFocused?.invoke() },
    ) { state ->
        LaunchedEffect(state.focused) {
            if (state.focused) {
                onLastFocused?.invoke()
            }
        }
        val bg by animateColorAsState(
            when {
                state.focused -> Palette.Focus
                on -> Palette.FillStrong
                else -> Palette.Fill
            },
            tween(140, easing = Motion.EaseOut), label = "chip-bg",
        )
        val fg = if (state.focused) Palette.OnFocus else Palette.Label
        Row(
            Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).padding(horizontal = if (compact) 15.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        ) {
            if (on) GlyphIcon(Glyph.Check, fg, 14.dp)
            BasicText(label, style = Type.Body.copy(color = fg))
        }
    }
}

/** A pill that does something rather than choosing a value: white when focused, a glyph after its label. */
@Composable
private fun ActionChip(
    label: String,
    glyph: Glyph,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    leftTarget: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    blockUp: Boolean = false,
    blockDown: Boolean = false,
    onBoundaryKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { false },
) {
    Pressable(
        onClick = onClick, focusRequester = focusRequester, focusedScale = 1.06f,
        modifier = Modifier.focusProperties {
            left = leftTarget ?: FocusRequester.Cancel
            right = FocusRequester.Cancel
            if (blockUp) up = FocusRequester.Cancel
            if (blockDown) down = FocusRequester.Cancel
        }.onPreviewKeyEvent { event ->
            onBoundaryKey(event)
        },
    ) { state ->
        if (onFocused != null) LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        val bg by animateColorAsState(if (state.focused) Palette.Focus else Palette.FillStrong, tween(140, easing = Motion.EaseOut), label = "action-bg")
        val fg = if (state.focused) Palette.OnFocus else Palette.Label
        Row(
            Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).padding(start = 20.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(label, style = Type.Body.copy(color = fg))
            GlyphIcon(glyph, fg, 18.dp)
        }
    }
}

@Composable
private fun ScreensaverChoice(
    onStart: () -> Unit,
    leftTarget: FocusRequester,
    firstFocusRequester: FocusRequester,
    lastFocusRequester: FocusRequester,
    onBoundaryFocus: (Set<SectionEdge>) -> Unit = {},
    onBoundaryKey: (androidx.compose.ui.input.key.KeyEvent, Set<SectionEdge>) -> Boolean = { _, _ -> false },
) {
    // Standby only where the guard can put the TV to sleep (issue #1436), or still chosen.
    val sleep = remember { HomeGuardService.canSleep } || Wallpapers.screensaver == ScreensaverMode.Sleep
    val modes = buildList {
        addAll(listOf(
        ScreensaverMode.Photos to R.string.ss_photos,
        ScreensaverMode.Clock to R.string.ss_clock,
        ScreensaverMode.Videos to R.string.ss_videos,
        ScreensaverMode.System to R.string.ss_system,
        ))
        if (sleep) add(ScreensaverMode.Sleep to R.string.ss_sleep)
    }
    val hasStart = Wallpapers.screensaver != ScreensaverMode.Sleep
    // The choice first, then the action that tries it.
    // Six choices with Standby: narrower chips and gaps, so the row's label keeps its room.
    Row(horizontalArrangement = Arrangement.spacedBy(if (sleep) 8.dp else 10.dp)) {
        modes.forEachIndexed { index, (mode, label) ->
            Chip(
                stringResource(label), on = Wallpapers.screensaver == mode, compact = sleep,
                rowStart = index == 0, rowEnd = !hasStart && index == modes.lastIndex,
                leftTarget = if (index == 0) leftTarget else null,
                focusRequester = if (index == 0) firstFocusRequester else null,
                extraFocusRequester = lastFocusRequester.takeIf { !hasStart && index == modes.lastIndex },
                blockUp = true,
                blockDown = !hasStart && index == modes.lastIndex,
                onBoundaryKey = { event -> onBoundaryKey(event, buildSet {
                    add(SectionEdge.First)
                    if (!hasStart && index == modes.lastIndex) add(SectionEdge.Last)
                }) },
                onFocused = {
                    onBoundaryFocus(buildSet {
                        add(SectionEdge.First)
                        if (!hasStart && index == modes.lastIndex) add(SectionEdge.Last)
                    })
                },
            ) { Wallpapers.chooseScreensaver(mode) }
        }
        if (!sleep) Spacer(Modifier.width(6.dp))
        // Nothing to try with Standby: starting it puts the TV to sleep. With its chip the row has
        // no room for "Start Now" in words (it wrapped to two lines and pushed the row's label out,
        // TCL MT5879): the play glyph alone then, still read out by its name.
        val start = stringResource(R.string.ss_start)
        if (hasStart) Pressable(
            onClick = onStart, focusedScale = 1.06f, label = start,
            modifier = Modifier.focusProperties {
                right = FocusRequester.Cancel
                // Start Now shares the first settings row with the screensaver mode chips. Up
                // should leave the section just like Up from any mode chip, not search for a
                // visually adjacent sidebar target.
                up = FocusRequester.Cancel
            }.onPreviewKeyEvent { event ->
                onBoundaryKey(event, setOf(SectionEdge.First))
            },
        ) { state ->
            val bg by animateColorAsState(if (state.focused) Palette.Focus else Palette.FillStrong, tween(140, easing = Motion.EaseOut), label = "ss-start")
            val fg = if (state.focused) Palette.OnFocus else Palette.Label
            Row(
                Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).then(if (sleep) Modifier.width(40.dp) else Modifier.padding(horizontal = 20.dp)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (sleep) Arrangement.Center else Arrangement.spacedBy(8.dp),
            ) {
                GlyphIcon(Glyph.Play, fg, 14.dp)
                if (!sleep) BasicText(start, style = Type.Body.copy(color = fg), maxLines = 1)
            }
        }
    }
}

@Composable
private fun PhoneCard(
    url: String?,
    qr: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(176.dp).smoothBackground(Color.White, 18.dp).padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (qr != null) {
                Image(qr, contentDescription = null, contentScale = ContentScale.Fit, filterQuality = FilterQuality.None, modifier = Modifier.fillMaxSize())
            } else {
                GlyphIcon(Glyph.Offline, Color.Black.copy(alpha = 0.35f), 40.dp)
            }
        }
        Spacer(Modifier.height(14.dp))
        BasicText(stringResource(R.string.wp_phone_title), style = Type.Headline.copy(color = Palette.SecondaryLabel))
        Spacer(Modifier.height(4.dp))
        if (url != null) {
            Spacer(Modifier.height(6.dp))
            // The whole address, token and all, to type into a computer's browser.
            BasicText(url.removePrefix("http://"), style = Type.Caption.copy(color = Palette.SecondaryLabel))
        }
    }
}

private val SheetHeight = 360.dp
private val SheetCorner = 30.dp

/**
 * How much of the screen's bottom the settled sheet hides whole: its height less its rounded top
 * corners, under which Home shows. Home drew all of itself under the opaque sheet every frame,
 * three full-screen layers and the tiles that nobody sees (Xiaomi MiTV-MFTR0).
 */
val SheetCovers = SheetHeight - SheetCorner
