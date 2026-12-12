package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.BillInput
import com.ezfinance.app.data.model.BillInsert
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.BillUpload
import com.ezfinance.app.data.model.SignerResponse
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

private const val BILL_FOLDER = "ezfinance/ledger-bills"

fun validHttpsImageUrl(url: String): Boolean = url.startsWith("https://", ignoreCase = true) &&
    runCatching { URL(url).host.isNotBlank() }.getOrDefault(false)

fun billSignerRequest(mime: String, size: Int) = signerRequest("ledger-bills", mime, size)

fun validateBill(input: BillInput): String? = when {
    input.imageUrl.isBlank() -> "A bill image is required"
    !validHttpsImageUrl(input.imageUrl) -> "Image URL must use https"
    input.billAmount != null && input.billAmount <= 0.0 -> "Amount must be greater than zero"
    input.billDate?.isNotBlank() == true && !validDate(input.billDate) -> "Bill date must be YYYY-MM-DD"
    else -> null
}

private fun validDate(value: String): Boolean = try {
    LocalDate.parse(value)
    true
} catch (error: DateTimeParseException) {
    false
}

private val billJson = Json { ignoreUnknownKeys = true }

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface BillsDataSource {
    suspend fun listBills(userId: String): List<BillRow>
    suspend fun listActivity(userId: String): List<ActivityInsert>
    suspend fun insertBill(row: BillInsert): BillRow
    suspend fun insertAttachment(row: AttachmentInsert): com.ezfinance.app.data.model.AttachmentRow
    suspend fun updateAttachmentEntity(userId: String, attachmentId: String, row: com.ezfinance.app.data.model.AttachmentEntityUpdate)
    suspend fun insertActivity(row: ActivityInsert): ActivityInsert
}

class SupabaseBillsDataSource : BillsDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listBills(userId: String) = fetchAllPages { from, to -> postgrest["ledger_bills"].select {

        filter { eq("user_id", userId) }
        order("created_at", Order.DESCENDING)
            range(from, to)
        }.decodeList<BillRow>() }

    override suspend fun listActivity(userId: String) = fetchAllPages { from, to -> postgrest["activity"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<ActivityInsert>() }

    override suspend fun insertBill(row: BillInsert) = postgrest["ledger_bills"]
        .insert(row) { select() }
        .decodeSingle<BillRow>()

    override suspend fun insertAttachment(row: AttachmentInsert) = postgrest["attachments"]
        .insert(row) { select() }
        .decodeSingle<com.ezfinance.app.data.model.AttachmentRow>()

    override suspend fun updateAttachmentEntity(userId: String, attachmentId: String, row: com.ezfinance.app.data.model.AttachmentEntityUpdate) {
        postgrest["attachments"].update(row) {
            filter {
                eq("id", attachmentId)
                eq("user_id", userId)
            }
        }
    }

    override suspend fun insertActivity(row: ActivityInsert) = postgrest["activity"]
        .insert(row) { select() }
        .decodeSingle<ActivityInsert>()
}

/**
 * ledger_bills has no deleted_at column, so an activity tombstone hides a bill
 * from reads. The attachment record is retained by design.
 */
class BillsRepository(
    private val source: BillsDataSource = SupabaseBillsDataSource(),
    private val signer: SignerBridge? = null,
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to manage bills")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    suspend fun load(): Result<List<BillRow>> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "bills:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<List<BillRow>> = runCatching {
        val userId = userIdProvider()
        val deleted = source.listActivity(userId)
            .filter { it.kind == "bill_deleted" }
            .mapNotNull { it.entityId }
            .toSet()
        source.listBills(userId).filterNot { it.id in deleted }
    }

    suspend fun create(input: BillInput): Result<BillRow> = runCatching {
        RepoCache.invalidateAll()
        validateBill(input)?.let { error(it) }
        val userId = userIdProvider()
        val publicId = input.imageUrl.substringAfterLast('/').substringBefore('?')
        val attachment = source.insertAttachment(
            AttachmentInsert(
                userId = userId,
                folder = BILL_FOLDER,
                publicId = publicId,
                url = input.imageUrl,
                mimeType = "image/*",
                bytes = 0,
                entityType = "bill",
                entityId = "pending",
            ),
        )
        val created = source.insertBill(
            BillInsert(
                userId = userId,
                ledgerEntryId = input.ledgerEntryId?.takeIf { it.isNotBlank() },
                contactId = input.contactId?.takeIf { it.isNotBlank() },
                attachmentId = attachment.id,
                billNumber = input.billNumber?.takeIf { it.isNotBlank() },
                billDate = input.billDate?.takeIf { it.isNotBlank() },
                billAmount = input.billAmount,
                notes = input.notes?.takeIf { it.isNotBlank() },
                imageUrl = input.imageUrl,
            ),
        )
        // Audit M10: replace the "pending" placeholder entity with the real bill id.
        // Best-effort: the bill already references the attachment by its real id.
        runCatching {
            source.updateAttachmentEntity(
                userId,
                attachment.id,
                com.ezfinance.app.data.model.AttachmentEntityUpdate(entityId = created.id),
            )
        }
        source.insertActivity(
            ActivityInsert(userId = userId, kind = "bill_added", summary = "Added a ledger bill", entityId = created.id),
        )
        created
    }

    /** Signature comes from the hosted web app; bytes go directly to Cloudinary. */
    suspend fun uploadImage(bytes: ByteArray, mime: String): Result<BillUpload> = runCatching {
        RepoCache.invalidateAll()
        val bridge = signer ?: error("Attachments signer is not configured")
        val signature: SignerResponse = bridge.sign(billSignerRequest(mime, bytes.size)).getOrThrow()
        require(signature.cloudName.matches(Regex("[A-Za-z0-9_-]+"))) { "Invalid Cloudinary cloud name" }
        val boundary = "----EZfinanceBillBoundary"
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val connection = URL("https://api.cloudinary.com/v1_1/${signature.cloudName}/image/upload")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 15_000
                connection.readTimeout = 120_000
                connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                val body = ByteArrayOutputStream().apply {
                    fun field(name: String, value: String) {
                        val safe = safeMultipartValue(value, boundary)
                        write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$safe\r\n".toByteArray())
                    }
                    field("api_key", signature.apiKey)
                    field("timestamp", signature.timestamp.toString())
                    field("signature", signature.signature)
                    field("folder", signature.folder)
                    write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"bill\"\r\n".toByteArray())
                    write("Content-Type: $mime\r\n\r\n".toByteArray())
                    write(bytes)
                    write("\r\n--$boundary--\r\n".toByteArray())
                }.toByteArray()
                connection.outputStream.use { it.write(body) }
                val response = readBounded(connection.inputStream)
                val json = billJson.parseToJsonElement(response).jsonObject
                val url = json["secure_url"]?.jsonPrimitive?.content.orEmpty()
                val publicId = json["public_id"]?.jsonPrimitive?.content.orEmpty()
                require(validCloudinaryUrl(url)) { "Cloudinary did not return a secure URL" }
                BillUpload(url, publicId)
            } finally {
                connection.disconnect()
            }
        }
    }

    /** One audit row; no hard delete; attachment metadata is left untouched. */
    suspend fun softDelete(id: String, reason: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val now = nowProvider()
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "bill_deleted",
                summary = "Deleted a ledger bill",
                entityId = id,
                metadata = JsonObject(
                    mapOf(
                        "reason" to JsonPrimitive(reason),
                        "deleted_at" to JsonPrimitive(now),
                        "attachment_retained" to JsonPrimitive(true),
                    ),
                ),
            ),
        )
    }
}
