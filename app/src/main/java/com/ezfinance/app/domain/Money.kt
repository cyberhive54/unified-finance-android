package com.ezfinance.app.domain

import kotlin.math.round

/** Pure Kotlin value types. No Android, Supabase or I/O imports in this package. */

data class LedgerEntry(
    val id: String,
    val userId: String = "",
    val amount: Double,
    val direction: String,
    val source: String = "personal",
    val accountId: String? = null,
    val contactId: String? = null,
    val categoryId: String? = null,
    val transferPairId: String? = null,
    val currency: String = "USD",
    val fxRateToUsd: Double? = null,
    val date: String = "",
    val deletedAt: String? = null,
)

data class SplitExpense(
    val id: String,
    val payerUserId: String? = null,
    val amount: Double,
    val currency: String,
    val splitRule: String? = null,
    val date: String? = null,
    val deletedAt: String? = null,
)

data class SplitShare(
    val id: String,
    val splitExpenseId: String,
    val userId: String? = null,
    val contactId: String? = null,
    val shareAmount: Double,
    val paidAmount: Double? = null,
    val currency: String,
)

data class Settlement(
    val id: String,
    val fromUserId: String,
    val toUserId: String,
    val amount: Double,
    val currency: String,
)

data class RateSnapshot(
    val rateToUsd: Double,
    val asOf: String,
    val estimated: Boolean,
)

data class DisplayConversion(
    val value: Double,
    val estimated: Boolean,
)

data class SimplifiedDebt(
    val fromUserId: String,
    val toUserId: String,
    val amount: Double,
    val currency: String,
)

sealed interface BalanceInput {
    val amount: Double
    val currency: String

    data class Net(val userId: String, override val amount: Double, override val currency: String) : BalanceInput
    data class Pairwise(
        val fromUserId: String,
        val toUserId: String,
        override val amount: Double,
        override val currency: String,
    ) : BalanceInput
}

fun roundMoney(amount: Double): Double = round(amount * 100) / 100
