package com.ezfinance.app.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.ezfinance.app.ui.feature.settings.SettingsViewModel
import com.ezfinance.app.ui.feature.transactions.TransactionsScreen
import com.ezfinance.app.ui.feature.transactions.TransactionsViewModel
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.ThemeStore
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule

private fun signerHosts(): List<String> = BuildConfig.ATTACHMENTS_SIGNER_HOSTS
    .split(',')
    .map { it.trim().lowercase() }
    .filter { it.isNotEmpty() }

private fun hubIcon(hub: String): ImageVector = when (hub) {
    Hubs.DASHBOARD -> Icons.Filled.Home
    Hubs.FINANCE -> Icons.Filled.AccountCircle
    Hubs.LEDGER -> Icons.AutoMirrored.Filled.List
    Hubs.SPLITEE -> Icons.Filled.Person
    Hubs.INBOX -> Icons.Filled.Email
    else -> Icons.Filled.Home
}

/** 48dp glass circle chrome button (bell/gear); badge is a small count chip. */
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
    ) {
        GlassSurface(backdrop = backdrop, shape = CircleShape, modifier = Modifier.fillMaxSize()) {
            Pressable(onClick = onClick, modifier = Modifier.fillMaxSize()) { content() }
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

/**
 * Fixed five-slot dock (2026-12-11 plan): every slot always shows icon over
 * label at an equal fixed width; selection is told apart only by the dark
 * inset [GlassPuck] gliding behind the slot — no width animation, no morph,
 * no panel. Slot width derives from the available dock width so five slots
 * plus the Munim pill fit a 360dp screen.
 */
@Composable
private fun FixedDock(
    backdrop: Backdrop,
    selectedHub: String?,
    onHubTap: (String) -> Unit,
    modifier: Modifier = Modifier,
    inboxBadge: Int = 0,
) {
    val reduceMotion = LocalReduceMotion.current
    val capsuleColor = MaterialTheme.colorScheme.onSurface
    val idleColor = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(modifier) {
        val slotWidth = (maxWidth - 12.dp - 8.dp) / 5
        val selectedIndex = Hubs.all.indexOf(selectedHub).coerceAtLeast(0)
        val puckX by animateDpAsState(
            targetValue = 6.dp + (slotWidth + 2.dp) * selectedIndex,
            animationSpec = motionSpec(reduceMotion),
            label = "dock-puck-x",
        )
        val puckAlpha by animateFloatAsState(
            targetValue = if (selectedHub == null) 0f else 1f,
            animationSpec = motionSpec(reduceMotion),
            label = "dock-puck-alpha",
        )
        Box {
            GlassPuck(
                backdrop = backdrop,
                modifier = Modifier
                    .offset(x = puckX, y = 6.dp)
                    .width(slotWidth)
                    .height(56.dp)
                    .alpha(puckAlpha),
            ) {}
            Row(
                Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Hubs.all.forEach { hub ->
                    val selected = hub == selectedHub
                    val tint = if (selected) capsuleColor else idleColor
                    Pressable(
                        onClick = { onHubTap(hub) },
                        modifier = Modifier
                            .width(slotWidth)
                            .height(56.dp)
                            .semantics { this.selected = selected },
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                Icon(
                                    hubIcon(hub),
                                    contentDescription = DockGraph.label(hub),
                                    tint = tint,
                                    modifier = Modifier.size(22.dp),
                                )
                                if (hub == Hubs.INBOX && inboxBadge > 0) {
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 6.dp, y = (-4).dp)
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            if (inboxBadge > 9) "9+" else inboxBadge.toString(),
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onError,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                DockGraph.label(hub),
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (hub != Hubs.all.last()) Spacer(Modifier.width(2.dp))
                }
            }
        }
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
    val chrome = remember { ScrollChromeState() }
    val reduceMotion = LocalReduceMotion.current
    val colors = LocalAppColors.current
    val density = LocalDensity.current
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

    fun navigateTo(target: String) {
        if (target == Routes.IMPORT || target == Routes.EXPORT) {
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

    val hubCurrent = hubRouteFor(current)
    val selectedHub = DockGraph.hubFor(hubCurrent)
    val selectorPages = selectedHub?.let { DockGraph.pages[it].orEmpty() }.orEmpty()
    val showSelector = selectorPages.size > 1
    val selectorHeight = if (showSelector) 60.dp else 0.dp
    val headerHeight by animateDpAsState(
        targetValue = if (scroll.hidden) 0.dp else 60.dp,
        animationSpec = motionSpec(reduceMotion),
        label = "header-height",
    )
    val contentTopPadding by animateDpAsState(
        targetValue = (if (scroll.hidden) 0.dp else 60.dp) + selectorHeight + 4.dp,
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
    var showMunim by remember { mutableStateOf(false) }
    var unreadCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var detectedCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(current) {
        unreadCount = ActivityRepository().unreadCount()
        detectedCount = CaptureRepository().detectedCount()
    }

    Box(modifier.fillMaxSize()) {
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
            CompositionLocalProvider(LocalScrollChrome provides chrome) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.OVERVIEW,
                    modifier = Modifier.padding(top = contentTopPadding, bottom = 84.dp),
                ) {
                    composable(Routes.OVERVIEW) {
                        OverviewScreen(
                            viewModel = viewModel { OverviewViewModel(OverviewRepository()) },
                            onNavigate = ::navigateTo,
                        )
                    }
                    composable(Routes.TRANSACTIONS) {
                        TransactionsScreen(viewModel { TransactionsViewModel(TransactionsRepository()) })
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
                    composable(Routes.INBOX) { InboxScreen() }
                    composable(Routes.NOTIFICATIONS) { NotificationsScreen() }
                    composable(Routes.HISTORY) { HistoryScreen() }
                    composable(Routes.SETTINGS) {
                        val context = LocalContext.current
                        SettingsScreen(
                            viewModel {
                                SettingsViewModel(
                                    SettingsRepository(context, ThemeStore(context), SessionRepository()),
                                )
                            },
                        )
                    }
                    composable(Routes.BUDGET) {
                        BudgetScreen(viewModel { BudgetViewModel(BudgetRepository()) })
                    }
                    composable(Routes.GOALS) {
                        GoalsScreen(viewModel { GoalsViewModel(GoalsRepository()) })
                    }
                    composable(Routes.ANALYTICS) {
                        AnalyticsScreen(viewModel { AnalyticsViewModel(AnalyticsRepository()) })
                    }
                    composable(Routes.REPORTS) {
                        ReportsScreen(
                            viewModel = viewModel { ReportsViewModel(ReportsRepository(), ExportRepository()) },
                            onNavigate = ::navigateTo,
                        )
                    }
                    composable(Routes.LEDGER) {
                        LedgerScreen(viewModel { LedgerViewModel(LedgerRepository()) })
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
                        ImportScreen(viewModel { ImportViewModel(TransactionsRepository(), LedgerRepository()) })
                    }
                    composable(Routes.EXPORT) { ExportScreen(viewModel { ExportViewModel(ExportRepository()) }) }
                    composable(Routes.BILLS) {
                        BillsScreen(
                            viewModel {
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

        // Soft fade where scrolled content meets the floating dock (black-band fix).
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 68.dp)
                .height(56.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = 0.85f)),
                    ),
                ),
        )

        // Header row (scrolls away) + selector bar (stays stuck on top).
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp),
        ) {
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
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() },
                        )
                        GlassCircleButton(
                            backdrop = glassBackdrop,
                            contentDescription = "Notifications",
                            badge = unreadCount,
                            onClick = { navigateTo(Routes.NOTIFICATIONS) },
                        ) {
                            Icon(
                                Icons.Filled.Notifications,
                                contentDescription = "Notifications",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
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
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
            if (showSelector) {
                EZPillRow(
                    options = selectorPages.map { it.route },
                    selected = hubCurrent,
                    onSelect = ::navigateTo,
                    label = { route -> DockGraph.pageLabel(route) ?: Routes.label(route) },
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }

        // Bottom dock + Munim pill: dock slides away on scroll-up, Munim stays.
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        ) {
            val dockWidth = maxWidth - 68.dp - 8.dp
            GlassSurface(
                backdrop = glassBackdrop,
                shape = Capsule(),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(y = dockSlideY),
            ) {
                FixedDock(
                    backdrop = glassBackdrop,
                    selectedHub = selectedHub,
                    onHubTap = ::onHubTap,
                    modifier = Modifier.width(dockWidth),
                    inboxBadge = detectedCount,
                )
            }
            // Munim pill: always visible at dock height, bottom-right.
            GlassSurface(
                backdrop = glassBackdrop,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(68.dp)
                    .alpha(chromeAlpha),
            ) {
                Pressable(onClick = { showMunim = true }, modifier = Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(colors.accent, colors.accentStrong))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = "Munim",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }
        }

        // Contextual FAB: labelled pill above Munim at page top; shrinks to the
        // + glyph at the bottom-left corner while the dock is hidden. The X
        // and Y travels are independent springs.
        val fabLabel = chrome.fabLabel
        val fabAction = chrome.fabAction
        if (fabLabel != null && fabAction != null) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
            ) {
                val shrunk = scroll.hidden
                val fabX by animateDpAsState(
                    targetValue = if (shrunk) 80.dp - maxWidth else 0.dp,
                    animationSpec = motionSpec(reduceMotion),
                    label = "fab-x",
                )
                val fabY by animateDpAsState(
                    targetValue = if (shrunk) 76.dp else 0.dp,
                    animationSpec = motionSpec(reduceMotion),
                    label = "fab-y",
                )
                val fabAlpha by animateFloatAsState(
                    targetValue = if (imeVisible) 0f else 1f,
                    animationSpec = motionSpec(reduceMotion),
                    label = "fab-alpha",
                )
                GlassSurface(
                    backdrop = glassBackdrop,
                    shape = Capsule(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 88.dp)
                        .offset(x = fabX, y = fabY)
                        .alpha(fabAlpha),
                ) {
                    Pressable(onClick = fabAction, modifier = Modifier.animateContentSize(motionSpec(reduceMotion))) {
                        AnimatedContent(
                            targetState = shrunk,
                            transitionSpec = {
                                (fadeIn(motionSpec(reduceMotion))) togetherWith
                                    (fadeOut(motionSpec(reduceMotion)))
                            },
                            label = "fab-content",
                        ) { isShrunk ->
                            if (isShrunk) {
                                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = fabLabel,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            } else {
                                Row(
                                    Modifier
                                        .height(56.dp)
                                        .clip(Capsule())
                                        .background(MaterialTheme.colorScheme.primary)
                                        .padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        fabLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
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
                )
            }
        }
    }
}
