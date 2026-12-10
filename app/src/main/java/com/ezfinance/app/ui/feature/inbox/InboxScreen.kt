package com.ezfinance.app.ui.feature.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.navigation.RegisterScrollChrome

/**
 * Phase 1 placeholder for AutoCapture (plan §3): the Detected/Added/Dismissed
 * selector exists now so the hub chrome is final; parsing, permissions and
 * staging cards arrive in Phase 3. Nothing is detected yet (count 0).
 */
@Composable
fun InboxScreen(modifier: Modifier = Modifier) {
    var tab by remember { mutableStateOf("detected") }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EZPillRow(
            options = listOf("detected", "added", "dismissed"),
            selected = tab,
            onSelect = { tab = it },
            label = { value ->
                when (value) {
                    "detected" -> "Detected"
                    "added" -> "Added"
                    else -> "Dismissed"
                }
            },
            badgeFor = { value -> if (value == "detected") 0 else null },
        )
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            item {
                Text(
                    when (tab) {
                        "detected" -> "Nothing detected yet. AutoCapture (SMS and notification parsing) arrives in a later phase; detected payments will appear here for review before anything is posted."
                        "added" -> "Nothing added from the inbox yet."
                        else -> "Nothing dismissed yet."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
