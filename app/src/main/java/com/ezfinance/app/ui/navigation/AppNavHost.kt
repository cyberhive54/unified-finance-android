package com.ezfinance.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.ezfinance.app.ui.common.GlassPuck
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.motionSpec
import com.ezfinance.app.ui.feature.accounts.AccountsScreen
import com.ezfinance.app.ui.feature.accounts.AccountsViewModel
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
import com.ezfinance.app.ui.feature.groups.GroupsViewModel
import com.ezfinance.app.ui.feature.import.ImportScreen
import com.ezfinance.app.ui.feature.import.ImportViewModel
import com.ezfinance.app.ui.feature.ledger.LedgerScreen
import com.ezfinance.app.ui.feature.ledger.LedgerViewModel
import com.ezfinance.app.ui.feature.overview.OverviewScreen
import com.ezfinance.app.ui.feature.overview.OverviewViewModel
import com.ezfinance.app.ui.feature.reports.ReportsScreen
import com.ezfinance.app.ui.feature.reports.ReportsViewModel
import com.ezfinance.app.ui.feature.settings.SettingsScreen
import com.ezfinance.app.ui.feature.settings.SettingsViewModel
import com.ezfinance.app.ui.feature.transactions.TransactionsScreen
import com.ezfinance.app.ui.feature.transactions.TransactionsViewModel
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.ThemeStore
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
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
    else -> Icons.Filled.Settings
}

/** The recorded page ground and the glass dock are siblings; one backdrop source feeds both. */
@Composable
private fun GlassAppScaffold(
    backdrop: LayerBackdrop,
    modifier: Modifier = Modifier,
    dock: @Composable () -> Unit,
    panel: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val ambient = LocalAppColors.current.accentSoft.copy(alpha = 0.10f)
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .background(Brush.verticalGradient(listOf(Color.Transparent, ambient)))
                .layerBackdrop(backdrop),
        ) { content() }
        panel()
        GlassSurface(
            backdrop = backdrop,
            shape = Capsule(),
            // Bar hugs its slots (no full-width stretch, no SpaceEvenly voids): width and
            // height come from the dock content — 6dp padding around 56dp slots.
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
                .navigationBarsPadding(),
            content = { dock() },
        )
    }
}

/** Slot content arrangements: idle labelled (BeatWave-style), icon-only (neighbours shrink while a toolbar is showing), selected (label in front of icon), inside-page actions. */
private enum class DockSlotMode { Vertical, IconOnly, Horizontal, Actions }

/**
 * Five labelled slots in a bar that hugs them (6dp padding, 2dp gaps — no full-width voids).
 * Every slot always shows icon + label. On selection the puck springs wider and the content
 * transitions so the label moves in front of the icon (horizontal row) on the same spring;
 * inside a sub-page it becomes the Home/Back toolbar. Settings stays a plain labelled slot
 * with no puck — selected is told by accent icon + semibold label, never colour alone.
 */
@Composable
private fun MorphingDock(
    backdrop: Backdrop,
    state: DockUiState,
    current: String,
    onHubTap: (String) -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val capsuleColor = MaterialTheme.colorScheme.onSurface
    val idleColor = MaterialTheme.colorScheme.onSurfaceVariant
    // While one hub shows its Home/Back toolbar, idle neighbours drop their labels (icon-only)
    // so five slots still fit a 360dp screen: 156 + 4*40 + chrome = 336dp compact.
    val anyActions = state.selectedHub != null &&
        state.selectedHub != Hubs.SETTINGS &&
        DockGraph.canGoBack(current, state.selectedHub)
    androidx.compose.foundation.layout.BoxWithConstraints {
    // Narrow phones: compact widths so five labelled slots never overflow a 360dp screen.
    val compact = maxWidth < 370.dp
    Row(
        Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Hubs.all.forEach { hub ->
            val selected = state.selectedHub == hub
            val showActions = selected && hub != Hubs.SETTINGS && DockGraph.canGoBack(current, hub)
            val mode = when {
                showActions -> DockSlotMode.Actions
                selected && hub != Hubs.SETTINGS -> DockSlotMode.Horizontal
                anyActions -> DockSlotMode.IconOnly
                else -> DockSlotMode.Vertical
            }
            // Capsule widens on selection (label moves in front of the icon) and further when
            // Home/Back appear, so both actions keep 48dp targets and the page label survives.
            // Widths must let five slots fit a 360dp screen in every mode: home state
            // compact 108 + 4*46 + chrome = 312dp; actions 156 + 4*40 + chrome = 336dp.
            val width by animateDpAsState(
                targetValue = when (mode) {
                    DockSlotMode.Actions -> if (compact) 156.dp else 160.dp
                    DockSlotMode.Horizontal -> if (compact) 108.dp else 116.dp
                    DockSlotMode.IconOnly -> if (compact) 40.dp else 44.dp
                    DockSlotMode.Vertical -> if (compact) 46.dp else 52.dp
                },
                animationSpec = motionSpec(reduceMotion),
                label = "dock-width",
            )
            val colors = LocalAppColors.current
            Pressable(
                onClick = { onHubTap(hub) },
                modifier = Modifier.width(width).height(56.dp),
            ) {
                if (selected && hub != Hubs.SETTINGS) {
                    GlassPuck(backdrop = backdrop, modifier = Modifier.fillMaxSize()) {}
                }
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = {
                        (fadeIn(motionSpec(reduceMotion)) +
                            slideInHorizontally(motionSpec(reduceMotion)) { it / 2 }) togetherWith
                            (fadeOut(motionSpec(reduceMotion)) +
                                slideOutHorizontally(motionSpec(reduceMotion)) { -it / 2 }) using
                            SizeTransform(clip = false)
                    },
                    label = "dock-slot-content",
                ) { slotMode ->
                    when (slotMode) {
                        DockSlotMode.Actions -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onHome, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.Home, contentDescription = "Module home", tint = capsuleColor)
                            }
                            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = capsuleColor,
                                )
                            }
                            Text(
                                DockGraph.pageLabel(current) ?: DockGraph.label(hub),
                                style = MaterialTheme.typography.labelMedium,
                                color = capsuleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        DockSlotMode.Horizontal -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                hubIcon(hub),
                                contentDescription = DockGraph.label(hub),
                                tint = capsuleColor,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                DockGraph.label(hub),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = capsuleColor,
                                maxLines = 1,
                            )
                        }
                        DockSlotMode.IconOnly -> Icon(
                            hubIcon(hub),
                            contentDescription = DockGraph.label(hub),
                            tint = idleColor,
                            modifier = Modifier.size(24.dp),
                        )
                        DockSlotMode.Vertical -> {
                            val tint = if (selected) colors.accentStrong else idleColor
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    hubIcon(hub),
                                    contentDescription = DockGraph.label(hub),
                                    tint = tint,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    DockGraph.label(hub),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

/** Animated card anchored above the stretched capsule; a solid surface avoids glass-on-glass. */
@Composable
private fun ModulePanel(
    backdrop: LayerBackdrop,
    state: DockUiState,
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val hub = state.selectedHub ?: return
    if (hub == Hubs.SETTINGS) return
    val reduceMotion = LocalReduceMotion.current
    val colors = LocalAppColors.current
    val origin = TransformOrigin(0.5f, 1f)
    Box(
        Modifier.fillMaxSize().padding(bottom = 88.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = state.panelOpen,
            enter = scaleIn(animationSpec = motionSpec(reduceMotion), initialScale = 0.92f, transformOrigin = origin) +
                fadeIn(animationSpec = motionSpec(reduceMotion)),
            exit = scaleOut(animationSpec = motionSpec(reduceMotion), targetScale = 0.92f, transformOrigin = origin) +
                fadeOut(animationSpec = motionSpec(reduceMotion)),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlassSurface(
                    backdrop = backdrop,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(0.7f),
                ) {
                    // Scrim inside the glass (mirrors GlassSheet): rows never sit on raw refraction.
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                            .padding(6.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                DockGraph.label(hub),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = "Close module pages")
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        DockGraph.pages[hub].orEmpty().forEach { page ->
                            val isCurrent = page.route == current
                            Pressable(
                                onClick = { onSelect(page.route) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isCurrent) colors.accentSoft else Color.Transparent),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        page.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isCurrent) {
                                        Box(
                                            Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(colors.accent),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Persistent app identity: the same hand-built vector used as the launcher icon. */
@Composable
private fun BrandBar() {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = "EZfinance",
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text("EZfinance", style = MaterialTheme.typography.titleMedium)
    }
}

/** One NavHost, one back stack, four module hubs behind a five-slot morphing dock. */
@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current = backStackEntry?.destination?.route ?: Routes.OVERVIEW
    var dock by remember { mutableStateOf(DockUiState()) }
    val glassBackdrop = rememberLayerBackdrop()

    BackHandler(enabled = dock.panelOpen) { dock = dock.copy(panelOpen = false) }

    LaunchedEffect(current) {
        val hub = DockGraph.hubFor(current)
        if (hub != null && hub != dock.selectedHub) dock = DockUiState(hub, false)
    }

    fun navigateTo(target: String) {
        DockGraph.hubFor(target)?.let { hub ->
            dock = dock.copy(selectedHub = hub)
        }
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

    fun onHubTap(hub: String) {
        if (hub == Hubs.SETTINGS) {
            dock = DockUiState(Hubs.SETTINGS, false)
            navigateTo(Routes.SETTINGS)
            return
        }
        val before = dock.selectedHub
        dock = dockTap(dock, hub)
        if (before != hub) navigateTo(DockGraph.root(hub))
    }

    fun goHome() {
        val hub = dock.selectedHub ?: return
        val root = DockGraph.root(hub)
        dock = DockUiState(hub, false)
        navController.navigate(root) { popUpTo(root) { inclusive = true } }
    }

    fun goBack() {
        val hub = dock.selectedHub ?: return
        if (DockGraph.canGoBack(current, hub)) navController.popBackStack()
    }

    Column(modifier.fillMaxSize()) {
        BrandBar()
        GlassAppScaffold(
            backdrop = glassBackdrop,
            modifier = Modifier.weight(1f),
            dock = {
                MorphingDock(
                    backdrop = glassBackdrop,
                    state = dock,
                    current = current,
                    onHubTap = ::onHubTap,
                    onHome = ::goHome,
                    onBack = ::goBack,
                )
            },
            panel = {
                ModulePanel(
                    backdrop = glassBackdrop,
                    state = dock,
                    current = current,
                    onSelect = ::navigateTo,
                    onDismiss = { dock = dock.copy(panelOpen = false) },
                )
            },
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.OVERVIEW,
                modifier = Modifier.padding(bottom = 84.dp),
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
                    GroupsScreen(viewModel { GroupsViewModel(GroupsRepository(), ContactsRepository()) })
                }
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
}
