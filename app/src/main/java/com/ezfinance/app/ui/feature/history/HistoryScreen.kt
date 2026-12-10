package com.ezfinance.app.ui.feature.history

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
 * Phase 1 stub for the Dashboard → History pill (plan §4): the full activity
 * audit feed lands in Phase 2. The bell (Notifications) is "new for me";
 * History is "everything that happened".
 */
@Composable
fun HistoryScreen(modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)
    LazyColumn(modifier.fillMaxSize().padding(16.dp), state = listState) {
        item {
            Text(
                "No history to show yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
