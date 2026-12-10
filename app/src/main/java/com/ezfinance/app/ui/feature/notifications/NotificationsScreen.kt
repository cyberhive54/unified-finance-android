package com.ezfinance.app.ui.feature.notifications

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
 * Phase 1 stub for the bell destination (plan §4): the real unread-first list
 * with mark-all-read lands in Phase 2. Route and chrome exist now so the
 * header is final.
 */
@Composable
fun NotificationsScreen(modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)
    LazyColumn(modifier.fillMaxSize().padding(16.dp), state = listState) {
        item {
            Text(
                "No notifications yet. New activity for you will appear here first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
