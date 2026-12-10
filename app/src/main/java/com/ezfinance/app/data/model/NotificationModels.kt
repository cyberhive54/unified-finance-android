package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NotificationRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("group_id") val groupId: String? = null,
    val kind: String,
    val title: String,
    val body: String? = null,
    @SerialName("entity_type") val entityType: String? = null,
    @SerialName("entity_id") val entityId: String? = null,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class NotificationReadUpdate(
    @SerialName("read_at") val readAt: String,
)
