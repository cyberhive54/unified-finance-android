package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.repository.validatePriorityName
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.common.EZField

/** Priorities sub-screen (step 35): rank-ordered list, inline add, rename/delete. */
@Composable
fun PrioritiesSettingsScreen(viewModel: TaxonomyViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    var newName by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<PriorityRow?>(null) }

    SettingsList(modifier) {
        state.error?.let { message ->
            item {
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
            }
        }
        item {
            SettingsInsetCard(modifier = Modifier.fillMaxWidth()) {
                EZField("New priority", newName, { newName = it })
                Spacer(Modifier.height(10.dp))
                EZButton(
                    "Add custom priority",
                    onClick = {
                        viewModel.addPriority(newName)
                        newName = ""
                    },
                )
            }
        }
        item {
            if (state.isLoading) {
                Text(
                    "Loading priorities…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (state.priorities.isEmpty()) {
                Text(
                    "No priorities yet. Add your first one above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SettingsCardGroup {
                    state.priorities.forEachIndexed { index, priority ->
                        if (index > 0) SettingsDivider()
                        SettingsNavRow(
                            title = priority.name,
                            subtitle = "Rank ${priority.rank}",
                            tile = { SettingsTextTile(profileInitials(priority.name)) },
                            onClick = { editing = priority },
                        )
                    }
                }
            }
        }
        item {
            SettingsFootnote("Priorities order your goals. Built-in priorities are created automatically on first visit.")
        }
    }

    editing?.let { priority ->
        var name by remember(priority.id) { mutableStateOf(priority.name) }
        var error by remember(priority.id) { mutableStateOf<String?>(null) }
        var confirmDelete by remember(priority.id) { mutableStateOf(false) }
        val sound = rememberFeedbackSound()
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(priority.name) },
            text = {
                Column {
                    EZField("Name", name, { name = it; error = null }, error = error)
                    if (confirmDelete) {
                        Text(
                            "Delete this priority? Goals using it will keep working.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                if (confirmDelete) {
                    TextButton(
                        onClick = {
                            viewModel.deletePriority(priority.id)
                            editing = null
                        },
                    ) { Text("Delete priority", color = MaterialTheme.colorScheme.error) }
                } else {
                    TextButton(
                        onClick = {
                            val problem = validatePriorityName(name)
                            if (problem != null) {
                                error = problem
                                sound(FeedbackSound.Error)
                            } else {
                                viewModel.renamePriority(priority.id, name.trim())
                                editing = null
                            }
                        },
                    ) { Text("Save") }
                }
            },
            dismissButton = {
                if (!confirmDelete) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            },
        )
    }
}
