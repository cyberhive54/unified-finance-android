package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GroupRow(
    val id: String,
    val name: String,
    @SerialName("user_id") val userId: String = "",
    val description: String? = null,
    @SerialName("default_currency") val defaultCurrency: String = "USD",
    @SerialName("invite_code") val inviteCode: String? = null,
    @SerialName("member_user_ids") val memberUserIds: List<String> = emptyList(),
    val archived: Boolean = false,
    @SerialName("deleted_at") val deletedAt: String? = null,
)

@Serializable
data class SplitExpenseRow(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("payer_user_id") val payerUserId: String? = null,
    val title: String = "",
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String,
    val date: String = "",
    @SerialName("split_rule") val splitRule: String = "equal",
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("fx_rate_to_usd") @Serializable(with = MoneySerializer::class) val fxRateToUsd: Double? = null,
)

@Serializable
data class SplitShareRow(
    val id: String,
    @SerialName("split_expense_id") val splitExpenseId: String,
    @SerialName("group_id") val groupId: String,
    val userId: String? = null,
    val contactId: String? = null,
    @SerialName("share_amount") @Serializable(with = MoneySerializer::class) val shareAmount: Double,
    @SerialName("paid_amount") @Serializable(with = MoneySerializer::class) val paidAmount: Double = 0.0,
    val currency: String,
)

@Serializable
data class SettlementRow(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("from_user_id") val fromUserId: String,
    @SerialName("to_user_id") val toUserId: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String,
    val date: String = "",
)

@Serializable
data class BudgetRow(
    val id: String,
    val name: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String = "USD",
    val period: String = "monthly",
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("deleted_at") val deletedAt: String? = null,
    // New canonical fields are appended so existing positional constructors keep working.
    @SerialName("user_id") val userId: String = "",
    @SerialName("parent_id") val parentId: String? = null,
    val rollover: Boolean = false,
    val recurring: Boolean = false,
    val notes: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class GoalRow(
    val id: String,
    val name: String,
    @SerialName("target_amount") @Serializable(with = MoneySerializer::class) val targetAmount: Double,
    @SerialName("current_amount") @Serializable(with = MoneySerializer::class) val currentAmount: Double,
    val currency: String = "USD",
    val status: String = "active",
    @SerialName("deleted_at") val deletedAt: String? = null,
    // Appended so slice-1 positional constructors keep compiling.
    @SerialName("user_id") val userId: String = "",
    @SerialName("priority_id") val priorityId: String? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    val notes: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class ActivityRow(
    val id: String,
    val kind: String,
    val summary: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("group_id") val groupId: String? = null,
    @SerialName("entity_type") val entityType: String? = null,
    @SerialName("entity_id") val entityId: String? = null,
)
