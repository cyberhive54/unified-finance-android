package com.ezfinance.app.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.SessionRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.SettingsRepository
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.feature.accounts.AccountsScreen
import com.ezfinance.app.ui.feature.accounts.AccountsViewModel
import com.ezfinance.app.ui.feature.overview.OverviewScreen
import com.ezfinance.app.ui.feature.groups.GroupsScreen
import com.ezfinance.app.ui.feature.groups.GroupsViewModel
import com.ezfinance.app.ui.feature.overview.OverviewViewModel
import com.ezfinance.app.ui.feature.settings.SettingsScreen
import com.ezfinance.app.ui.feature.settings.SettingsViewModel
import com.ezfinance.app.ui.theme.ThemeStore
import com.ezfinance.app.ui.feature.transactions.TransactionsScreen
import com.ezfinance.app.ui.feature.transactions.TransactionsViewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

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
private fun GlassBottomBar(current: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Routes.all.forEach { route ->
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

    Column(modifier.fillMaxSize()) {
        BrandBar()
        GlassAppScaffold(
            modifier = Modifier.weight(1f),
            bottomBar = {
                GlassBottomBar(current) { target ->
                    val next = singlePathNavigate(current, target)
                    if (next != current) {
                        navController.navigate(next) {
                            launchSingleTop = true
                            restoreState = true
                            popUpTo(Routes.OVERVIEW) { saveState = true }
                        }
                    }
                }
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
                        onNavigate = { route -> navController.navigate(route) },
                    )
                }
                composable(Routes.TRANSACTIONS) {
                    TransactionsScreen(viewModel { TransactionsViewModel(TransactionsRepository()) })
                }
                composable(Routes.ACCOUNTS) {
                    AccountsScreen(viewModel { AccountsViewModel(AccountsRepository()) })
                }
                composable(Routes.GROUPS) {
                    GroupsScreen(viewModel { GroupsViewModel(GroupsRepository()) })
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
            }
        }
    }
}
