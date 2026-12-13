package com.ezfinance.app.data.munim

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.repository.BudgetInput
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.model.DeletedAtUpdate
import com.ezfinance.app.data.model.GoalInput
import com.ezfinance.app.data.model.MoneySerializer
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.BillInput
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.ProfileRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.BillsRepository
import com.ezfinance.app.data.repository.AnalyticsRepository
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.ExchangeRatesRepository
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.LedgerInput
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.ReportsRepository
import com.ezfinance.app.data.repository.TransactionItem
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.data.repository.TransactionInput
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.validateAccountInput
import com.ezfinance.app.data.repository.validateBudgetInput
import com.ezfinance.app.data.repository.validateContribution
import com.ezfinance.app.data.repository.validateGoalInput
import com.ezfinance.app.data.repository.validateLedgerInput
import com.ezfinance.app.data.repository.validateTransactionInput
import com.ezfinance.app.data.repository.validateTransferInput
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

enum class ToolKind { READ, CREATE, GATED }

/** One labelled row on a confirmation card (Phase 4); [before] renders as `before → value`. */
data class ConfirmField(
    val label: String,
    val value: String,
    val before: String? = null,
)

/** Batch confirm card title: homogeneous batches keep the item title (`×N`). */
internal fun munimBatchTitle(toolNames: List<String>, firstTitle: String): String = when {
    toolNames.size <= 1 -> firstTitle
    toolNames.all { it == toolNames.first() } -> "$firstTitle ×${toolNames.size}"
    else -> "Review ${toolNames.size} actions"
}

data class PendingMunimAction(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val title: String,
    val diffLines: List<String>,
    val beforeText: String,
    val execute: suspend () -> ToolAuto,
    /** Labelled rows for the Phase 4 confirm card; empty = fall back to [diffLines]. */
    val fields: List<ConfirmField> = emptyList(),
    /** Deletes/settles render with destructive styling in the sheet. */
    val destructive: Boolean = false,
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

/**
 * Tool JSON schema (P0 hardening): `required` lists the fields the dispatcher
 * actually demands, `additionalProperties:false` stops models inventing
 * near-miss field names, and optional enums pin closed vocabularies
 * (direction, period, mode, contact type). Pure string building — no
 * provider-side strict mode is assumed.
 */
private fun schema(
    vararg fields: Pair<String, String>,
    required: Set<String> = emptySet(),
    enums: Map<String, List<String>> = emptyMap(),
): String {
    val props = fields.joinToString(",") { (name, type) ->
        val enumPart = enums[name]?.joinToString(",", ",\"enum\":[", "]") { "\"$it\"" }.orEmpty()
        "\"$name\":{\"type\":\"$type\"$enumPart}"
    }
    val req = required.joinToString(",", "[", "]") { "\"$it\"" }
    return "{\"type\":\"object\",\"properties\":{$props},\"required\":$req,\"additionalProperties\":false}"
}

/** Confirmation-diff money: `500.00 INR` (never a hard-coded currency symbol). */
internal fun munimMoney(amount: Double, currency: String?): String {
    val formatted = "%.2f".format(java.util.Locale.US, amount)
    val cur = currency?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
    return if (cur == null) formatted else "$formatted $cur"
}

/** Short human handle for UUIDs that have no display name (group members). */
internal fun munimShortId(id: String): String =
    if (id.length <= 8) id else id.take(8) + "…"

/** Strict `in`/`out` (trimmed, case-insensitive); anything else is rejected. */
internal fun munimDirectionOrNull(raw: String?): String? =
    when (raw?.trim()?.lowercase()) {
        "in" -> "in"
        "out" -> "out"
        else -> null
    }

/** Strict ISO `YYYY-MM-DD` calendar date or null. */
internal fun munimIsoDateOrNull(raw: String?): String? {
    val value = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return runCatching { LocalDate.parse(value).toString() }.getOrNull()
}

/** 3-letter currency code, uppercased, or null. */
internal fun munimCurrencyOrNull(raw: String?): String? {
    val value = raw?.trim()?.uppercase() ?: return null
    return value.takeIf { it.matches(Regex("[A-Z]{3}")) }
}

/** Finite, strictly positive amount or null (models must not send 0/NaN/Inf). */
internal fun munimAmountOrNull(value: Double?): Double? =
    value?.takeIf { it.isFinite() && it > 0.0 }

/** Per-account activity aggregate (Phase 1 `account_activity` + monthly enrichment). */
data class MunimAccountActivity(
    val accountId: String,
    val accountName: String,
    val currency: String,
    val income: Double,
    val expenses: Double,
    val net: Double,
    val count: Int,
    val lastDate: String,
)

/**
 * Pure aggregation over personal transaction items in the inclusive ISO
 * date window [from]..[to]. Items without an account are skipped; accounts
 * with no entries in the window still appear with zeroes only when no
 * [accountId] filter is set... (they are omitted — the tool answers
 * "activity", and empty accounts add noise). Sorted by account name.
 */
internal fun munimAccountActivity(
    items: List<TransactionItem>,
    accounts: List<AccountRow>,
    accountId: String?,
    from: String,
    to: String,
): List<MunimAccountActivity> {
    val byId = accounts.associateBy { it.id }
    val inWindow = items.filter { item ->
        val account = item.accountId ?: return@filter false
        (accountId == null || account == accountId) && item.date >= from && item.date <= to
    }
    return inWindow.groupBy { it.accountId!! }.map { (id, rows) ->
        val account = byId[id]
        val income = rows.filter { it.direction == "in" }.sumOf { it.amount }
        val expenses = rows.filter { it.direction == "out" }.sumOf { it.amount }
        MunimAccountActivity(
            accountId = id,
            accountName = account?.name ?: id,
            currency = account?.currency ?: rows.first().currency,
            income = income,
            expenses = expenses,
            net = income - expenses,
            count = rows.size,
            lastDate = rows.maxOf { it.date },
        )
    }.sortedBy { it.accountName }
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
private data class AccountActiveUpdate(
    @SerialName("is_active") val isActive: Boolean,
)

@Serializable
private data class RecurringExpenseRow(
    val id: String = "",
    @SerialName("group_id") val groupId: String? = null,
    val title: String = "",
    @Serializable(with = MoneySerializer::class) val amount: Double = 0.0,
    val currency: String = "",
    val frequency: String = "",
    @SerialName("split_rule") val splitRule: String = "",
    @SerialName("next_run_date") val nextRunDate: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("category_id") val categoryId: String? = null,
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
    private val reports: ReportsRepository = ReportsRepository(),
    private val exchangeRates: ExchangeRatesRepository = ExchangeRatesRepository(),
    private val activity: ActivityRepository = ActivityRepository(),
    private val bills: BillsRepository = BillsRepository(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to use Munim")
    },
) {
    /**
     * Bill photo bytes (bytes to mime type) attached to the CURRENT chat turn,
     * set by the sheet/ViewModel layer before the agent loop runs. The model
     * can never supply image bytes through tool arguments — this is the only
     * path, and it is cleared every turn.
     */
    var attachedBillPhoto: Pair<ByteArray, String>? = null

    val definitions: List<MunimToolDef> = listOf(
        MunimToolDef("search_transactions", "Search personal transactions by text or direction (in=income, out=expense). Returns matching transactions plus the user's accounts (id, name, currency) for resolving accountId values.", schema("query" to "string", "direction" to "string", enums = mapOf("direction" to listOf("in", "out")))),
        MunimToolDef("account_balances", "List accounts with balances, ids and currencies.", schema()),
        MunimToolDef("budget_status", "Active budgets with spent/remaining.", schema()),
        MunimToolDef("goal_progress", "Goals with current/target and derived status.", schema()),
        MunimToolDef("group_balances", "Groups with your net, settle suggestions and your own user id (myUserId) for payerUserId/fromUserId values.", schema()),
        MunimToolDef("monthly_summary", "This month income, expenses, net, owed/owe KPIs.", schema()),
        MunimToolDef("list_contacts", "Search contacts by name. Returns ids for contactId values.", schema("query" to "string")),
        MunimToolDef("list_ledger_entries", "List/search ledger (You Gave/You Got) entries. Optional query (description), contactId (resolve via list_contacts), direction (in=You Gave, out=You Got), from/to dates (YYYY-MM-DD). Returns running balance per entry.", schema("query" to "string", "contactId" to "string", "direction" to "string", "from" to "string", "to" to "string", enums = mapOf("direction" to listOf("in", "out")))),
        MunimToolDef("list_categories", "List expense/income categories with ids and names. Optional kind filter (expense/income).", schema("kind" to "string", enums = mapOf("kind" to listOf("expense", "income")))),
        MunimToolDef("group_detail", "Full detail for one group by groupId (resolve via group_balances): members with display names and per-currency nets, expenses, settlements, settle suggestions.", schema("groupId" to "string", required = setOf("groupId"))),
        MunimToolDef("analytics_summary", "Personal-finance analytics: six-month income/expense trend plus anchor-month category and account breakdowns (USD-converted). Optional anchor date (YYYY-MM-DD, defaults current month).", schema("anchor" to "string")),
        MunimToolDef("reports_summary", "Unified reports summary for a period: Personal, Ledger and Groups totals side by side in one display currency (null total = Unconverted, never a guessed rate). preset: ALL/THIS_MONTH/LAST_30_DAYS/LAST_90_DAYS/CUSTOM (CUSTOM needs from/to).", schema("preset" to "string", "from" to "string", "to" to "string", "displayCurrency" to "string", enums = mapOf("preset" to listOf("ALL", "THIS_MONTH", "LAST_30_DAYS", "LAST_90_DAYS", "CUSTOM")))),
        MunimToolDef("get_transaction_detail", "Full detail of one personal transaction by id (resolve via search_transactions): notes, category/account names, transfer link, FX snapshot, attachment flag.", schema("id" to "string", required = setOf("id"))),
        MunimToolDef("get_contact_detail", "Full detail of one contact by contactId (resolve via list_contacts): type/phone/email, balance, activity totals, recent ledger entries with running balances.", schema("contactId" to "string", required = setOf("contactId"))),
        MunimToolDef("budget_goal_detail", "Full detail of one budget or goal: kind (budget/goal) + id (resolve via budget_status/goal_progress), with its log history (rollovers, contributions, pauses).", schema("kind" to "string", "id" to "string", required = setOf("kind", "id"), enums = mapOf("kind" to listOf("budget", "goal")))),
        MunimToolDef("recurring_status", "Recurring items: recurring budgets and group recurring expense templates (title, amount, currency, frequency, next run date, active).", schema()),
        MunimToolDef("exchange_rates_list", "Stored exchange rates (Frankfurter cache + manual overrides) from the app rate subsystem. Optional currency (3-letter) to filter pairs involving it. Newest first.", schema("currency" to "string")),
        MunimToolDef("recent_activity_feed", "Recent activity events plus unread notifications (kind, title, time). Answers 'what happened lately / anything new?'", schema()),
        MunimToolDef("account_activity", "Per-account income/expense totals for a period (default last 30 days): in, out, net, transaction count, last transaction date. Optional accountId (resolve via account_balances), from/to dates (YYYY-MM-DD).", schema("accountId" to "string", "from" to "string", "to" to "string")),
        MunimToolDef("add_transaction", "Add a transaction. Requires description, amount (>0), direction (in/out), accountId (resolve via account_balances/search_transactions). Optional date (YYYY-MM-DD, defaults today), categoryId, notes.", schema("description" to "string", "amount" to "number", "direction" to "string", "accountId" to "string", "date" to "string", "categoryId" to "string", "notes" to "string", required = setOf("description", "amount", "direction", "accountId"), enums = mapOf("direction" to listOf("in", "out")))),
        MunimToolDef("transfer_money", "Transfer money between two of the user's own accounts as one paired transaction. Requires amount (>0), fromAccountId, toAccountId (resolve via account_balances). Optional description, date (YYYY-MM-DD), notes.", schema("amount" to "number", "fromAccountId" to "string", "toAccountId" to "string", "description" to "string", "date" to "string", "notes" to "string", required = setOf("amount", "fromAccountId", "toAccountId"))),
        MunimToolDef("add_ledger_entry", "Add ledger entry: amount (>0), direction (in=You Gave, out=You Got), optional contactId (resolve via list_contacts), description, date (YYYY-MM-DD), notes.", schema("amount" to "number", "direction" to "string", "contactId" to "string", "description" to "string", "date" to "string", "notes" to "string", required = setOf("amount", "direction"), enums = mapOf("direction" to listOf("in", "out")))),
        MunimToolDef("create_budget", "Create a budget: name, amount (>0), currency (3-letter code), period (weekly/monthly/yearly/custom; custom needs startDate and endDate).", schema("name" to "string", "amount" to "number", "currency" to "string", "period" to "string", "startDate" to "string", "endDate" to "string", "categoryId" to "string", required = setOf("name", "amount", "currency"), enums = mapOf("period" to listOf("weekly", "monthly", "yearly", "custom")))),
        MunimToolDef("create_goal", "Create a goal: name, targetAmount (>0), currency (3-letter code), endDate (YYYY-MM-DD; goals require a deadline — ask the user if unstated).", schema("name" to "string", "targetAmount" to "number", "currency" to "string", "endDate" to "string", "startDate" to "string", required = setOf("name", "targetAmount", "currency", "endDate"))),
        MunimToolDef("contribute_to_goal", "Add or deduct a goal contribution: goalId (resolve via goal_progress), amount (>0), mode (add/deduct).", schema("goalId" to "string", "amount" to "number", "mode" to "string", required = setOf("goalId", "amount", "mode"), enums = mapOf("mode" to listOf("add", "deduct")))),
        MunimToolDef("create_contact", "Create a contact: name, optional phone/email/type (customer/supplier/other).", schema("name" to "string", "phone" to "string", "email" to "string", "type" to "string", required = setOf("name"), enums = mapOf("type" to listOf("customer", "supplier", "other")))),
        MunimToolDef("create_group", "Create a group with the signed-in user as owner: name, currency (3-letter code).", schema("name" to "string", "currency" to "string", required = setOf("name", "currency"))),
        MunimToolDef("add_group_expense", "Add an equal-split group expense: groupId, title, amount (>0), currency, payerUserId (your myUserId from group_balances, or a member id), optional memberUserIds to include in the split, date (YYYY-MM-DD), categoryId.", schema("groupId" to "string", "title" to "string", "amount" to "number", "currency" to "string", "payerUserId" to "string", "memberUserIds" to "array", "date" to "string", "categoryId" to "string", required = setOf("groupId", "title", "amount", "currency"))),
        MunimToolDef("add_bill", "Add a bill using the photo attached to the user's current chat message. Requires amount (>0) read from the bill; optional billNumber, billDate (YYYY-MM-DD), contactId (resolve via list_contacts), notes. Fails with a clear error when no photo is attached this turn.", schema("amount" to "number", "billNumber" to "string", "billDate" to "string", "contactId" to "string", "notes" to "string", required = setOf("amount"))),
        MunimToolDef("create_account", "Create a money account: name, type (checking/savings/cash/credit/investment/other), currency (3-letter code). Optional openingBalance (>=0), institution, notes.", schema("name" to "string", "type" to "string", "currency" to "string", "openingBalance" to "number", "institution" to "string", "notes" to "string", required = setOf("name", "type", "currency"), enums = mapOf("type" to listOf("checking", "savings", "cash", "credit", "investment", "other")))),
        MunimToolDef("edit_account", "Edit an account (needs confirmation): id (resolve via account_balances) plus any of name/type/currency/openingBalance/institution/notes. Current balance is derived from entries and is never edited directly.", schema("id" to "string", "name" to "string", "type" to "string", "currency" to "string", "openingBalance" to "number", "institution" to "string", "notes" to "string", required = setOf("id"), enums = mapOf("type" to listOf("checking", "savings", "cash", "credit", "investment", "other")))),
        MunimToolDef("edit_ledger_entry", "Edit a ledger entry (needs confirmation): id (resolve via list_ledger_entries) plus any of amount/direction(in=You Gave,out=You Got)/date/description/contactId/notes/accountId/categoryId. Omitted fields stay unchanged.", schema("id" to "string", "amount" to "number", "direction" to "string", "date" to "string", "description" to "string", "contactId" to "string", "notes" to "string", "accountId" to "string", "categoryId" to "string", required = setOf("id"), enums = mapOf("direction" to listOf("in", "out")))),
        MunimToolDef("edit_budget", "Edit a budget (needs confirmation): id (resolve via budget_status) plus any of name/amount/currency/period/startDate/endDate/categoryId. Omitted fields stay unchanged.", schema("id" to "string", "name" to "string", "amount" to "number", "currency" to "string", "period" to "string", "startDate" to "string", "endDate" to "string", "categoryId" to "string", required = setOf("id"), enums = mapOf("period" to listOf("weekly", "monthly", "yearly", "custom")))),
        MunimToolDef("edit_goal", "Edit a goal (needs confirmation): id (resolve via goal_progress) plus any of name/targetAmount/currency/startDate/endDate. Omitted fields stay unchanged.", schema("id" to "string", "name" to "string", "targetAmount" to "number", "currency" to "string", "startDate" to "string", "endDate" to "string", required = setOf("id"))),
        MunimToolDef("edit_contact", "Edit a contact (needs confirmation): id (resolve via list_contacts) plus any of name/phone/email/type(customer/supplier/other)/address. Omitted fields stay unchanged.", schema("id" to "string", "name" to "string", "phone" to "string", "email" to "string", "type" to "string", "address" to "string", required = setOf("id"), enums = mapOf("type" to listOf("customer", "supplier", "other")))),
        MunimToolDef("edit_transaction", "Edit a transaction (needs confirmation): id (resolve via search_transactions) plus any of description/amount/direction(in/out)/date/accountId/categoryId. Omitted fields stay unchanged.", schema("id" to "string", "description" to "string", "amount" to "number", "direction" to "string", "date" to "string", "accountId" to "string", "categoryId" to "string", required = setOf("id"), enums = mapOf("direction" to listOf("in", "out")))),
        MunimToolDef("delete_transaction", "Delete (soft) a transaction by id (resolve via search_transactions). Needs confirmation.", schema("id" to "string", required = setOf("id"))),
        MunimToolDef("delete_transactions", "Soft-delete several transactions by ids (resolve via search_transactions). Needs confirmation, per-item diff.", schema("ids" to "array", required = setOf("ids"))),
        MunimToolDef("delete_ledger_entry", "Delete (soft) a ledger entry by id. Needs confirmation.", schema("id" to "string", required = setOf("id"))),
        MunimToolDef("delete_budget", "Delete (soft) a budget by id (resolve via budget_status). Needs confirmation.", schema("id" to "string", required = setOf("id"))),
        MunimToolDef("delete_goal", "Delete (soft) a goal by id (resolve via goal_progress). Needs confirmation.", schema("id" to "string", required = setOf("id"))),
        MunimToolDef("delete_contact", "Delete (soft) a contact by id (resolve via list_contacts). Needs confirmation.", schema("id" to "string", required = setOf("id"))),
        MunimToolDef("settle_up", "Record a settlement payment in a group (fromUserId pays toUserId; resolve ids via group_balances). Requires groupId, fromUserId, toUserId, amount (>0), currency. Optional date (YYYY-MM-DD), notes. Needs confirmation.", schema("groupId" to "string", "fromUserId" to "string", "toUserId" to "string", "amount" to "number", "currency" to "string", "date" to "string", "notes" to "string", required = setOf("groupId", "fromUserId", "toUserId", "amount", "currency"))),
    )

    private val kinds: Map<String, ToolKind> = mapOf(
        "search_transactions" to ToolKind.READ,
        "account_balances" to ToolKind.READ,
        "budget_status" to ToolKind.READ,
        "goal_progress" to ToolKind.READ,
        "group_balances" to ToolKind.READ,
        "monthly_summary" to ToolKind.READ,
        "list_contacts" to ToolKind.READ,
        "list_ledger_entries" to ToolKind.READ,
        "list_categories" to ToolKind.READ,
        "group_detail" to ToolKind.READ,
        "analytics_summary" to ToolKind.READ,
        "reports_summary" to ToolKind.READ,
        "get_transaction_detail" to ToolKind.READ,
        "get_contact_detail" to ToolKind.READ,
        "budget_goal_detail" to ToolKind.READ,
        "recurring_status" to ToolKind.READ,
        "exchange_rates_list" to ToolKind.READ,
        "recent_activity_feed" to ToolKind.READ,
        "account_activity" to ToolKind.READ,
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
        "create_account" to ToolKind.CREATE,
        "edit_account" to ToolKind.GATED,
        "edit_ledger_entry" to ToolKind.GATED,
        "edit_budget" to ToolKind.GATED,
        "edit_goal" to ToolKind.GATED,
        "edit_contact" to ToolKind.GATED,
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
            val accountNames = snap.accounts.associate { it.id to it.name }
            val categoryNames = snap.categories.associate { it.id to it.name }
            jsonText {
                put("count", items.size)
                put("transactions", buildJsonArray {
                    items.forEach { item ->
                        add(buildJsonObject {
                            put("id", item.id); put("description", item.description)
                            put("amount", item.amount); put("currency", item.currency)
                            put("direction", item.direction); put("date", item.date)
                            item.accountId?.let { put("accountName", accountNames[it] ?: it) }
                            item.categoryId?.let { put("categoryName", categoryNames[it] ?: it) }
                            put("hasAttachment", item.hasAttachment)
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
            val myId = userIdProvider()
            // Phase 1 enrichment: display names so the model stops relaying UUIDs.
            val allMemberIds = list.flatMap { g ->
                g.memberNets.map { it.memberId } +
                    g.suggestions.flatMap { listOf(it.fromUserId, it.toUserId) }
            }.distinct()
            val names = memberNames(allMemberIds + myId)
            fun who(id: String) = names[id] ?: if (id == myId) "You" else munimShortId(id)
            jsonText {
                // Lets the model name itself as payer/sender without guessing ids.
                put("myUserId", myId)
                put("myName", names[myId] ?: "You")
                put("groups", buildJsonArray {
                    list.forEach { g ->
                        add(buildJsonObject {
                            put("id", g.id); put("name", g.name); put("currency", g.currency)
                            put("myNet", buildJsonObject { g.myNetByCurrency.forEach { (c, v) -> put(c, v) } })
                            put("members", buildJsonArray {
                                g.memberNets.groupBy { it.memberId }.forEach { (memberId, nets) ->
                                    add(buildJsonObject {
                                        put("userId", memberId); put("name", who(memberId))
                                        put("net", buildJsonObject { nets.forEach { put(it.currency, it.amount) } })
                                    })
                                }
                            })
                            put("suggestions", buildJsonArray {
                                g.suggestions.forEach { d ->
                                    add(buildJsonObject {
                                        put("from", d.fromUserId); put("fromName", who(d.fromUserId))
                                        put("to", d.toUserId); put("toName", who(d.toUserId))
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
            // Phase 1 enrichment: per-account this-month split from personal entries.
            val txSnap = transactions.load().getOrThrow()
            val monthPrefix = LocalDate.now().toString().take(7)
            val monthItems = txSnap.items.filter { it.date.startsWith(monthPrefix) }
            val accountRows = munimAccountActivity(
                monthItems, txSnap.accounts, null,
                "$monthPrefix-01", LocalDate.now().toString(),
            )
            jsonText {
                put("balanceByCurrency", buildJsonObject { snap.kpis.balanceByCurrency.forEach { (c, v) -> put(c, v) } })
                put("incomeThisMonth", buildJsonObject { snap.kpis.incomeByCurrency.forEach { (c, v) -> put(c, v) } })
                put("expensesThisMonth", buildJsonObject { snap.kpis.expensesByCurrency.forEach { (c, v) -> put(c, v) } })
                put("owed", buildJsonObject { snap.kpis.owedByCurrency.forEach { (c, v) -> put(c, v) } })
                put("owe", buildJsonObject { snap.kpis.oweByCurrency.forEach { (c, v) -> put(c, v) } })
                put("accountsThisMonth", buildJsonArray {
                    accountRows.forEach { row ->
                        add(buildJsonObject {
                            put("accountId", row.accountId); put("accountName", row.accountName)
                            put("currency", row.currency)
                            put("income", row.income); put("expenses", row.expenses); put("net", row.net)
                            put("count", row.count)
                        })
                    }
                })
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
                            put("email", s.contact.email ?: "")
                            put("balance", s.balance); put("currency", s.currency)
                        })
                    }
                })
            }
        }))

        // ---------- Phase 1 reads (auto-run) ----------
        "list_ledger_entries" -> {
            val direction = args.str("direction")?.let {
                munimDirectionOrNull(it) ?: return ToolOutcome.Error("direction must be \"in\" (You Gave) or \"out\" (You Got)")
            }
            val from = args.str("from")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("from must be YYYY-MM-DD") }
            val to = args.str("to")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("to must be YYYY-MM-DD") }
            val query = args.str("query").orEmpty().lowercase()
            val contactId = args.str("contactId")
            val snap = ledger.load().getOrThrow()
            val filtered = snap.items.filter { item ->
                val row = item.row
                (query.isEmpty() || row.description.lowercase().contains(query)) &&
                    (contactId == null || row.contactId == contactId) &&
                    (direction == null || row.direction == direction) &&
                    (from == null || row.date >= from) &&
                    (to == null || row.date <= to)
            }.sortedByDescending { it.row.date }
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("count", filtered.size)
                put("entries", buildJsonArray {
                    filtered.take(20).forEach { item ->
                        add(buildJsonObject {
                            put("id", item.row.id); put("description", item.row.description)
                            put("amount", item.row.amount); put("currency", item.row.currency)
                            put("direction", item.row.direction)
                            put("label", if (item.row.direction == "in") "You Gave" else "You Got")
                            put("date", item.row.date)
                            if (item.contactName.isNotBlank()) put("contactName", item.contactName)
                            put("runningBalance", item.running)
                            put("hasBill", item.hasBill)
                        })
                    }
                })
            }))
        }
        "list_categories" -> {
            val kind = args.str("kind")?.trim()?.lowercase()
            if (kind != null && kind !in setOf("expense", "income")) {
                return ToolOutcome.Error("kind must be expense or income")
            }
            val snap = transactions.load().getOrThrow()
            val rows = snap.categories.filter { kind == null || it.kind == kind }
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("categories", buildJsonArray {
                    rows.forEach { c ->
                        add(buildJsonObject {
                            put("id", c.id); put("name", c.name); put("kind", c.kind); put("isActive", c.isActive)
                        })
                    }
                })
            }))
        }
        "group_detail" -> {
            val groupId = args.str("groupId") ?: return ToolOutcome.Error("groupId is required — use group_balances to find one")
            val g = groups.load().getOrThrow().firstOrNull { it.id == groupId }
                ?: return ToolOutcome.Error("Group not found — use group_balances to get a valid groupId")
            val memberIds = (
                g.memberNets.map { it.memberId } +
                    g.suggestions.flatMap { listOf(it.fromUserId, it.toUserId) } +
                    g.expenses.mapNotNull { it.payerUserId } +
                    g.settlements.flatMap { listOf(it.fromUserId, it.toUserId) }
                ).distinct()
            val names = memberNames(memberIds)
            val myId = runCatching { userIdProvider() }.getOrNull()
            fun who(id: String) = names[id] ?: if (id == myId) "You" else munimShortId(id)
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("id", g.id); put("name", g.name); put("currency", g.currency)
                put("members", buildJsonArray {
                    memberIds.forEach { memberId ->
                        add(buildJsonObject {
                            put("userId", memberId)
                            put("name", who(memberId))
                            put("net", buildJsonObject {
                                g.memberNets.filter { it.memberId == memberId }.forEach { put(it.currency, it.amount) }
                            })
                        })
                    }
                })
                put("expenses", buildJsonArray {
                    g.expenses.forEach { e ->
                        add(buildJsonObject {
                            put("id", e.id); put("title", e.title)
                            put("amount", e.amount); put("currency", e.currency); put("date", e.date)
                            put("splitRule", e.splitRule)
                            e.payerUserId?.let { put("payerUserId", it); put("payerName", who(it)) }
                        })
                    }
                })
                put("settlements", buildJsonArray {
                    g.settlements.forEach { s ->
                        add(buildJsonObject {
                            put("id", s.id)
                            put("from", s.fromUserId); put("fromName", who(s.fromUserId))
                            put("to", s.toUserId); put("toName", who(s.toUserId))
                            put("amount", s.amount); put("currency", s.currency); put("date", s.date)
                        })
                    }
                })
                put("suggestions", buildJsonArray {
                    g.suggestions.forEach { d ->
                        add(buildJsonObject {
                            put("from", d.fromUserId); put("fromName", who(d.fromUserId))
                            put("to", d.toUserId); put("toName", who(d.toUserId))
                            put("amount", d.amount); put("currency", d.currency)
                        })
                    }
                })
            }))
        }
        "analytics_summary" -> {
            val anchor = args.str("anchor")?.let {
                (munimIsoDateOrNull(it) ?: return ToolOutcome.Error("anchor must be YYYY-MM-DD")).let { d ->
                    LocalDate.parse(d).withDayOfMonth(1)
                }
            }
            val result = analytics.load(anchor).getOrThrow()
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("currency", "USD (converted)")
                put("monthly", buildJsonArray {
                    result.monthly.forEach { m ->
                        add(buildJsonObject {
                            put("month", m.month); put("prefix", m.prefix)
                            put("income", m.income); put("expenses", m.expenses)
                        })
                    }
                })
                put("byCategory", buildJsonArray {
                    result.byCategory.forEach { b -> add(buildJsonObject { put("name", b.name); put("value", b.value) }) }
                })
                put("byAccount", buildJsonArray {
                    result.byAccount.forEach { b -> add(buildJsonObject { put("name", b.name); put("value", b.value) }) }
                })
                put("transfersExcluded", result.transfers)
                put("unconverted", result.unconverted)
            }))
        }
        "reports_summary" -> {
            val preset = runCatching {
                DatePreset.valueOf(args.str("preset")?.uppercase() ?: "THIS_MONTH")
            }.getOrElse {
                return ToolOutcome.Error("preset must be ALL, THIS_MONTH, LAST_30_DAYS, LAST_90_DAYS or CUSTOM")
            }
            val from = args.str("from")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("from must be YYYY-MM-DD") }
            val to = args.str("to")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("to must be YYYY-MM-DD") }
            val displayCurrency = args.str("displayCurrency")?.let {
                munimCurrencyOrNull(it) ?: return ToolOutcome.Error("displayCurrency must be a 3-letter code")
            } ?: "USD"
            val snap = reports.load(preset, from, to, displayCurrency).getOrThrow()
            fun conv(total: Double?, unconverted: Int, count: Int) = buildJsonObject {
                put("count", count)
                if (total == null) put("total", JsonNull) else put("total", total)
                put("unconverted", unconverted)
            }
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("preset", preset.name)
                put("displayCurrency", snap.displayCurrency)
                put("unconverted", snap.unconverted)
                put("combined", buildJsonArray {
                    snap.combined.forEach { row ->
                        add(buildJsonObject {
                            put("key", row.key); put("module", row.module); put("records", row.records)
                            if (row.total == null) put("total", JsonNull) else put("total", row.total)
                            put("detail", row.detail)
                        })
                    }
                })
                put("personal", conv(snap.personal.total, snap.personal.unconverted, snap.personal.items.size))
                put("ledger", conv(snap.ledger.total, snap.ledger.unconverted, snap.ledger.items.size))
                put("groups", conv(snap.groups.total, snap.groups.unconverted, snap.groups.items.size))
            }))
        }
        "get_transaction_detail" -> {
            val id = args.str("id") ?: return ToolOutcome.Error("id is required — use search_transactions to find one")
            val snap = transactions.load().getOrThrow()
            val item = snap.items.firstOrNull { it.id == id }
                ?: return ToolOutcome.Error("Transaction not found — use search_transactions to get a valid id")
            val accountNames = snap.accounts.associate { it.id to it.name }
            val categoryNames = snap.categories.associate { it.id to it.name }
            // Full row (notes, transfer link, FX) via RLS-scoped direct read —
            // TransactionItem deliberately drops those fields.
            val row = runCatching {
                SupabaseProvider.client.postgrest["ledger_entries"]
                    .select { filter { eq("id", id) } }
                    .decodeList<TransactionRow>()
                    .firstOrNull()
            }.getOrNull()
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("id", item.id); put("description", item.description)
                put("amount", item.amount); put("currency", item.currency)
                put("direction", item.direction); put("date", item.date)
                put("hasAttachment", item.hasAttachment)
                item.accountId?.let { put("accountId", it); put("accountName", accountNames[it] ?: it) }
                item.categoryId?.let { put("categoryId", it); put("categoryName", categoryNames[it] ?: it) }
                row?.let { r ->
                    r.notes?.let { put("notes", it) }
                    r.contactId?.let { put("contactId", it) }
                    r.transferPairId?.let { put("transferPairId", it); put("isTransfer", true) }
                    put("fxRateToUsd", r.fxRateToUsd)
                    put("source", r.source)
                }
            }))
        }
        "get_contact_detail" -> {
            val contactId = args.str("contactId") ?: return ToolOutcome.Error("contactId is required — use list_contacts to find one")
            val summary = contacts.load().getOrThrow().contacts.firstOrNull { it.contact.id == contactId }
                ?: return ToolOutcome.Error("Contact not found — use list_contacts to get a valid contactId")
            val entries = ledger.load().getOrThrow().items
                .filter { it.row.contactId == contactId }
                .sortedBy { it.row.date }
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("id", summary.contact.id); put("name", summary.contact.name)
                put("type", summary.contact.type)
                put("phone", summary.contact.phone ?: ""); put("email", summary.contact.email ?: "")
                put("address", summary.contact.address ?: "")
                put("balance", summary.balance); put("currency", summary.currency)
                put("activity", buildJsonObject {
                    put("count", summary.activity.count)
                    put("lastDate", summary.activity.lastDate)
                    summary.activity.lastAmount?.let { put("lastAmount", it) }
                })
                put("recentEntries", buildJsonArray {
                    entries.takeLast(20).forEach { item ->
                        add(buildJsonObject {
                            put("id", item.row.id); put("date", item.row.date)
                            put("amount", item.row.amount); put("currency", item.row.currency)
                            put("direction", item.row.direction)
                            put("label", if (item.row.direction == "in") "You Gave" else "You Got")
                            put("description", item.row.description)
                            put("runningBalance", item.running)
                        })
                    }
                })
            }))
        }
        "budget_goal_detail" -> {
            val kind = args.str("kind")?.trim()?.lowercase() ?: return ToolOutcome.Error("kind is required: budget or goal")
            if (kind !in setOf("budget", "goal")) return ToolOutcome.Error("kind must be budget or goal")
            val id = args.str("id") ?: return ToolOutcome.Error("id is required")
            if (kind == "budget") {
                val snap = budgets.load().getOrThrow()
                val found = (snap.active + snap.history).firstOrNull { it.budget.id == id }
                    ?: return ToolOutcome.Error("Budget not found — use budget_status to get a valid id")
                val b = found.budget
                ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                    put("kind", "budget")
                    put("budget", buildJsonObject {
                        put("id", b.id); put("name", b.name)
                        put("amount", b.amount); put("currency", b.currency); put("period", b.period)
                        b.startDate?.let { put("startDate", it) }; b.endDate?.let { put("endDate", it) }
                        b.categoryId?.let { put("categoryId", it) }
                        put("rollover", b.rollover); put("recurring", b.recurring); put("isActive", b.isActive)
                        b.notes?.let { put("notes", it) }
                        put("spent", found.spent); put("remaining", found.remaining); put("percent", found.percent)
                    })
                    put("logs", buildJsonArray {
                        snap.logs.filter { it.budgetId == id }.sortedByDescending { it.createdAt }.take(20).forEach { log ->
                            add(buildJsonObject {
                                put("action", log.action); put("createdAt", log.createdAt)
                                log.amount?.let { put("amount", it) }
                            })
                        }
                    })
                }))
            } else {
                val snap = goals.load().getOrThrow()
                val found = snap.goals.firstOrNull { it.goal.id == id }
                    ?: return ToolOutcome.Error("Goal not found — use goal_progress to get a valid id")
                val g = found.goal
                ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                    put("kind", "goal")
                    put("goal", buildJsonObject {
                        put("id", g.id); put("name", g.name)
                        put("currentAmount", g.currentAmount); put("targetAmount", g.targetAmount)
                        put("currency", g.currency); put("status", g.status)
                        put("derivedStatus", found.status.key); put("paused", found.paused)
                        put("percent", found.percent)
                        g.startDate?.let { put("startDate", it) }; g.endDate?.let { put("endDate", it) }
                        g.priorityId?.let { put("priorityId", it) }
                        g.notes?.let { put("notes", it) }
                    })
                    put("logs", buildJsonArray {
                        snap.logs.filter { it.goalId == id }.sortedByDescending { it.createdAt }.take(20).forEach { log ->
                            add(buildJsonObject {
                                put("action", log.action); put("createdAt", log.createdAt)
                                log.amount?.let { put("amount", it) }
                            })
                        }
                    })
                }))
            }
        }
        "recurring_status" -> {
            val budgetSnap = budgets.load().getOrThrow()
            val recurringBudgets = budgetSnap.active.filter { it.budget.recurring }
            val templates = SupabaseProvider.client.postgrest["recurring_expenses"]
                .select { filter { eq("is_active", true) } }
                .decodeList<RecurringExpenseRow>()
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("recurringBudgets", buildJsonArray {
                    recurringBudgets.forEach { item ->
                        add(buildJsonObject {
                            put("id", item.budget.id); put("name", item.budget.name)
                            put("amount", item.budget.amount); put("currency", item.budget.currency)
                            put("period", item.budget.period)
                        })
                    }
                })
                put("recurringGroupExpenses", buildJsonArray {
                    templates.forEach { t ->
                        add(buildJsonObject {
                            put("id", t.id); put("title", t.title)
                            put("amount", t.amount); put("currency", t.currency)
                            put("frequency", t.frequency); put("splitRule", t.splitRule)
                            t.groupId?.let { put("groupId", it) }
                            t.nextRunDate?.let { put("nextRunDate", it) }
                        })
                    }
                })
            }))
        }
        "exchange_rates_list" -> {
            val currency = args.str("currency")?.let {
                munimCurrencyOrNull(it) ?: return ToolOutcome.Error("currency must be a 3-letter code")
            }
            val rows = exchangeRates.load().getOrThrow()
                .filter { currency == null || it.fromCurrency == currency || it.toCurrency == currency }
                .take(50)
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("rates", buildJsonArray {
                    rows.forEach { r ->
                        add(buildJsonObject {
                            put("fromCurrency", r.fromCurrency); put("toCurrency", r.toCurrency)
                            put("rate", r.rate); put("asOf", r.asOf); put("source", r.source)
                        })
                    }
                })
            }))
        }
        "recent_activity_feed" -> {
            val feed = activity.loadActivity().getOrThrow()
            val notifications = activity.loadNotifications().getOrThrow()
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("unreadNotifications", notifications.count { it.readAt == null })
                put("notifications", buildJsonArray {
                    notifications.take(20).forEach { n ->
                        add(buildJsonObject {
                            put("id", n.id); put("kind", n.kind); put("title", n.title)
                            n.body?.let { put("body", it.take(200)) }
                            put("createdAt", n.createdAt); put("read", n.readAt != null)
                        })
                    }
                })
                put("activity", buildJsonArray {
                    feed.rows.take(20).forEach { a ->
                        add(buildJsonObject {
                            put("kind", a.kind); put("summary", a.summary); put("createdAt", a.createdAt)
                            a.groupId?.let { put("groupId", it) }
                        })
                    }
                })
                put("activityByCategory", buildJsonObject {
                    feed.categoryCounts.forEach { (k, v) -> put(k, v) }
                })
            }))
        }
        "account_activity" -> {
            val accountId = args.str("accountId")
            val to = args.str("to")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("to must be YYYY-MM-DD") }
                ?: LocalDate.now().toString()
            val from = args.str("from")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("from must be YYYY-MM-DD") }
                ?: LocalDate.parse(to).minusDays(29).toString()
            val snap = transactions.load().getOrThrow()
            if (accountId != null && snap.accounts.none { it.id == accountId }) {
                return ToolOutcome.Error("accountId not found — use account_balances to get a valid account id")
            }
            val rows = munimAccountActivity(snap.items, snap.accounts, accountId, from, to)
            ToolOutcome.Auto(ToolAuto(resultText = jsonText {
                put("from", from); put("to", to)
                put("accounts", buildJsonArray {
                    rows.forEach { row ->
                        add(buildJsonObject {
                            put("accountId", row.accountId); put("accountName", row.accountName)
                            put("currency", row.currency)
                            put("income", row.income); put("expenses", row.expenses); put("net", row.net)
                            put("count", row.count); put("lastDate", row.lastDate)
                        })
                    }
                })
            }))
        }

        // ---------- Creates (review-gated: nothing writes until the user approves) ----------
        "add_transaction" -> {
            val description = args.str("description") ?: return ToolOutcome.Error("description is required")
            val amount = munimAmountOrNull(args.num("amount")) ?: return ToolOutcome.Error("amount is required and must be greater than zero")
            val direction = munimDirectionOrNull(args.str("direction")) ?: return ToolOutcome.Error("direction must be \"in\" (income) or \"out\" (expense)")
            val accountId = args.str("accountId") ?: return ToolOutcome.Error("accountId is required — use account_balances/search_transactions to find one")
            val date = munimIsoDateOrNull(args.str("date")) ?: return ToolOutcome.Error("date must be YYYY-MM-DD (actual calendar date) or omitted for today")
            val categoryId = args.str("categoryId")
            val notes = args.str("notes")
            validateTransactionInput(description, amount, accountId, date, direction)?.let {
                return ToolOutcome.Error(it)
            }
            // Resolve names before the card so the user approves people/places, not UUIDs.
            val snap = transactions.load().getOrThrow()
            val account = snap.accounts.firstOrNull { it.id == accountId }
                ?: return ToolOutcome.Error("accountId not found — use account_balances to get a valid account id")
            val category = categoryId?.let { id -> snap.categories.firstOrNull { it.id == id } }
            if (categoryId != null && category == null) {
                return ToolOutcome.Error("categoryId not found — omit it or use one from the app categories")
            }
            val input = TransactionInput(description, amount, direction, date, accountId, categoryId, notes)
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name,
                title = if (direction == "in") "Add income" else "Add expense",
                diffLines = buildList {
                    add("Add: $description · ${munimMoney(amount, account.currency)} · $direction · $date")
                    add("Account: ${account.name} (${account.currency})")
                    category?.let { add("Category: ${it.name}") }
                    notes?.let { add("Notes: $it") }
                },
                beforeText = "Nothing recorded yet",
                fields = buildList {
                    add(ConfirmField("Description", description))
                    add(ConfirmField("Amount", munimMoney(amount, account.currency)))
                    add(ConfirmField("Type", if (direction == "in") "Income" else "Expense"))
                    add(ConfirmField("Account", "${account.name} (${account.currency})"))
                    add(ConfirmField("Date", date))
                    category?.let { add(ConfirmField("Category", it.name)) }
                    notes?.let { add(ConfirmField("Notes", it)) }
                },
                execute = {
                    val created = transactions.create(input).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", created.id); put("description", created.description); put("amount", created.amount) },
                        undo = UndoAction("delete_transaction", created.id),
                        resultId = created.id,
                    )
                },
            ))
        }
        "add_ledger_entry" -> {
            val amount = munimAmountOrNull(args.num("amount")) ?: return ToolOutcome.Error("amount is required and must be greater than zero")
            val direction = munimDirectionOrNull(args.str("direction")) ?: return ToolOutcome.Error("direction must be \"in\" (You Gave) or \"out\" (You Got)")
            val contactId = args.str("contactId")
            val date = munimIsoDateOrNull(args.str("date")) ?: return ToolOutcome.Error("date must be YYYY-MM-DD (actual calendar date) or omitted for today")
            val description = args.str("description").orEmpty()
            val notes = args.str("notes")
            val input = LedgerInput(amount, direction, contactId, date, description, notes)
            validateLedgerInput(input)?.let { return ToolOutcome.Error(it) }
            val contactName = contactId?.let { id ->
                contacts.load().getOrThrow().contacts.firstOrNull { it.contact.id == id }?.contact?.name
                    ?: return ToolOutcome.Error("contactId not found — use list_contacts to get a valid contact id")
            }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Add ledger entry",
                diffLines = buildList {
                    add("Add entry: ${munimMoney(amount, null)} · ${if (direction == "in") "You Gave" else "You Got"} · $date")
                    contactName?.let { add("Contact: $it") }
                    if (description.isNotBlank()) add("Description: $description")
                    notes?.let { add("Notes: $it") }
                },
                beforeText = "Nothing recorded yet",
                fields = buildList {
                    add(ConfirmField("Amount", munimMoney(amount, null)))
                    add(ConfirmField("Direction", if (direction == "in") "You Gave" else "You Got"))
                    add(ConfirmField("Date", date))
                    contactName?.let { add(ConfirmField("Contact", it)) }
                    if (description.isNotBlank()) add(ConfirmField("Description", description))
                    notes?.let { add(ConfirmField("Notes", it)) }
                },
                execute = {
                    val created = ledger.create(input).getOrThrow()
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
            val amount = munimAmountOrNull(args.num("amount")) ?: return ToolOutcome.Error("amount is required and must be greater than zero")
            val currency = munimCurrencyOrNull(args.str("currency"))
                ?: return ToolOutcome.Error("currency is required as a 3-letter code (e.g. INR, USD) — never guess it")
            val period = args.str("period") ?: "monthly"
            if (period !in setOf("weekly", "monthly", "yearly", "custom")) {
                return ToolOutcome.Error("period must be weekly, monthly, yearly or custom")
            }
            val input = BudgetInput(
                budgetName, amount, currency, period,
                startDate = args.str("startDate")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("startDate must be YYYY-MM-DD") },
                endDate = args.str("endDate")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("endDate must be YYYY-MM-DD") },
                categoryId = args.str("categoryId"),
            )
            validateBudgetInput(input)?.let { return ToolOutcome.Error(it) }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Create budget",
                diffLines = listOf("Create: $budgetName · ${munimMoney(amount, currency)} · $period"),
                beforeText = "Nothing recorded yet",
                fields = listOf(
                    ConfirmField("Budget", budgetName),
                    ConfirmField("Amount", munimMoney(amount, currency)),
                    ConfirmField("Period", period),
                ),
                execute = {
                    val created = budgets.create(input).getOrThrow()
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
            val target = munimAmountOrNull(args.num("targetAmount")) ?: return ToolOutcome.Error("targetAmount is required and must be greater than zero")
            val currency = munimCurrencyOrNull(args.str("currency"))
                ?: return ToolOutcome.Error("currency is required as a 3-letter code (e.g. INR, USD) — never guess it")
            val endDate = munimIsoDateOrNull(args.str("endDate"))
                ?: return ToolOutcome.Error("endDate (YYYY-MM-DD) is required — ask the user for the goal deadline if unstated")
            val startDate = args.str("startDate")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("startDate must be YYYY-MM-DD") }
            val input = GoalInput(goalName, target, currency, startDate = startDate, endDate = endDate)
            validateGoalInput(input)?.let { return ToolOutcome.Error(it) }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Create goal",
                diffLines = listOf("Create: $goalName · target ${munimMoney(target, currency)}", "Deadline: $endDate"),
                beforeText = "Nothing recorded yet",
                fields = listOf(
                    ConfirmField("Goal", goalName),
                    ConfirmField("Target", munimMoney(target, currency)),
                    ConfirmField("Deadline", endDate),
                ),
                execute = {
                    val created = goals.create(input).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", created.goal.id) },
                        undo = UndoAction("delete_goal", created.goal.id),
                        resultId = created.goal.id,
                    )
                },
            ))
        }
        "contribute_to_goal" -> {
            val goalId = args.str("goalId") ?: return ToolOutcome.Error("goalId is required — use goal_progress to find one")
            val amount = munimAmountOrNull(args.num("amount")) ?: return ToolOutcome.Error("amount is required and must be greater than zero")
            validateContribution(amount)?.let { return ToolOutcome.Error(it) }
            val mode = args.str("mode")?.trim()?.lowercase()
            if (mode != "add" && mode != "deduct") return ToolOutcome.Error("mode must be \"add\" or \"deduct\"")
            val goal = goals.load().getOrThrow().goals.firstOrNull { it.goal.id == goalId }?.goal
                ?: return ToolOutcome.Error("Goal not found — use goal_progress to get a valid goalId")
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name,
                title = if (mode == "deduct") "Deduct from goal" else "Contribute to goal",
                diffLines = listOf("$mode ${munimMoney(amount, goal.currency)} to '${goal.name}'"),
                beforeText = "Goal unchanged yet",
                fields = listOf(
                    ConfirmField("Goal", goal.name),
                    ConfirmField(if (mode == "deduct") "Deduct" else "Contribute", munimMoney(amount, goal.currency)),
                ),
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
            val type = args.str("type")?.trim()?.lowercase() ?: "other"
            if (type !in setOf("customer", "supplier", "other")) {
                return ToolOutcome.Error("type must be customer, supplier or other")
            }
            val phone = args.str("phone")
            val email = args.str("email")
            if (email != null && !email.contains("@")) {
                return ToolOutcome.Error("email does not look like an email address")
            }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Create contact",
                diffLines = buildList {
                    add("Create: $contactName · $type")
                    phone?.let { add("Phone: $it") }
                    email?.let { add("Email: $it") }
                },
                beforeText = "Nothing recorded yet",
                fields = buildList {
                    add(ConfirmField("Name", contactName))
                    add(ConfirmField("Type", type))
                    phone?.let { add(ConfirmField("Phone", it)) }
                    email?.let { add(ConfirmField("Email", it)) }
                },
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
            val currency = munimCurrencyOrNull(args.str("currency"))
                ?: return ToolOutcome.Error("currency is required as a 3-letter code (e.g. INR, USD) — never guess it")
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Create group",
                diffLines = listOf("Create: $groupName · $currency", "You will be the owner."),
                beforeText = "Nothing recorded yet",
                fields = listOf(
                    ConfirmField("Group", groupName),
                    ConfirmField("Currency", currency),
                    ConfirmField("Role", "You will be the owner"),
                ),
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
            val amount = munimAmountOrNull(args.num("amount")) ?: return ToolOutcome.Error("amount is required and must be greater than zero")
            val fromId = args.str("fromAccountId") ?: return ToolOutcome.Error("fromAccountId is required — use account_balances to find accounts")
            val toId = args.str("toAccountId") ?: return ToolOutcome.Error("toAccountId is required — use account_balances to find accounts")
            val date = munimIsoDateOrNull(args.str("date")) ?: return ToolOutcome.Error("date must be YYYY-MM-DD (actual calendar date) or omitted for today")
            val description = args.str("description") ?: "Transfer"
            validateTransferInput(amount, fromId, toId, date, description)?.let {
                return ToolOutcome.Error(it)
            }
            val accountList = accounts.load().getOrThrow().accounts
            val from = accountList.firstOrNull { it.id == fromId }
                ?: return ToolOutcome.Error("fromAccountId not found — use account_balances to get valid account ids")
            val to = accountList.firstOrNull { it.id == toId }
                ?: return ToolOutcome.Error("toAccountId not found — use account_balances to get valid account ids")
            val notes = args.str("notes")
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Transfer money",
                diffLines = buildList {
                    add("Transfer ${munimMoney(amount, from.currency)}: ${from.name} → ${to.name} · $date")
                    if (to.currency != from.currency) {
                        add("Note: accounts use different currencies (${from.currency} → ${to.currency}); no conversion rate is applied by Munim.")
                    }
                    add("Description: $description")
                    notes?.let { add("Notes: $it") }
                },
                beforeText = "No transfer recorded yet",
                fields = buildList {
                    add(ConfirmField("Amount", munimMoney(amount, from.currency)))
                    add(ConfirmField("From", "${from.name} (${from.currency})"))
                    add(ConfirmField("To", "${to.name} (${to.currency})"))
                    add(ConfirmField("Date", date))
                    add(ConfirmField("Description", description))
                    notes?.let { add(ConfirmField("Notes", it)) }
                },
                execute = {
                    val ids = transactions.createTransfer(
                        com.ezfinance.app.data.repository.TransferInput(amount, fromId, toId, date, description, notes),
                    ).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", ids.first()); put("pairId", ids.last()); put("amount", amount) },
                        undo = UndoAction("delete_transfer", ids.joinToString(",")),
                        resultId = ids.first(),
                    )
                },
            ))
        }
        "add_bill" -> {
            val amount = munimAmountOrNull(args.num("amount"))
                ?: return ToolOutcome.Error("amount is required and must be greater than zero (read it from the bill photo)")
            val photo = attachedBillPhoto
                ?: return ToolOutcome.Error("No bill photo is attached to this chat turn — ask the user to attach the bill photo first, then retry.")
            val billDate = args.str("billDate")?.let {
                munimIsoDateOrNull(it) ?: return ToolOutcome.Error("billDate must be YYYY-MM-DD")
            } ?: LocalDate.now().toString()
            val contactId = args.str("contactId")
            val contactName = contactId?.let { id ->
                contacts.load().getOrThrow().contacts.firstOrNull { it.contact.id == id }?.contact?.name
                    ?: return ToolOutcome.Error("contactId not found — use list_contacts to get a valid contact id")
            }
            val billNumber = args.str("billNumber")
            val notes = args.str("notes")
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Add bill",
                diffLines = buildList {
                    add("Add bill: ${munimMoney(amount, null)} · $billDate")
                    billNumber?.let { add("Bill no: $it") }
                    contactName?.let { add("Contact: $it") }
                    add("Photo: attached image (uploads on approval)")
                    notes?.let { add("Notes: $it") }
                },
                beforeText = "Nothing recorded yet",
                fields = buildList {
                    add(ConfirmField("Amount", munimMoney(amount, null)))
                    add(ConfirmField("Bill date", billDate))
                    billNumber?.let { add(ConfirmField("Bill no", it)) }
                    contactName?.let { add(ConfirmField("Contact", it)) }
                    add(ConfirmField("Photo", "Attached image (uploads on approval)"))
                    notes?.let { add(ConfirmField("Notes", it)) }
                },
                execute = {
                    val upload = bills.uploadImage(photo.first, photo.second).getOrThrow()
                    val created = bills.create(
                        BillInput(
                            imageUrl = upload.url,
                            contactId = contactId,
                            billNumber = billNumber,
                            billDate = billDate,
                            billAmount = amount,
                            notes = notes,
                        ),
                    ).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", created.id); put("billAmount", amount) },
                        undo = UndoAction("delete_bill", created.id),
                        resultId = created.id,
                    )
                },
            ))
        }
        "create_account" -> {
            val accountName = args.str("name") ?: return ToolOutcome.Error("name is required")
            val type = (args.str("type") ?: "checking").trim().lowercase()
            if (type !in setOf("checking", "savings", "cash", "credit", "investment", "other")) {
                return ToolOutcome.Error("type must be checking, savings, cash, credit, investment or other")
            }
            val currency = munimCurrencyOrNull(args.str("currency"))
                ?: return ToolOutcome.Error("currency is required as a 3-letter code (e.g. INR, USD) — never guess it")
            val opening = if (args["openingBalance"] != null) {
                val v = args.num("openingBalance")
                if (v == null || !v.isFinite() || v < 0.0) return ToolOutcome.Error("openingBalance must be zero or greater")
                v
            } else 0.0
            validateAccountInput(accountName, type, currency)?.let { return ToolOutcome.Error(it) }
            val input = AccountInput(accountName, type, currency, opening, args.str("institution"), args.str("notes"))
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Create account",
                diffLines = buildList {
                    add("Create: $accountName · $type · $currency")
                    add("Opening balance: ${munimMoney(opening, currency)}")
                    args.str("institution")?.let { add("Institution: $it") }
                    args.str("notes")?.let { add("Notes: $it") }
                },
                beforeText = "Nothing recorded yet",
                fields = buildList {
                    add(ConfirmField("Account", accountName))
                    add(ConfirmField("Type", type))
                    add(ConfirmField("Currency", currency))
                    add(ConfirmField("Opening balance", munimMoney(opening, currency)))
                    args.str("institution")?.let { add(ConfirmField("Institution", it)) }
                    args.str("notes")?.let { add(ConfirmField("Notes", it)) }
                },
                execute = {
                    val created = accounts.create(input).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", created.id); put("name", created.name) },
                        undo = UndoAction("delete_account", created.id),
                        resultId = created.id,
                    )
                },
            ))
        }
        "edit_account" -> {
            val id = args.str("id") ?: return ToolOutcome.Error("id is required — use account_balances to find one")
            val current = accounts.load().getOrThrow().accounts.firstOrNull { it.id == id }
                ?: return ToolOutcome.Error("Account not found — use account_balances to get a valid id")
            val merged = AccountInput(
                name = args.str("name") ?: current.name,
                type = (args.str("type") ?: current.type).trim().lowercase(),
                currency = args.str("currency")?.let {
                    munimCurrencyOrNull(it) ?: return ToolOutcome.Error("currency must be a 3-letter code")
                } ?: current.currency,
                openingBalance = args.num("openingBalance")?.let {
                    if (!it.isFinite() || it < 0.0) return ToolOutcome.Error("openingBalance must be zero or greater")
                    it
                } ?: current.openingBalance,
                institution = args.str("institution") ?: current.institution,
                notes = args.str("notes") ?: current.notes,
            )
            validateAccountInput(merged.name, merged.type, merged.currency)?.let { return ToolOutcome.Error(it) }
            val beforeText = "${current.name} · ${current.type} · ${munimMoney(current.openingBalance, current.currency)}"
            val afterText = "${merged.name} · ${merged.type} · ${munimMoney(merged.openingBalance, merged.currency)}"
            val undoExtra = jsonText {
                put("name", current.name); put("type", current.type); put("currency", current.currency)
                put("openingBalance", current.openingBalance)
                current.institution?.let { put("institution", it) }
                current.notes?.let { put("notes", it) }
            }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Edit account",
                diffLines = listOf("Before: $beforeText", "After: $afterText"),
                beforeText = beforeText,
                fields = listOf(
                    ConfirmField("Name", merged.name, before = current.name.takeIf { it != merged.name }),
                    ConfirmField("Type", merged.type, before = current.type.takeIf { it != merged.type }),
                    ConfirmField(
                        "Opening balance",
                        munimMoney(merged.openingBalance, merged.currency),
                        before = munimMoney(current.openingBalance, current.currency)
                            .takeIf { current.openingBalance != merged.openingBalance },
                    ),
                ),
                execute = {
                    accounts.update(id, merged).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", id); put("updated", true) },
                        undo = UndoAction("restore_account_edit", id, undoExtra),
                        resultId = id,
                    )
                },
            ))
        }
        "edit_ledger_entry" -> {
            val id = args.str("id") ?: return ToolOutcome.Error("id is required — use list_ledger_entries to find one")
            val current = ledger.load().getOrThrow().items.firstOrNull { it.row.id == id }?.row
                ?: return ToolOutcome.Error("Ledger entry not found — use list_ledger_entries to get a valid id")
            val amount = args.num("amount")?.let {
                munimAmountOrNull(it) ?: return ToolOutcome.Error("amount must be greater than zero")
            } ?: current.amount
            val direction = args.str("direction")?.let {
                munimDirectionOrNull(it) ?: return ToolOutcome.Error("direction must be \"in\" (You Gave) or \"out\" (You Got)")
            } ?: current.direction
            val date = args.str("date")?.let {
                munimIsoDateOrNull(it) ?: return ToolOutcome.Error("date must be YYYY-MM-DD")
            } ?: current.date
            val contactId = args.str("contactId") ?: current.contactId
            val merged = LedgerInput(
                amount = amount,
                direction = direction,
                contactId = contactId,
                date = date,
                description = args.str("description") ?: current.description,
                notes = args.str("notes") ?: current.notes,
                currency = current.currency,
                accountId = args.str("accountId") ?: current.accountId,
                categoryId = args.str("categoryId") ?: current.categoryId,
            )
            validateLedgerInput(merged)?.let { return ToolOutcome.Error(it) }
            val contactNames = contacts.load().getOrThrow().contacts.associate { it.contact.id to it.contact.name }
            if (contactId != null && contactId !in contactNames) {
                return ToolOutcome.Error("contactId not found — omit it or use list_contacts")
            }
            fun label(rowAmount: Double, rowDirection: String, rowContact: String?) =
                "${munimMoney(rowAmount, current.currency)} · ${if (rowDirection == "in") "You Gave" else "You Got"} · $date" +
                    (rowContact?.let { " · ${contactNames[it] ?: it}" } ?: "")
            val beforeText = "${current.description} · ${label(current.amount, current.direction, current.contactId)} · ${current.date}"
            val afterText = "${merged.description} · ${label(merged.amount, merged.direction, merged.contactId)} · ${merged.date}"
            val undoExtra = jsonText {
                put("amount", current.amount); put("direction", current.direction); put("date", current.date)
                put("description", current.description)
                current.contactId?.let { put("contactId", it) }
                current.notes?.let { put("notes", it) }
                current.accountId?.let { put("accountId", it) }
                current.categoryId?.let { put("categoryId", it) }
                put("currency", current.currency)
            }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Edit ledger entry",
                diffLines = listOf("Before: $beforeText", "After: $afterText"),
                beforeText = beforeText,
                fields = listOf(
                    ConfirmField(
                        "Amount",
                        munimMoney(merged.amount, current.currency),
                        before = munimMoney(current.amount, current.currency).takeIf { current.amount != merged.amount },
                    ),
                    ConfirmField("Date", merged.date, before = current.date.takeIf { it != merged.date }),
                    ConfirmField("Description", merged.description, before = current.description.takeIf { it != merged.description }),
                    ConfirmField("Contact", contactNames[merged.contactId] ?: merged.contactId ?: "—"),
                ),
                execute = {
                    ledger.update(id, merged).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", id); put("updated", true) },
                        undo = UndoAction("restore_ledger_edit", id, undoExtra),
                        resultId = id,
                    )
                },
            ))
        }
        "edit_budget" -> {
            val id = args.str("id") ?: return ToolOutcome.Error("id is required — use budget_status to find one")
            val snap = budgets.load().getOrThrow()
            val current = (snap.active + snap.history).firstOrNull { it.budget.id == id }?.budget
                ?: return ToolOutcome.Error("Budget not found — use budget_status to get a valid id")
            val period = args.str("period")?.trim()?.lowercase() ?: current.period
            if (period !in setOf("weekly", "monthly", "yearly", "custom")) {
                return ToolOutcome.Error("period must be weekly, monthly, yearly or custom")
            }
            val merged = BudgetInput(
                name = args.str("name") ?: current.name,
                amount = args.num("amount")?.let {
                    munimAmountOrNull(it) ?: return ToolOutcome.Error("amount must be greater than zero")
                } ?: current.amount,
                currency = args.str("currency")?.let {
                    munimCurrencyOrNull(it) ?: return ToolOutcome.Error("currency must be a 3-letter code")
                } ?: current.currency,
                period = period,
                startDate = args.str("startDate")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("startDate must be YYYY-MM-DD") } ?: current.startDate,
                endDate = args.str("endDate")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("endDate must be YYYY-MM-DD") } ?: current.endDate,
                categoryId = args.str("categoryId") ?: current.categoryId,
                parentId = current.parentId,
                rollover = current.rollover,
                recurring = current.recurring,
                notes = current.notes,
            )
            validateBudgetInput(merged)?.let { return ToolOutcome.Error(it) }
            val beforeText = "${current.name} · ${munimMoney(current.amount, current.currency)} · ${current.period}"
            val afterText = "${merged.name} · ${munimMoney(merged.amount, merged.currency)} · ${merged.period}"
            val undoExtra = jsonText {
                put("name", current.name); put("amount", current.amount); put("currency", current.currency)
                put("period", current.period)
                current.startDate?.let { put("startDate", it) }; current.endDate?.let { put("endDate", it) }
                current.categoryId?.let { put("categoryId", it) }
                put("rollover", current.rollover); put("recurring", current.recurring)
                current.notes?.let { put("notes", it) }
            }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Edit budget",
                diffLines = listOf("Before: $beforeText", "After: $afterText"),
                beforeText = beforeText,
                fields = listOf(
                    ConfirmField("Name", merged.name, before = current.name.takeIf { it != merged.name }),
                    ConfirmField(
                        "Amount",
                        munimMoney(merged.amount, merged.currency),
                        before = munimMoney(current.amount, current.currency).takeIf { current.amount != merged.amount },
                    ),
                    ConfirmField("Period", merged.period, before = current.period.takeIf { it != merged.period }),
                ),
                execute = {
                    budgets.update(id, merged).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", id); put("updated", true) },
                        undo = UndoAction("restore_budget_edit", id, undoExtra),
                        resultId = id,
                    )
                },
            ))
        }
        "edit_goal" -> {
            val id = args.str("id") ?: return ToolOutcome.Error("id is required — use goal_progress to find one")
            val current = goals.load().getOrThrow().goals.firstOrNull { it.goal.id == id }?.goal
                ?: return ToolOutcome.Error("Goal not found — use goal_progress to get a valid id")
            val merged = GoalInput(
                name = args.str("name") ?: current.name,
                targetAmount = args.num("targetAmount")?.let {
                    munimAmountOrNull(it) ?: return ToolOutcome.Error("targetAmount must be greater than zero")
                } ?: current.targetAmount,
                currency = args.str("currency")?.let {
                    munimCurrencyOrNull(it) ?: return ToolOutcome.Error("currency must be a 3-letter code")
                } ?: current.currency,
                startDate = args.str("startDate")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("startDate must be YYYY-MM-DD") } ?: current.startDate,
                endDate = args.str("endDate")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("endDate must be YYYY-MM-DD") } ?: current.endDate,
                priorityId = current.priorityId,
                notes = current.notes,
                status = current.status,
            )
            validateGoalInput(merged)?.let { return ToolOutcome.Error(it) }
            val beforeText = "${current.name} · target ${munimMoney(current.targetAmount, current.currency)}"
            val afterText = "${merged.name} · target ${munimMoney(merged.targetAmount, merged.currency)}"
            val undoExtra = jsonText {
                put("name", current.name); put("targetAmount", current.targetAmount); put("currency", current.currency)
                current.startDate?.let { put("startDate", it) }; current.endDate?.let { put("endDate", it) }
                current.priorityId?.let { put("priorityId", it) }
                current.notes?.let { put("notes", it) }
                put("status", current.status)
            }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Edit goal",
                diffLines = listOf("Before: $beforeText", "After: $afterText${merged.endDate?.let { " · deadline $it" }.orEmpty()}"),
                beforeText = beforeText,
                fields = listOf(
                    ConfirmField("Name", merged.name, before = current.name.takeIf { it != merged.name }),
                    ConfirmField(
                        "Target",
                        munimMoney(merged.targetAmount, merged.currency),
                        before = munimMoney(current.targetAmount, current.currency)
                            .takeIf { current.targetAmount != merged.targetAmount },
                    ),
                    ConfirmField("Deadline", merged.endDate ?: "—", before = current.endDate?.takeIf { it != merged.endDate }),
                ),
                execute = {
                    goals.update(id, merged).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", id); put("updated", true) },
                        undo = UndoAction("restore_goal_edit", id, undoExtra),
                        resultId = id,
                    )
                },
            ))
        }
        "edit_contact" -> {
            val id = args.str("id") ?: return ToolOutcome.Error("id is required — use list_contacts to find one")
            val current = contacts.load().getOrThrow().contacts.firstOrNull { it.contact.id == id }?.contact
                ?: return ToolOutcome.Error("Contact not found — use list_contacts to get a valid id")
            val type = (args.str("type") ?: current.type).trim().lowercase()
            if (type !in setOf("customer", "supplier", "other")) {
                return ToolOutcome.Error("type must be customer, supplier or other")
            }
            val email = args.str("email") ?: current.email
            if (email != null && !email.contains("@")) {
                return ToolOutcome.Error("email does not look like an email address")
            }
            val merged = ContactInput(
                name = args.str("name") ?: current.name,
                type = type,
                phone = args.str("phone") ?: current.phone,
                email = email,
                address = args.str("address") ?: current.address,
                notes = current.notes,
            )
            val beforeText = "${current.name} · ${current.type}" +
                (current.phone?.let { " · $it" }.orEmpty()) + (current.email?.let { " · $it" }.orEmpty())
            val afterText = "${merged.name} · ${merged.type}" +
                (merged.phone?.let { " · $it" }.orEmpty()) + (merged.email?.let { " · $it" }.orEmpty())
            val undoExtra = jsonText {
                put("name", current.name); put("type", current.type)
                current.phone?.let { put("phone", it) }; current.email?.let { put("email", it) }
                current.address?.let { put("address", it) }; current.notes?.let { put("notes", it) }
            }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Edit contact",
                diffLines = listOf("Before: $beforeText", "After: $afterText"),
                beforeText = beforeText,
                fields = listOf(
                    ConfirmField("Name", merged.name, before = current.name.takeIf { it != merged.name }),
                    ConfirmField("Type", merged.type, before = current.type.takeIf { it != merged.type }),
                    ConfirmField("Phone", merged.phone ?: "—", before = current.phone?.takeIf { it != merged.phone }),
                    ConfirmField("Email", merged.email ?: "—", before = current.email?.takeIf { it != merged.email }),
                ),
                execute = {
                    contacts.update(id, merged).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", id); put("updated", true) },
                        undo = UndoAction("restore_contact_edit", id, undoExtra),
                        resultId = id,
                    )
                },
            ))
        }

        // ---------- Gated writes (confirmation required) ----------
        "edit_transaction" -> {
            val id = args.str("id") ?: return ToolOutcome.Error("id is required — use search_transactions to find one")
            val snap = transactions.load().getOrThrow()
            val current = snap.items.firstOrNull { it.id == id }
                ?: return ToolOutcome.Error("Transaction not found — use search_transactions to get a valid id")
            val description = args.str("description") ?: current.description
            val amount = args.num("amount")?.let { munimAmountOrNull(it) }
                ?: if (args["amount"] != null) return ToolOutcome.Error("amount must be greater than zero") else current.amount
            val direction = args.str("direction")?.let { munimDirectionOrNull(it) ?: return ToolOutcome.Error("direction must be \"in\" or \"out\"") }
                ?: current.direction
            val date = args.str("date")?.let { munimIsoDateOrNull(it) ?: return ToolOutcome.Error("date must be YYYY-MM-DD") }
                ?: current.date
            val accountId = args.str("accountId") ?: current.accountId ?: return ToolOutcome.Error("accountId is required")
            val categoryId = args.str("categoryId") ?: current.categoryId
            validateTransactionInput(description, amount, accountId, date, direction)?.let {
                return ToolOutcome.Error(it)
            }
            val account = snap.accounts.firstOrNull { it.id == accountId }
                ?: return ToolOutcome.Error("accountId not found — use account_balances to get a valid account id")
            val beforeInput = TransactionInput(current.description, current.amount, current.direction, current.date, current.accountId ?: accountId, current.categoryId)
            val before = "${current.description} · ${munimMoney(current.amount, current.currency)} · ${current.direction} · ${current.date}"
            val after = "$description · ${munimMoney(amount, account.currency)} · $direction · $date"
            // Real undo payload: the full pre-edit input replayed through update().
            val undoExtra = jsonText {
                put("description", beforeInput.description); put("amount", beforeInput.amount)
                put("direction", beforeInput.direction); put("date", beforeInput.date)
                put("accountId", beforeInput.accountId)
                beforeInput.categoryId?.let { put("categoryId", it) }
            }
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Edit transaction",
                diffLines = listOf("Before: $before", "After: $after", "Account: ${account.name} (${account.currency})"),
                beforeText = before,
                fields = listOf(
                    ConfirmField("Description", description, before = current.description.takeIf { it != description }),
                    ConfirmField(
                        "Amount",
                        munimMoney(amount, account.currency),
                        before = munimMoney(current.amount, current.currency).takeIf { current.amount != amount },
                    ),
                    ConfirmField("Date", date, before = current.date.takeIf { it != date }),
                    ConfirmField("Account", "${account.name} (${account.currency})"),
                ),
                execute = {
                    transactions.update(id, TransactionInput(description, amount, direction, date, accountId, categoryId)).getOrThrow()
                    ToolAuto(
                        resultText = jsonText { put("id", id); put("updated", true) },
                        undo = UndoAction("restore_transaction_edit", id, undoExtra),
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
                fields = found.map { (_, label) -> ConfirmField("Delete", label) },
                destructive = true,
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
                // No repository restore exists yet — honest no-undo (null hides the Undo button).
                ToolAuto(jsonText { put("id", id); put("deleted", true); put("undoAvailable", false) }, null, id)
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
                // No repository restore exists yet — honest no-undo (null hides the Undo button).
                ToolAuto(jsonText { put("id", id); put("deleted", true); put("undoAvailable", false) }, null, id)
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
                // No repository restore exists yet — honest no-undo (null hides the Undo button).
                ToolAuto(jsonText { put("id", id); put("deleted", true); put("undoAvailable", false) }, null, id)
            },
            idArg = args.str("id"),
        )
        "settle_up" -> {
            val groupId = args.str("groupId") ?: return ToolOutcome.Error("groupId is required — use group_balances to find one")
            val from = args.str("fromUserId") ?: return ToolOutcome.Error("fromUserId is required — use group_balances (myUserId / suggestions)")
            val to = args.str("toUserId") ?: return ToolOutcome.Error("toUserId is required — use group_balances (myUserId / suggestions)")
            val amount = munimAmountOrNull(args.num("amount")) ?: return ToolOutcome.Error("amount is required and must be greater than zero")
            val currency = munimCurrencyOrNull(args.str("currency"))
                ?: return ToolOutcome.Error("currency is required as a 3-letter code (e.g. INR, USD) — never guess it")
            if (from == to) return ToolOutcome.Error("fromUserId and toUserId must differ")
            val date = munimIsoDateOrNull(args.str("date")) ?: return ToolOutcome.Error("date must be YYYY-MM-DD (actual calendar date) or omitted for today")
            val notes = args.str("notes")
            val summary = groups.load().getOrThrow().firstOrNull { it.id == groupId }
                ?: return ToolOutcome.Error("Group not found — use group_balances to get a valid groupId")
            // Best-effort membership universe from the summary projection (nets
            // are filtered to non-zero, so also include suggestion and row ids).
            val memberIds = (
                summary.memberNets.map { it.memberId } +
                    summary.suggestions.flatMap { listOf(it.fromUserId, it.toUserId) } +
                    summary.expenses.map { it.payerUserId } +
                    summary.settlements.flatMap { listOf(it.fromUserId, it.toUserId) }
                ).distinct()
            if (from !in memberIds || to !in memberIds) {
                return ToolOutcome.Error("fromUserId/toUserId must be members of '${summary.name}' — use group_balances member ids")
            }
            val myId = runCatching { userIdProvider() }.getOrNull()
            fun who(id: String) = if (id == myId) "You" else munimShortId(id)
            val before = "No settlement recorded yet"
            val after = "${who(from)} pays ${who(to)} ${munimMoney(amount, currency)} in '${summary.name}' on $date"
            ToolOutcome.Confirm(PendingMunimAction(
                toolName = name, title = "Record settlement",
                diffLines = buildList {
                    add("Group: ${summary.name}")
                    add("Before: $before")
                    add("After: $after")
                    notes?.let { add("Notes: $it") }
                },
                beforeText = before,
                fields = buildList {
                    add(ConfirmField("Group", summary.name))
                    add(ConfirmField("From", who(from)))
                    add(ConfirmField("To", who(to)))
                    add(ConfirmField("Amount", munimMoney(amount, currency)))
                    add(ConfirmField("Date", date))
                    notes?.let { add(ConfirmField("Notes", it)) }
                },
                destructive = true,
                execute = {
                    // Repository path (same validation as Quick Add), not a raw insert.
                    val settlementId = groups.settle(groupId, from, to, amount, currency, date, notes).getOrThrow()
                    ToolAuto(jsonText { put("id", settlementId) }, UndoAction("delete_settlement", settlementId), settlementId)
                },
            ))
        }
        else -> ToolOutcome.Error("Unknown tool: $name")
    }

    /**
     * Best-effort display names for user ids (Phase 1 enrichment): profiles
     * first (RLS may only return the signed-in user's own row), then the
     * user's contacts linked to those ids. Missing names fall back to short
     * ids at the call site — never an error for a read tool.
     */
    private suspend fun memberNames(ids: Collection<String>): Map<String, String> {
        val wanted = ids.distinct().filter { it.isNotBlank() }
        if (wanted.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, String>()
        runCatching {
            val rows = SupabaseProvider.client.postgrest["profiles"]
                .select { filter { isIn("id", wanted.map { it as Any }) } }
                .decodeList<ProfileRow>()
            rows.forEach { row -> if (row.fullName.isNotBlank()) result[row.id] = row.fullName }
        }
        runCatching {
            val rows = SupabaseProvider.client.postgrest["contacts"]
                .select { filter { isIn("linked_user_id", wanted.map { it as Any }) } }
                .decodeList<ContactRow>()
            rows.forEach { row ->
                val linked = row.linkedUserId
                if (!linked.isNullOrBlank() && linked !in result) result[linked] = row.name
            }
        }
        return result
    }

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
            fields = listOf(
                ConfirmField("Item", before),
                ConfirmField("Action", "Delete (soft — recoverable from audit history)"),
            ),
            destructive = true,
            execute = { execute(id) },
        ))
    }

    /** Review-gated group expense: validate + diff now, write only on approval. */
    private suspend fun confirmGroupExpense(args: JsonObject): ToolOutcome {
        val groupId = args.str("groupId") ?: return ToolOutcome.Error("groupId is required — use group_balances to find one")
        val title = args.str("title") ?: return ToolOutcome.Error("title is required")
        val amount = munimAmountOrNull(args.num("amount")) ?: return ToolOutcome.Error("amount is required and must be greater than zero")
        val currency = munimCurrencyOrNull(args.str("currency"))
            ?: return ToolOutcome.Error("currency is required as a 3-letter code (e.g. INR, USD) — never guess it")
        val date = munimIsoDateOrNull(args.str("date")) ?: return ToolOutcome.Error("date must be YYYY-MM-DD (actual calendar date) or omitted for today")
        val payer = args.str("payerUserId") ?: userIdProvider()
        val summary = groups.load().getOrThrow().firstOrNull { it.id == groupId }
            ?: return ToolOutcome.Error("Group not found — use group_balances to get a valid groupId")
        val members = args.strList("memberUserIds").ifEmpty {
            (summary.memberNets.map { it.memberId } + payer).distinct()
        }
        if (payer !in members) return ToolOutcome.Error("payerUserId must be included in memberUserIds")
        if (members.isEmpty()) return ToolOutcome.Error("No members to split with")
        // Cent-exact split identical to GroupsRepository.createExpense
        // (per-share minor units, remainder to the payer) so the diff never lies.
        val totalCents = Math.round(amount * 100)
        val perShareCents = totalCents / members.size
        val payerShareCents = perShareCents + (totalCents - perShareCents * members.size)
        fun shareOf(member: String) = (if (member == payer) payerShareCents else perShareCents) / 100.0
        val myId = runCatching { userIdProvider() }.getOrNull()
        fun who(id: String) = if (id == myId) "You" else munimShortId(id)
        return ToolOutcome.Confirm(PendingMunimAction(
            toolName = "add_group_expense",
            title = "Split \"$title\"",
            diffLines = buildList {
                add("Group: ${summary.name} · total ${munimMoney(amount, currency)} · $date")
                add("Equal split · ${members.size} people")
                members.forEach { member ->
                    val shareText = munimMoney(shareOf(member), currency)
                    add(if (member == payer) "Paid by ${who(member)}: $shareText" else "${who(member)} owes: $shareText")
                }
            },
            beforeText = "Nothing recorded yet",
            fields = listOf(
                ConfirmField("Group", summary.name),
                ConfirmField("Title", title),
                ConfirmField("Total", munimMoney(amount, currency)),
                ConfirmField("Split", "Equal · ${members.size} people"),
                ConfirmField("Paid by", who(payer)),
                ConfirmField("Date", date),
            ),
            execute = { executeGroupExpense(args, groupId, title, amount, currency, payer, members, date) },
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
        date: String,
    ): ToolAuto {
        // Write path lives in GroupsRepository (equal split, remainder to payer).
        val expenseId = groups.createExpense(
            groupId = groupId,
            title = title,
            amount = amount,
            currency = currency,
            date = date,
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
            "restore_transaction_edit" -> {
                // P0: replay the full pre-edit input captured at confirm time.
                val before = Json.parseToJsonElement(action.extra).jsonObject
                val original = TransactionInput(
                    description = before.str("description").orEmpty(),
                    amount = before.num("amount") ?: error("Undo snapshot missing amount"),
                    direction = before.str("direction") ?: "out",
                    date = before.str("date") ?: LocalDate.now().toString(),
                    accountId = before.str("accountId") ?: error("Undo snapshot missing accountId"),
                    categoryId = before.str("categoryId"),
                )
                transactions.update(action.targetId, original).getOrThrow()
                "Transaction restored to its previous values."
            }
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
                groups.deleteExpense(action.targetId).getOrThrow()
                "Group expense deleted (undo, soft)."
            }
            "delete_settlement" -> {
                groups.deleteSettlement(action.targetId).getOrThrow()
                "Settlement removed (undo)."
            }
            "delete_account" -> {
                // money_accounts has no deleted_at: deactivation is the soft path.
                SupabaseProvider.client.postgrest["money_accounts"].update(
                    AccountActiveUpdate(false),
                ) { filter { eq("id", action.targetId) } }
                "Account deactivated (undo)."
            }
            "restore_account_edit" -> {
                val before = Json.parseToJsonElement(action.extra).jsonObject
                accounts.update(
                    action.targetId,
                    AccountInput(
                        name = before.str("name").orEmpty(),
                        type = before.str("type") ?: "other",
                        currency = before.str("currency") ?: "USD",
                        openingBalance = before.num("openingBalance") ?: 0.0,
                        institution = before.str("institution"),
                        notes = before.str("notes"),
                    ),
                ).getOrThrow()
                "Account restored to its previous values."
            }
            "restore_ledger_edit" -> {
                val before = Json.parseToJsonElement(action.extra).jsonObject
                ledger.update(
                    action.targetId,
                    LedgerInput(
                        amount = before.num("amount") ?: error("Undo snapshot missing amount"),
                        direction = before.str("direction") ?: "in",
                        contactId = before.str("contactId"),
                        date = before.str("date") ?: LocalDate.now().toString(),
                        description = before.str("description").orEmpty(),
                        notes = before.str("notes"),
                        currency = before.str("currency"),
                        accountId = before.str("accountId"),
                        categoryId = before.str("categoryId"),
                    ),
                ).getOrThrow()
                "Ledger entry restored to its previous values."
            }
            "restore_budget_edit" -> {
                val before = Json.parseToJsonElement(action.extra).jsonObject
                budgets.update(
                    action.targetId,
                    BudgetInput(
                        name = before.str("name").orEmpty(),
                        amount = before.num("amount") ?: error("Undo snapshot missing amount"),
                        currency = before.str("currency") ?: "USD",
                        period = before.str("period") ?: "monthly",
                        startDate = before.str("startDate"),
                        endDate = before.str("endDate"),
                        categoryId = before.str("categoryId"),
                        rollover = (before["rollover"] as? JsonPrimitive)?.booleanOrNull ?: false,
                        recurring = (before["recurring"] as? JsonPrimitive)?.booleanOrNull ?: false,
                        notes = before.str("notes"),
                    ),
                ).getOrThrow()
                "Budget restored to its previous values."
            }
            "restore_goal_edit" -> {
                val before = Json.parseToJsonElement(action.extra).jsonObject
                goals.update(
                    action.targetId,
                    GoalInput(
                        name = before.str("name").orEmpty(),
                        targetAmount = before.num("targetAmount") ?: error("Undo snapshot missing targetAmount"),
                        currency = before.str("currency") ?: "USD",
                        startDate = before.str("startDate"),
                        endDate = before.str("endDate"),
                        priorityId = before.str("priorityId"),
                        notes = before.str("notes"),
                        status = before.str("status") ?: "active",
                    ),
                ).getOrThrow()
                "Goal restored to its previous values."
            }
            "restore_contact_edit" -> {
                val before = Json.parseToJsonElement(action.extra).jsonObject
                contacts.update(
                    action.targetId,
                    ContactInput(
                        name = before.str("name").orEmpty(),
                        type = before.str("type") ?: "other",
                        phone = before.str("phone"),
                        email = before.str("email"),
                        address = before.str("address"),
                        notes = before.str("notes"),
                    ),
                ).getOrThrow()
                "Contact restored to its previous values."
            }
            "delete_bill" -> {
                bills.softDelete(action.targetId, "Undone Munim create").getOrThrow()
                "Bill deleted (undo)."
            }
            "unavailable" -> error(action.extra.ifBlank { "Undo unavailable for this action." })
            else -> error("Undo unavailable: ${action.kind}")
        }
    }
}

private fun JsonObject.int(name: String): Int? = (this[name] as? JsonPrimitive)?.intOrNull
