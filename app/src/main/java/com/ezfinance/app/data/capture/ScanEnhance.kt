package com.ezfinance.app.data.capture

import android.graphics.Bitmap
import android.util.Base64
import com.ezfinance.app.data.munim.MunimAuditRepository
import com.ezfinance.app.data.munim.MunimChatMessage
import com.ezfinance.app.data.munim.MunimClient
import com.ezfinance.app.data.munim.MunimException
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.data.munim.isFallbackError
import com.ezfinance.app.data.munim.orderedProfiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream

/** Fields a Munim scan-enhance reply may correct on a Detected item (never auto-written). */
data class ScanEnhanceResult(
    val merchant: String? = null,
    val amount: Double? = null,
    val direction: String? = null,
    val dateIso: String? = null,
    val categoryHint: String? = null,
)

class ScanEnhanceNoKeyException : Exception("No provider key configured")

private val enhanceJson = Json { ignoreUnknownKeys = true }

/** Parses the model's JSON reply (fence/prose tolerant). Pure. */
fun parseScanEnhanceJson(raw: String): ScanEnhanceResult? {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    val obj = runCatching { enhanceJson.parseToJsonElement(raw.substring(start, end + 1)).let { it as? kotlinx.serialization.json.JsonObject } }.getOrNull()
        ?: return null
    fun str(vararg names: String): String? = names.firstNotNullOfOrNull { name ->
        (obj[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
    }
    val amount = obj["amount"]?.let { element ->
        ((element as? JsonPrimitive)?.doubleOrNull)
            ?: (element as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
    }?.takeIf { it > 0 }
    val date = str("date", "dateIso")?.takeIf { Regex("""^\d{4}-\d{2}-\d{2}$""").matches(it) }
    return ScanEnhanceResult(
        merchant = str("merchant")?.take(60),
        amount = amount,
        direction = str("direction")?.lowercase(),
        dateIso = date,
        categoryHint = str("categoryHint", "category")?.take(40),
    )
}

fun bitmapToJpegDataUrl(bitmap: Bitmap, maxLongEdge: Int = 1568): String {
    val upload = ScanImageIO.downscale(bitmap, maxLongEdge)
    val bytes = ByteArrayOutputStream().use { out ->
        upload.compress(Bitmap.CompressFormat.JPEG, 85, out)
        out.toByteArray()
    }
    return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
}

private const val ENHANCE_SYSTEM_PROMPT =
    "You extract transaction fields from receipt or payment-screen images. " +
        "Reply with ONLY a JSON object, no prose: " +
        "{\"merchant\":string|null,\"amount\":number,\"direction\":\"debit\"|\"credit\",\"date\":\"yyyy-MM-dd\"|null,\"categoryHint\":string|null}. " +
        "Use null for anything you cannot read. Amounts are plain numbers without currency symbols."

/**
 * Explicit-tap Munim enhancement for one scan image (plan C1/G3): sends the
 * downscaled image to the first keyed vision-capable profile (fallback chain
 * rules) and returns corrected fields for the caller to apply to the staged
 * Detected item. Never writes transactions itself.
 */
suspend fun enhanceScanImage(
    bitmap: Bitmap,
    store: MunimStore,
    client: MunimClient,
    audit: MunimAuditRepository? = null,
    auditItemId: String? = null,
): Result<ScanEnhanceResult> = runCatching {
    val config = store.settings.first()
    val chain = orderedProfiles(config.profiles, hasImages = true)
    val dataUrl = bitmapToJpegDataUrl(bitmap)
    var lastError: Throwable? = null
    var anyKey = false
    for (profile in chain) {
        val apiKey = store.loadKeyFor(profile.id)
        if (apiKey.isNullOrBlank()) continue
        anyKey = true
        try {
            val reply = client.chat(
                profile = profile,
                apiKey = apiKey,
                messages = listOf(
                    MunimChatMessage(role = "system", content = ENHANCE_SYSTEM_PROMPT),
                    MunimChatMessage(
                        role = "user",
                        content = "Extract the transaction fields from this image.",
                        imageDataUrls = listOf(dataUrl),
                    ),
                ),
                tools = emptyList(),
            )
            val parsed = parseScanEnhanceJson(reply.message.content)
                ?: throw IllegalStateException("Munim reply had no readable fields")
            audit?.record(
                "scan_enhance",
                buildJsonObject { put("item", auditItemId ?: "scan") }.toString(),
                null, auditItemId, "auto", "done",
            )
            return@runCatching parsed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = e
            val status = (e as? MunimException)?.status
            if (!isFallbackError(status)) throw e
        }
    }
    if (!anyKey) throw ScanEnhanceNoKeyException()
    throw lastError ?: IllegalStateException("All providers failed")
}
