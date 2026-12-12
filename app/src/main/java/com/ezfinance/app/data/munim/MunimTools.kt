package com.ezfinance.app.data.munim

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.repository.BudgetInput
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.model.DeletedAtUpdate
import com.ezfinance.app.data.model.GoalInput
import com.ezfinance.app.data.model.MoneySerializer
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.AnalyticsRepository
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.LedgerInput
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.TransactionInput
import com.ezfinance.app.data.repository.TransactionsRepository
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

enum class ToolKind { READ, CREATE, GATED }

data class PendingMunimAction(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val title: String,
    val diffLines: List<String>,
    val beforeText: String,
    val execute: suspend () -> ToolAuto,
)

data class ToolAuto(val resultText: String, val undo: UndoAction? = null, val resultId: String? = null)

data class UndoAction(val kind: String, val targetId: String, val extra: String = "")

sealed interface ToolOutcome {
    data class Auto(val value: ToolAuto) : ToolOutcome
    data class Confirm(val action: PendingMunimAction) : ToolOutcome
    data class Error(val message: String) : ToolOutcome
}

private fun JsonObject.str(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

private fun JsonObject.num(name: String): Double? =
    (this[name] as? JsonPrimitive)?.doubleOrNull

private fun JsonObject.strList(name: String): List<String> =
    (this[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

private fun schema(vararg fields: Pair<String, String>): String =
    fields.joinToString(",", "{\"type\":\"object\",\"properties\":{", "},\"required\":[]}") { (name, type) ->
        "\"$name\":{\"type\":\"$type\"}"
    }

private fun jsonText(block: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): String =
    buildJsonObject(block).toString()

@Serializable
private data class IdRow(val id: String = "")

@Serializable
private data class GroupInsert(
    @SerialName("user_id") val userId: String,
    val name: String,
    @SerialName("default_currency") val defaultCurrency: String,
    @SerialName("member_user_ids") val memberUserIds: List<String>,
)

@Serializable
private data class GroupMemberInsert(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    val role: String = "owner",
)

@Serializable
private data class SplitExpenseInsert(
    @SerialName("group_id") val groupId: String,
    @SerialName("payer_user_id") val payerUserId: String,
    val title: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String,
    val date: String,
    @SerialName("split_rule") val splitRule: String = "equal",
)

@Serializable
private data class SplitShareInsert(
    @SerialName("split_expense_id") val splitExpenseId: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    @Serializable(with = MoneySerializer::class) val shareAmount: Double,
    @Serializable(with = MoneySerializer::class) val paidAmount: Double = 0.0,
    val currency: String,
)

@Serializable
private data class SettlementInsert(
    @SerialName("group_id") val groupId: String,
    @SerialName("from_user_id") val fromUserId: String,
    @SerialName("to_user_id") val toUserId: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String,
    val date: String,
    @SerialName("created_by") val createdBy: String,
    val notes: String? = null,
)

/**
 * Allowlisted Munim tools (plan §5.3). No arbitrary query/SQL/URL. Reads run
 * automatically; EVERY write (create/edit/delete/settle) returns a
 * [PendingMunimAction] that only the human-facing confirmation card can run
 * (review-before-adding, user decision 2026-12-12) — approved writes keep
 * their Undo actions. Amounts are validated by the same repository
 * validators as manual flows.
 */
class MunimToolRegistry(
    private val transactions: TransactionsRepository = TransactionsRepository(),
    private val accounts: AccountsRepository = AccountsRepository(),
    private val analytics: AnalyticsRepository = AnalyticsRepository(),
    private val budgets: BudgetRepository = BudgetRepository(),
    private val goals: GoalsRepository = GoalsRepository(),
    private val contacts: ContactsRepository = ContactsRepository(),
    private val ledger: LedgerRepository = LedgerRepository(),
    private val groups: GroupsRepository = GroupsRepository(),
    private val overview: OverviewRepository = OverviewRepository(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to use Munim")
    },
) {
    val definitions: List<MunimToolDef> = listOf(
        MunimToolDef("search_transactions", "Search personal transactions by text or direction (in/out).", schema("query" to "string", "direction" to "string")),
        MunimToolDef("account_balances", "List accounts with balances.", schema()),
        MunimToolDef("budget_status", "Active budgets with spent/remaining.", schema()),
        MunimToolDef("goal_progress", "Goals with current/target and derived status.", schema()),
        MunimToolDef("group_balances", "Groups with your net and member nets.", schema()),
        MunimToolDef("monthly_summary", "This month income, expenses, net, owed/owe KPIs.", schema()),
        MunimToolDef("list_contacts", "Search contacts by name.", schema("query" to "string")),
        MunimToolDef("add_transaction", "Add a transaction. Requires description, amount, direction (in/out), accountId. Optional date (YYYY-MM-DD), categoryId.", schema("description" to "string", "amount" to "number", "direction" to "string", "accountId" to "string", "date" to "string")),
        MunimToolDef("transfer_money", "Transfer money between two of the user's own accounts as one paired transaction. Requires amount, fromAccountId, toAccountId. Optional description, date.", schema("amount" to "number", "fromAccountId" to "string", "toAccountId" to "string", "description" to "string", "date" to "string", "notes" to "string")),
        MunimToolDef("add_ledger_entry", "Add ledger entry: amount, direction (in=You Gave, out=You Got), optional contactId, description, date.", schema("amount" to "number", "direction" to "string", "contactId" to "string", "description" to "string", "date" to "string")),
        MunimToolDef("create_budget", "Create a budget: name, amount, currency, period (weekly/monthly/yearly/custom).", schema("name" to "string", "amount" to "number", "currency" to "string", "period" to "string")),
        MunimToolDef("create_goal", "Create a goal: name, targetAmount, currency, optional endDate.", schema("name" to "string", "targetAmount" to "number", "currency" to "string", "endDate" to "string")),
        MunimToolDef("contribute_to_goal", "Add or deduct a goal contribution: goalId, amount, mode (add/deduct).", schema("goalId" to "string", "amount" to "number", "mode" to "string")),
        MunimToolDef("create_contact", "Create a contact: name, optional phone/email/type.", schema("name" to "string", "phone" to "string", "email" to "string", "type" to "string")),
        MunimToolDef("create_group", "Create a group with the signed-in user as owner: name, currency.", schema("name" to "string", "currency" to "string")),
        MunimToolDef("add_group_expense", "Add an equal-split group expense: groupId, title, amount, currency, payerUserId (must be the signed-in user or a member id from group_balances), optional memberUserIds to include in the split.", schema("groupId" to "string", "title" to "string", "amount" to "number", "currency" to "string", "payerUserId" to "string", "memberUserIds" to "array")),
        MunimToolDef("add_bill", "Add a bill. Bills need a photo, so this always returns a handoff error.", schema()),
        MunimToolDef("edit_transaction", "Edit a transaction (needs confirmation): id plus description/amount/direction/date/accountId.", schema("id" to "string", "description" to "string", "amount" to "number", "direction" to "string", "date" to "string", "accountId" to "string")),
        MunimToolDef("delete_transaction", "Delete (soft) a transaction by id. Needs confirmation.", schema("id" to "string")),
        MunimToolDef("delete_transactions", "Soft-delete several transactions by ids. Needs confirmation, per-item diff.", schema("ids" to "array")),
        MunimToolDef("delete_ledger_entry", "Delete (soft) a ledger entry by id. Needs confirmation.", schema("id" to "string")),
        MunimToolDef("delete_budget", "Delete (soft) a budget by id. Needs confirmation.", schema("id" to "string")),
        MunimToolDef("delete_goal", "Delete (soft) a goal by id. Needs confirmation.", schema("id" to "string")),
        MunimToolDef("delete_contact", "Delete (soft) a contact by id. Needs confirmation.", schema("id" to "string")),
        MunimToolDef("settle_up", "Record a settlement payment in a group (fromUserId pays toUserId). Needs confirmation.", schema("groupId" to "string", "fromUserId" to "string", "toUserId" to "string", "amount" to "number", "currency" to "string")),
    )

    private val kinds: Map<String, ToolKind> = mapOf(
        "search_transactions" to ToolKind.READ,
        "account_balances" to ToolKind.READ,
        "budget_status" to ToolKind.READ,
        "goal_progress" to ToolKind.READ,
        "group_balances" to ToolKind.READ,
        "monthly_summary" to ToolKind.READ,
        "list_contacts" to ToolKind.READ,
        "add_transaction" to ToolKind.CREATE,
        "transfer_money" to ToolKind.CREATE,
        "add_ledger_entry" to ToolKind.CREATE,
        "create_budget" to ToolKind.CREATE,
        "create_goal" to ToolKind.CREATE,
        "contribute_to_goal" to ToolKind.CREATE,
        "create_contact" to ToolKind.CREATE,
        "create_group" to ToolKind.CREATE,
        "add_group_expense" to ToolKind.CREATE,
        "add_bill" to ToolKind.CREATE,
        "edit_transaction" to ToolKind.GATED,
        "delete_transaction" to ToolKind.GATED,
        "delete_transactions" to ToolKind.GATED,
        "delete_ledger_entry" to ToolKind.GATED,
        "delete_budget" to ToolKind.GATED,
        "delete_goal" to ToolKind.GATED,
        "delete_contact" to ToolKind.GATED,
        "settle_up" to ToolKind.GATED,
    )

    fun kindOf(name: String): ToolKind = kinds[name] ?: ToolKind.GATED

    suspend fun execute(name: String, argsJson: String): ToolOutcome {
        val args = runCatching { Json.parseToJsonElement(argsJson) as? JsonObject }.getOrNull()
            ?: return ToolOutcome.Error("Tool arguments were not a JSON object.")
        return runCatching { dispatch(name, args) }
            .getOrElse { ToolOutcome.Error(it.message ?: "Tool failed") }
    }

    private suspend fun dispatch(name: String, args: JsonObject): ToolOutcome = when (name) {
        // ---------- Reads (auto-run) ----------
        "search_transactions" -> ToolOutcome.Auto(ToolAuto(resultText = run {
            val snap = transactions.load().getOrThrow()
            val query = args.str("query").orEmpty().lowercase()
            val direction = args.str("direction").orEmpty()
            val items = snap.items.filter {
                (query.isEmpty() || it.description.lowercase().contains(query)) &&
                    (direction.isBlank() || it.direction == direction)
            }.take(20)
            jsonText {
                put("count", items.size)
                put("transactions", buildJsonArray {
                    items.forEach { item ->
                        add(buildJsonObject {
                            put("id", item.id); put("description", item.description)
                            put("amount", item.amount); put("currency", item.currency)
                            put("direction", item.direction); put("date", item.date)
                        })
                    }
                })
                put("accounts", buildJsonArray {
                    snap.accounts.forEach { a -> add(buildJsonObject { put("id", a.id); put("name", a.name); put("currency", a.currency) }) }
                })
            }
        }))
        "account_balances" -> ToolOutcome.Auto(ToolAuto(resultText = run {
            val snap = accounts.load().getOrThrow()
            jsonText {
                put("accounts", buildJsonArray {
                    snap.accounts.forEach { a ->
                        add(buildJsonObject {
                            put("id", a.id); put("name", a.name); put("currency", a.currency); put("balance", a.balance)
                        })
                    }
                })
            }
        }))
        "budget_status" -> ToolOutcome.Auto(ToolAuto(resultText = run {
            val snap = budgets.load().getOrThrow()
            jsonText {
                put("active", buildJsonArray {
                    snap.active.forEach { item ->
                        add(buildJsonObject {
                            put("id", item.budget.id); put("name", item.budget.name)
                            put("amount", item.budget.amount); put("currency", item.budget.currency)
                            put("spent", item.spent); put("remaining", item.remaining)
                        })
                    }
                })
            }
        }))
        "goal_progress" -> ToolOutcome.Auto(ToolAuto(resultText = run {
            val snap = goals.load().getOrThrow()
            jsonText {
                put("goals", buildJsonArray {
                    snap.goals.forEach { item ->
                        add(buildJsonObject {
                            put("id", item.goal.id); put("name", item.goal.name)
                            put("current", item.goal.currentAmount); put("target", item.goal.targetAmount)
                            put("currency", item.goal.currency); put("percent", item.percent)
                        })
                    }
                })
            }
        }))
        "group_balances" -> ToolOutcome.Auto(ToolAuto(resultText = run {
            val list = groups.load().getOrThrow()
            jsonText {
                put("groups", buildJsonArray {
                    list.forEach { g ->
                        add(buildJsonObject {
                            put("id", g.id); put("name", g.name); put("currency", g.currency)
                            put("myNet", buildJsonObject { g.myNetByCurrency.forEach { (c, v) -> put(c, v) } })
                            put("suggestions", buildJsonArray {
                                g.suggestions.forEach { d ->
                                    add(buildJsonObject {
                                        put("from", d.fromUserId); put("to", d.toUserId)
                                        put("amount", d.amount); put("currency", d.currency)
                                    })
                                }
                            })
                        })
                    }
                })
            }
        }))
        "monthly_summary" -> ToolOutcome.Auto(ToolAuto(resultText = run {
            val snap = overview.load().getOrThrow()
            jsonText {
                put("balanceByCurrency", buildJsonObject { snap.kpis.balanceByCurrency.forEach { (c, v) -> put(c, v) } })
                put("incomeThisMonth", buildJsonObject { snap.kpis.incomeByCurrency.forEach { (c, v) -> put(c, v) } })
                put("expensesThisMonth", buildJsonObject { snap.kpis.expensesByCurrency.forEach { (c, v) -> put(c, v) } })
                put("owed", buildJsonObject { snap.kpis.owedByCurrency.forEach { (c, v) -> put(c, v) } })
                put("owe", buildJsonObject { snap.kpis.oweByCurrency.forEach { (c, v) -> put(c, v) } })
            }
        }))
        "list_contacts" -> ToolOutcome.Auto(ToolAuto(resultText = run {
            val snap = contacts.load().getOrThrow()
            val query = args.str("query").orEmpty().lowercase()
            val list = snap.contacts.filter {
                query.isEmpty() || it.contact.name.lowercase().contains(query)
            }.take(20)
            jsonText {
                put("contacts", buildJsonArray {
                    list.forEach { s ->
                        add(buildJsonObject {
                            put("id", s.contact.id); put("name", s.contact.name)
                            put("type", s.contact.type); put("phone", s.contact.phone ?: "")
                            put("balance", s.balance); put("currency", s.currency)
                        })
                    }
                })
            }
        }))

        // ---------- Creates (review-gated: nothing writes until the user approves) ----------
        "add_transaction" -> {
            val description = args.str("description") ?: return ToolOutcome.Error("description is required")
            val amount = args.num("amount") ?: return ToolOutcome.Error("amount is required")
            val direction = args.str("direction") ?: return ToolOutcome.Error("direction (in/out) is required")
            val accountId = args.str("accountId") ?: return ToolOutcome.Error("accountId is required — use account_balances/search_transactions to find one")
            val date = args.str("date") ?: LocalDate.now().toString()
            val categoryId = args.str("categoryId")
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name,
                title = if (direction == "in") "Add income" else "Add expense",
                diffLines = buildList {
                    add("Add: $description · $amount · $direction · $date")
                    add("Account: $accountId")
                    categoryId?.let { add("Category: $it") }
                },
                beforeText = "Nothing recorded yet",
                execute = {
                    val created = transactions.create(
                        TransactionInput(description, amount, direction, date, accountId, categoryId),
                    ).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", created.id); put("description", created.description); put("amount", created.amount) },
                        undo = UndoAction("delete_transaction", created.id),
                        resultId = created.id,
                    )
                },
            ))
        }
        "add_ledger_entry" -> {
            val amount = args.num("amount") ?: return ToolOutcome.Error("amount is required")
            val direction = args.str("direction") ?: return ToolOutcome.Error("direction required: in = You Gave, out = You Got")
            val contactId = args.str("contactId")
            val date = args.str("date") ?: LocalDate.now().toString()
            val description = args.str("description").orEmpty()
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Add ledger entry",
                diffLines = buildList {
                    add("Add entry: $amount · $direction · $date")
                    contactId?.let { add("Contact: $it") }
                    if (description.isNotBlank()) add("Description: $description")
                },
                beforeText = "Nothing recorded yet",
                execute = {
                    val created = ledger.create(
                        LedgerInput(amount, direction, contactId, date, description),
                    ).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", created.row.id) },
                        undo = UndoAction("delete_ledger", created.row.id),
                        resultId = created.row.id,
                    )
                },
            ))
        }
        "create_budget" -> {
            val budgetName = args.str("name") ?: return ToolOutcome.Error("name is required")
            val amount = args.num("amount") ?: return ToolOutcome.Error("amount is required")
            val currency = args.str("currency") ?: "INR"
            val period = args.str("period") ?: "monthly"
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Create budget",
                diffLines = listOf("Create: $budgetName · $amount $currency · $period"),
                beforeText = "Nothing recorded yet",
                execute = {
                    val created = budgets.create(BudgetInput(budgetName, amount, currency, period)).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", created.budget.id) },
                        undo = UndoAction("delete_budget", created.budget.id),
                        resultId = created.budget.id,
                    )
                },
            ))
        }
        "create_goal" -> {
            val goalName = args.str("name") ?: return ToolOutcome.Error("name is required")
            val target = args.num("targetAmount") ?: return ToolOutcome.Error("targetAmount is required")
            val currency = args.str("currency") ?: "INR"
            val endDate = args.str("endDate")
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Create goal",
                diffLines = buildList {
                    add("Create: $goalName · target $target $currency")
                    endDate?.let { add("Deadline: $it") }
                },
                beforeText = "Nothing recorded yet",
                execute = {
                    val created = goals.create(GoalInput(goalName, target, currency, endDate)).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", created.goal.id) },
                        undo = UndoAction("delete_goal", created.goal.id),
                        resultId = created.goal.id,
                    )
                },
            ))
        }
        "contribute_to_goal" -> {
            val goalId = args.str("goalId") ?: return ToolOutcome.Error("goalId is required")
            val amount = args.num("amount") ?: return ToolOutcome.Error("amount is required")
            val mode = args.str("mode") ?: "add"
            val goalName = goals.load().getOrThrow().goals.firstOrNull { it.goal.id == goalId }?.goal?.name
                ?: return ToolOutcome.Error("Goal $goalId not found")
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name,
                title = if (mode == "deduct") "Deduct from goal" else "Contribute to goal",
                diffLines = listOf("$mode $amount to '$goalName'"),
                beforeText = "Goal unchanged yet",
                execute = {
                    goals.contribute(goalId, amount, mode).getOrThrow()
                    val reverse = if (mode == "add") "deduct" else "add"
                    ToolAuto(
                        resultText = jsonText { put("goalId", goalId); put("mode", mode); put("amount", amount) },
                        undo = UndoAction("contribute_reverse", goalId, "$reverse:$amount"),
                        resultId = goalId,
                    )
                },
            ))
        }
        "create_contact" -> {
            val contactName = args.str("name") ?: return ToolOutcome.Error("name is required")
            val type = args.str("type") ?: "other"
            val phone = args.str("phone")
            val email = args.str("email")
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Create contact",
                diffLines = buildList {
                    add("Create: $contactName · $type")
                    phone?.let { add("Phone: $it") }
                    email?.let { add("Email: $it") }
                },
                beforeText = "Nothing recorded yet",
                execute = {
                    val created = contacts.create(ContactInput(contactName, type, phone, email)).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", created.contact.id) },
                        undo = UndoAction("delete_contact", created.contact.id),
                        resultId = created.contact.id,
                    )
                },
            ))
        }
        "create_group" -> {
            val groupName = args.str("name") ?: return ToolOutcome.Error("name is required")
            val currency = args.str("currency") ?: "INR"
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Create group",
                diffLines = listOf("Create: $groupName · $currency", "You will be the owner."),
                beforeText = "Nothing recorded yet",
                execute = {
                    val userId = userIdProvider()
                    val row = SupabaseProvider.client.postgrest["groups"]
                        .insert(GroupInsert(userId, groupName, currency, listOf(userId)))
                        .decodeSingle<IdRow>()
                    SupabaseProvider.client.postgrest["group_members"].insert(GroupMemberInsert(row.id, userId))
                    ToolAuto(
                        resultText = jsonText { put("id", row.id); put("name", groupName) },
                        undo = UndoAction("delete_group", row.id),
                        resultId = row.id,
                    )
                },
            ))
        }
        "add_group_expense" -> confirmGroupExpense(args)
        "transfer_money" -> {
            val amount = args.num("amount") ?: return ToolOutcome.Error("amount is required")
            val fromId = args.str("fromAccountId") ?: return ToolOutcome.Error("fromAccountId is required — use account_balances to find accounts")
            val toId = args.str("toAccountId") ?: return ToolOutcome.Error("toAccountId is required — use account_balances to find accounts")
            if (fromId == toId) return ToolOutcome.Error("fromAccountId and toAccountId must differ")
            val date = args.str("date") ?: LocalDate.now().toString()
            val description = args.str("description") ?: "Transfer"
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Transfer money",
                diffLines = listOf("Transfer $amount: $fromId → $toId · $date"),
                beforeText = "No transfer recorded yet",
                execute = {
                    val ids = transactions.createTransfer(
                        com.ezfinance.app.data.repository.TransferInput(amount, fromId, toId, date, description, args.str("notes")),
                    ).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", ids.first()); put("pairId", ids.last()); put("amount", amount) },
                        undo = UndoAction("delete_transfer", ids.joinToString(",")),
                        resultId = ids.first(),
                    )
                },
            ))
        }
        "add_bill" -> ToolOutcome.Error(
            "Bills need a photo. Ask the user to add the bill from the Ledger → Bills screen instead.",
        )

        // ---------- Gated writes (confirmation required) ----------
        "edit_transaction" -> {
            val id = args.str("id") ?: return ToolOutcome.Error("id is required")
            val snap = transactions.load().getOrThrow()
            val current = snap.items.firstOrNull { it.id == id }
                ?: return ToolOutcome.Error("Transaction $id not found")
            val description = args.str("description") ?: current.description
            val amount = args.num("amount") ?: current.amount
            val direction = args.str("direction") ?: current.direction
            val date = args.str("date") ?: current.date
            val accountId = args.str("accountId") ?: current.accountId ?: return ToolOutcome.Error("accountId is required")
            val before = "${current.description} · ${current.amount} ${current.currency} · ${current.direction} · ${current.date}"
            val after = "$description · $amount · $direction · $date"
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Edit transaction",
                diffLines = listOf("Before: $before", "After: $after"),
                beforeText = before,
                execute = {
                    transactions.update(id, TransactionInput(description, amount, direction, date, accountId, current.categoryId)).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", id); put("updated", true) },
                        undo = UndoAction("restore_transaction_edit", id, before),
                        resultId = id,
                    )
                },
            ))
        }
        "delete_transaction" -> gatedDelete(
            name = name,
            find = {
                val item = transactions.load().getOrThrow().items.firstOrNull { it.id == (args.str("id") ?: "") }
                item?.let { "${it.description} · ${it.amount} ${it.currency} · ${it.date}" }
            },
            title = "Delete transaction",
            execute = { id ->
                transactions.softDelete(id).getOrThrow()
                ToolAuto(jsonText { put("id", id); put("deleted", true) }, UndoAction("restore_transaction", id), id)
            },
            idArg = args.str("id"),
        )
        "delete_transactions" -> {
            val ids = args.strList("ids")
            if (ids.isEmpty()) return ToolOutcome.Error("ids is required")
            val snap = transactions.load().getOrThrow()
            val found = ids.mapNotNull { id -> snap.items.firstOrNull { it.id == id }?.let { it.id to "${it.description} · ${it.amount} ${it.currency}" } }
            if (found.isEmpty()) return ToolOutcome.Error("None of those transactions were found")
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Delete ${found.size} transaction(s)",
                diffLines = found.map { (id, label) -> "Delete: $label ($id)" },
                beforeText = found.joinToString("; ") { it.second },
                execute = {
                    found.forEach { (id, _) -> transactions.softDelete(id).getOrThrow() }
                    ToolAuto(
                        jsonText { put("deleted", buildJsonArray { found.forEach { add(JsonPrimitive(it.first)) } }) },
                        UndoAction("restore_transactions", found.joinToString(",") { it.first }),
                        found.first().first,
                    )
                },
            ))
        }
        "delete_ledger_entry" -> gatedDelete(
            name = name,
            find = {
                val item = ledger.load().getOrThrow().items.firstOrNull { it.row.id == (args.str("id") ?: "") }
                item?.let { "${it.row.description} · ${it.row.amount} ${it.row.currency} · ${it.row.date}" }
            },
            title = "Delete ledger entry",
            execute = { id ->
                ledger.softDelete(listOf(id), "Deleted by Munim").getOrThrow()
                ToolAuto(jsonText { put("id", id); put("deleted", true) }, UndoAction("restore_ledger", id), id)
            },
            idArg = args.str("id"),
        )
        "delete_budget" -> gatedDelete(
            name = name,
            find = {
                val item = budgets.load().getOrThrow().let { it.active + it.history }
                    .firstOrNull { it.budget.id == (args.str("id") ?: "") }
                item?.let { "${it.budget.name} · ${it.budget.amount} ${it.budget.currency}" }
            },
            title = "Delete budget",
            execute = { id ->
                budgets.softDelete(id).getOrThrow()
                ToolAuto(jsonText { put("id", id); put("deleted", true) }, undoUnavailable("Budget delete cannot be auto-undone; restore it manually if needed."), id)
            },
            idArg = args.str("id"),
        )
        "delete_goal" -> gatedDelete(
            name = name,
            find = {
                val item = goals.load().getOrThrow().goals.firstOrNull { it.goal.id == (args.str("id") ?: "") }
                item?.let { "${it.goal.name} · ${it.goal.currentAmount}/${it.goal.targetAmount} ${it.goal.currency}" }
            },
            title = "Delete goal",
            execute = { id ->
                goals.softDelete(id).getOrThrow()
                ToolAuto(jsonText { put("id", id); put("deleted", true) }, undoUnavailable("Goal delete cannot be auto-undone; restore it manually if needed."), id)
            },
            idArg = args.str("id"),
        )
        "delete_contact" -> gatedDelete(
            name = name,
            find = {
                val item = contacts.load().getOrThrow().contacts.firstOrNull { it.contact.id == (args.str("id") ?: "") }
                item?.let { "${it.contact.name} · ${it.contact.type}" }
            },
            title = "Delete contact",
            execute = { id ->
                contacts.softDelete(id, "Deleted by Munim").getOrThrow()
                ToolAuto(jsonText { put("id", id); put("deleted", true) }, undoUnavailable("Contact delete cannot be auto-undone; restore it manually if needed."), id)
            },
            idArg = args.str("id"),
        )
        "settle_up" -> {
            val groupId = args.str("groupId") ?: return ToolOutcome.Error("groupId is required")
            val from = args.str("fromUserId") ?: return ToolOutcome.Error("fromUserId is required")
            val to = args.str("toUserId") ?: return ToolOutcome.Error("toUserId is required")
            val amount = args.num("amount") ?: return ToolOutcome.Error("amount is required")
            val currency = args.str("currency") ?: return ToolOutcome.Error("currency is required")
            if (from == to) return ToolOutcome.Error("fromUserId and toUserId must differ")
            val before = "No settlement recorded yet"
            val after = "$from pays $to $amount $currency in group $groupId"
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Record settlement",
                diffLines = listOf("Before: $before", "After: $after"),
                beforeText = before,
                execute = {
                    val row = SupabaseProvider.client.postgrest["settlements"].insert(
                        SettlementInsert(groupId, from, to, amount, currency, LocalDate.now().toString(), userIdProvider()),
                    ).decodeSingle<IdRow>()
                    ToolAuto(jsonText { put("id", row.id) }, UndoAction("delete_settlement", row.id), row.id)
                },
            ))
        }
        else -> ToolOutcome.Error("Unknown tool: $name")
    }

    private fun undoUnavailable(note: String): UndoAction = UndoAction("unavailable", "", note)

    private suspend fun gatedDelete(
        name: String,
        find: suspend () -> String?,
        title: String,
        execute: suspend (String) -> ToolAuto,
        idArg: String?,
    ): ToolOutcome {
        val id = idArg ?: return ToolOutcome.Error("id is required")
        val before = find() ?: return ToolOutcome.Error("Item $id not found")
        return ToolOutcome.Confirm(PendingMunimAction(
            toolName = name,
            title = title,
            diffLines = listOf("Before: $before", "After: deleted (soft delete — recoverable from audit history)"),
            beforeText = before,
            execute = { execute(id) },
        ))
    }

    /** Review-gated group expense: validate + diff now, write only on approval. */
    private suspend fun confirmGroupExpense(args: JsonObject): ToolOutcome {
        val groupId = args.str("groupId") ?: return ToolOutcome.Error("groupId is required")
        val title = args.str("title") ?: return ToolOutcome.Error("title is required")
        val amount = args.num("amount") ?: return ToolOutcome.Error("amount is required")
        val currency = args.str("currency") ?: return ToolOutcome.Error("currency is required")
        val payer = args.str("payerUserId") ?: userIdProvider()
        val summary = groups.load().getOrThrow().firstOrNull { it.id == groupId }
            ?: return ToolOutcome.Error("Group $groupId not found")
        val members = args.strList("memberUserIds").ifEmpty {
            (summary.memberNets.map { it.memberId } + payer).distinct()
        }
        if (payer !in members) return ToolOutcome.Error("payerUserId must be included in memberUserIds")
        if (members.isEmpty()) return ToolOutcome.Error("No members to split with")
        val share = amount / members.size
        val shareText = "%.2f".format(share)
        return ToolOutcome.Confirm(PendingMunimAction(
            toolName = "add_group_expense",
            title = "Split \"$title\"",
            diffLines = buildList {
                add("Group: ${summary.name} · total $amount $currency")
                add("Equal split · ${members.size} people · share $shareText $currency")
                members.forEach { member ->
                    add(if (member == payer) "Paid by $member: $shareText" else "$member owes: $shareText")
                }
            },
            beforeText = "Nothing recorded yet",
            execute = { executeGroupExpense(args, groupId, title, amount, currency, payer, members) },
        ))
    }

    private suspend fun executeGroupExpense(
        args: JsonObject,
        groupId: String,
        title: String,
        amount: Double,
        currency: String,
        payer: String,
        members: List<String>,
    ): ToolAuto {
        // Write path lives in GroupsRepository (equal split, remainder to payer).
        val expenseId = groups.createExpense(
            groupId = groupId,
            title = title,
            amount = amount,
            currency = currency,
            date = LocalDate.now().toString(),
            memberIds = members,
            payerUserId = payer,
            categoryId = args.str("categoryId"),
        ).getOrThrow()
        return ToolAuto(
            resultText = jsonText {
                put("id", expenseId); put("title", title); put("amount", amount); put("splitWith", members.size)
                args.str("categoryId")?.let { put("categoryId", it) }
            },
            undo = UndoAction("delete_group_expense", expenseId),
            resultId = expenseId,
        )
    }

    /** Undo an approved write via its inverse repository operation. */
    suspend fun undo(action: UndoAction): Result<String> = runCatching {
        when (action.kind) {
            "delete_transaction" -> { transactions.softDelete(action.targetId).getOrThrow(); "Transaction deleted (undo)." }
            "delete_transfer" -> {
                action.targetId.split(",").filter { it.isNotBlank() }.forEach { transactions.softDelete(it).getOrThrow() }
                "Transfer deleted (undo)."
            }
            "restore_transaction" -> { transactions.restore(action.targetId).getOrThrow(); "Transaction restored." }
            "restore_transactions" -> {
                action.targetId.split(",").forEach { transactions.restore(it).getOrThrow() }
                "Transactions restored."
            }
            "restore_transaction_edit" -> "Edit undo: re-run the edit with the previous values shown in the confirmation diff."
            "delete_ledger" -> { ledger.softDelete(listOf(action.targetId), "Undone Munim create").getOrThrow(); "Ledger entry deleted (undo)." }
            "restore_ledger" -> { ledger.restore(listOf(action.targetId)).getOrThrow(); "Ledger entry restored." }
            "delete_budget" -> { budgets.softDelete(action.targetId).getOrThrow(); "Budget deleted (undo)." }
            "delete_goal" -> { goals.softDelete(action.targetId).getOrThrow(); "Goal deleted (undo)." }
            "delete_contact" -> { contacts.softDelete(action.targetId, "Undone Munim create").getOrThrow(); "Contact deleted (undo)." }
            "contribute_reverse" -> {
                val (mode, amount) = action.extra.split(":")
                goals.contribute(action.targetId, amount.toDouble(), mode).getOrThrow()
                "Goal contribution reversed."
            }
            "delete_group" -> {
                SupabaseProvider.client.postgrest["groups"].update(
                    DeletedAtUpdate(Instant.now().toString()),
                ) { filter { eq("id", action.targetId) } }
                "Group deleted (undo, soft)."
            }
            "delete_group_expense" -> {
                SupabaseProvider.client.postgrest["split_expenses"].update(
                    DeletedAtUpdate(Instant.now().toString()),
                ) { filter { eq("id", action.targetId) } }
                "Group expense deleted (undo, soft)."
            }
            "delete_settlement" -> {
                SupabaseProvider.client.postgrest["settlements"].delete {
                    filter { eq("id", action.targetId) }
                }
                "Settlement removed (undo)."
            }
            "unavailable" -> error(action.extra.ifBlank { "Undo unavailable for this action." })
            else -> error("Undo unavailable: ${action.kind}")
        }
    }
}

private fun JsonObject.int(name: String): Int? = (this[name] as? JsonPrimitive)?.intOrNull
