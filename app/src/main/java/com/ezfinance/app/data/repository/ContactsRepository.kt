package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.ContactInsert
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.ContactUpdate
import com.ezfinance.app.data.model.SignerRequest
import com.ezfinance.app.data.model.SignerResponse
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.toLedgerEntry
import com.ezfinance.app.domain.BalanceEngine
import com.ezfinance.app.domain.roundMoney
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlin.math.floor

data class ScoredContact(val contact: ContactRow, val score: Int)
data class ContactActivity(val count: Int, val lastDate: String, val lastAmount: Double?)
data class ContactSummary(
    val contact: ContactRow,
    val balance: Double,
    val activity: ContactActivity,
    val currency: String = "USD",
)

data class ContactsSnapshot(val contacts: List<ContactSummary>)

private fun normalized(value: String?): String = value?.trim()?.lowercase().orEmpty()

/** Web parity: name weight 1000, phone/email 400; a prefix always outranks a substring. */
fun scoreContact(name: String?, phone: String?, email: String?, query: String): Int {
    val needle = normalized(query)
    if (needle.isBlank()) return 0
    var best = 0
    listOf(name to 1000, phone to 400, email to 400).forEach { (value, weight) ->
        val text = normalized(value)
        if (text.isEmpty()) return@forEach
        if (text.startsWith(needle)) {
            best = maxOf(best, weight + (100 - minOf(text.length, 99)))
        } else {
            val index = text.indexOf(needle)
            if (index >= 0) best = maxOf(best, floor(weight / 2.0).toInt() - index)
        }
    }
    return best
}

fun smartSearchContacts(contacts: List<ContactRow>, query: String): List<ScoredContact> {
    if (query.isBlank()) return contacts.map { ScoredContact(it, 0) }
    return contacts.map { scoreContact(it.name, it.phone, it.email, query) to it }
        .filter { (score, _) -> score > 0 }
        .sortedWith(compareByDescending<Pair<Int, ContactRow>> { it.first }.thenBy { it.second.name })
        .map { (score, contact) -> ScoredContact(contact, score) }
}

/**
 * Canonical engine only; zero balances are kept so "settled up" can be derived.
 * Audit H4: a contact's entries are grouped by currency first; when a contact
 * spans currencies the summary balance uses the latest entry's currency subset
 * (the summary model holds one currency) — other currencies remain visible in
 * the Ledger per-currency KPIs, never blended into this number.
 */
fun contactBalances(contacts: List<ContactRow>, entries: List<TransactionRow>): Map<String, Double> {
    val domain = entries.filter { it.deletedAt == null }.map { it.toLedgerEntry() }
    return contacts.associate { contact ->
        val rows = domain.filter { it.contactId == contact.id }
        val latestCurrency = rows.maxByOrNull { it.date }?.currency ?: "USD"
        val subset = rows.filter { it.currency == latestCurrency }
        contact.id to roundMoney(BalanceEngine.computeContactBalance(subset, contact.id))
    }
}

fun activityFor(entries: List<TransactionRow>): ContactActivity {
    var count = 0
    var lastDate = ""
    var lastAmount: Double? = null
    for (entry in entries) {
        if (entry.deletedAt != null) continue
        count++
        if (entry.date > lastDate) {
            lastDate = entry.date
            lastAmount = entry.amount
        }
    }
    return ContactActivity(count, lastDate, lastAmount)
}

/** Nine sorts; missing "recent" dates go last, other ties break by name ascending. */
fun sortContacts(
    contacts: List<ContactRow>,
    sort: String,
    balances: Map<String, Double>,
    lastDates: Map<String, String>,
): List<ContactRow> {
    val byName = compareBy<ContactRow> { it.name }
    return when (sort) {
        "name-asc" -> contacts.sortedWith(byName)
        "name-desc" -> contacts.sortedWith(byName.reversed())
        "added-desc" -> contacts.sortedWith(compareByDescending<ContactRow> { it.createdAt }.then(byName))
        "added-asc" -> contacts.sortedWith(compareBy<ContactRow> { it.createdAt }.then(byName))
        "balance-desc" -> contacts.sortedWith(compareByDescending<ContactRow> { balances[it.id] ?: 0.0 }.then(byName))
        "balance-asc" -> contacts.sortedWith(compareBy<ContactRow> { balances[it.id] ?: 0.0 }.then(byName))
        "recent-desc", "recent-asc" -> {
            val newestFirst = sort == "recent-desc"
            contacts.sortedWith { a, b ->
                val left = lastDates[a.id].orEmpty()
                val right = lastDates[b.id].orEmpty()
                when {
                    left.isEmpty() && right.isEmpty() -> byName.compare(a, b)
                    left.isEmpty() -> 1
                    right.isEmpty() -> -1
                    else -> {
                        val comparison = left.compareTo(right)
                        (if (newestFirst) -comparison else comparison).let { if (it != 0) it else byName.compare(a, b) }
                    }
                }
            }
        }
        else -> contacts
    }
}

fun validSignerUrl(url: String): Boolean {
    if (!url.startsWith("https://", ignoreCase = true)) return false
    return runCatching {
        val parsed = URL(url)
        parsed.host.isNotBlank() && parsed.userInfo == null && (parsed.port == -1 || parsed.port == 443)
    }.getOrDefault(false)
}

/** Uploads and viewers only accept Cloudinary's HTTPS hosts. */
fun validCloudinaryUrl(url: String): Boolean {
    if (!validSignerUrl(url)) return false
    val host = URL(url).host.lowercase()
    return host == "res.cloudinary.com" || host.endsWith(".cloudinary.com")
}

private const val MAX_RESPONSE_BYTES = 256 * 1024

internal fun readBounded(stream: InputStream?, limit: Int = MAX_RESPONSE_BYTES): String {
    if (stream == null) return ""
    val buffer = ByteArray(8 * 1024)
    val out = java.io.ByteArrayOutputStream()
    var total = 0
    while (true) {
        val read = stream.read(buffer)
        if (read < 0) break
        total += read
        if (total > limit) error("Response exceeded the safe size limit")
        out.write(buffer, 0, read)
    }
    return out.toString(Charsets.UTF_8.name())
}

internal fun safeMultipartValue(value: String, boundary: String): String {
    require(!value.contains('\r') && !value.contains('\n') && !value.contains(boundary)) {
        "Unsafe value in signed upload response"
    }
    return value
}

private val ALLOWED_MIMES = setOf("image/jpeg", "image/png", "image/webp")

fun signerRequest(module: String, mime: String, size: Int): SignerRequest {
    require(mime in ALLOWED_MIMES) { "Only JPEG, PNG and WebP images are supported" }
    val limit = if (module == "ledger-contacts" || module == "profile") 3 * 1024 * 1024 else 6 * 1024 * 1024
    require(size in 1..limit) { "Image must be between 1 byte and ${limit / (1024 * 1024)} MB" }
    return SignerRequest(module, mime, size)
}

private val signerJson = Json { ignoreUnknownKeys = true }

/** Hosted web signer only: no secret, no unsigned preset, HTTPS enforced at the boundary. */
interface SignerBridge {
    suspend fun sign(request: SignerRequest): Result<SignerResponse>
}

class HttpSignerBridge(
    private val baseUrl: String,
    private val allowedHosts: List<String> = emptyList(),
) : SignerBridge {
    override suspend fun sign(request: SignerRequest): Result<SignerResponse> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                require(validSignerUrl(baseUrl)) { "Attachments signer must use HTTPS" }
                val host = URL(baseUrl).host.lowercase()
                require(host in allowedHosts.map { it.lowercase() }) { "Signer host is not allowlisted" }
                val endpoint = baseUrl.trimEnd('/') + "/api/attachments/sign"
                val connection = URL(endpoint).openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 60_000
                    connection.setRequestProperty("Content-Type", "application/json")
                    SupabaseProvider.client.auth.currentSessionOrNull()?.accessToken?.let { token ->
                        connection.setRequestProperty("Authorization", "Bearer $token")
                    }
                    connection.outputStream.use { it.write(signerJson.encodeToString(request).toByteArray(Charsets.UTF_8)) }
                    val code = connection.responseCode
                    val body = readBounded(if (code in 200..299) connection.inputStream else connection.errorStream)
                    check(code in 200..299) { "Signer returned HTTP $code" }
                    signerJson.decodeFromString<SignerResponse>(body)
                } finally {
                    connection.disconnect()
                }
            }
        }
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface ContactsDataSource {
    suspend fun listContacts(userId: String): List<ContactRow>
    suspend fun listEntries(userId: String): List<TransactionRow>
    suspend fun listActivities(userId: String): List<ActivityInsert>
    suspend fun insertContact(row: ContactInsert): ContactRow
    suspend fun updateContact(userId: String, id: String, row: ContactUpdate): ContactRow
    suspend fun insertActivity(row: ActivityInsert): ActivityInsert
}

class SupabaseContactsDataSource : ContactsDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listContacts(userId: String) = fetchAllPages { from, to -> postgrest["contacts"].select {

        filter { eq("user_id", userId) }
        order("name", Order.ASCENDING)
            range(from, to)
        }.decodeList<ContactRow>() }

    override suspend fun listEntries(userId: String) = fetchAllPages { from, to -> postgrest["ledger_entries"].select {

        filter {
            eq("user_id", userId)
            eq("source", "ledger")
        }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<TransactionRow>() }

    override suspend fun listActivities(userId: String) = fetchAllPages { from, to -> postgrest["activity"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<ActivityInsert>() }

    override suspend fun insertContact(row: ContactInsert) = postgrest["contacts"]
        .insert(row) { select() }
        .decodeSingle<ContactRow>()

    override suspend fun updateContact(userId: String, id: String, row: ContactUpdate) = postgrest["contacts"]
        .update(row) {
            filter { eq("id", id); eq("user_id", userId) }
            select()
        }.decodeSingle<ContactRow>()

    override suspend fun insertActivity(row: ActivityInsert) = postgrest["activity"]
        .insert(row) { select() }
        .decodeSingle<ActivityInsert>()
}

/**
 * Contacts have no deleted_at column, so an activity tombstone marks a soft
 * delete: the row stays in the database but is excluded from every read.
 */
class ContactsRepository(
    private val source: ContactsDataSource = SupabaseContactsDataSource(),
    private val signer: SignerBridge? = null,
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to manage contacts")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    suspend fun load(): Result<ContactsSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "contacts:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<ContactsSnapshot> = runCatching {
        val userId = userIdProvider()
        val entries = source.listEntries(userId)
        val deletedIds = source.listActivities(userId)
            .filter { it.kind == "contact_deleted" }
            .mapNotNull { it.entityId }
            .toSet()
        val contacts = source.listContacts(userId).filterNot { it.id in deletedIds }
        val balances = contactBalances(contacts, entries)
        ContactsSnapshot(
            contacts.map { contact ->
                val rows = entries.filter { it.contactId == contact.id }
                ContactSummary(
                    contact = contact,
                    balance = balances[contact.id] ?: 0.0,
                    activity = activityFor(rows),
                    currency = rows.maxByOrNull { it.date }?.currency ?: "USD",
                )
            },
        )
    }

    suspend fun create(input: ContactInput): Result<ContactSummary> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val created = source.insertContact(input.toInsert(userId))
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "contact_created",
                summary = "Added contact ${input.name.trim()}",
                entityId = created.id,
            ),
        )
        ContactSummary(created, 0.0, ContactActivity(0, "", null))
    }

    suspend fun update(id: String, input: ContactInput): Result<ContactSummary> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val updated = source.updateContact(
            userId,
            id,
            ContactUpdate(
                name = input.name.trim(),
                type = input.type,
                phone = input.phone?.takeIf { it.isNotBlank() },
                email = input.email?.takeIf { it.isNotBlank() },
                address = input.address?.takeIf { it.isNotBlank() },
                notes = input.notes?.takeIf { it.isNotBlank() },
                photoUrl = input.photoUrl?.takeIf { it.isNotBlank() },
                updatedAt = nowProvider(),
            ),
        )
        source.insertActivity(
            ActivityInsert(userId = userId, kind = "contact_updated", summary = "Updated a contact", entityId = id),
        )
        val entries = source.listEntries(userId).filter { it.contactId == id }
        ContactSummary(updated, contactBalances(listOf(updated), entries)[id] ?: 0.0, activityFor(entries))
    }

    /** One audit row, no hard delete; linked entries keep their amounts and dates. */
    suspend fun softDelete(id: String, reason: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val linked = source.listEntries(userId).filter { it.contactId == id }
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "contact_deleted",
                summary = "Deleted a contact",
                entityId = id,
                metadata = JsonObject(
                    mapOf(
                        "reason" to JsonPrimitive(reason),
                        "deleted_at" to JsonPrimitive(nowProvider()),
                        "linked_entries" to JsonPrimitive(linked.size),
                    ),
                ),
            ),
        )
    }

    suspend fun signUpload(mime: String, size: Int, module: String = "ledger-contacts"): Result<SignerResponse> {
        val bridge = signer ?: return Result.failure(IllegalStateException("Attachments signer is not configured"))
        return bridge.sign(signerRequest(module, mime, size))
    }

    /** Signature comes from the signed-in hosted web app; bytes go straight to Cloudinary. */
    suspend fun uploadPhoto(
        bytes: ByteArray,
        mime: String,
        module: String = "ledger-contacts",
    ): Result<String> = runCatching {
        RepoCache.invalidateAll()
        val signature = signUpload(mime, bytes.size, module).getOrThrow()
        require(signature.cloudName.matches(Regex("[A-Za-z0-9_-]+"))) { "Invalid Cloudinary cloud name" }
        val boundary = "----EZfinanceUploadBoundary"
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val connection = URL("https://api.cloudinary.com/v1_1/${signature.cloudName}/image/upload")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 15_000
                connection.readTimeout = 120_000
                connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                val body = buildMultipart(boundary, signature, bytes, mime)
                connection.outputStream.use { it.write(body) }
                val response = readBounded(connection.inputStream)
                val secureUrl = signerJson.parseToJsonElement(response).jsonObject["secure_url"]?.jsonPrimitive?.content.orEmpty()
                require(validCloudinaryUrl(secureUrl)) { "Cloudinary did not return a secure URL" }
                secureUrl
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun buildMultipart(
        boundary: String,
        signature: SignerResponse,
        bytes: ByteArray,
        mime: String,
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        fun field(name: String, value: String) {
            val safe = safeMultipartValue(value, boundary)
            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$safe\r\n".toByteArray())
        }
        field("api_key", signature.apiKey)
        field("timestamp", signature.timestamp.toString())
        field("signature", signature.signature)
        field("folder", signature.folder)
        out.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"photo\"\r\n".toByteArray())
        out.write("Content-Type: $mime\r\n\r\n".toByteArray())
        out.write(bytes)
        out.write("\r\n--$boundary--\r\n".toByteArray())
        return out.toByteArray()
    }

    private fun ContactInput.toInsert(userId: String) = ContactInsert(
        userId = userId,
        name = name.trim(),
        type = type,
        phone = phone?.takeIf { it.isNotBlank() },
        email = email?.takeIf { it.isNotBlank() },
        address = address?.takeIf { it.isNotBlank() },
        notes = notes?.takeIf { it.isNotBlank() },
        photoUrl = photoUrl?.takeIf { it.isNotBlank() },
    )
}
