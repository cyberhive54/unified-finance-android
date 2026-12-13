package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Column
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
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.isSeededCategory
import com.ezfinance.app.data.repository.validateCategoryName
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSegmentedSelector

/** Categories sub-screen (step 35): expense/income lists with add, rename, delete. */
@Composable
fun CategoriesSettingsScreen(viewModel: TaxonomyViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    var editing by remember { mutableStateOf<CategoryRow?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    SettingsList(modifier) {
        item {
            EZSegmentedSelector(
                options = listOf("expense", "income"),
                selected = state.kind,
                onSelect = viewModel::setKind,
                label = { if (it == "expense") "Expense" else "Income" },
            )
        }
        state.error?.let { message ->
            item {
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
            }
        }
        item {
            if (state.isLoading) {
                Text(
                    "Loading categories…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (state.visibleCategories.isEmpty()) {
                Text(
                    "No ${state.kind} categories yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SettingsCardGroup {
                    state.visibleCategories.forEachIndexed { index, category ->
                        if (index > 0) SettingsDivider()
                        SettingsNavRow(
                            title = category.name,
                            subtitle = category.kind.replaceFirstChar { it.uppercase() },
                            tile = { SettingsTextTile(profileInitials(category.name)) },
                            chipText = if (isSeededCategory(category.name)) "Default" else null,
                            onClick = { editing = category },
                        )
                    }
                }
            }
        }
        item {
            EZButton("Add category", onClick = { showAdd = true })
        }
        item {
            SettingsFootnote("Categories are managed only here. Names are limited to 50 characters; seeded categories are marked Default.")
        }
    }

    if (showAdd) {
        CategoryNameDialog(
            title = "Add category",
            initialName = "",
            confirmLabel = "Add category",
            onDismiss = { showAdd = false },
            onConfirm = { name ->
                viewModel.addCategory(name)
                showAdd = false
            },
        )
    }
    editing?.let { category ->
        CategoryNameDialog(
            title = category.name,
            initialName = category.name,
            confirmLabel = "Save",
            onDismiss = { editing = null },
            onConfirm = { name ->
                viewModel.renameCategory(category.id, name)
                editing = null
            },
            onDelete = {
                viewModel.deleteCategory(category.id)
                editing = null
            },
        )
    }
}

@Composable
private fun CategoryNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember(title) { mutableStateOf(initialName) }
    var error by remember(title) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(title) { mutableStateOf(false) }
    val sound = rememberFeedbackSound()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                EZField("Name", name, { name = it; error = null }, error = error)
                if (confirmDelete) {
                    Text(
                        "Delete this category? Existing records keep working; new ones will not offer it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (confirmDelete && onDelete != null) {
                TextButton(onClick = onDelete) {
                    Text("Delete category", color = MaterialTheme.colorScheme.error)
                }
            } else {
                TextButton(
                    onClick = {
                        val problem = validateCategoryName(name)
                        if (problem != null) {
                            error = problem
                            sound(FeedbackSound.Error)
                        } else onConfirm(name.trim())
                    },
                ) { Text(confirmLabel) }
            }
        },
        dismissButton = {
            if (onDelete != null && !confirmDelete) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
