package com.ezfinance.app.ui.feature.activity

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.navigation.RegisterScrollChrome

/**
 * Phase 1 stub for Splitee → Activity (plan §4): group-scoped activity lands
 * in Phase 2. Route and selector pill exist now so Splitee chrome is final.
 */
@Composable
fun SpliteeActivityScreen(modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)
    LazyColumn(modifier.fillMaxSize().padding(16.dp), state = listState) {
        item {
            Text(
                "No group activity to show yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
