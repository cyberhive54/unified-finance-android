package com.ezfinance.app.data.capture

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.ezfinance.app.MainActivity
import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.repository.CaptureRepository
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Receives shared payment screenshots (ACTION_SEND with an image type): copies the image
 * into the app cache, OCRs + stages it into Inbox when a session exists
 * (otherwise the Inbox drains the shared-scan folder on next open), then opens
 * the app. Nothing writes to the ledger from here — staging only.
 */
class ShareActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = extractImageUri(intent)
        if (uri == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            val copied = withContext(Dispatchers.IO) { copyToSharedCache(uri) }
            if (copied != null) {
                val signedIn = runCatching {
                    SupabaseProvider.client.auth.currentUserOrNull() != null
                }.getOrDefault(false)
                if (signedIn) {
                    runCatching {
                        val bitmap = ScanImageIO.decodeNormalizedFile(copied)
                            ?: error("Could not read the shared image")
                        processScanBitmap(
                            context = applicationContext,
                            capture = CaptureRepository(),
                            fullBitmap = bitmap,
                            takenAtMs = System.currentTimeMillis(),
                        ).getOrThrow()
                        copied.delete()
                    }
                }
            }
            startActivity(
                Intent(this@ShareActivity, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_INBOX, true)
                },
            )
            finish()
        }
    }

    private fun extractImageUri(intent: Intent): Uri? {
        val type = intent.type.orEmpty()
        if (!type.startsWith("image/")) return null
        val single = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        if (single != null) return single
        @Suppress("DEPRECATION")
        val multiple: ArrayList<Uri>? = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        multiple?.firstOrNull()?.let { return it }
        return intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
    }

    private fun copyToSharedCache(uri: Uri): File? = runCatching {
        val dir = File(cacheDir, "shared_scan").apply { mkdirs() }
        val target = File(dir, "shared_${System.currentTimeMillis()}.jpg")
        contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return@runCatching null
        target.takeIf { it.length() > 0 }
    }.getOrNull()

    companion object {
        const val EXTRA_OPEN_INBOX = "ezfinance_open_inbox"
    }
}
