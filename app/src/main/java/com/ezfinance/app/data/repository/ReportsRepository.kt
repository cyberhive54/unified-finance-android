package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.resolveDateRange
import com.ezfinance.app.ui.feature.reports.CombinedRow
import com.ezfinance.app.ui.feature.reports.Convertible
import com.ezfinance.app.ui.feature.reports.ReportContactRow
import com.ezfinance.app.ui.feature.reports.ReportsSnapshot
import com.ezfinance.app.ui.feature.reports.convertRows
import com.ezfinance.app.ui.feature.reports.groupsRows
import com.ezfinance.app.ui.feature.reports.ledgerRows
import com.ezfinance.app.ui.feature.reports.personalRows
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import java.time.LocalDate

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface ReportsDataSource {
    suspend fun personalEntries(userId: String): List<TransactionRow>
    suspend fun ledgerEntries(userId: String): List<TransactionRow>
    suspend fun categories(userId: String): List<CategoryRow>
    suspend fun contacts(userId: String): List<ReportContactRow>
    suspend fun groups(userId: String): List<GroupRow>
    suspend fun expenses(userId: String, groupIds: List<String>): List<SplitExpenseRow>
    suspend fun settlements(userId: String, groupIds: List<String>): List<SettlementRow>
    suspend fun rates(userId: String): List<ExchangeRateRow>
}

class SupabaseReportsDataSource : ReportsDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun personalEntries(userId: String) = postgrest["ledger_entries"].select {
        filter {
            eq("user_id", userId)
            eq("source", "personal")
        }
    }.decodeList<TransactionRow>()

    override suspend fun ledgerEntries(userId: String) = postgrest["ledger_entries"].select {
        filter {
            eq("user_id", userId)
            eq("source", "ledger")
        }
    }.decodeList<TransactionRow>()

    override suspend fun categories(userId: String) = postgrest["categories"].select {
        filter { eq("user_id", userId) }
    }.decodeList<CategoryRow>()

    override suspend fun contacts(userId: String) = postgrest["contacts"].select {
        filter { eq("user_id", userId) }
    }.decodeList<ReportContactRow>()

    override suspend fun groups(userId: String) = postgrest["groups"].select {
        filter { eq("user_id", userId) }
    }.decodeList<GroupRow>()

    override suspend fun expenses(userId: String, groupIds: List<String>): List<SplitExpenseRow> =
        if (groupIds.isEmpty()) emptyList() else postgrest["split_expenses"].select {
            filter { isIn("group_id", groupIds.map { it as Any }) }
        }.decodeList<SplitExpenseRow>()

    override suspend fun settlements(userId: String, groupIds: List<String>): List<SettlementRow> =
        if (groupIds.isEmpty()) emptyList() else postgrest["settlements"].select {
            filter { isIn("group_id", groupIds.map { it as Any }) }
        }.decodeList<SettlementRow>()

    override suspend fun rates(userId: String) = postgrest["exchange_rates"].select {
        filter { eq("user_id", userId) }
    }.decodeList<ExchangeRateRow>()
}

/**
 * One unified Reports surface. Per-module totals stay side by side; only record
 * counts are added. A missing rate yields null, rendered as "Unconverted".
 */
class ReportsRepository(
    private val source: ReportsDataSource = SupabaseReportsDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to view reports")
    },
    private val todayProvider: () -> String = { LocalDate.now().toString() },
) {
    suspend fun load(
        preset: DatePreset,
        customFrom: String? = null,
        customTo: String? = null,
        displayCurrency: String = "USD",
    ): Result<ReportsSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "reports:$uid:$preset:$customFrom:$customTo:$displayCurrency") { loadUncached(preset, customFrom, customTo, displayCurrency) }
    }

    private suspend fun loadUncached(
        preset: DatePreset,
        customFrom: String? = null,
        customTo: String? = null,
        displayCurrency: String = "USD",
    ): Result<ReportsSnapshot> = runCatching {
        val userId = userIdProvider()
        val range = resolveDateRange(preset, todayProvider(), customFrom, customTo)
        val groups = source.groups(userId)
        val groupIds = groups.map { it.id }
        val rates = source.rates(userId)

        val personal = convertRows(
            personalRows(source.personalEntries(userId), source.categories(userId), range),
            { Convertible(it.id, it.amount, it.currency, it.date, it.fxRateToUsd) },
            rates,
            displayCurrency,
        )
        val ledger = convertRows(
            ledgerRows(source.ledgerEntries(userId), source.contacts(userId), range),
            { Convertible(it.id, it.amount, it.currency, it.date, it.fxRateToUsd) },
            rates,
            displayCurrency,
        )
        val groupData = groupsRows(
            groups,
            source.expenses(userId, groupIds),
            source.settlements(userId, groupIds),
            range,
        )
        val groupsConverted = convertRows(
            groupData.rows,
            { Convertible(it.id, it.amount, it.currency, it.date, it.fxRateToUsd) },
            rates,
            displayCurrency,
        )

        val combined = listOf(
            CombinedRow(
                key = "personal",
                module = "Personal finance",
                records = personal.items.size,
                detail = "Income and expenses",
                total = personal.total,
                href = "transactions",
                linkLabel = "View transactions",
            ),
            CombinedRow(
                key = "ledger",
                module = "Ledger",
                records = ledger.items.size + groupData.settlements,
                detail = "Money owed",
                total = ledger.total,
                href = "ledger",
                linkLabel = "View ledger",
            ),
            CombinedRow(
                key = "groups",
                module = "Groups",
                records = groupsConverted.items.size + groupData.settlements,
                detail = "Shared expenses",
                total = groupsConverted.total,
                href = "groups",
                linkLabel = "View groups",
            ),
        )

        ReportsSnapshot(
            personal = personal,
            ledger = ledger,
            groups = groupsConverted,
            combined = combined,
            unconverted = personal.unconverted + ledger.unconverted + groupsConverted.unconverted,
            displayCurrency = displayCurrency,
        )
    }
}
