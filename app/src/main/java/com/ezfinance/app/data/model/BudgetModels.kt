package com.ezfinance.app.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** PostgREST numeric columns arrive as a JSON number or a string; logs may be null. */
object NullableMoneySerializer : KSerializer<Double?> {
    override val descriptor = PrimitiveSerialDescriptor("NullableMoney", PrimitiveKind.DOUBLE)

    override fun deserialize(decoder: Decoder): Double? {
        val primitive = JsonElement.serializer().deserialize(decoder) as? JsonPrimitive ?: return null
        return if (primitive.isString) primitive.content.toDoubleOrNull() else primitive.doubleOrNull
    }

    override fun serialize(encoder: Encoder, value: Double?) {
        if (value == null) encoder.encodeNull() else encoder.encodeDouble(value)
    }
}

@Serializable
data class BudgetLogRow(
    val id: String,
    @SerialName("budget_id") val budgetId: String,
    @SerialName("user_id") val userId: String,
    val action: String,
    @Serializable(with = NullableMoneySerializer::class) val amount: Double? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class BudgetInsert(
    @SerialName("user_id") val userId: String,
    val name: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String = "USD",
    val period: String = "monthly",
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("parent_id") val parentId: String? = null,
    val rollover: Boolean = false,
    val recurring: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = true,
    val notes: String? = null,
)

/** Full replacement patch: every field is written, so nulls deliberately clear optional values. */
@Serializable
data class BudgetUpdate(
    val name: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val currency: String,
    val period: String,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    val rollover: Boolean = false,
    val recurring: Boolean = false,
    val notes: String? = null,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class BudgetLifecycleUpdate(
    @SerialName("deleted_at") val deletedAt: String,
    @SerialName("is_active") val isActive: Boolean = false,
    @SerialName("updated_at") val updatedAt: String,
)

/** Rollover deactivation only (audit H5): flips is_active without tombstoning the source budget. */
@Serializable
data class BudgetDeactivateUpdate(
    @SerialName("is_active") val isActive: Boolean = false,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class BudgetRecurringUpdate(
    val recurring: Boolean,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class BudgetLogInsert(
    @SerialName("budget_id") val budgetId: String,
    @SerialName("user_id") val userId: String,
    val action: String,
    @Serializable(with = NullableMoneySerializer::class) val amount: Double? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
)
