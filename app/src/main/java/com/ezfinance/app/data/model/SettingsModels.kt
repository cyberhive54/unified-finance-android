package com.ezfinance.app.data.model

// CategoryRow / ExchangeRateRow live in TransactionModels.kt (canonical models).

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Shared DB settings row (web `SettingsRow` parity). Density/modules are
 *  preserved untouched by Android until their deferred pass. */
@Serializable
data class SettingsRow(
    @SerialName("user_id") val userId: String,
    val theme: String = "forest",
    val mode: String = "system",
    val amoled: Boolean = false,
    val density: String = "comfortable",
    @SerialName("default_currency") val defaultCurrency: String = "USD",
    val locale: String = "en-US",
    val timezone: String = "UTC",
    @SerialName("number_locale") val numberLocale: String = "en-US",
    @SerialName("date_format") val dateFormat: String = "locale",
    @SerialName("week_start") val weekStart: Int = 1,
    val notifications: JsonObject = JsonObject(emptyMap()),
    val modules: JsonObject = JsonObject(emptyMap()),
)

/** Single-purpose patches: every field is always present, so deferred columns
 *  (density, modules) can never be wiped by an Android write. */
@Serializable
data class SettingsThemePatch(
    val theme: String,
    val mode: String,
    val amoled: Boolean,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class SettingsFormatPatch(
    @SerialName("default_currency") val defaultCurrency: String,
    val timezone: String,
    @SerialName("number_locale") val numberLocale: String,
    @SerialName("date_format") val dateFormat: String,
    @SerialName("week_start") val weekStart: Int,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class SettingsNotificationsPatch(
    val notifications: JsonObject,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class ProfileRow(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("default_currency") val defaultCurrency: String = "USD",
    val locale: String = "en-US",
    val timezone: String = "UTC",
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class ProfileUpdate(
    @SerialName("full_name") val fullName: String,
    val timezone: String,
    val locale: String,
    @SerialName("avatar_url") val avatarUrl: String?,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class CategoryInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("group_id") val groupId: String? = null,
    val name: String,
    val kind: String,
    val color: String? = null,
    val icon: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
)

@Serializable
data class CategoryUpdate(
    val name: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class PriorityInsert(
    @SerialName("user_id") val userId: String,
    val name: String,
    val rank: Int,
    val color: String? = null,
)

@Serializable
data class PriorityUpdate(
    val name: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class ExchangeRateInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("from_currency") val fromCurrency: String,
    @SerialName("to_currency") val toCurrency: String,
    @SerialName("rate") @Serializable(with = MoneySerializer::class) val rate: Double,
    @SerialName("as_of") val asOf: String,
    val source: String,
)
