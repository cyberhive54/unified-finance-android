package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ContactRow(
    val id: String,
    @SerialName("user_id") val userId: String = "",
    val name: String,
    val type: String = "other",
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    @SerialName("linked_user_id") val linkedUserId: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    val notes: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

data class ContactInput(
    val name: String,
    val type: String = "other",
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val notes: String? = null,
    val photoUrl: String? = null,
)

@Serializable
data class ContactInsert(
    @SerialName("user_id") val userId: String,
    val name: String,
    val type: String,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val notes: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
)

@Serializable
data class ContactUpdate(
    val name: String,
    val type: String,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val notes: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class SignerRequest(
    val module: String,
    val mime: String,
    val size: Int,
)

@Serializable
data class SignerResponse(
    @SerialName("cloudName") val cloudName: String,
    @SerialName("apiKey") val apiKey: String,
    @SerialName("timestamp") val timestamp: Long,
    @SerialName("signature") val signature: String,
    @SerialName("folder") val folder: String,
    @SerialName("mime") val mime: String,
)
