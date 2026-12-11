package com.ezfinance.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.ui.feature.auth.AuthGuard
import com.ezfinance.app.ui.feature.auth.AuthScreen
import com.ezfinance.app.ui.navigation.AppNavHost
import com.ezfinance.app.ui.navigation.DeepLinkHolder
import com.ezfinance.app.ui.theme.EZFinanceTheme
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.ThemeStore

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        render(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        render(intent)
    }

    private fun render(intent: Intent) {
        SupabaseProvider.handleDeeplink(intent)
        DeepLinkHolder.offer(intent.dataString)
        if (intent.getBooleanExtra(com.ezfinance.app.data.capture.ShareActivity.EXTRA_OPEN_INBOX, false)) {
            DeepLinkHolder.offer("ezfinance://inbox")
        }
        val isResetLink = intent.data?.scheme == "ezfinance" &&
            intent.data?.host == "auth" &&
            intent.data?.path == "/reset"

        setContent {
            val context = this@MainActivity
            val themeStore = remember { ThemeStore(context) }
            val preferences by themeStore.preferences.collectAsState(ThemePreferences())

            EZFinanceTheme(preferences = preferences) {
                AuthGuard(initialScreen = if (isResetLink) AuthScreen.RESET else AuthScreen.SIGN_IN) {
                    AppNavHost()
                }
            }
        }
    }
}
