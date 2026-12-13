package com.ezfinance.app.data.repository

import com.ezfinance.app.BuildConfig
import com.ezfinance.app.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.HttpURLConnection
import java.net.URL

/** Row inserted into `public.support_requests` (migration 0016, drafted — applied only on user go). */
@Serializable
data class SupportInsert(
    @SerialName("user_id") val userId: String,
    val source: String,
    val type: String,
    val subject: String,
    val details: String,
    @SerialName("app_version") val appVersion: String,
    @SerialName("device_model") val deviceModel: String,
    @SerialName("screenshot_path") val screenshotPath: String? = null,
)

/** Minimal acknowledgement decoded from the insert response (RLS insert-own). */
@Serializable
data class SupportAck(val id: String)

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface SupportDataSource {
    suspend fun insert(row: SupportInsert): Result<Unit>
}

class SupabaseSupportDataSource : SupportDataSource {
    override suspend fun insert(row: SupportInsert): Result<Unit> = runCatching {
        SupabaseProvider.client.postgrest["support_requests"]
            .insert(row) { select() }
            .decodeSingle<SupportAck>()
        Unit
    }
}

/**
 * Sends one queued support entry: optional private screenshot upload to the
 * `support-attachments` bucket (direct Storage REST call with the session token,
 * same pattern as the attachments signer bridge), then the table insert.
 */
class SupportRepository(
    private val dataSource: SupportDataSource = SupabaseSupportDataSource(),
    private val screenshotUploader: suspend (path: String, bytes: ByteArray, mime: String) -> Result<Unit> =
        { path, bytes, mime -> uploadSupportScreenshot(path, bytes, mime) },
) {

    suspend fun send(entry: SupportQueueEntry, screenshotBytes: ByteArray?): Result<Unit> = runCatching {
        require(entry.userId.isNotBlank()) { "Not signed in" }
        var screenshotPath: String? = null
        if (screenshotBytes != null) {
            val mime = entry.screenshotMime ?: "image/jpeg"
            require(validScreenshotMime(mime)) { "Unsupported screenshot type" }
            require(screenshotBytes.size in 1..SUPPORT_SCREENSHOT_MAX_BYTES) {
                "Screenshot must be between 1 byte and 3 MB"
            }
            val ext = when (mime) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            screenshotPath = "${entry.userId}/${entry.id}/screenshot.$ext"
            screenshotUploader(screenshotPath, screenshotBytes, mime).getOrThrow()
        }
        dataSource.insert(
            SupportInsert(
                userId = entry.userId,
                source = entry.source,
                type = entry.type,
                subject = entry.subject.trim(),
                details = entry.details.trim(),
                appVersion = entry.appVersion,
                deviceModel = entry.deviceModel,
                screenshotPath = screenshotPath,
            ),
        ).getOrThrow()
    }
}

/**
 * Supabase Storage upload over HTTPS with the signed-in session token.
 * Path convention "<user_id>/<request_id>/screenshot.<ext>" matches the
 * insert-own storage policy in migration 0016; upsert makes retries idempotent.
 */
private suspend fun uploadSupportScreenshot(
    path: String,
    bytes: ByteArray,
    mime: String,
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val base = BuildConfig.SUPABASE_URL.trimEnd('/')
        require(validSignerUrl(base)) { "Supabase URL must use HTTPS" }
        val token = SupabaseProvider.client.auth.currentSessionOrNull()?.accessToken
            ?: error("Not signed in")
        // Path segments are uuids/fixed names by construction; encode defensively anyway.
        val encodedPath = path.split('/').joinToString("/") { segment ->
            java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        val connection = URL("$base/storage/v1/object/support-attachments/$encodedPath")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            connection.setRequestProperty("Content-Type", mime)
            connection.setRequestProperty("x-upsert", "true")
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            require(code in 200..299) { "Screenshot upload failed (HTTP $code)" }
        } finally {
            connection.disconnect()
        }
    }
}
