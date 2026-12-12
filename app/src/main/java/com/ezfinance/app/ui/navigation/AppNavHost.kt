package com.ezfinance.app.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ezfinance.app.BuildConfig
import com.ezfinance.app.R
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
import com.ezfinance.app.ui.feature.settings.FormattingSettingsScreen
import com.ezfinance.app.ui.feature.settings.GlassSettingsScreen
import com.ezfinance.app.ui.feature.settings.MunimSettingsScreen
import com.ezfinance.app.ui.feature.settings.NotificationsSettingsScreen
import com.ezfinance.app.ui.feature.settings.PrioritiesSettingsScreen
import com.ezfinance.app.ui.feature.settings.ProfileSettingsScreen
import com.ezfinance.app.ui.feature.settings.ProfileViewModel
import com.ezfinance.app.ui.feature.settings.SecuritySettingsScreen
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
import com.ezfinance.app.ui.feature.capture.CaptureMode
import com.ezfinance.app.ui.feature.capture.CaptureSheet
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
                Pressable(onClick = onClick, modifier = Modifier.fillMaxSize()) { content() }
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
    var captureMode by remember { mutableStateOf(CaptureMode.TYPE) }
    fun openCapture(mode: CaptureMode) {
        captureMode = mode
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
            DeepLinkTarget.VOICE -> openCapture(CaptureMode.SPEAK)
            DeepLinkTarget.SCAN -> openCapture(CaptureMode.SCAN)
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
    val dockSlideY by animateDpAsState(
        targetValue = if (scroll.hidden || imeVisible) 96.dp else 0.dp,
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
            CompositionLocalProvider(LocalScrollChrome provides chrome, LocalFormatPreferences provides formatPreferencesOf(themePrefs)) {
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
                            onOpenCaptureScan = { openCapture(CaptureMode.SCAN) },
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
                    composable(Routes.SETTINGS_GLASS) {
                        GlassSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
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
                        MunimSettingsScreen()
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
                            viewModel = viewModel { LedgerViewModel(LedgerRepository()) },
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
                .padding(horizontal = 10.dp),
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

        // Bottom dock: 60dp fluid bar; slides away on scroll-up. Munim is the
        // edge lines (MunimEdgeLayer below), not a button in the dock.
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
                    inboxBadge = detectedCount,
                )
            }
        }
        }

        // Contextual FAB: round + circle with its label below; shrinks to the
        // bare + at bottom-left while the dock is hidden (UI_POLISH §4).
        val fabLabel = chrome.fabLabel
        val fabAction = chrome.fabAction
        if (!isSettings && fabLabel != null && fabAction != null) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
            ) {
                val shrunk = scroll.hidden
                val fabX by animateDpAsState(
                    targetValue = if (shrunk) 78.dp - maxWidth else 0.dp,
                    animationSpec = motionSpec(reduceMotion),
                    label = "fab-x",
                )
                val fabY by animateDpAsState(
                    targetValue = if (shrunk) 88.dp else 0.dp,
                    animationSpec = motionSpec(reduceMotion),
                    label = "fab-y",
                )
                val fabAlpha by animateFloatAsState(
                    targetValue = if (imeVisible) 0f else 1f,
                    animationSpec = motionSpec(reduceMotion),
                    label = "fab-alpha",
                )
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 100.dp)
                        .offset(x = fabX, y = fabY)
                        .alpha(fabAlpha),
                ) {
                    AnimatedVisibility(
                        visible = !shrunk,
                        enter = fadeIn(motionSpec(reduceMotion)) + expandVertically(motionSpec(reduceMotion)),
                        exit = fadeOut(motionSpec(reduceMotion)) + shrinkVertically(motionSpec(reduceMotion)),
                    ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                    Pressable(onClick = { openCapture(CaptureMode.SCAN) }) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                ScanIcon,
                                contentDescription = "Scan to add",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Pressable(onClick = { openCapture(CaptureMode.SPEAK) }) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                MicIcon,
                                contentDescription = "Voice add",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    }
                    }
                    Pressable(
                        onClick = fabAction,
                        onLongPress = { openCapture(CaptureMode.SPEAK) },
                        modifier = Modifier.animateContentSize(motionSpec(reduceMotion)),
                    ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = fabLabel,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        AnimatedVisibility(
                            visible = !shrunk,
                            enter = fadeIn(motionSpec(reduceMotion)) + expandVertically(motionSpec(reduceMotion)),
                            exit = fadeOut(motionSpec(reduceMotion)) + shrinkVertically(motionSpec(reduceMotion)),
                        ) {
                            Box(
                                Modifier
                                    .padding(top = 5.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    fabLabel,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    } // FAB pressable
                } // satellites column
            }
        }

      } // end blurred content wrapper

        if (!isSettings) {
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
                CaptureSheet(
                    initialMode = captureMode,
                    onParsed = { parse ->
                        showCapture = false
                        routeVoiceParse(parse)
                    },
                    onSendToMunimText = { text ->
                        showCapture = false
                        pendingMunimText = text
                        showMunim = true
                    },
                    onManual = {
                        showCapture = false
                        navigateTo(Routes.TRANSACTIONS)
                        pendingTxVoice = VoiceParse(amountMissing = true)
                    },
                    onStagedToInbox = {
                        showCapture = false
                        navigateTo(Routes.INBOX)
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
                        openCapture(mode)
                    },
                )
            }
        }
    }
}
