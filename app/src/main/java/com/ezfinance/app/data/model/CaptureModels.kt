package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** One staged AutoCapture row (supabase/migrations/0011_capture_items.sql). */
@Serializable
data class CapturedItemRow(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("dedup_hash") val dedupHash: String,
    val source: String,
    val sender: String = "",
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("raw_body") val rawBody: String? = null,
    val parsed: JsonObject = JsonObject(emptyMap()),
    val confidence: String = "low",
    val status: String = "detected",
    @SerialName("linked_transaction_id") val linkedTransactionId: String? = null,
    @SerialName("possible_duplicate") val possibleDuplicate: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class CaptureRuleRow(
    val id: String = "",
    @SerialName("user_id") val userId: String,
    @SerialName("merchant_keyword") val merchantKeyword: String,
    val category: String? = null,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class CapturedStatusUpdate(
    val status: String,
    @SerialName("linked_transaction_id") val linkedTransactionId: String? = null,
    @SerialName("raw_body") val rawBody: String? = null,
)

/** Replaces parsed fields + confidence on a still-detected item (Munim scan enhancement). */
@Serializable
data class CapturedParsedUpdate(
    val parsed: JsonObject,
    val confidence: String,
)

/** Parsed fields carried inside the `parsed` jsonb column. Null amount = amount-missing state. */
data class CapturedFields(
    val amount: Double? = null,
    val direction: String = "",
    val merchant: String? = null,
    val accountLast4: String? = null,
    val currency: String = "INR",
    val ref: String? = null,
    val categoryHint: String? = null,
    /** Balance stated in the source message (audit refinement: stored for corroboration). */
    val balanceAfter: Double? = null,
    /** Repository-resolved account suggestion (learned link or last-4 match); null = unresolved. */
    val suggestedAccountId: String? = null,
    /** Repository-resolved strong contact match for Ledger routing suggestions. */
    val suggestedContactId: String? = null,
    /** Capture sources merged into this item (sms_live, notification, scan…). */
    val sources: List<String> = emptyList(),
    /** OCR-extracted transaction date (yyyy-MM-dd) for scan items; null = captured date. */
    val dateStr: String? = null,
    /** Local cache paths for scan thumbnails/originals (device-local, not synced). */
    val thumbPath: String? = null,
    val originalPath: String? = null,
)

fun CapturedFields.toJson(): JsonObject = buildJsonObject {
    amount?.let { put("amount", it) }
    put("direction", direction)
    merchant?.let { put("merchant", it) }
    accountLast4?.let { put("accountLast4", it) }
    put("currency", currency)
    ref?.let { put("ref", it) }
    categoryHint?.let { put("categoryHint", it) }
    dateStr?.let { put("dateStr", it) }
    thumbPath?.let { put("thumbPath", it) }
    originalPath?.let { put("originalPath", it) }
    balanceAfter?.let { put("balanceAfter", it) }
    suggestedAccountId?.let { put("suggestedAccountId", it) }
    suggestedContactId?.let { put("suggestedContactId", it) }
    if (sources.isNotEmpty()) {
        put("sources", kotlinx.serialization.json.JsonArray(sources.map { JsonPrimitive(it) }))
    }
}

fun fieldsFromJson(json: JsonObject): CapturedFields = CapturedFields(
    amount = (json["amount"] as? JsonPrimitive)?.doubleOrNull,
    direction = (json["direction"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
    merchant = (json["merchant"] as? JsonPrimitive)?.contentOrNull,
    accountLast4 = (json["accountLast4"] as? JsonPrimitive)?.contentOrNull,
    currency = (json["currency"] as? JsonPrimitive)?.contentOrNull ?: "INR",
    ref = (json["ref"] as? JsonPrimitive)?.contentOrNull,
    categoryHint = (json["categoryHint"] as? JsonPrimitive)?.contentOrNull,
    dateStr = (json["dateStr"] as? JsonPrimitive)?.contentOrNull,
    thumbPath = (json["thumbPath"] as? JsonPrimitive)?.contentOrNull,
    originalPath = (json["originalPath"] as? JsonPrimitive)?.contentOrNull,
    balanceAfter = (json["balanceAfter"] as? JsonPrimitive)?.doubleOrNull,
    suggestedAccountId = (json["suggestedAccountId"] as? JsonPrimitive)?.contentOrNull,
    suggestedContactId = (json["suggestedContactId"] as? JsonPrimitive)?.contentOrNull,
    sources = (json["sources"] as? kotlinx.serialization.json.JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        ?.filter { it.isNotBlank() }
        .orEmpty(),
)
