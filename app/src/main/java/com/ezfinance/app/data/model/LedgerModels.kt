package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class LedgerContactRow(val id: String, val name: String)

@Serializable
data class LedgerBillRefRow(@SerialName("ledger_entry_id") val ledgerEntryId: String? = null)

@Serializable
data class ActivityInsert(
    @SerialName("user_id") val userId: String,
    val kind: String,
    val summary: String,
    @SerialName("entity_type") val entityType: String = "ledger",
    @SerialName("entity_id") val entityId: String? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class LedgerEntryInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("contact_id") val contactId: String? = null,
    val direction: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String = "USD",
    @SerialName("fx_rate_to_usd") @Serializable(with = MoneySerializer::class) val fxRateToUsd: Double,
    val date: String,
    val description: String,
    val notes: String? = null,
    val source: String = "ledger",
    val frequency: String = "one_time",
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class LedgerEntryUpdate(
    @SerialName("contact_id") val contactId: String? = null,
    val direction: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String,
    @SerialName("fx_rate_to_usd") @Serializable(with = MoneySerializer::class) val fxRateToUsd: Double,
    val date: String,
    val description: String,
    val notes: String? = null,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class LedgerSoftDeleteUpdate(
    @SerialName("deleted_at") val deletedAt: String,
    @SerialName("updated_at") val updatedAt: String,
)
