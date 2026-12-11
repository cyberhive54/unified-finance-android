package com.ezfinance.app.ui.feature.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSkeleton
import kotlinx.coroutines.launch

/**
 * Group-expense review sheet for voice splits (plan §1.4): prefilled from the
 * parser, group picker shown when no unique group matched, equal split on save
 * through [GroupsRepository.createExpense]. Nothing writes until Save.
 */
@Composable
fun GroupExpenseSheet(
    parse: VoiceParse,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
    modifier: Modifier = Modifier,
    repository: GroupsRepository = GroupsRepository(),
) {
    var groups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedGroupId by remember { mutableStateOf(parse.groupId) }
    var title by remember { mutableStateOf(parse.merchant ?: parse.note ?: "Expense") }
    var amount by remember {
        mutableStateOf(
            parse.amount?.let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }.orEmpty(),
        )
    }
    var date by remember { mutableStateOf(parse.date.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val loaded = repository.load().getOrDefault(emptyList())
        groups = loaded
        if (selectedGroupId == null) selectedGroupId = loaded.firstOrNull()?.id
        loading = false
    }

    val selectedGroup = groups.firstOrNull { it.id == selectedGroupId }
    val memberIds = selectedGroup?.memberNets?.map { it.memberId }?.distinct().orEmpty()

    Column(
        modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Group expense",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (loading) {
            EZSkeleton(rows = 2)
        } else if (groups.isEmpty()) {
            Text(
                "No groups yet. Create a group first, then voice-split into it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            if (parse.groupId == null) {
                Text(
                    "Pick a group",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EZPillRow(
                    options = groups,
                    selected = selectedGroup ?: groups.first(),
                    onSelect = { selectedGroupId = it.id },
                    label = { it.name },
                )
            } else {
                Text(
                    selectedGroup?.name.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            EZField("Title", title, { title = it; error = null })
            EZField("Amount", amount, { amount = it; error = null })
            EZField("Date (YYYY-MM-DD)", date, { date = it; error = null })
            Text(
                "Split equally with ${memberIds.size} member(s).",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            error?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            }
            EZButton(
                if (saving) "Saving…" else "Save expense",
                onClick = {
                    val value = amount.toDoubleOrNull()
                    val group = selectedGroup
                    when {
                        group == null -> error = "Choose a group first."
                        title.isBlank() -> error = "Title is required."
                        value == null || value <= 0 -> error = "Enter an amount greater than zero."
                        date.isBlank() -> error = "Enter a date."
                        else -> {
                            saving = true
                            scope.launch {
                                repository.createExpense(
                                    groupId = group.id,
                                    title = title,
                                    amount = value,
                                    currency = group.currency,
                                    date = date,
                                    memberIds = memberIds,
                                ).fold(
                                    onSuccess = { id ->
                                        saving = false
                                        onSaved(group.id)
                                    },
                                    onFailure = { e ->
                                        saving = false
                                        error = e.message ?: "Could not save this expense"
                                    },
                                )
                            }
                        }
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}
