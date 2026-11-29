package com.ezfinance.app.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ezfinance.app.R
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.BuildConfig
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.AnalyticsRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.ExportRepository
import com.ezfinance.app.data.repository.HttpSignerBridge
import com.ezfinance.app.data.repository.BillsRepository
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.SessionRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.ReportsRepository
import com.ezfinance.app.data.repository.SettingsRepository
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.feature.accounts.AccountsScreen
import com.ezfinance.app.ui.feature.accounts.AccountsViewModel
import com.ezfinance.app.ui.feature.analytics.AnalyticsScreen
import com.ezfinance.app.ui.feature.contacts.ContactsScreen
import com.ezfinance.app.ui.feature.contacts.ContactsViewModel
import com.ezfinance.app.ui.feature.analytics.AnalyticsViewModel
import com.ezfinance.app.ui.feature.bills.BillsScreen
import com.ezfinance.app.ui.feature.bills.BillsViewModel
import com.ezfinance.app.ui.feature.budget.BudgetScreen
import com.ezfinance.app.ui.feature.budget.BudgetViewModel
import com.ezfinance.app.ui.feature.overview.OverviewScreen
import com.ezfinance.app.ui.feature.groups.GroupsScreen
import com.ezfinance.app.ui.feature.groups.GroupsViewModel
import com.ezfinance.app.ui.feature.goals.GoalsScreen
import com.ezfinance.app.ui.feature.import.ImportScreen
import com.ezfinance.app.ui.feature.import.ImportViewModel
import com.ezfinance.app.ui.feature.ledger.LedgerScreen
import com.ezfinance.app.ui.feature.ledger.LedgerViewModel
import com.ezfinance.app.ui.feature.goals.GoalsViewModel
import com.ezfinance.app.ui.feature.overview.OverviewViewModel
import com.ezfinance.app.ui.feature.reports.ReportsScreen
import com.ezfinance.app.ui.feature.reports.ReportsViewModel
import com.ezfinance.app.ui.feature.settings.SettingsScreen
import com.ezfinance.app.ui.feature.settings.SettingsViewModel
import com.ezfinance.app.ui.theme.ThemeStore
import com.ezfinance.app.ui.feature.transactions.TransactionsScreen
import com.ezfinance.app.ui.feature.transactions.TransactionsViewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private fun signerHosts(): List<String> = BuildConfig.ATTACHMENTS_SIGNER_HOSTS
    .split(',')
    .map { it.trim().lowercase() }
    .filter { it.isNotEmpty() }

private fun iconFor(route: String): ImageVector = when (route) {
    Routes.OVERVIEW -> Icons.Filled.Home
    Routes.TRANSACTIONS -> Icons.AutoMirrored.Filled.List
    Routes.ACCOUNTS -> Icons.Filled.AccountCircle
    Routes.GROUPS -> Icons.Filled.Person
    Routes.SETTINGS -> Icons.Filled.Settings
    else -> Icons.Filled.Home
}

/**
 * The recorded page ground and the glass bar are siblings: the bar samples the
 * page behind it, never a source nested inside itself (which would stop AGSL).
 */
@Composable
private fun GlassAppScaffold(
    modifier: Modifier = Modifier,
    bottomBar: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier.fillMaxSize()) {
        // Paint the theme canvas; otherwise the white Activity window shows
        // through in dark mode while the cards are dark.
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .layerBackdrop(backdrop),
        ) { content() }
        GlassSurface(
            backdrop = backdrop,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(76.dp),
            content = { bottomBar() },
        )
    }
}

@Composable
private fun GlassBottomBar(
    current: String,
    menuOpen: Boolean,
    onSelect: (String) -> Unit,
    onMenu: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Routes.bottomTabs.forEach { route ->
            Pressable(onClick = { onSelect(route) }, modifier = Modifier.weight(1f)) {
                val active = route == current
                val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(iconFor(route), contentDescription = null, tint = color)
                    Text(Routes.label(route), style = MaterialTheme.typography.labelSmall, color = color)
                }
            }
        }
        Pressable(onClick = onMenu, modifier = Modifier.weight(1f)) {
            val color = if (menuOpen || isMenuRoute(current)) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Filled.Menu, contentDescription = "More modules", tint = color)
                Text("Menu", style = MaterialTheme.typography.labelSmall, color = color)
            }
        }
    }
}

/** Modal sheet of the seven slice-2 destinations, reachable from the Menu bottom-bar item. */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION") // rememberBottomSheetState migration tracked for a later slice.
@Composable
private fun MoreModulesSheet(
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("More modules", style = MaterialTheme.typography.titleLarge)
            LazyColumn(Modifier.fillMaxWidth()) {
                items(Routes.menuTabs, key = { it }) { route ->
                    Pressable(onClick = { onSelect(route) }, modifier = Modifier.fillMaxWidth()) {
                        EZCard(Modifier.fillMaxWidth()) {
                            Text(
                                Routes.label(route),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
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

@Composable
private fun ModulePlaceholder(title: String) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text("Module UI arrives in a later task.", style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * One NavHost, one back stack, one glass bottom bar. No document-tab system:
 * that belongs to the web shell, not the phone app.
 */
@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current = backStackEntry?.destination?.route ?: Routes.OVERVIEW
    var showMenu by remember { mutableStateOf(false) }

    fun navigateTo(target: String) {
        if (target == Routes.IMPORT) {
            navController.navigate(Routes.IMPORT)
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

    Column(modifier.fillMaxSize()) {
        BrandBar()
        GlassAppScaffold(
            modifier = Modifier.weight(1f),
            bottomBar = {
                GlassBottomBar(
                    current = current,
                    menuOpen = showMenu,
                    onSelect = ::navigateTo,
                    onMenu = { showMenu = !showMenu },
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
                    ImportScreen(
                        viewModel { ImportViewModel(TransactionsRepository(), LedgerRepository()) },
                    )
                }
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

    if (showMenu) {
        MoreModulesSheet(
            onDismiss = { showMenu = false },
            onSelect = { route ->
                showMenu = false
                navigateTo(route)
            },
        )
    }
}
