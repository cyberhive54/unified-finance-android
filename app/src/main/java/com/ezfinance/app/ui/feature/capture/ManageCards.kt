package com.ezfinance.app.ui.feature.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.capture.ManageKind
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.GoalInput
import com.ezfinance.app.data.repository.BudgetInput
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.GoalItem
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.TaxonomyRepository
import com.ezfinance.app.data.repository.isSeededCategory
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.GlassButton
import com.ezfinance.app.ui.common.GlassButtonKind
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/**
 * Manage surfaces inside the fused QuickAdd sheet (Categories / Priorities /
 * Budgets / Goals create+edit), with the same fields as the real settings and
 * module screens. Every save goes through the ordinary repositories — the
 * same validators and paths as the standalone screens.
 */
@Composable
fun ManageView(kind: ManageKind, onClose: () -> Unit) {
    when (kind) {
        ManageKind.CATEGORIES -> CategoriesManage(onClose)
        ManageKind.PRIORITIES -> PrioritiesManage(onClose)
        ManageKind.BUDGETS -> BudgetsManage(onClose)
        ManageKind.GOALS -> GoalsManage(onClose)
    }
}

@Composable
private fun ManageHead(title: String, sub: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to menu")
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(6.dp))
}

private fun initialsOf(name: String): String =
    name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" }

@Composable
private fun ManageRow(
    title: String,
    sub: String,
    chip: String? = null,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(initialsOf(title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            trailing?.invoke()
        }
        if (chip != null) {
            Text(
                chip,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PercentBar(pct: Double) {
    val frac = (if (pct <= 1.0) pct * 100 else pct).coerceIn(0.0, 100.0)
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            Modifier
                .fillMaxWidth(frac.toFloat() / 100f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

private fun fmtMoney(value: Double): String {
    val grouped = String.format(Locale("en", "IN"), "%,.0f", value)
    return "₹$grouped"
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/* ---------------- Categories ---------------- */

@Composable
private fun CategoriesManage(onClose: () -> Unit) {
    val repo = remember { TaxonomyRepository() }
    var kind by remember { mutableStateOf("expense") }
    var items by remember { mutableStateOf<List<CategoryRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(kind) {
        loading = true
        items = repo.loadCategories(kind).getOrDefault(emptyList())
        loading = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ManageHead("Categories", "Expense / income names for entries", onClose)
        EZSegmentedSelector(
            options = listOf("expense", "income"),
            selected = kind,
            onSelect = { kind = it; editId = null; name = ""; error = null; confirmDelete = false },
            label = { if (it == "expense") "Expense" else "Income" },
        )
        if (loading) {
            EZSkeleton(rows = 2)
        } else if (items.isEmpty()) {
            Text("No $kind categories yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            items.forEach { category ->
                ManageRow(
                    title = category.name,
                    sub = category.kind.replaceFirstChar { it.uppercase() },
                    chip = if (isSeededCategory(category.name)) "Default" else null,
                    onClick = { editId = category.id; name = category.name; error = null; confirmDelete = false },
                )
            }
        }
        EZField(if (editId != null) "Name" else "New category name", name, { name = it; error = null })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium) }
        saved?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
        if (editId != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EZButton(
                    "Save",
                    onClick = {
                        scope.launch {
                            repo.renameCategory(editId!!, name).fold(
                                onSuccess = {
                                    items = repo.loadCategories(kind).getOrDefault(items)
                                    editId = null; name = ""; saved = "Category saved"
                                },
                                onFailure = { e -> error = e.message ?: "Could not save this category" },
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                GlassButton(
                    if (confirmDelete) "Tap again to delete" else "Delete category",
                    onClick = {
                        if (!confirmDelete) {
                            confirmDelete = true
                        } else {
                            scope.launch {
                                repo.deleteCategory(editId!!).fold(
                                    onSuccess = {
                                        items = repo.loadCategories(kind).getOrDefault(items)
                                        editId = null; name = ""; confirmDelete = false; saved = "Category deleted"
                                    },
                                    onFailure = { e -> error = e.message ?: "Could not delete this category" },
                                )
                            }
                        }
                    },
                    kind = GlassButtonKind.Secondary,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            EZButton(
                "Add category",
                onClick = {
                    scope.launch {
                        repo.addCategory(name, kind).fold(
                            onSuccess = {
                                items = repo.loadCategories(kind).getOrDefault(items)
                                name = ""; saved = "Category added"
                            },
                            onFailure = { e -> error = e.message ?: "Could not add this category" },
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            "Categories are managed only here. Names are limited to 50 characters; seeded categories are marked Default.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
    }
}

/* ---------------- Priorities ---------------- */

@Composable
private fun PrioritiesManage(onClose: () -> Unit) {
    val repo = remember { TaxonomyRepository() }
    var items by remember { mutableStateOf<List<com.ezfinance.app.data.model.PriorityRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        items = repo.loadPriorities().getOrDefault(emptyList())
        loading = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ManageHead("Priorities", "Rank-ordered · tap a row to rename", onClose)
        if (loading) {
            EZSkeleton(rows = 2)
        } else if (items.isEmpty()) {
            Text("No priorities yet. Add your first one above.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            items.forEach { priority ->
                ManageRow(
                    title = priority.name,
                    sub = "Rank ${priority.rank}",
                    onClick = { editId = priority.id; name = priority.name; error = null; confirmDelete = false },
                )
            }
        }
        EZField(if (editId != null) "Name" else "New priority", name, { name = it; error = null })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium) }
        saved?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
        if (editId != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EZButton(
                    "Save",
                    onClick = {
                        scope.launch {
                            repo.renamePriority(editId!!, name).fold(
                                onSuccess = {
                                    items = repo.loadPriorities().getOrDefault(items)
                                    editId = null; name = ""; saved = "Priority saved"
                                },
                                onFailure = { e -> error = e.message ?: "Could not save this priority" },
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                GlassButton(
                    if (confirmDelete) "Tap again to delete" else "Delete priority",
                    onClick = {
                        if (!confirmDelete) {
                            confirmDelete = true
                        } else {
                            scope.launch {
                                repo.deletePriority(editId!!).fold(
                                    onSuccess = {
                                        items = repo.loadPriorities().getOrDefault(items)
                                        editId = null; name = ""; confirmDelete = false; saved = "Priority deleted"
                                    },
                                    onFailure = { e -> error = e.message ?: "Could not delete this priority" },
                                )
                            }
                        }
                    },
                    kind = GlassButtonKind.Secondary,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            EZButton(
                "Add custom priority",
                onClick = {
                    scope.launch {
                        repo.addPriority(name).fold(
                            onSuccess = {
                                items = repo.loadPriorities().getOrDefault(items)
                                name = ""; saved = "Priority added"
                            },
                            onFailure = { e -> error = e.message ?: "Could not add this priority" },
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            "Priorities order your goals. Built-in priorities are created automatically on first visit.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
    }
}

/* ---------------- Budgets ---------------- */

@Composable
private fun BudgetsManage(onClose: () -> Unit) {
    val repo = remember { BudgetRepository() }
    val taxonomy = remember { TaxonomyRepository() }
    var items by remember { mutableStateOf<List<com.ezfinance.app.data.repository.BudgetItem>>(emptyList()) }
    var allCategories by remember { mutableStateOf<List<CategoryRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("INR") }
    var period by remember { mutableStateOf("monthly") }
    var startDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var endDate by remember { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
    var categoryId by remember { mutableStateOf<String?>(null) }
    var parentId by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    var rollover by remember { mutableStateOf(false) }
    var recurring by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        items = repo.load().getOrNull()?.active ?: emptyList()
    }

    LaunchedEffect(Unit) {
        reload()
        allCategories = taxonomy.loadCategories("expense").getOrDefault(emptyList()) +
            taxonomy.loadCategories("income").getOrDefault(emptyList())
        loading = false
    }

    fun resetForm() {
        name = ""; amount = ""; currency = "INR"; period = "monthly"
        startDate = LocalDate.now().toString(); endDate = LocalDate.now().plusMonths(1).toString()
        categoryId = null; parentId = null; notes = ""; rollover = false; recurring = false
        editId = null; confirmDelete = false; error = null
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ManageHead(if (editId != null) "Edit budget" else "Budgets", "Spending limits by period", onClose)
        if (loading) {
            EZSkeleton(rows = 2)
        } else if (items.isEmpty()) {
            Text("No budgets yet. Set your first one below.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            items.forEach { item ->
                val b = item.budget
                ManageRow(
                    title = b.name,
                    sub = "${b.period.replaceFirstChar { it.uppercase() }} · ${fmtMoney(item.spent)} of ${fmtMoney(b.amount)} spent",
                    onClick = {
                        editId = b.id; name = b.name
                        amount = if (b.amount % 1.0 == 0.0) b.amount.toLong().toString() else b.amount.toString()
                        currency = b.currency; period = b.period
                        startDate = b.startDate ?: startDate; endDate = b.endDate ?: endDate
                        categoryId = b.categoryId; parentId = b.parentId; notes = b.notes.orEmpty()
                        rollover = b.rollover; recurring = b.recurring
                        error = null; confirmDelete = false
                    },
                ) {
                    Spacer(Modifier.height(6.dp))
                    PercentBar(item.percent)
                }
            }
        }
        EZField("Name", name, { name = it; error = null }, error = error)
        EZField("Amount", amount, { amount = it; error = null }, error = error)
        Text("Currency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        EZPillRow(
            options = listOf("INR", "USD", "EUR"),
            selected = currency,
            onSelect = { currency = it },
            label = { it },
        )
        Text("Period", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        EZPillRow(
            options = listOf("weekly", "monthly", "yearly", "custom"),
            selected = period,
            onSelect = { period = it },
            label = { it.replaceFirstChar { c -> c.uppercaseChar() } },
        )
        if (period == "custom") {
            EZField("Start date (YYYY-MM-DD)", startDate, { startDate = it })
            EZField("End date (YYYY-MM-DD)", endDate, { endDate = it })
        }
        Text("Category (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        EZPillRow(
            options = listOf("None") + allCategories.map { it.name },
            selected = allCategories.firstOrNull { it.id == categoryId }?.name ?: "None",
            onSelect = { label -> categoryId = allCategories.firstOrNull { it.name == label }?.id },
            label = { it },
        )
        Text("Parent budget (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val parentOptions = items.map { it.budget }
        EZPillRow(
            options = listOf("None") + parentOptions.filter { it.id != editId }.map { it.name },
            selected = parentOptions.firstOrNull { it.id == parentId }?.name ?: "None",
            onSelect = { label -> parentId = parentOptions.firstOrNull { it.name == label && it.id != editId }?.id },
            label = { it },
        )
        EZField("Notes (optional)", notes, { notes = it })
        SwitchRow("Rollover", rollover) { rollover = it }
        SwitchRow("Recurring (label only)", recurring) { recurring = it }
        saved?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
        EZButton(
            if (busy) "Saving…" else if (editId != null) "Save budget" else "Set budget",
            onClick = {
                val amt = amount.toDoubleOrNull()
                if (name.isBlank() || amt == null || amt <= 0) {
                    error = "Name and an amount greater than zero are required."
                    return@EZButton
                }
                busy = true
                scope.launch {
                    val input = BudgetInput(
                        name = name.trim(),
                        amount = amt,
                        currency = currency,
                        period = period,
                        startDate = if (period == "custom") startDate.takeIf { it.isNotBlank() } else null,
                        endDate = if (period == "custom") endDate.takeIf { it.isNotBlank() } else null,
                        categoryId = categoryId,
                        parentId = parentId,
                        rollover = rollover,
                        recurring = recurring,
                        notes = notes.takeIf { it.isNotBlank() },
                    )
                    val result = if (editId != null) repo.update(editId!!, input) else repo.create(input)
                    busy = false
                    result.fold(
                        onSuccess = {
                            saved = if (editId != null) "Budget saved" else "Budget set"
                            resetForm()
                            reload()
                        },
                        onFailure = { e -> error = e.message ?: "Could not save this budget" },
                    )
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (editId != null) {
            GlassButton(
                if (confirmDelete) "Tap again to delete" else "Delete budget",
                onClick = {
                    if (!confirmDelete) {
                        confirmDelete = true
                    } else {
                        busy = true
                        scope.launch {
                            repo.softDelete(editId!!).fold(
                                onSuccess = {
                                    busy = false
                                    saved = "Budget deleted"
                                    resetForm()
                                    reload()
                                },
                                onFailure = { e -> busy = false; error = e.message ?: "Could not delete this budget" },
                            )
                        }
                    }
                },
                kind = GlassButtonKind.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

/* ---------------- Goals ---------------- */

@Composable
private fun GoalsManage(onClose: () -> Unit) {
    val repo = remember { GoalsRepository() }
    var items by remember { mutableStateOf<List<GoalItem>>(emptyList()) }
    var priorities by remember { mutableStateOf<List<com.ezfinance.app.data.model.PriorityRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("INR") }
    var startDate by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf(LocalDate.now().plusYears(1).toString()) }
    var priorityId by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        repo.load().getOrNull()?.let { snap ->
            items = snap.goals
            priorities = snap.priorities
        }
    }

    LaunchedEffect(Unit) {
        reload()
        loading = false
    }

    fun resetForm() {
        name = ""; target = ""; currency = "INR"; startDate = ""
        deadline = LocalDate.now().plusYears(1).toString()
        priorityId = null; notes = ""; color = ""; icon = ""
        editId = null; confirmDelete = false; error = null
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ManageHead(if (editId != null) "Edit goal" else "Goals", "Targets you save toward", onClose)
        if (loading) {
            EZSkeleton(rows = 2)
        } else if (items.isEmpty()) {
            Text("No goals yet. Create your first one below.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            items.forEach { item ->
                val g = item.goal
                ManageRow(
                    title = g.name,
                    sub = "${fmtMoney(g.currentAmount)} of ${fmtMoney(g.targetAmount)} · ${item.percent.toInt()}%${g.endDate?.let { " · due $it" } ?: ""}",
                    onClick = {
                        editId = g.id; name = g.name
                        target = if (g.targetAmount % 1.0 == 0.0) g.targetAmount.toLong().toString() else g.targetAmount.toString()
                        currency = g.currency
                        startDate = g.startDate.orEmpty()
                        deadline = g.endDate.orEmpty()
                        priorityId = g.priorityId
                        notes = g.notes.orEmpty()
                        color = item.appearance.color.orEmpty()
                        icon = item.appearance.icon.orEmpty()
                        error = null; confirmDelete = false
                    },
                ) {
                    Spacer(Modifier.height(6.dp))
                    PercentBar(item.percent)
                }
            }
        }
        EZField("Name", name, { name = it; error = null }, error = error)
        EZField("Target amount", target, { target = it; error = null }, error = error)
        Text("Currency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        EZPillRow(
            options = listOf("INR", "USD", "EUR"),
            selected = currency,
            onSelect = { currency = it },
            label = { it },
        )
        EZField("Start date (YYYY-MM-DD, optional)", startDate, { startDate = it })
        EZField("Deadline (YYYY-MM-DD)", deadline, { deadline = it })
        Text("Priority (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        EZPillRow(
            options = listOf("None") + priorities.map { it.name },
            selected = priorities.firstOrNull { it.id == priorityId }?.name ?: "None",
            onSelect = { label -> priorityId = priorities.firstOrNull { it.name == label }?.id },
            label = { it },
        )
        EZField("Notes (optional)", notes, { notes = it })
        EZField("Color (optional hex)", color, { color = it })
        EZField("Icon name (optional)", icon, { icon = it })
        saved?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
        EZButton(
            if (busy) "Saving…" else if (editId != null) "Save goal" else "Set goal",
            onClick = {
                val amt = target.toDoubleOrNull()
                if (name.isBlank() || amt == null || amt <= 0) {
                    error = "Name and a target amount greater than zero are required."
                    return@EZButton
                }
                busy = true
                scope.launch {
                    val input = GoalInput(
                        name = name.trim(),
                        targetAmount = amt,
                        currency = currency,
                        startDate = startDate.takeIf { it.isNotBlank() },
                        endDate = deadline.takeIf { it.isNotBlank() },
                        priorityId = priorityId,
                        notes = notes.takeIf { it.isNotBlank() },
                        color = color.takeIf { it.isNotBlank() },
                        icon = icon.takeIf { it.isNotBlank() },
                    )
                    val result = if (editId != null) repo.update(editId!!, input) else repo.create(input)
                    busy = false
                    result.fold(
                        onSuccess = {
                            saved = if (editId != null) "Goal saved" else "Goal set"
                            resetForm()
                            reload()
                        },
                        onFailure = { e -> error = e.message ?: "Could not save this goal" },
                    )
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (editId != null) {
            GlassButton(
                if (confirmDelete) "Tap again to delete" else "Delete goal",
                onClick = {
                    if (!confirmDelete) {
                        confirmDelete = true
                    } else {
                        busy = true
                        scope.launch {
                            repo.softDelete(editId!!).fold(
                                onSuccess = {
                                    busy = false
                                    saved = "Goal deleted"
                                    resetForm()
                                    reload()
                                },
                                onFailure = { e -> busy = false; error = e.message ?: "Could not delete this goal" },
                            )
                        }
                    }
                },
                kind = GlassButtonKind.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}
