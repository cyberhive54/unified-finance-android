package com.ezfinance.app.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ezfinance.app.ui.feature.munim.MunimSettingsSection

/** Munim sub-screen (step 35): the existing BYOK section, unchanged. */
@Composable
fun MunimSettingsScreen(modifier: Modifier = Modifier) {
    SettingsList(modifier) {
        item {
            MunimSettingsSection()
        }
    }
}
