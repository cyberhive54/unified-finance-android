package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.LedgerContactRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.ui.common.money
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportInput(
    val personal: List<List<Any?>> = emptyList(),
    val ledger: List<List<Any?>> = emptyList(),
    val groups: List<List<Any?>> = emptyList(),
    val generatedAt: String = Instant.now().toString(),
)

private val PERSONAL_HEADERS = listOf("Date", "Title", "Category", "Direction", "Amount", "Currency")
private val LEDGER_HEADERS = listOf("Date", "Contact", "Type", "Amount", "Currency", "Description")
private val GROUP_HEADERS = listOf("Group", "Date", "Title", "Split rule", "Amount", "Currency", "Shares")

/** Every cell is quoted; spreadsheet formulas are prefixed with an apostrophe. */
fun escapeCsvCell(value: Any?): String {
    val raw = value?.toString() ?: ""
    val trimmed = raw.dropWhile { it.isWhitespace() || it == '\uFEFF' }
    val safe = if (value is String && trimmed.isNotEmpty() && trimmed.first() in "=+@-\t\r") "'$trimmed" else raw
    return "\"${safe.replace("\"", "\"\"")}\""
}

private fun csv(headers: List<String>, rows: List<List<Any?>>): String =
    (listOf(headers.map { it as Any? }) + rows).joinToString("\r\n") { row ->
        row.joinToString(",") { escapeCsvCell(it) }
    }

private fun rowsToJson(rows: List<List<Any?>>): JsonArray = JsonArray(rows.map { row ->
    JsonArray(row.map { JsonPrimitive(it?.toString() ?: "") })
})

private val snapshotJson = Json { prettyPrint = true; prettyPrintIndent = "  " }

/** One exporter: the four filenames and their contents are fixed by the locked decision. */
fun buildExportFiles(input: ExportInput): Map<String, String> {
    val snapshot = JsonObject(
        mapOf(
            "generated_at" to JsonPrimitive(input.generatedAt),
            "counts" to JsonObject(
                mapOf(
                    "personal" to JsonPrimitive(input.personal.size),
                    "ledger" to JsonPrimitive(input.ledger.size),
                    "split" to JsonPrimitive(input.groups.size),
                ),
            ),
            "personal" to rowsToJson(input.personal),
            "ledger" to rowsToJson(input.ledger),
            "groups" to rowsToJson(input.groups),
        ),
    )
    return linkedMapOf(
        "personal.csv" to csv(PERSONAL_HEADERS, input.personal),
        "ledger.csv" to csv(LEDGER_HEADERS, input.ledger),
        "groups.csv" to csv(GROUP_HEADERS, input.groups),
        "snapshot.json" to snapshotJson.encodeToString(JsonObject.serializer(), snapshot),
    )
}

fun writeExportZip(files: Map<String, String>): ByteArray = ByteArrayOutputStream().use { buffer ->
    ZipOutputStream(buffer).use { zip ->
        files.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    buffer.toByteArray()
}

/** Seam for JVM tests; reads only, never writes a source row. */
interface ExportDataSource {
    suspend fun personalEntries(userId: String): List<TransactionRow>
    suspend fun categories(userId: String): List<CategoryRow>
    suspend fun ledgerEntries(userId: String): List<TransactionRow>
    suspend fun contacts(userId: String): List<LedgerContactRow>
    suspend fun groups(userId: String): List<GroupRow>
    suspend fun expenses(userId: String, groupIds: List<String>): List<SplitExpenseRow>
    suspend fun shares(userId: String, groupIds: List<String>): List<SplitShareRow>
    suspend fun settlements(userId: String, groupIds: List<String>): List<SettlementRow>
}

class SupabaseExportDataSource : ExportDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun personalEntries(userId: String) = postgrest["ledger_entries"].select {
        filter { eq("user_id", userId); eq("source", "personal") }
    }.decodeList<TransactionRow>()

    override suspend fun categories(userId: String) = postgrest["categories"].select {
        filter { eq("user_id", userId) }
    }.decodeList<CategoryRow>()

    override suspend fun ledgerEntries(userId: String) = postgrest["ledger_entries"].select {
        filter { eq("user_id", userId); eq("source", "ledger") }
    }.decodeList<TransactionRow>()

    override suspend fun contacts(userId: String) = postgrest["contacts"].select {
        filter { eq("user_id", userId) }
    }.decodeList<LedgerContactRow>()

    override suspend fun groups(userId: String) = postgrest["groups"].select {
        filter { eq("user_id", userId) }
    }.decodeList<GroupRow>()

    override suspend fun expenses(userId: String, groupIds: List<String>): List<SplitExpenseRow> =
        if (groupIds.isEmpty()) emptyList() else postgrest["split_expenses"].select {
            filter { isIn("group_id", groupIds.map { it as Any }) }
        }.decodeList<SplitExpenseRow>()

    override suspend fun shares(userId: String, groupIds: List<String>): List<SplitShareRow> =
        if (groupIds.isEmpty()) emptyList() else postgrest["split_shares"].select {
            filter { isIn("group_id", groupIds.map { it as Any }) }
        }.decodeList<SplitShareRow>()

    override suspend fun settlements(userId: String, groupIds: List<String>): List<SettlementRow> =
        if (groupIds.isEmpty()) emptyList() else postgrest["settlements"].select {
            filter { isIn("group_id", groupIds.map { it as Any }) }
        }.decodeList<SettlementRow>()
}

class ExportRepository(
    private val source: ExportDataSource = SupabaseExportDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to export")
    },
) {
    suspend fun buildInput(): Result<ExportInput> = runCatching {
        val userId = userIdProvider()
        val categories = source.categories(userId).associate { it.id to it.name }
        val contacts = source.contacts(userId).associate { it.id to it.name }
        val groups = source.groups(userId)
        val groupIds = groups.map { it.id }
        val groupNames = groups.associate { it.id to it.name }
        val expenses = source.expenses(userId, groupIds).filter { it.deletedAt == null }
        val shares = source.shares(userId, groupIds)
        ExportInput(
            personal = source.personalEntries(userId).filter { it.deletedAt == null }.map { row ->
                listOf(
                    row.date, row.description, categories[row.categoryId] ?: "Uncategorized",
                    if (row.direction == "in") "Income" else "Expense",
                    money(row.currency, row.amount).substringAfter(' '), row.currency,
                )
            },
            ledger = source.ledgerEntries(userId).filter { it.deletedAt == null }.map { row ->
                listOf(
                    row.date, contacts[row.contactId] ?: "Unspecified", labelForDirection(row.direction),
                    money(row.currency, row.amount).substringAfter(' '), row.currency, row.description,
                )
            },
            groups = expenses.map { expense ->
                listOf(
                    groupNames[expense.groupId] ?: "Unknown group", expense.date, expense.title,
                    expense.splitRule, money(expense.currency, expense.amount).substringAfter(' '),
                    expense.currency, shares.count { it.splitExpenseId == expense.id },
                )
            },
        )
    }

    suspend fun exportZip(): Result<ByteArray> = runCatching {
        writeExportZip(buildExportFiles(buildInput().getOrThrow()))
    }
}
