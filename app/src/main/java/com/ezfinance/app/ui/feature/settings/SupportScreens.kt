package com.ezfinance.app.ui.feature.settings

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.BuildConfig
import com.ezfinance.app.R
import com.ezfinance.app.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import com.ezfinance.app.data.repository.SUPPORT_SCREENSHOT_MAX_BYTES
import com.ezfinance.app.data.repository.SupportOutboxSender
import com.ezfinance.app.data.repository.SupportQueueStore
import com.ezfinance.app.data.repository.UpdateCheck
import com.ezfinance.app.data.repository.UpdateManifest
import com.ezfinance.app.data.repository.UpdateRepository
import com.ezfinance.app.data.repository.isMeteredConnection
import com.ezfinance.app.data.repository.validScreenshotMime
import com.ezfinance.app.data.repository.validateSupportForm
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.UUID

/** Small "Demo" chip used by every not-yet-wired support screen so nothing pretends to be live. */
@Composable
private fun DemoChip(text: String = "Demo") {
    Box(
        Modifier.clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SupportNavRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

// --- Help Centre (static FAQ + unified contact form) ---------------------------

private val FAQ_ITEMS = listOf(
    "How do balances work?" to "Every account, contact and group balance comes from one shared engine over your ledger entries, per currency. Nothing is rounded across currencies — unconverted totals stay visibly unconverted instead of silently pretending to be 1:1.",
    "Where does my data live?" to "In your Supabase project, protected by row-level security so only your account can read it. The Android app reaches it with your signed-in session; the device PIN lock never leaves this phone.",
    "How do I back up or export?" to "Settings → Export & Backup builds the same ZIP as Reports → Export: personal.csv, ledger.csv, groups.csv and snapshot.json. Save it somewhere you control, then Import replays CSVs through the wizard.",
    "What does Munim send to my AI provider?" to "Only what you ask about, to the provider whose key you added (BYOK). Keys stay in the Android Keystore on this device. Every write Munim proposes waits for your confirmation with a before/after diff.",
    "I forgot my PIN. Am I locked out?" to "No. The lock screen offers Sign out & reset, which clears the PIN on this device and signs you out. Sign back in and set a new PIN in Settings → Privacy & Lock.",
)

@Composable
fun HelpCentreScreen(modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf<Int?>(0) }
    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Frequently asked",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(6.dp))
                FAQ_ITEMS.forEachIndexed { index, (question, answer) ->
                    if (index > 0) SettingsDivider()
                    Pressable(onClick = { expanded = if (expanded == index) null else index }) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                question,
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (expanded == index) "−" else "+",
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    if (expanded == index) {
                        Text(
                            answer,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                }
            }
        }
        item {
            SupportFormCard(source = "help", allowScreenshot = false)
        }
    }
}

// --- Request Centre (Phase 7: unified form, Bug/Feature only) ---------------------

@Composable
fun RequestCentreScreen(modifier: Modifier = Modifier) {
    SettingsList(modifier) {
        item {
            SupportFormCard(source = "request", allowScreenshot = true)
        }
    }
}

/**
 * Unified support form behind Help contact ("question") and Request Centre
 * ("bug"/"feature"): enqueues locally first, then attempts an immediate send;
 * failures stay queued with discard/retry. Backend: support_requests (0016 draft).
 */
@Composable
private fun SupportFormCard(source: String, allowScreenshot: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sound = rememberFeedbackSound()
    val queueStore = remember(context) { SupportQueueStore(context) }
    val sender = remember(queueStore) { SupportOutboxSender(queueStore) }
    val pending by queueStore.entries.collectAsState(initial = emptyList())
    var type by remember(source) { mutableStateOf(if (source == "request") "bug" else "question") }
    var subject by remember(source) { mutableStateOf("") }
    var details by remember(source) { mutableStateOf("") }
    var screenshotBytes by remember(source) { mutableStateOf<ByteArray?>(null) }
    var screenshotMime by remember(source) { mutableStateOf<String?>(null) }
    var screenshotBitmap by remember(source) { mutableStateOf<Bitmap?>(null) }
    var error by remember(source) { mutableStateOf<String?>(null) }
    var note by remember(source) { mutableStateOf<String?>(null) }
    var busy by remember(source) { mutableStateOf(false) }
    val deviceModel = remember { "${Build.MANUFACTURER} ${Build.MODEL}".trim() }
    val appVersion = remember { "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})" }

    LaunchedEffect(Unit) { sender.flush() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (bytes == null) null else Triple(
                        mime,
                        bytes,
                        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull(),
                    )
                }
                when {
                    picked == null -> {
                        error = "That image could not be read. Try choosing it again."
                        sound(FeedbackSound.Error)
                    }
                    !validScreenshotMime(picked.first) -> {
                        error = "Use a JPEG, PNG or WebP screenshot."
                        sound(FeedbackSound.Error)
                    }
                    picked.second.size > SUPPORT_SCREENSHOT_MAX_BYTES -> {
                        error = "That screenshot is larger than 3 MB. Choose a smaller image."
                        sound(FeedbackSound.Error)
                    }
                    else -> {
                        screenshotBytes = picked.second
                        screenshotMime = picked.first
                        screenshotBitmap = picked.third
                        error = null
                    }
                }
            }
        }
    }

    fun submit() {
        val problem = validateSupportForm(subject, details)
        if (problem != null) {
            error = problem
            sound(FeedbackSound.Error)
            return
        }
        val userId = SupabaseProvider.client.auth.currentUserOrNull()?.id
        if (userId.isNullOrBlank()) {
            error = "Sign in to send a request."
            sound(FeedbackSound.Error)
            return
        }
        busy = true
        error = null
        note = null
        scope.launch {
            val bytes = screenshotBytes
            val mime = screenshotMime
            val entry = com.ezfinance.app.data.repository.SupportQueueEntry(
                id = UUID.randomUUID().toString(),
                userId = userId,
                source = source,
                type = type,
                subject = subject.trim(),
                details = details.trim(),
                appVersion = appVersion,
                deviceModel = deviceModel,
                screenshotFile = bytes?.let {
                    val ext = when (mime) {
                        "image/png" -> "png"
                        "image/webp" -> "webp"
                        else -> "jpg"
                    }
                    "shot-${UUID.randomUUID()}.$ext"
                },
                screenshotMime = mime,
                createdAt = Instant.now().toString(),
            )
            queueStore.enqueue(entry, bytes)
            sender.flush()
            val remaining = queueStore.entries.first()
            busy = false
            if (remaining.none { it.id == entry.id }) {
                note = "Sent — thank you. We'll reply by email."
                sound(FeedbackSound.Success)
                subject = ""
                details = ""
                screenshotBytes = null
                screenshotMime = null
                screenshotBitmap = null
            } else {
                note = "Saved on this device — it will send automatically when the connection allows. You can discard it below if you change your mind."
                sound(FeedbackSound.Tick)
            }
        }
    }

    SettingsInsetCard(modifier) {
        Text(
            if (source == "help") "Contact support" else "Send a request",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        if (source == "request") {
            Text("Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            EZSegmentedSelector(
                options = listOf("bug", "feature"),
                selected = type,
                onSelect = { type = it },
                label = { if (it == "bug") "Bug" else "Feature" },
            )
            Spacer(Modifier.height(12.dp))
        } else {
            Text(
                "Type: Question",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
        }
        EZField("Subject", subject, { subject = it; error = null })
        Spacer(Modifier.height(8.dp))
        EZField("Details", details, { details = it; error = null }, singleLine = false)
        if (allowScreenshot) {
            Spacer(Modifier.height(12.dp))
            Text("Screenshot (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                "Screenshots may contain financial data — crop or redact before attaching.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (screenshotBitmap != null) {
                    Image(
                        bitmap = screenshotBitmap!!.asImageBitmap(),
                        contentDescription = "Attached screenshot",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Pressable(onClick = { picker.launch("image/*") }) {
                    Text(
                        if (screenshotBytes == null) "Add screenshot" else "Replace screenshot",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                if (screenshotBytes != null) {
                    TextButton(onClick = {
                        screenshotBytes = null
                        screenshotMime = null
                        screenshotBitmap = null
                    }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Includes app version $appVersion and device $deviceModel — shown before sending.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
        }
        note?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(12.dp))
        EZButton(if (busy) "Sending…" else "Send request", { submit() }, enabled = !busy)
        if (pending.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            SettingsDivider()
            Spacer(Modifier.height(8.dp))
            Text(
                "Waiting to send (${pending.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            pending.forEach { queued ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            queued.subject,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text(
                            "${queued.createdAt.take(10)} · attempts ${queued.attempts}" +
                                (queued.lastError?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = { scope.launch { queueStore.discard(queued.id) } }) {
                        Text("Discard", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            TextButton(onClick = { scope.launch { sender.flush() } }) {
                Text("Send now")
            }
        }
    }
}

// --- About ---------------------------------------------------------------------

@Composable
fun AboutScreen(
    onOpenPolicy: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenLicences: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = "EZfinance",
                        modifier = Modifier.size(64.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "EZfinance",
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Personal, ledger and group finances — one balance engine, your data in your Supabase project.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                SettingsDivider()
                SupportNavRow("Privacy Policy", "Sample policy — see Support") { onOpenPolicy() }
                SettingsDivider()
                SupportNavRow("Updates", "Check for a newer build") { onOpenUpdates() }
                SettingsDivider()
                SupportNavRow("Open-source licences", "Third-party notices for this app") { onOpenLicences() }
            }
        }
    }
}

// --- Updates (Phase 8: hosted manifest check + verified in-app download) ----------

private fun formatCheckTime(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm"))

@Composable
fun UpdatesScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sound = rememberFeedbackSound()
    val state by viewModel.uiState.collectAsState()
    val prefs = state.theme
    val repository = remember(context) { UpdateRepository(context) }
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var available by remember { mutableStateOf<UpdateManifest?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    fun checkNow() {
        if (checking) return
        checking = true
        scope.launch {
            viewModel.recordUpdateCheck()
            repository.checkForUpdate(BuildConfig.VERSION_CODE.toLong()).fold(
                onSuccess = { result ->
                    checking = false
                    when (result) {
                        UpdateCheck.Unconfigured -> {
                            status = "Update checks aren't configured yet by the publisher."
                            sound(FeedbackSound.Tick)
                        }
                        is UpdateCheck.UpToDate -> {
                            status = "You're on the latest version (${result.manifest.versionName})."
                            sound(FeedbackSound.Success)
                        }
                        is UpdateCheck.Available -> {
                            available = result.manifest
                            status = "Version ${result.manifest.versionName} is available."
                            sound(FeedbackSound.Success)
                        }
                    }
                },
                onFailure = {
                    checking = false
                    status = "Couldn't check for updates. Check your connection and try again."
                    sound(FeedbackSound.Error)
                },
            )
        }
    }

    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Text(
                    "Current build",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                ToggleRow(
                    "Automatic update checks",
                    prefs.autoUpdateEnabled,
                    subtitle = "Checks on launch at most once a day. Downloads only after you confirm.",
                ) { viewModel.setAutoUpdateEnabled(it) }
                if (prefs.lastUpdateCheckEpochMs > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Last checked ${formatCheckTime(prefs.lastUpdateCheckEpochMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                EZButton(
                    if (checking) "Checking…" else "Check for updates",
                    { checkNow() },
                    enabled = !checking,
                )
                status?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                available?.let { manifest ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Version ${manifest.versionName} is ready to download.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    EZButton("Download update", { showDialog = true })
                }
            }
        }
        item {
            SettingsInsetCard {
                Text(
                    "Changelog",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "• Settings redesign: gear long-press quick menu, Dock/Glass/Munim split, Privacy & Lock PIN, Sound & Haptics, Export & Backup.\n• Photo upload now shows your avatar and explains signer setup.\n• Munim edge lines float above the dock.\n• In-app updater: verified downloads with manual or automatic checks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (showDialog && available != null) {
        UpdateAvailableDialog(manifest = available!!, onDismiss = { showDialog = false })
    }
}

private fun friendlyUpdateError(error: Throwable): String {
    val raw = error.message.orEmpty().lowercase()
    return when {
        "signature" in raw -> "This download failed its signature check and won't be installed."
        "sha-256" in raw || "checksum" in raw ->
            "The downloaded file didn't match its checksum and was deleted. Try again."
        "not newer" in raw -> "This update is not newer than your installed version."
        "different app" in raw -> "This download is for a different app and won't be installed."
        "version does not match" in raw -> "The downloaded version doesn't match the manifest. Try again."
        else -> "The download failed. Check your connection and try again."
    }
}

/**
 * Notify-first update prompt (Phase 8): shows changelog/size/metered warning,
 * downloads with progress (notification permission requested first when needed),
 * verifies SHA-256 + package + signature, then hands off to the system installer.
 */
@Composable
fun UpdateAvailableDialog(manifest: UpdateManifest, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sound = rememberFeedbackSound()
    val repository = remember(context) { UpdateRepository(context) }
    var downloading by remember(manifest.versionCode) { mutableStateOf(false) }
    var progress by remember(manifest.versionCode) { mutableFloatStateOf(0f) }
    var readyFile by remember(manifest.versionCode) { mutableStateOf<File?>(null) }
    var failure by remember(manifest.versionCode) { mutableStateOf<String?>(null) }
    val metered = remember(context) { isMeteredConnection(context) }
    val sizeMb = remember(manifest.sizeBytes) {
        if (manifest.sizeBytes > 0) manifest.sizeBytes / 1_000_000 else 0
    }

    fun startDownload() {
        scope.launch {
            downloading = true
            failure = null
            repository.downloadAndVerify(manifest) { downloaded, total ->
                progress = if (total > 0) downloaded.toFloat() / total else 0f
            }.fold(
                onSuccess = { file ->
                    downloading = false
                    readyFile = file
                    sound(FeedbackSound.Success)
                },
                onFailure = { error ->
                    downloading = false
                    failure = friendlyUpdateError(error)
                    sound(FeedbackSound.Error)
                },
            )
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { startDownload() }

    fun onDownloadClicked() {
        val availableBytes = runCatching { StatFs(context.cacheDir.path).availableBytes }
            .getOrDefault(Long.MAX_VALUE)
        if (manifest.sizeBytes > 0 && availableBytes < manifest.sizeBytes * 6 / 5) {
            failure = "Not enough free space to download this update."
            sound(FeedbackSound.Error)
            return
        }
        failure = null
        val needsNotif = Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsNotif) {
            notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startDownload()
        }
    }

    fun install() {
        val file = readyFile ?: return
        if (!repository.canRequestInstalls()) {
            runCatching {
                context.startActivity(
                    Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            }
            failure = "Allow installs from EZfinance in system settings, then tap Install again."
            return
        }
        runCatching { context.startActivity(repository.installIntent(file)) }
            .onFailure {
                failure = "Couldn't open the installer. Try again."
                sound(FeedbackSound.Error)
            }
    }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("Update available") },
        text = {
            Column {
                Text(
                    "Version ${manifest.versionName} (${manifest.versionCode}) is ready.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (sizeMb > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "About $sizeMb MB.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (metered && sizeMb > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "You're on mobile data — this download uses data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (manifest.changelog.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        manifest.changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Downloading… ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (readyFile != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Downloaded and verified. Tap Install to continue.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (readyFile == null && !downloading && !repository.canRequestInstalls()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "You'll be asked to allow installs from EZfinance in system settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                failure?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            when {
                readyFile != null -> TextButton(onClick = { install() }) { Text("Install") }
                downloading -> TextButton(enabled = false, onClick = {}) { Text("Downloading…") }
                else -> TextButton(onClick = { onDownloadClicked() }) { Text("Download") }
            }
        },
        dismissButton = {
            if (!downloading) {
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        },
    )
}

// --- Privacy Policy (Phase 6 real draft; source: project planning/privacy-policy-draft.md) ---

@Composable
fun PrivacyPolicyScreen(modifier: Modifier = Modifier) {
    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Privacy Policy",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    DemoChip("Draft")
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Draft v1.0 — effective date pending owner review. Owner, contact and date placeholders are still to be confirmed; this draft is replaced with the reviewed policy at publish.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(12.dp))
                PolicySection(
                    "Who we are",
                    "EZfinance is operated by its owner (details to be confirmed before this policy takes effect). This policy explains what the app collects, where it goes, and the choices you control in Settings.",
                )
                PolicySection(
                    "Account and financial data",
                    "Your sign-in email and the records you create — accounts, transactions, ledger entries, contacts, bills, budgets, goals, groups, expenses and settlements — live in your Supabase project, readable only by your signed-in account (row-level security). Records keep their own currency and saved exchange rate; totals are never silently converted 1:1.",
                )
                PolicySection(
                    "Photos and attachments",
                    "Profile photos, contact photos and bill images upload to Cloudinary using server-signed requests (the signing secret never ships in the app). Only the resulting image URL and metadata are stored with your records.",
                )
                PolicySection(
                    "Munim (optional BYOK AI)",
                    "Munim is off until you add your own provider key. Keys stay in the Android Keystore on this device, are never synced or logged, and are cleared on sign-out. Your prompts — which may include financial summaries you ask about — go to the provider you chose, under that provider's terms. Every write Munim proposes waits for your confirmation.",
                )
                PolicySection(
                    "AutoCapture (SMS and notifications)",
                    "With your permission, the app scans SMS on this device and listens to notifications from apps you enable, parsing payment details locally to suggest entries in Inbox. Message text is deleted once you add or dismiss an item. Each source can be turned off or have its permission revoked at any time.",
                )
                PolicySection(
                    "Device security features",
                    "The optional PIN lock is stored on this device as a salted hash — a convenience lock over your signed-in session, not encryption. Privacy Mode masks amounts on screen, and screenshot blocking (when enabled) protects only lock/PIN screens.",
                )
                PolicySection(
                    "Support requests",
                    "When support forms ship, your message, request type, account email, app version/device model (shown to you before sending) and any screenshot you attach are stored in our Supabase project so we can reply by email. Offline submissions queue on your device and can be discarded before sending. Screenshots may contain financial data — please crop or redact them first.",
                )
                PolicySection(
                    "Exports, backups and updates",
                    "Export ZIP files are created on your request and saved where you choose; we never receive them. When automatic backups ship they write the same ZIP to a folder you pick. Update checks contact a hosted manifest to compare versions, and downloads are verified before install is offered.",
                )
                PolicySection(
                    "Sharing",
                    "We do not sell personal data. Data is shared only with the processors needed to run the features you use: Supabase (database and auth), Cloudinary (images), an email provider for support replies, and the AI provider whose key you add for Munim.",
                )
                PolicySection(
                    "Retention and deletion",
                    "Account data is kept while your account is active. When account deletion ships, you will be prompted to export first, then your data is erased after a grace period you can cancel by signing in; groups you own transfer to the oldest remaining member. Signing out clears the Munim key on the device, and signing out from the lock screen also clears the local PIN.",
                )
                PolicySection(
                    "Your choices",
                    "Export or import your data, revoke permissions (Settings → Permissions), turn off AutoCapture sources and Munim at any time, and mask amounts with Privacy Mode. Material policy changes will be published with a new version and effective date before they take effect.",
                )
            }
        }
    }
}

@Composable
private fun PolicySection(title: String, body: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
    )
    Text(
        body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
