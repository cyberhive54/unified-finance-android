package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class GoalLogRow(
    val id: String,
    @SerialName("goal_id") val goalId: String,
    @SerialName("user_id") val userId: String,
    val action: String,
    @Serializable(with = NullableMoneySerializer::class) val amount: Double? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class PriorityRow(
    val id: String,
    @SerialName("user_id") val userId: String = "",
    val name: String,
    val rank: Int = 0,
    val color: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class GoalInsert(
    @SerialName("user_id") val userId: String,
    val name: String,
    @SerialName("target_amount") @Serializable(with = MoneySerializer::class) val targetAmount: Double,
    val currency: String = "USD",
    val status: String = "active",
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("priority_id") val priorityId: String? = null,
    val notes: String? = null,
)

@Serializable
data class GoalUpdate(
    val name: String,
    @SerialName("target_amount") @Serializable(with = MoneySerializer::class) val targetAmount: Double,
    val currency: String,
    val status: String,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("priority_id") val priorityId: String? = null,
    val notes: String? = null,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class GoalCurrentUpdate(
    @SerialName("current_amount") @Serializable(with = MoneySerializer::class) val currentAmount: Double,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class GoalStatusUpdate(
    val status: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class GoalDeleteUpdate(
    @SerialName("deleted_at") val deletedAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class GoalLogInsert(
    @SerialName("goal_id") val goalId: String,
    @SerialName("user_id") val userId: String,
    val action: String,
    @Serializable(with = NullableMoneySerializer::class) val amount: Double? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
)

/** Only the fields needed to read canonical goal links from a ledger entry. */
@Serializable
data class GoalEntryRow(
    val id: String,
    val direction: String = "out",
    @SerialName("deleted_at") val deletedAt: String? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class EntryMetadataUpdate(val metadata: JsonObject)

data class GoalAllocation(val goalId: String, val amount: Double)

data class GoalAppearance(val color: String? = null, val icon: String? = null)

data class GoalInput(
    val name: String,
    val targetAmount: Double,
    val currency: String,
    val startDate: String? = null,
    val endDate: String? = null,
    val priorityId: String? = null,
    val notes: String? = null,
    val status: String = "active",
    val color: String? = null,
    val icon: String? = null,
)
