package com.ezfinance.app

import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.ui.feature.auth.AuthGuard
import com.ezfinance.app.ui.feature.auth.AuthScreen
import com.ezfinance.app.ui.navigation.AppNavHost
import com.ezfinance.app.ui.navigation.DeepLinkHolder
import com.ezfinance.app.ui.theme.EZFinanceTheme
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.ThemeStore
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Register Munim gesture exclusions before the first frame wherever possible:
        // read the persisted edge settings synchronously (fast, cached DataStore read).
        val initialPrefs = runCatching {
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                ThemeStore(applicationContext).preferences.first()
            }
        }.getOrDefault(ThemePreferences())
        latestMunimPrefs = initialPrefs
        updateMunimGestureExclusions(initialPrefs)
        // Munim edge strips own their corner zones: exclude exactly those rects
        // from system gesture dispatch so the pull gesture wins there (and only
        // there). Rects follow the user's Munim edge settings live.
        lifecycleScope.launch {
            ThemeStore(applicationContext).preferences.collect { prefs ->
                latestMunimPrefs = prefs
                updateMunimGestureExclusions(prefs)
            }
        }
        render(intent)
    }

    private var latestMunimPrefs: ThemePreferences? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        latestMunimPrefs?.let { updateMunimGestureExclusions(it) }
    }

    override fun onResume() {
        super.onResume()
        latestMunimPrefs?.let { updateMunimGestureExclusions(it) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) latestMunimPrefs?.let { updateMunimGestureExclusions(it) }
    }

    private fun updateMunimGestureExclusions(prefs: ThemePreferences) {
        val decor = window.decorView
        decor.post {
            val density = resources.displayMetrics.density
            val stripWidthPx = (maxOf(12f, prefs.munimEdgeThicknessDp) * density).toInt()
            val stripHeightPx = (prefs.munimEdgeHeightDp * density).toInt()
            val navBottom = decor.rootWindowInsets
                ?.getInsets(WindowInsets.Type.navigationBars())?.bottom ?: 0
            val bottomY = decor.height - navBottom - (12f * density).toInt()
            val topY = (bottomY - stripHeightPx).coerceAtLeast(0)
            val rects = mutableListOf<Rect>()
            if (prefs.munimEdgeLeftEnabled) {
                rects += Rect(0, topY, stripWidthPx, bottomY)
            }
            if (prefs.munimEdgeRightEnabled) {
                rects += Rect(decor.width - stripWidthPx, topY, decor.width, bottomY)
            }
            decor.setSystemGestureExclusionRects(rects)
            window.setSystemGestureExclusionRects(rects)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        render(intent)
    }

    // setContent must run exactly once: calling it again on every onNewIntent
    // (launcher relaunch from Recents/Home) recreated the NavHost, losing the
    // back stack and forcing every screen to reload from scratch.
    private var contentRendered = false
    private val authScreenState = mutableStateOf(AuthScreen.SIGN_IN)

    private fun render(intent: Intent) {
        SupabaseProvider.handleDeeplink(intent)
        DeepLinkHolder.offer(intent.dataString)
        if (intent.getBooleanExtra(com.ezfinance.app.data.capture.ShareActivity.EXTRA_OPEN_INBOX, false)) {
            DeepLinkHolder.offer("ezfinance://inbox")
        }
        val isResetLink = intent.data?.scheme == "ezfinance" &&
            intent.data?.host == "auth" &&
            intent.data?.path == "/reset"
        if (isResetLink) {
            authScreenState.value = AuthScreen.RESET
        }
        if (contentRendered) return
        contentRendered = true

        setContent {
            val context = this@MainActivity
            val themeStore = remember { ThemeStore(context) }
            val preferences by themeStore.preferences.collectAsState(ThemePreferences())
            val authScreen by authScreenState

            EZFinanceTheme(preferences = preferences) {
                AuthGuard(initialScreen = authScreen) {
                    AppNavHost()
                }
            }
        }
    }
}
