package com.ezfinance.app.data.model

import com.ezfinance.app.domain.LedgerEntry
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double

/** PostgREST can return numeric(18,4) as a JSON number or a string. */
object MoneySerializer : KSerializer<Double> {
    override val descriptor = PrimitiveSerialDescriptor("Money", PrimitiveKind.DOUBLE)

    override fun deserialize(decoder: Decoder): Double {
        val element = JsonElement.serializer().deserialize(decoder)
        return (element as? JsonPrimitive)?.double ?: 0.0
    }

    override fun serialize(encoder: Encoder, value: Double) = encoder.encodeDouble(value)
}

@Serializable
data class AccountRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    val type: String,
    val currency: String,
    @SerialName("opening_balance") @Serializable(with = MoneySerializer::class) val openingBalance: Double,
    val institution: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    val notes: String? = null,
)

@Serializable
data class AccountInsert(
    @SerialName("user_id") val userId: String,
    val name: String,
    val type: String,
    val currency: String,
    @SerialName("opening_balance") @Serializable(with = MoneySerializer::class) val openingBalance: Double,
    val institution: String? = null,
    val notes: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
)

@Serializable
data class LedgerEntryRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val direction: String,
    val source: String,
    @SerialName("account_id") val accountId: String? = null,
    val currency: String,
    @SerialName("fx_rate_to_usd") @Serializable(with = MoneySerializer::class) val fxRateToUsd: Double? = null,
    val date: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain() = LedgerEntry(
        id = id,
        userId = userId,
        amount = amount,
        direction = direction,
        source = source,
        accountId = accountId,
        currency = currency,
        fxRateToUsd = fxRateToUsd,
        date = date,
        deletedAt = deletedAt,
    )
}
