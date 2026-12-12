package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BillRow(
    val id: String,
    @SerialName("user_id") val userId: String = "",
    @SerialName("ledger_entry_id") val ledgerEntryId: String? = null,
    @SerialName("contact_id") val contactId: String? = null,
    @SerialName("attachment_id") val attachmentId: String? = null,
    @SerialName("bill_number") val billNumber: String? = null,
    @SerialName("bill_date") val billDate: String? = null,
    @SerialName("bill_amount") @Serializable(with = MoneySerializer::class) val billAmount: Double? = null,
    val notes: String? = null,
    @SerialName("image_url") val imageUrl: String,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

data class BillInput(
    val imageUrl: String,
    val ledgerEntryId: String? = null,
    val contactId: String? = null,
    val billNumber: String? = null,
    val billDate: String? = null,
    val billAmount: Double? = null,
    val notes: String? = null,
)

@Serializable
data class BillInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("ledger_entry_id") val ledgerEntryId: String? = null,
    @SerialName("contact_id") val contactId: String? = null,
    @SerialName("attachment_id") val attachmentId: String? = null,
    @SerialName("bill_number") val billNumber: String? = null,
    @SerialName("bill_date") val billDate: String? = null,
    @SerialName("bill_amount") @Serializable(with = MoneySerializer::class) val billAmount: Double? = null,
    val notes: String? = null,
    @SerialName("image_url") val imageUrl: String,
)

@Serializable
data class AttachmentRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    val folder: String,
    @SerialName("public_id") val publicId: String,
    val url: String,
    @SerialName("resource_type") val resourceType: String = "image",
    @SerialName("mime_type") val mimeType: String,
    val bytes: Long,
    @SerialName("entity_type") val entityType: String,
    @SerialName("entity_id") val entityId: String,
)

@Serializable
data class AttachmentEntityUpdate(
    @SerialName("entity_id") val entityId: String,
)

@Serializable
data class AttachmentInsert(
    @SerialName("user_id") val userId: String,
    val folder: String,
    @SerialName("public_id") val publicId: String,
    val url: String,
    @SerialName("resource_type") val resourceType: String = "image",
    @SerialName("mime_type") val mimeType: String,
    val bytes: Long,
    @SerialName("entity_type") val entityType: String,
    @SerialName("entity_id") val entityId: String,
)

data class BillUpload(val url: String, val publicId: String)
