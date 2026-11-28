package com.ezfinance.app.ui.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.GoalLogRow
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.repository.DerivedGoalStatus
import com.ezfinance.app.data.repository.GoalItem
import com.ezfinance.app.data.repository.GoalsSnapshot
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.theme.LocalAppColors

private fun statusLabel(status: DerivedGoalStatus): String = when (status) {
    DerivedGoalStatus.UPCOMING -> "Upcoming"
    DerivedGoalStatus.IN_PROGRESS -> "In progress"
    DerivedGoalStatus.DELAYED -> "Delayed"
    DerivedGoalStatus.COMPLETED -> "Completed"
    DerivedGoalStatus.ARCHIVED -> "Archived"
}

private fun priorityLabel(item: GoalItem, priorities: List<PriorityRow>): String =
    priorities.firstOrNull { it.id == item.goal.priorityId }?.name ?: "No priority"

@Composable
private fun GoalKpiBand(kpis: GoalKpis) {
    EZCard {
        Text("Your goals", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Target", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(kpis.target), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("Saved", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(kpis.saved), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Remaining", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(kpis.remaining), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("Active goals", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(kpis.activeCount.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortControl(state: GoalsUiState, viewModel: GoalsViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val label = GOAL_SORT_OPTIONS.firstOrNull { it.first == state.sort }?.second ?: "Sort"
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Sort goals") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            GOAL_SORT_OPTIONS.forEach { (value, optionLabel) ->
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    onClick = {
                        viewModel.selectSort(value)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun GoalRow(item: GoalItem, priorities: List<PriorityRow>, today: String, onClick: () -> Unit) {
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        EZCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.goal.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (item.paused) {
                    Text("Paused", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                "${statusLabel(item.status)} · ${daysStatus(item.goal, today)} · ${priorityLabel(item, priorities)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { (item.percent / 100.0).coerceIn(0.0, 1.0).toFloat() },
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                color = LocalAppColors.current.accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Text(
                "${money(item.goal.currency, item.goal.currentAmount)} of ${money(item.goal.currency, item.goal.targetAmount)}" +
                    " · ${item.percent.toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}

private fun goalDrawerTargetId(drawer: GoalDrawer): String? = when (drawer) {
    is GoalDrawer.Edit -> drawer.id
    is GoalDrawer.Detail -> drawer.id
    is GoalDrawer.Contribute -> drawer.id
    is GoalDrawer.Action -> drawer.id
    else -> null
}

@Composable
private fun GoalFormDrawer(state: GoalsUiState, viewModel: GoalsViewModel) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(
            if (state.drawer is GoalDrawer.Edit) "Edit goal" else "New goal",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(12.dp))
        EZField("Name", state.name, viewModel::onName, error = state.formError)
        EZField("Target amount", state.target, viewModel::onTarget, error = state.formError)
        EZField("Currency", state.currency, viewModel::onCurrency)
        EZField("Start date (YYYY-MM-DD, optional)", state.startDate, viewModel::onStartDate)
        EZField("Deadline (YYYY-MM-DD)", state.endDate, viewModel::onEndDate, error = state.formError)
        EZField("Priority ID (optional)", state.priorityId, viewModel::onPriorityId)
        EZField("Notes (optional)", state.notes, viewModel::onNotes)
        EZField("Color (optional hex)", state.color, viewModel::onColor)
        EZField("Icon name (optional)", state.icon, viewModel::onIcon)
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        EZButton(if (state.isSaving) "Saving…" else "Save goal", viewModel::save, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
private fun GoalDetailDrawer(
    item: GoalItem,
    logs: List<GoalLogRow>,
    state: GoalsUiState,
    viewModel: GoalsViewModel,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(item.goal.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "${statusLabel(item.status)} · ${daysStatus(item.goal, state.today)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (item.paused) {
            Text("Paused", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Text("Target ${money(item.goal.currency, item.goal.targetAmount)}", style = MaterialTheme.typography.bodyMedium)
        Text("Saved ${money(item.goal.currency, item.goal.currentAmount)}", style = MaterialTheme.typography.bodyMedium)
        Text("Remaining ${money(item.goal.currency, item.goal.targetAmount - item.goal.currentAmount)}", style = MaterialTheme.typography.bodyMedium)
        item.goal.notes?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { viewModel.openContribute(item.goal.id) }, modifier = Modifier.fillMaxWidth()) {
            Text("Add or deduct contribution")
        }
        TextButton(onClick = { viewModel.openEdit(item) }, modifier = Modifier.fillMaxWidth()) { Text("Edit goal") }
        TextButton(onClick = { viewModel.setPaused(item.goal.id, !item.paused) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (item.paused) "Activate" else "Pause")
        }
        TextButton(
            onClick = {
                viewModel.openAction(
                    item.goal.id,
                    if (item.status == DerivedGoalStatus.ARCHIVED) GoalAction.UNARCHIVE else GoalAction.ARCHIVE,
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (item.status == DerivedGoalStatus.ARCHIVED) "Unarchive" else "Archive") }
        TextButton(onClick = { viewModel.openAction(item.goal.id, GoalAction.DELETE) }, modifier = Modifier.fillMaxWidth()) {
            Text("Remove goal")
        }
        Spacer(Modifier.height(8.dp))
        Text("Activity", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        if (logs.isEmpty()) {
            Text("No activity yet.", style = MaterialTheme.typography.bodySmall)
        } else {
            logs.forEach { log ->
                Text(
                    "${log.action.replace('_', ' ')}${log.amount?.let { " · ${money(item.goal.currency, it)}" } ?: ""}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GoalContributionDrawer(state: GoalsUiState, viewModel: GoalsViewModel) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Contribution", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        EZField("Amount", state.contributionAmount, viewModel::onContributionAmount, error = state.formError)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("add" to "Add", "deduct" to "Deduct").forEach { (value, label) ->
                FilterChip(
                    selected = state.contributionMode == value,
                    onClick = { viewModel.onContributionMode(value) },
                    label = { Text(label) },
                )
            }
        }
        EZField("Linked entry ID (optional)", state.linkedEntryId, viewModel::onLinkedEntryId)
        EZField("Entry date (YYYY-MM-DD, optional)", state.linkedDate, viewModel::onLinkedDate)
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        val id = (state.drawer as? GoalDrawer.Contribute)?.id
        EZButton(
            if (state.isSaving) "Saving…" else "Save contribution",
            onClick = { if (id != null) viewModel.contribute(id) },
            enabled = !state.isSaving && id != null,
        )
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
private fun GoalActionDrawer(state: GoalsUiState, viewModel: GoalsViewModel) {
    val action = (state.drawer as? GoalDrawer.Action)?.action
    val title = when (action) {
        GoalAction.ARCHIVE -> "Archive this goal?"
        GoalAction.UNARCHIVE -> "Bring this goal back?"
        GoalAction.DELETE -> "Remove this goal?"
        null -> "Confirm"
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            when (action) {
                GoalAction.DELETE -> "The goal is hidden and its log history is kept. Linked transactions keep their amounts and dates but lose the goal link."
                GoalAction.ARCHIVE -> "Archived goals leave the active list but keep their history. You can restore them later."
                GoalAction.UNARCHIVE -> "The goal returns to the active list with its saved progress unchanged."
                null -> ""
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
        if (action == GoalAction.DELETE) {
            val id = (state.drawer as? GoalDrawer.Action)?.id
            TextButton(
                onClick = { if (id != null) { viewModel.setPaused(id, true); viewModel.closeDrawer() } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Pause instead") }
            TextButton(
                onClick = { if (id != null) viewModel.openAction(id, GoalAction.ARCHIVE) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Archive instead") }
        } else if (action == GoalAction.ARCHIVE) {
            val id = (state.drawer as? GoalDrawer.Action)?.id
            TextButton(
                onClick = { if (id != null) { viewModel.setPaused(id, true); viewModel.closeDrawer() } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Pause instead") }
        }
        EZButton(
            when (action) {
                GoalAction.DELETE -> "Remove goal"
                GoalAction.ARCHIVE -> "Archive goal"
                GoalAction.UNARCHIVE -> "Restore goal"
                null -> "Confirm"
            },
            viewModel::confirmAction,
            enabled = !state.isSaving,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
private fun GoalDrawerSheet(state: GoalsUiState, snapshot: GoalsSnapshot, viewModel: GoalsViewModel) {
    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        val selected = goalDrawerTargetId(state.drawer)?.let { id -> snapshot.goals.firstOrNull { it.goal.id == id } }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            when {
                state.drawer is GoalDrawer.Create -> GoalFormDrawer(state, viewModel)
                state.drawer is GoalDrawer.Edit && selected != null -> GoalFormDrawer(state, viewModel)
                state.drawer is GoalDrawer.Detail && selected != null -> GoalDetailDrawer(
                    selected,
                    snapshot.logs.filter { it.goalId == selected.goal.id },
                    state,
                    viewModel,
                )
                state.drawer is GoalDrawer.Contribute && selected != null -> GoalContributionDrawer(state, viewModel)
                state.drawer is GoalDrawer.Action -> GoalActionDrawer(state, viewModel)
                else -> Unit
            }
        }
    }
}

@Composable
fun GoalsScreen(viewModel: GoalsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Goals",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::openCreate) { Text("New goal") }
        }

        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> {
                Text("Your goals could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Try again", viewModel::load)
            }
            else -> {
                val snapshot = state.snapshot!!
                GoalKpiBand(goalKpis(snapshot.goals))
                SortControl(state, viewModel)
                val sorted = sortGoals(snapshot.goals.map { it.goal }, state.sort, snapshot.priorities)
                val byId = snapshot.goals.associateBy { it.goal.id }
                val sections = goalSections(sorted.mapNotNull { byId[it.id] })
                if (snapshot.goals.isEmpty()) {
                    Text(
                        "No goals yet. Set a target and a deadline to start tracking progress.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    EZButton("Create a goal", viewModel::openCreate)
                } else {
                    LazyColumn(Modifier.fillMaxSize().weight(1f)) {
                        listOf(GoalSection.ACTIVE, GoalSection.COMPLETED, GoalSection.ARCHIVED).forEach { section ->
                            val entries = sections[section].orEmpty()
                            if (entries.isNotEmpty()) {
                                item {
                                    Text(
                                        when (section) {
                                            GoalSection.ACTIVE -> "Active"
                                            GoalSection.COMPLETED -> "Completed"
                                            GoalSection.ARCHIVED -> "Archived"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                                items(entries, key = { it.goal.id }) { entry ->
                                    GoalRow(entry, snapshot.priorities, state.today) { viewModel.openDetail(entry.goal.id) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.drawer != GoalDrawer.None && state.snapshot != null) {
        GoalDrawerSheet(state, state.snapshot!!, viewModel)
    }
}
