package com.ezfinance.app.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.ezfinance.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** Hosted update manifest (Phase 8): served by the app-update-manifest Edge Function. */
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long = 0,
    val changelog: String = "",
    val publishedAt: String? = null,
)

sealed interface UpdateCheck {
    /** Publisher has not configured a manifest yet (endpoint reports configured=false). */
    data object Unconfigured : UpdateCheck
    data class UpToDate(val manifest: UpdateManifest) : UpdateCheck
    data class Available(val manifest: UpdateManifest) : UpdateCheck
}

internal fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }

internal fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

internal fun sha256Matches(bytes: ByteArray, expectedHex: String): Boolean =
    sha256Hex(bytes).equals(expectedHex.trim().lowercase(), ignoreCase = true)

internal fun isNewerVersion(currentVersionCode: Long, manifestVersionCode: Long): Boolean =
    manifestVersionCode > currentVersionCode

/** Auto-check policy (pure): enabled, and at least 24h since the last recorded check. */
internal fun shouldAutoCheck(lastCheckEpochMs: Long, nowEpochMs: Long, enabled: Boolean): Boolean =
    enabled && (lastCheckEpochMs <= 0L || nowEpochMs - lastCheckEpochMs >= 86_400_000L)

/** True on cellular or otherwise metered connections (drives the mobile-data ask). */
internal fun isMeteredConnection(context: Context): Boolean {
    val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) ||
        !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}

internal fun normalizeFingerprint(fingerprint: String): String =
    fingerprint.replace(Regex("[^0-9a-fA-F]"), "").uppercase()

/**
 * Parses the hosted manifest JSON. A `configured:false` payload (or HTTP 503 body)
 * fails with message "unconfigured" so callers can show the honest not-set-up state.
 */
internal fun parseUpdateManifest(jsonText: String): Result<UpdateManifest> = runCatching {
    val obj = Json.parseToJsonElement(jsonText).jsonObject
    if (obj["configured"]?.jsonPrimitive?.booleanOrNull == false) {
        throw IllegalStateException("unconfigured")
    }
    val versionCode = obj["versionCode"]?.jsonPrimitive?.longOrNull
        ?: throw IllegalStateException("Manifest is missing versionCode")
    val apkUrl = obj["apkUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
    require(validSignerUrl(apkUrl)) { "Manifest APK URL must use HTTPS" }
    val sha256 = obj["sha256"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().lowercase()
    require(Regex("[0-9a-f]{64}").matches(sha256)) { "Manifest SHA-256 is invalid" }
    UpdateManifest(
        versionCode = versionCode,
        versionName = obj["versionName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        apkUrl = apkUrl,
        sha256 = sha256,
        sizeBytes = obj["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
        changelog = obj["changelog"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        publishedAt = obj["publishedAt"]?.jsonPrimitive?.contentOrNull,
    )
}

/**
 * Fetches the hosted manifest, downloads APKs with progress notification, and
 * verifies a download before install is offered: SHA-256, package id, versionCode
 * equality with the manifest, newer than installed, and signing-certificate match.
 */
class UpdateRepository(private val context: Context) {

    fun currentVersionCode(): Long =
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

    fun canRequestInstalls(): Boolean =
        context.packageManager.canRequestPackageInstalls()

    suspend fun fetchManifest(): Result<UpdateManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val base = BuildConfig.SUPABASE_URL.trimEnd('/')
            require(validSignerUrl(base)) { "Update server URL must use HTTPS" }
            val connection = URL("$base/functions/v1/app-update-manifest")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
                connection.setRequestProperty("Authorization", "Bearer ${BuildConfig.SUPABASE_ANON_KEY}")
                val code = connection.responseCode
                val body = readBounded(
                    if (code in 200..299) connection.inputStream else connection.errorStream,
                )
                if (code == 503) throw IllegalStateException("unconfigured")
                require(code in 200..299) { "Update check failed (HTTP $code)" }
                parseUpdateManifest(body).getOrThrow()
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun checkForUpdate(currentVersionCode: Long): Result<UpdateCheck> = runCatching {
        fetchManifest().fold(
            onSuccess = { manifest ->
                if (isNewerVersion(currentVersionCode, manifest.versionCode)) {
                    UpdateCheck.Available(manifest)
                } else {
                    UpdateCheck.UpToDate(manifest)
                }
            },
            onFailure = { error ->
                if (error.message == "unconfigured") UpdateCheck.Unconfigured else throw error
            },
        )
    }

    /** Downloads (or reuses a verified cache copy), verifies, and returns the APK file. */
    suspend fun downloadAndVerify(
        manifest: UpdateManifest,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val dest = File(dir, "update-${manifest.versionCode}.apk")
            if (dest.exists() && dest.length() > 0 &&
                sha256Hex(dest).equals(manifest.sha256, ignoreCase = true)
            ) {
                verifyDownloadedApk(dest, manifest)
                return@runCatching dest
            }
            dest.delete()
            val connection = URL(manifest.apkUrl).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 15_000
                connection.readTimeout = 120_000
                val code = connection.responseCode
                require(code in 200..299) { "APK download failed (HTTP $code)" }
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: manifest.sizeBytes
                var downloaded = 0L
                var lastPercent = -1
                connection.inputStream.use { input: InputStream ->
                    dest.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                            val percent = if (total > 0) (downloaded * 100 / total).toInt() else -1
                            if (percent != lastPercent && percent in 0..100) {
                                lastPercent = percent
                                notifyProgress(manifest, downloaded, total, done = false)
                            }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            require(sha256Hex(dest).equals(manifest.sha256, ignoreCase = true)) {
                "Downloaded file failed its SHA-256 check"
            }
            verifyDownloadedApk(dest, manifest)
            notifyProgress(manifest, dest.length(), dest.length(), done = true)
            dest
        }.onFailure {
            runCatching { NotificationManagerCompat.from(context).cancel(NOTIF_ID) }
            val dir = File(context.cacheDir, "updates")
            runCatching { File(dir, "update-${manifest.versionCode}.apk").delete() }
        }
    }

    private fun verifyDownloadedApk(file: File, manifest: UpdateManifest) {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: error("Downloaded file is not a valid APK")
        require(archive.packageName == context.packageName) {
            "Downloaded APK is for a different app"
        }
        require(archive.longVersionCode == manifest.versionCode) {
            "Downloaded APK version does not match the manifest"
        }
        require(archive.longVersionCode > currentVersionCode()) {
            "Downloaded APK is not newer than the installed app"
        }
        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val matches = signingFingerprints(archive).intersect(signingFingerprints(installed)).isNotEmpty()
        require(matches) { "Downloaded APK signature does not match the installed app" }
    }

    private fun signingFingerprints(info: PackageInfo): Set<String> {
        val signers = info.signingInfo?.apkContentsSigners ?: return emptySet()
        val factory = CertificateFactory.getInstance("X.509")
        return signers.map { signature ->
            val cert = factory.generateCertificate(signature.toByteArray().inputStream()) as X509Certificate
            sha256Hex(cert.encoded)
        }.toSet()
    }

    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun notifyProgress(manifest: UpdateManifest, downloaded: Long, total: Long, done: Boolean) {
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            val channel = android.app.NotificationChannel(
                CHANNEL_ID, "App updates", android.app.NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
            val needsPermission = android.os.Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            if (needsPermission) return
            val progress = if (total > 0) (downloaded * 100 / total).toInt() else 0
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Downloading EZfinance ${manifest.versionName}" )
                .setContentText(if (done) "Download complete — tap Install in the app." else "Downloading update…")
                .setOngoing(!done)
                .setOnlyAlertOnce(true)
                .setProgress(if (total > 0) 100 else 0, progress.coerceIn(0, 100), total <= 0)
                .build()
            manager.notify(NOTIF_ID, notification)
        }
    }

    private companion object {
        const val CHANNEL_ID = "app_updates"
        const val NOTIF_ID = 801
    }
}
