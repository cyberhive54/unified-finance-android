package com.ezfinance.app.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import android.app.Activity
import android.view.WindowManager
import com.ezfinance.app.BuildConfig
import com.ezfinance.app.R
import com.ezfinance.app.data.PrivacyPrefs
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.data.SessionRepository
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.AnalyticsRepository
import com.ezfinance.app.data.repository.BillsRepository
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.ExportRepository
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.HttpSignerBridge
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.AnalyticsCache
import com.ezfinance.app.data.repository.ReportsCache
import com.ezfinance.app.data.repository.OverviewCache
import com.ezfinance.app.data.repository.ReportsRepository
import com.ezfinance.app.data.repository.SettingsRepository
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.GlassPuck
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.REDUCED_MOTION_DURATION_MS
import com.ezfinance.app.ui.common.motionSpec
import com.ezfinance.app.ui.feature.accounts.AccountsScreen
import com.ezfinance.app.ui.feature.accounts.AccountsViewModel
import com.ezfinance.app.ui.feature.activity.SpliteeActivityScreen
import com.ezfinance.app.ui.feature.analytics.AnalyticsScreen
import com.ezfinance.app.ui.feature.analytics.AnalyticsViewModel
import com.ezfinance.app.ui.feature.bills.BillsScreen
import com.ezfinance.app.ui.feature.bills.BillsViewModel
import com.ezfinance.app.ui.feature.budget.BudgetScreen
import com.ezfinance.app.ui.feature.budget.BudgetViewModel
import com.ezfinance.app.ui.feature.contacts.ContactsScreen
import com.ezfinance.app.ui.feature.contacts.ContactsViewModel
import com.ezfinance.app.ui.feature.export.ExportScreen
import com.ezfinance.app.ui.feature.export.ExportViewModel
import com.ezfinance.app.ui.feature.goals.GoalsScreen
import com.ezfinance.app.ui.feature.goals.GoalsViewModel
import com.ezfinance.app.ui.feature.groups.GroupsScreen
import com.ezfinance.app.ui.feature.groups.GroupDetailScreen
import com.ezfinance.app.ui.feature.groups.GroupDetailViewModel
import com.ezfinance.app.ui.feature.groups.GroupsViewModel
import com.ezfinance.app.ui.feature.history.HistoryScreen
import com.ezfinance.app.ui.feature.import.ImportScreen
import com.ezfinance.app.ui.feature.import.ImportViewModel
import com.ezfinance.app.ui.feature.inbox.InboxScreen
import com.ezfinance.app.ui.feature.ledger.LedgerScreen
import com.ezfinance.app.ui.feature.ledger.LedgerViewModel
import com.ezfinance.app.ui.feature.notifications.NotificationsScreen
import com.ezfinance.app.ui.feature.overview.OverviewScreen
import com.ezfinance.app.ui.feature.overview.OverviewViewModel
import com.ezfinance.app.ui.feature.reports.ReportsScreen
import com.ezfinance.app.ui.feature.reports.ReportsViewModel
import com.ezfinance.app.ui.feature.settings.SettingsScreen
import com.ezfinance.app.data.repository.ProfileRepository
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.formatPreferencesOf
import com.ezfinance.app.ui.feature.settings.AppearanceSettingsScreen
import com.ezfinance.app.ui.feature.settings.AutoCaptureSettingsScreen
import com.ezfinance.app.ui.feature.settings.CategoriesSettingsScreen
import com.ezfinance.app.ui.feature.settings.DockSettingsScreen
import com.ezfinance.app.ui.feature.settings.ExchangeSettingsScreen
import com.ezfinance.app.ui.feature.settings.ExchangeViewModel
import com.ezfinance.app.ui.feature.settings.AboutScreen
import com.ezfinance.app.ui.feature.settings.ExportBackupScreen
import com.ezfinance.app.ui.feature.settings.FormattingSettingsScreen
import com.ezfinance.app.ui.feature.settings.HelpCentreScreen
import com.ezfinance.app.ui.feature.settings.LockScreen
import com.ezfinance.app.ui.feature.settings.MunimSettingsScreen
import com.ezfinance.app.ui.feature.settings.NotificationsSettingsScreen
import com.ezfinance.app.ui.feature.settings.PrioritiesSettingsScreen
import com.ezfinance.app.ui.feature.settings.PrivacyPolicyScreen
import com.ezfinance.app.ui.feature.settings.LicencesSettingsScreen
import com.ezfinance.app.data.repository.UpdateCheck
import com.ezfinance.app.data.repository.UpdateManifest
import com.ezfinance.app.data.repository.UpdateRepository
import com.ezfinance.app.data.repository.shouldAutoCheck
import com.ezfinance.app.ui.feature.settings.PermissionsSettingsScreen
import com.ezfinance.app.ui.feature.settings.UpdateAvailableDialog
import com.ezfinance.app.ui.feature.settings.PrivacySettingsScreen
import com.ezfinance.app.ui.feature.settings.ProfileSettingsScreen
import com.ezfinance.app.ui.feature.settings.ProfileViewModel
import com.ezfinance.app.ui.feature.settings.RequestCentreScreen
import com.ezfinance.app.ui.feature.settings.SecuritySettingsScreen
import com.ezfinance.app.ui.feature.settings.SetupScreen
import com.ezfinance.app.ui.feature.settings.SoundSettingsScreen
import com.ezfinance.app.ui.feature.settings.UpdatesScreen
import com.ezfinance.app.ui.feature.settings.SettingsViewModel
import com.ezfinance.app.ui.feature.settings.TaxonomyViewModel
import com.ezfinance.app.ui.feature.transactions.TransactionsScreen
import com.ezfinance.app.ui.feature.transactions.TransactionsViewModel
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.ui.common.MicIcon
import com.ezfinance.app.ui.common.ScanIcon
import com.ezfinance.app.ui.common.SelectorTrack
import com.ezfinance.app.ui.feature.groups.GroupExpenseSheet
import com.ezfinance.app.ui.feature.capture.QuickAddIntent
import com.ezfinance.app.ui.feature.capture.QuickAddSheet
import com.ezfinance.app.ui.feature.voice.VoiceMode
import com.ezfinance.app.ui.feature.voice.VoiceSheet
import com.ezfinance.app.ui.widget.WidgetUpdater
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.parseDockMaterial
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.ThemeStore
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private fun signerHosts(): List<String> = BuildConfig.ATTACHMENTS_SIGNER_HOSTS
    .split(',')
    .map { it.trim().lowercase() }
    .filter { it.isNotEmpty() }

/** 48dp touch target with a 40dp visual glass circle (UI_POLISH §2); badge is a small count chip. */
@Composable
private fun GlassCircleButton(
    backdrop: Backdrop,
    contentDescription: String,
    badge: Int = 0,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(48.dp)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp)) {
            GlassSurface(backdrop = backdrop, shape = CircleShape, modifier = Modifier.fillMaxSize()) {
                Pressable(onClick = onClick, onLongPress = onLongPress, modifier = Modifier.fillMaxSize()) { content() }
            }
        }
        if (badge > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (badge > 9) "9+" else badge.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onError,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** Settings header (step 35): glass back + title only — no brand tile, Review,
 *  gear, or dock. Back pops to the exact page the gear was tapped from. */
@Composable
private fun SettingsHeaderRow(backdrop: Backdrop, title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassCircleButton(backdrop = backdrop, contentDescription = "Back", onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight(650),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** One NavHost, one back stack, fixed dock + collapsing header + selector bar. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current = backStackEntry?.destination?.route ?: Routes.OVERVIEW
    val glassBackdrop = rememberLayerBackdrop()
    val themeContext = LocalContext.current
    val themeStore = remember(themeContext) { ThemeStore(themeContext) }
    val themePrefs by themeStore.preferences.collectAsState(ThemePreferences())
    val settingsRepository = remember(themeContext) {
        SettingsRepository(themeContext, themeStore, SessionRepository())
    }
    LaunchedEffect(Unit) { settingsRepository.syncFromDatabase() }
    // PIN lock gate (Settings redesign): locked at cold start when enabled;
    // enabling mid-session counts as unlocked (the user just set it).
    val privacyStore = remember(themeContext) { PrivacyStore(themeContext) }
    val privacyPrefs by privacyStore.preferences.collectAsState(null)
    var unlocked by remember { mutableStateOf(false) }
    var launchChecked by remember { mutableStateOf(false) }
    var previousPinEnabled by remember { mutableStateOf(false) }
    LaunchedEffect(privacyPrefs?.pinEnabled) {
        val enabled = privacyPrefs?.pinEnabled ?: return@LaunchedEffect
        if (!launchChecked) {
            launchChecked = true
            previousPinEnabled = enabled
        } else if (enabled && !previousPinEnabled) {
            unlocked = true
            previousPinEnabled = true
        } else {
            previousPinEnabled = enabled
        }
    }
    var backgroundedAt by remember { mutableStateOf<Long?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val lockTimeoutMinutes = privacyPrefs?.lockTimeoutMinutes ?: 0
    val pinEnabledNow = privacyPrefs?.pinEnabled == true
    DisposableEffect(lifecycleOwner, pinEnabledNow, lockTimeoutMinutes) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> backgroundedAt = System.currentTimeMillis()
                Lifecycle.Event.ON_START -> {
                    val at = backgroundedAt
                    if (at != null && pinEnabledNow) {
                        val elapsed = System.currentTimeMillis() - at
                        if (lockTimeoutMinutes == 0 || elapsed >= lockTimeoutMinutes * 60_000L) {
                            unlocked = false
                        }
                    }
                    backgroundedAt = null
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val isLocked = pinEnabledNow && !unlocked
    // Screenshot blocking (Phase 3, separate feature): FLAG_SECURE only while a
    // lock/PIN screen is visible, and only when the user toggle is on.
    val pinScreenVisible = isLocked || current == Routes.SETTINGS_PRIVACY
    val screenshotBlockOn = privacyPrefs?.screenshotBlockEnabled == true
    LaunchedEffect(pinScreenVisible, screenshotBlockOn) {
        val window = (themeContext as? Activity)?.window ?: return@LaunchedEffect
        if (pinScreenVisible && screenshotBlockOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    // Updater auto-check (Phase 8): launch-daily-max, notify-first via dialog below.
    val updateRepository = remember(themeContext) { UpdateRepository(themeContext) }
    var pendingUpdate by remember { mutableStateOf<UpdateManifest?>(null) }
    LaunchedEffect(Unit) {
        val currentPrefs = themeStore.preferences.first()
        if (shouldAutoCheck(
                currentPrefs.lastUpdateCheckEpochMs,
                System.currentTimeMillis(),
                currentPrefs.autoUpdateEnabled,
            )
        ) {
            settingsRepository.recordUpdateCheckNow()
            updateRepository.checkForUpdate(BuildConfig.VERSION_CODE.toLong()).onSuccess { result ->
                if (result is UpdateCheck.Available) pendingUpdate = result.manifest
            }
        }
    }
    var showGearMenu by remember { mutableStateOf(false) }
    val dockMaterial = parseDockMaterial(themePrefs.dockMaterial)
    var pullProgress by remember { mutableFloatStateOf(0f) }
    val chrome = remember { ScrollChromeState() }
    val reduceMotion = LocalReduceMotion.current
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val statusTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val hideThresholdPx = remember(density) { with(density) { 24.dp.toPx().toInt() } }

    var scroll by remember { mutableStateOf(ChromeScroll()) }
    LaunchedEffect(current) { scroll = ChromeScroll() }
    LaunchedEffect(current, chrome.listState) {
        val listState = chrome.listState ?: return@LaunchedEffect
        var previousTotal = scrollTotal(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val total = scrollTotal(index, offset)
                scroll = nextChromeScroll(scroll, previousTotal, total, hideThresholdPx)
                previousTotal = total
            }
    }

    var showMunim by remember { mutableStateOf(false) }
    var showVoice by remember { mutableStateOf(false) }
    var voiceMode by remember { mutableStateOf(VoiceMode.LOCAL) }
    var pendingTxVoice by remember { mutableStateOf<VoiceParse?>(null) }
    var pendingTxDirection by remember { mutableStateOf<String?>(null) }
    var pendingTxCategory by remember { mutableStateOf<String?>(null) }
    var pendingTxEditId by remember { mutableStateOf<String?>(null) }
    var pendingLedgerVoice by remember { mutableStateOf<VoiceParse?>(null) }
    var pendingGroupVoice by remember { mutableStateOf<VoiceParse?>(null) }
    var pendingMunimText by remember { mutableStateOf<String?>(null) }
    var showCapture by remember { mutableStateOf(false) }
    var quickAddIntent by remember { mutableStateOf(QuickAddIntent.NONE) }
    fun openQuickAdd(intent: QuickAddIntent) {
        quickAddIntent = intent
        showCapture = true
    }
    var pendingBill by remember { mutableStateOf<com.ezfinance.app.data.repository.CapturedItem?>(null) }
    val navScope = rememberCoroutineScope()
    fun navigateTo(target: String) {
        if (target == Routes.IMPORT || target == Routes.EXPORT || isSettingsRoute(target)) {
            navController.navigate(target)
            return
        }
        val next = singlePathNavigate(current, target)
        if (next != current) {
            navController.navigate(next) {
                launchSingleTop = true
                restoreState = true
                popUpTo(Routes.OVERVIEW) { saveState = true }
            }
        }
    }

    fun onHubTap(hub: String) = navigateTo(DockGraph.root(hub))

    LaunchedEffect(themePrefs.palette, themePrefs.mode, themePrefs.amoled) {
        WidgetUpdater.refreshAllAsync(themeContext)
    }
    LaunchedEffect(DeepLinkHolder.pending) {
        val uri = DeepLinkHolder.pending ?: return@LaunchedEffect
        val target = deepLinkTarget(uri)
        DeepLinkHolder.consume()
        when (target) {
            DeepLinkTarget.ADD_TRANSACTION -> {
                navigateTo(Routes.TRANSACTIONS)
                pendingTxVoice = VoiceParse(amountMissing = true)
            }
            DeepLinkTarget.VOICE -> openQuickAdd(QuickAddIntent.VOICE)
            DeepLinkTarget.SCAN -> openQuickAdd(QuickAddIntent.SCAN)
            DeepLinkTarget.MUNIM -> showMunim = true
            DeepLinkTarget.INBOX -> navigateTo(Routes.INBOX)
            null -> Unit
        }
    }

    fun routeVoiceParse(parse: VoiceParse) {
        when {
            parse.groupId != null -> pendingGroupVoice = parse
            parse.contactName != null -> {
                navigateTo(Routes.LEDGER)
                pendingLedgerVoice = parse
            }
            else -> {
                navigateTo(Routes.TRANSACTIONS)
                pendingTxVoice = parse
            }
        }
    }

    val isSettings = isSettingsRoute(current)
    val hubCurrent = hubRouteFor(current)
    val selectedHub = DockGraph.hubFor(hubCurrent)
    val selectorPages = selectedHub?.let { DockGraph.pages[it].orEmpty() }.orEmpty()
    val showSelector = selectorPages.size > 1
    // Selector block = 10dp top padding (the header -> selector gap) + 40dp
    // track. The selector -> content gap (12dp) is owned by contentTopPadding.
    val selectorHeight = if (showSelector) 50.dp else 0.dp
    val headerHeight by animateDpAsState(
        targetValue = if (scroll.hidden) 0.dp else 60.dp,
        animationSpec = motionSpec(reduceMotion),
        label = "header-height",
    )
    val contentTopPadding by animateDpAsState(
        // Proper container spacing, status-aware on every device: below the
        // (possibly hidden) header and selector there is always a clear 12dp
        // gap before screen content. Settings screens: 60dp header + 12dp.
        targetValue = if (isSettings) statusTopDp + 72.dp
        else statusTopDp + (if (scroll.hidden) 0.dp else 60.dp) + selectorHeight + 12.dp,
        animationSpec = motionSpec(reduceMotion),
        label = "content-top-padding",
    )
    // Keyboard up: dock + FAB + Munim hide behind it; selector stays (Phase 2).
    val imeVisible = WindowInsets.isImeVisible
    // Scroll behaviour (user-locked redesign): scrolling up no longer slides
    // the dock down — it morphs fast (spring, slight settle bounce) into a
    // single liquid-glass + at the dock's right end, and springs back on
    // scroll-down. Only the keyboard still slides the dock away entirely.
    val dockCollapsed = scroll.hidden && !imeVisible
    val dockMorph by animateFloatAsState(
        targetValue = if (dockCollapsed) 1f else 0f,
        animationSpec = if (reduceMotion) {
            tween(REDUCED_MOTION_DURATION_MS)
        } else {
            spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessHigh)
        },
        label = "dock-morph",
    )
    val dockSlideY by animateDpAsState(
        targetValue = if (imeVisible) 96.dp else 0.dp,
        animationSpec = motionSpec(reduceMotion),
        label = "dock-slide-y",
    )
    val chromeAlpha by animateFloatAsState(
        targetValue = if (imeVisible) 0f else 1f,
        animationSpec = motionSpec(reduceMotion),
        label = "chrome-ime-alpha",
    )
    var unreadCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var detectedCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var historyCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var accountsCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(current) {
        WidgetUpdater.refreshAllAsync(themeContext)
        unreadCount = ActivityRepository().unreadCount()
        detectedCount = CaptureRepository().detectedCount()
        historyCount = runCatching { ActivityRepository().loadActivity().getOrThrow().rows.size }.getOrDefault(0)
        accountsCount = runCatching { AccountsRepository().load().getOrThrow().accounts.size }.getOrDefault(0)
    }

    Box(modifier.fillMaxSize()) {
      Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                renderEffect = if (pullProgress > 0.02f) {
                    val r = 2f + 6f * pullProgress
                    BlurEffect(r, r, TileMode.Decal)
                } else null
            },
      ) {
        // Recorded ground: sibling of every glass surface (dock, puck, header
        // buttons, Munim). Content scrolls under the floating dock; the ground
        // gradient continues behind it with a soft fade (no black band).
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, colors.accentSoft.copy(alpha = 0.10f)),
                    ),
                )
                .layerBackdrop(glassBackdrop),
        ) {
            CompositionLocalProvider(
                LocalScrollChrome provides chrome,
                // Privacy Mode (Phase 3): masked amounts flow through the central
                // formatter; formatting settings/previews use unmasked prefs.
                LocalFormatPreferences provides formatPreferencesOf(themePrefs)
                    .copy(masked = privacyPrefs?.privacyModeEnabled == true),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.OVERVIEW,
                    modifier = Modifier.padding(top = contentTopPadding),
                ) {
                    composable(Routes.OVERVIEW) {
                        val overviewContext = LocalContext.current
                        OverviewScreen(
                            viewModel = viewModel {
                                OverviewViewModel(OverviewRepository(), cache = OverviewCache(overviewContext))
                            },
                            onNavigate = ::navigateTo,
                            onOpenTransactionsDir = { direction ->
                                pendingTxDirection = direction
                                navigateTo(Routes.TRANSACTIONS)
                            },
                        )
                    }
                    composable(Routes.TRANSACTIONS) {
                        TransactionsScreen(
                            viewModel = viewModel { TransactionsViewModel(TransactionsRepository()) },
                            voicePrefill = pendingTxVoice,
                            onVoiceConsumed = { pendingTxVoice = null },
                            initialDirection = pendingTxDirection,
                            onDirectionConsumed = { pendingTxDirection = null },
                            initialCategory = pendingTxCategory,
                            onCategoryConsumed = { pendingTxCategory = null },
                            initialEditId = pendingTxEditId,
                            onEditConsumed = { pendingTxEditId = null },
                            onSpeakAgain = {
                                voiceMode = VoiceMode.LOCAL
                                showVoice = true
                            },
                            onCreateSplit = { parse -> pendingGroupVoice = parse },
                        )
                    }
                    composable(Routes.ACCOUNTS) {
                        AccountsScreen(viewModel { AccountsViewModel(AccountsRepository()) })
                    }
                    composable(Routes.GROUPS) {
                        GroupsScreen(
                            viewModel = viewModel { GroupsViewModel(GroupsRepository(), ContactsRepository()) },
                            onOpenGroup = { groupId -> navController.navigate(groupDetailRoute(groupId)) },
                        )
                    }
                    composable(Routes.GROUP_DETAIL) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        GroupDetailScreen(
                            groupId = groupId,
                            viewModel = viewModel {
                                GroupDetailViewModel(GroupsRepository(), ActivityRepository(), ContactsRepository())
                            },
                        )
                    }
                    composable(Routes.SPLITEE_ACTIVITY) { SpliteeActivityScreen() }
                    composable(Routes.INBOX) {
                        InboxScreen(
                            onOpenCaptureScan = { openQuickAdd(QuickAddIntent.SCAN) },
                            onSaveAsBill = { item ->
                                navigateTo(Routes.BILLS)
                                pendingBill = item
                            },
                        )
                    }
                    composable(Routes.NOTIFICATIONS) { NotificationsScreen() }
                    composable(Routes.HISTORY) { HistoryScreen() }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            viewModel { SettingsViewModel(settingsRepository) },
                            onOpenSection = { route ->
                                navController.navigate(route) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(Routes.SETTINGS_PROFILE) {
                        ProfileSettingsScreen(
                            viewModel {
                                ProfileViewModel(
                                    ProfileRepository(
                                        photoUploader = { bytes, mime ->
                                            ContactsRepository(
                                                signer = HttpSignerBridge(BuildConfig.ATTACHMENTS_SIGNER_URL, signerHosts()),
                                            ).uploadPhoto(bytes, mime, "profile")
                                        },
                                    ),
                                    emailProvider = { settingsRepository.currentEmail().orEmpty() },
                                    signerConfigured = BuildConfig.ATTACHMENTS_SIGNER_URL.isNotBlank() &&
                                        signerHosts().isNotEmpty(),
                                )
                            },
                        )
                    }
                    composable(Routes.SETTINGS_APPEARANCE) {
                        AppearanceSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_FORMATTING) {
                        FormattingSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_SETUP) {
                        SetupScreen()
                    }
                    composable(Routes.SETTINGS_SOUND) {
                        SoundSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_IMPORT) {
                        ImportScreen(
                            viewModel = viewModel { ImportViewModel(TransactionsRepository(), LedgerRepository()) },
                            onViewTransactions = { navigateTo(Routes.TRANSACTIONS) },
                        )
                    }
                    composable(Routes.SETTINGS_EXPORT_BACKUP) {
                        ExportBackupScreen(onOpenImport = { navController.navigate(Routes.SETTINGS_IMPORT) })
                    }
                    composable(Routes.SETTINGS_PRIVACY) {
                        PrivacySettingsScreen()
                    }
                    composable(Routes.SETTINGS_PERMISSIONS) {
                        PermissionsSettingsScreen()
                    }
                    composable(Routes.SETTINGS_HELP) {
                        HelpCentreScreen()
                    }
                    composable(Routes.SETTINGS_REQUEST) {
                        RequestCentreScreen()
                    }
                    composable(Routes.SETTINGS_ABOUT) {
                        AboutScreen(
                            onOpenPolicy = { navController.navigate(Routes.SETTINGS_POLICY) },
                            onOpenUpdates = { navController.navigate(Routes.SETTINGS_UPDATES) },
                            onOpenLicences = { navController.navigate(Routes.SETTINGS_LICENCES) },
                        )
                    }
                    composable(Routes.SETTINGS_UPDATES) {
                        UpdatesScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_POLICY) {
                        PrivacyPolicyScreen()
                    }
                    composable(Routes.SETTINGS_LICENCES) {
                        LicencesSettingsScreen()
                    }
                    composable(Routes.SETTINGS_DOCK) {
                        DockSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_CATEGORIES) {
                        CategoriesSettingsScreen(viewModel { TaxonomyViewModel() })
                    }
                    composable(Routes.SETTINGS_PRIORITIES) {
                        PrioritiesSettingsScreen(viewModel { TaxonomyViewModel() })
                    }
                    composable(Routes.SETTINGS_EXCHANGE) {
                        ExchangeSettingsScreen(
                            viewModel {
                                ExchangeViewModel(
                                    defaultCurrencyProvider = { formatPreferencesOf(themePrefs).defaultCurrency },
                                )
                            },
                        )
                    }
                    composable(Routes.SETTINGS_NOTIFICATIONS) {
                        NotificationsSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_AUTOCAPTURE) {
                        AutoCaptureSettingsScreen()
                    }
                    composable(Routes.SETTINGS_MUNIM) {
                        MunimSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_SECURITY) {
                        SecuritySettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.BUDGET) {
                        BudgetScreen(viewModel { BudgetViewModel(BudgetRepository()) })
                    }
                    composable(Routes.GOALS) {
                        GoalsScreen(viewModel { GoalsViewModel(GoalsRepository()) })
                    }
                    composable(Routes.ANALYTICS) {
                        val analyticsContext = LocalContext.current
                        val analyticsSettingsRepo = remember(analyticsContext) {
                            SettingsRepository(analyticsContext, ThemeStore(analyticsContext), SessionRepository())
                        }
                        AnalyticsScreen(
                            viewModel = viewModel {
                                AnalyticsViewModel(
                                    AnalyticsRepository(),
                                    cache = AnalyticsCache(analyticsContext),
                                    settingsRepository = analyticsSettingsRepo,
                                )
                            },
                            onNavigate = ::navigateTo,
                            onOpenCategory = { categoryId ->
                                pendingTxCategory = categoryId
                                navigateTo(Routes.TRANSACTIONS)
                            },
                        )
                    }
                    composable(Routes.REPORTS) {
                        val reportsContext = LocalContext.current
                        ReportsScreen(
                            viewModel = viewModel {
                                ReportsViewModel(ReportsRepository(), ExportRepository(), cache = ReportsCache(reportsContext))
                            },
                            onNavigate = ::navigateTo,
                            onOpenTransaction = { txId ->
                                pendingTxEditId = txId
                                navigateTo(Routes.TRANSACTIONS)
                            },
                            onOpenGroup = { groupId -> navController.navigate(groupDetailRoute(groupId)) },
                        )
                    }
                    composable(Routes.LEDGER) {
                        LedgerScreen(
                            viewModel = viewModel {
                                LedgerViewModel(
                                    LedgerRepository(
                                        defaultCurrencyProvider = { formatPreferencesOf(themePrefs).defaultCurrency },
                                    ),
                                )
                            },
                            voicePrefill = pendingLedgerVoice,
                            onVoiceConsumed = { pendingLedgerVoice = null },
                            onSpeakAgain = {
                                voiceMode = VoiceMode.LOCAL
                                showVoice = true
                            },
                        )
                    }
                    composable(Routes.CONTACTS) {
                        ContactsScreen(
                            viewModel {
                                ContactsViewModel(
                                    ContactsRepository(
                                        signer = HttpSignerBridge(BuildConfig.ATTACHMENTS_SIGNER_URL, signerHosts()),
                                    ),
                                )
                            },
                        )
                    }
                    composable(Routes.IMPORT) {
                        ImportScreen(
                            viewModel = viewModel { ImportViewModel(TransactionsRepository(), LedgerRepository()) },
                            onViewTransactions = { navigateTo(Routes.TRANSACTIONS) },
                        )
                    }
                    composable(Routes.EXPORT) { ExportScreen(viewModel { ExportViewModel(ExportRepository()) }) }
                    composable(Routes.BILLS) {
                        BillsScreen(
                            pendingBill = pendingBill,
                            onPendingBillConsumed = { pendingBill = null },
                            viewModel = viewModel {
                                BillsViewModel(
                                    BillsRepository(
                                        signer = HttpSignerBridge(BuildConfig.ATTACHMENTS_SIGNER_URL, signerHosts()),
                                    ),
                                    ContactsRepository(
                                        signer = HttpSignerBridge(BuildConfig.ATTACHMENTS_SIGNER_URL, signerHosts()),
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }

        // Header row (scrolls away) + selector bar (stays stuck on top).
        // NOTE: no fade band above the dock — content is only covered by the
        // dock itself, within its own bounds (UI_POLISH step 15/34).
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                // Phase 1: Settings screens use 16dp margins (incl. their header);
                // the rest of the app keeps the locked 10dp header geometry.
                .padding(horizontal = if (isSettings) 16.dp else 10.dp),
        ) {
            if (isSettings) {
                SettingsHeaderRow(
                    backdrop = glassBackdrop,
                    title = Routes.label(current),
                    onBack = { if (!navController.popBackStack()) navigateTo(Routes.OVERVIEW) },
                )
            } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(headerHeight)
                    .clipToBounds(),
            ) {
                if (headerHeight > 4.dp) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = "EZfinance",
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (current.startsWith("group_detail/")) "Group" else Routes.label(hubCurrent),
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 17.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight(650),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() },
                        )
                        // Inbox moved inline with Review/gear (user direction):
                        // same page as Review for now, diverging later. Badge
                        // counts detected + unread, matching Review today.
                        GlassCircleButton(
                            backdrop = glassBackdrop,
                            contentDescription = "Inbox",
                            badge = detectedCount + unreadCount,
                            onClick = { navigateTo(Routes.INBOX) },
                        ) {
                            Icon(
                                Icons.Filled.Email,
                                contentDescription = "Inbox",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        GlassCircleButton(
                            backdrop = glassBackdrop,
                            contentDescription = "Review",
                            badge = detectedCount + unreadCount,
                            onClick = { navigateTo(Routes.INBOX) },
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = "Review",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        GlassCircleButton(
                            backdrop = glassBackdrop,
                            contentDescription = "Settings",
                            onClick = { navigateTo(Routes.SETTINGS) },
                            onLongPress = { showGearMenu = true },
                        ) {
                            Icon(
                                Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            if (showSelector) {
                SelectorTrack(
                    options = selectorPages.map { it.route },
                    selected = hubCurrent,
                    onSelect = ::navigateTo,
                    label = { route -> DockGraph.pageLabel(route) ?: Routes.label(route) },
                    badgeFor = { route ->
                        when (route) {
                            Routes.HISTORY -> historyCount.takeIf { it > 0 }
                            Routes.ACCOUNTS -> accountsCount.takeIf { it > 0 }
                            else -> null
                        }
                    },
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            }
        }

        // Bottom dock: 60dp fluid bar; on scroll-up it morphs (fast spring)
        // into the collapsed + at its right end instead of sliding away, and
        // springs back on scroll-down. Keyboard still slides it down/out.
        // Munim is the edge lines (MunimEdgeLayer below), not a dock button.
        if (!isSettings) {
        Box(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .offset(y = dockSlideY),
            ) {
                FixedDock(
                    backdrop = glassBackdrop,
                    selectedHub = selectedHub,
                    onHubTap = ::onHubTap,
                    material = dockMaterial,
                    modifier = Modifier.fillMaxWidth(),
                    onCenterPlusClick = { openQuickAdd(QuickAddIntent.NONE) },
                    collapseFraction = dockMorph,
                    // Placeholder tap: the collapsed +'s feature lands later.
                    onCollapsedPlusClick = {},
                )
            }
        }
        }


      } // end blurred content wrapper

        // Gear long-press quick menu (Settings redesign): scrim + liquid popup
        // anchored to the gear corner, spring-expanding from that origin.
        if (showGearMenu && !isLocked) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.15f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        showGearMenu = false
                    },
            )
        }
        BackHandler(enabled = showGearMenu && !isLocked) { showGearMenu = false }
        AnimatedVisibility(
            visible = showGearMenu && !isLocked,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = statusTopDp + 66.dp, end = 10.dp),
            enter = if (reduceMotion) {
                fadeIn(tween(120))
            } else {
                fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) +
                    scaleIn(
                        initialScale = 0.88f,
                        transformOrigin = TransformOrigin(1f, 0f),
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(100))
            } else {
                fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) +
                    scaleOut(
                        targetScale = 0.92f,
                        transformOrigin = TransformOrigin(1f, 0f),
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                    )
            },
        ) {
            GearMenu(
                backdrop = glassBackdrop,
                theme = themePrefs,
                systemDark = androidx.compose.foundation.isSystemInDarkTheme(),
                onPalette = { navScope.launch { settingsRepository.setPalette(it) } },
                onMode = { navScope.launch { settingsRepository.setMode(it) } },
                onAmoled = { navScope.launch { settingsRepository.setAmoled(it) } },
                onDockMaterial = { navScope.launch { settingsRepository.setDockMaterial(it) } },
                onOpenPrivacy = {
                    showGearMenu = false
                    navigateTo(Routes.SETTINGS_PRIVACY)
                },
                onToggleMunim = { navScope.launch { settingsRepository.setMunimEnabled(it) } },
                onOpenMunimSettings = {
                    showGearMenu = false
                    navigateTo(Routes.SETTINGS_MUNIM)
                },
                onSignOut = {
                    showGearMenu = false
                    navScope.launch { settingsRepository.signOut() }
                },
                onDismiss = { showGearMenu = false },
            )
        }

        if (pendingUpdate != null) {
            UpdateAvailableDialog(
                manifest = pendingUpdate!!,
                onDismiss = { pendingUpdate = null },
            )
        }

        if (!isSettings && !isLocked) {
        MunimEdgeLayer(
            thicknessDp = themePrefs.munimEdgeThicknessDp,
            heightDp = themePrefs.munimEdgeHeightDp,
            leftEnabled = themePrefs.munimEdgeLeftEnabled,
            rightEnabled = themePrefs.munimEdgeRightEnabled,
            faded = scroll.hidden,
            imeVisible = imeVisible,
            onProgress = { pullProgress = it },
            onActivate = { showMunim = true },
        )
        }

        if (showVoice) {
            ModalBottomSheet(
                onDismissRequest = { showVoice = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                VoiceSheet(
                    mode = voiceMode,
                    onParsed = { parse ->
                        showVoice = false
                        routeVoiceParse(parse)
                    },
                    onTranscriptForMunim = { text ->
                        showVoice = false
                        pendingMunimText = text
                        showMunim = true
                    },
                    onManualAdd = {
                        showVoice = false
                        navigateTo(Routes.TRANSACTIONS)
                        pendingTxVoice = VoiceParse(amountMissing = true)
                    },
                    onDismiss = { showVoice = false },
                )
            }
        }

        if (showCapture) {
            ModalBottomSheet(
                onDismissRequest = { showCapture = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                QuickAddSheet(
                    intent = quickAddIntent,
                    onSendToMunimText = { text ->
                        showCapture = false
                        pendingMunimText = text
                        showMunim = true
                    },
                    onDismiss = { showCapture = false },
                )
            }
        }

        if (pendingGroupVoice != null) {
            val groupParse = pendingGroupVoice!!
            ModalBottomSheet(
                onDismissRequest = { pendingGroupVoice = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                GroupExpenseSheet(
                    parse = groupParse,
                    onDismiss = { pendingGroupVoice = null },
                    onSaved = { groupId ->
                        pendingGroupVoice = null
                        navController.navigate(groupDetailRoute(groupId))
                    },
                )
            }
        }

        if (showMunim) {
            ModalBottomSheet(
                onDismissRequest = { showMunim = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                com.ezfinance.app.ui.feature.munim.MunimSheet(
                    onDismiss = { showMunim = false },
                    onOpenSettings = {
                        showMunim = false
                        navigateTo(Routes.SETTINGS)
                    },
                    onVoiceRequest = {
                        navScope.launch {
                            val hasKey = runCatching { MunimStore(themeContext).hasKey() }.getOrDefault(false)
                            voiceMode = if (hasKey && themePrefs.munimEnabled) VoiceMode.TO_MUNIM else VoiceMode.LOCAL
                            showVoice = true
                        }
                    },
                    pendingText = pendingMunimText,
                    onPendingTextConsumed = { pendingMunimText = null },
                    onOpenCapture = { mode ->
                        showMunim = false
                        openQuickAdd(mode)
                    },
                )
            }
        }

        // PIN lock gate: covers the entire scaffold (incl. Munim edges above).
        val lockedPrefs = privacyPrefs
        if (isLocked && lockedPrefs != null) {
            LockScreen(
                prefs = lockedPrefs,
                onUnlocked = { unlocked = true },
                onResetSignOut = {
                    navScope.launch {
                        settingsRepository.signOut()
                        privacyStore.clearAll()
                        unlocked = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
