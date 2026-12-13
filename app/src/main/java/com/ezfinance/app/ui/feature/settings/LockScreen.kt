package com.ezfinance.app.ui.feature.settings

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.PrivacyPrefs
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val MAX_PIN_ATTEMPTS = 5
private const val COOLDOWN_MS = 30_000L

/**
 * Unlock gate shown over the whole app when PIN lock is on (Settings redesign).
 * Auto-submits at the stored PIN length; 5 wrong tries start a 30s cooldown.
 */
@Composable
fun LockScreen(
    prefs: PrivacyPrefs,
    onUnlocked: () -> Unit,
    onResetSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { PrivacyStore(context) }
    val colors = LocalAppColors.current
    val sound = rememberFeedbackSound()
    val targetLength = prefs.pinLength.coerceIn(4, 6)
    var entered by remember { mutableStateOf("") }
    var attempts by remember { mutableIntStateOf(0) }
    var cooldownUntil by remember { mutableStateOf(0L) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var error by remember { mutableStateOf<String?>(null) }
    val shake = remember { Animatable(0f) }
    val biometricOk = remember(context) { biometricAvailable(context) }
    val showBiometric = prefs.biometricEnabled && biometricOk
    val coolingDown = cooldownUntil > nowMs
    val cooldownSeconds = ((cooldownUntil - nowMs + 999) / 1000).coerceAtLeast(0)

    LaunchedEffect(coolingDown) {
        while (cooldownUntil > System.currentTimeMillis()) {
            nowMs = System.currentTimeMillis()
            delay(250)
        }
        nowMs = System.currentTimeMillis()
        if (cooldownUntil != 0L && cooldownUntil <= nowMs) {
            cooldownUntil = 0L
            attempts = 0
        }
    }

    fun submit(pin: String) {
        scope.launch {
            if (store.verifyPin(pin)) {
                sound(FeedbackSound.Success)
                onUnlocked()
            } else {
                attempts += 1
                entered = ""
                error = if (attempts >= MAX_PIN_ATTEMPTS) {
                    cooldownUntil = System.currentTimeMillis() + COOLDOWN_MS
                    "Too many wrong tries — wait ${COOLDOWN_MS / 1000} seconds."
                } else {
                    "Incorrect PIN."
                }
                sound(FeedbackSound.Error)
                shake.animateTo(
                    0f,
                    animationSpec = keyframes {
                        durationMillis = 400
                        -14f at 0
                        12f at 120
                        -8f at 240
                        5f at 330
                        0f at 400
                    },
                )
            }
        }
    }

    fun keyPressed(key: String) {
        if (coolingDown) return
        error = null
        if (key == "back") {
            entered = entered.dropLast(1)
            return
        }
        if (entered.length >= targetLength) return
        entered += key
        // No per-digit sound: ordinary taps stay silent (meaningful events only).
        if (entered.length == targetLength) submit(entered)
    }

    fun promptBiometric() {
        val activity = context as? Activity ?: return
        promptBiometricUnlock(
            activity = activity,
            onSuccess = {
                sound(FeedbackSound.Success)
                onUnlocked()
            },
            onError = { message -> error = message },
        )
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Unlock EZfinance",
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Enter your PIN to continue.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.offset { IntOffset(shake.value.roundToInt(), 0) },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(targetLength) { index ->
                    val filled = index < entered.length
                    Box(
                        Modifier.size(14.dp).clip(CircleShape)
                            .background(if (filled) colors.accentStrong else MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    coolingDown -> "Locked for ${cooldownSeconds}s after too many tries."
                    error != null -> error!!
                    else -> " "
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.height(20.dp),
            )
            Spacer(Modifier.height(12.dp))
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("", "0", "back"),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.alpha(if (coolingDown) 0.4f else 1f)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { key ->
                            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                                if (key.isNotEmpty()) {
                                    Pressable(onClick = { keyPressed(key) }, enabled = !coolingDown) {
                                        Box(
                                            Modifier.size(72.dp).clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surface),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                if (key == "back") "⌫" else key,
                                                fontSize = if (key == "back") 22.sp else 26.sp,
                                                lineHeight = 30.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (showBiometric) {
                Pressable(onClick = { promptBiometric() }) {
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp))
                            .background(colors.accentSoft)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(
                            "Use fingerprint",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accentStrong,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.weight(1f))
            Pressable(onClick = onResetSignOut) {
                Text(
                    "Forgot PIN? Sign out & reset",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            Text(
                "Signing out clears the PIN on this device. Your account data is untouched.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Sensitive-action re-authentication (Phase 3): PIN-first dialog with an optional
 * secondary fingerprint button. Used before export; turn-off-PIN / change-PIN /
 * change-password already re-authenticate via their inline current-credential fields.
 */
@Composable
fun ReAuthDialog(
    store: PrivacyStore,
    prefs: PrivacyPrefs,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sound = rememberFeedbackSound()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val activity = context as? Activity
    val showBiometric = prefs.biometricEnabled && activity != null && biometricAvailable(context)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm it's you") },
        text = {
            Column {
                Text(
                    "Enter your PIN to continue.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                EZField("PIN", pin, { pin = it.filter { c -> c.isDigit() }; error = null }, password = true)
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !checking,
                onClick = {
                    checking = true
                    scope.launch {
                        val ok = store.verifyPin(pin)
                        checking = false
                        if (ok) {
                            sound(FeedbackSound.Success)
                            onSuccess()
                        } else {
                            error = "Incorrect PIN."
                            sound(FeedbackSound.Error)
                        }
                    }
                },
            ) { Text("Unlock") }
        },
        dismissButton = {
            Row {
                if (showBiometric && activity != null) {
                    TextButton(onClick = {
                        promptBiometricUnlock(
                            activity = activity,
                            onSuccess = {
                                sound(FeedbackSound.Success)
                                onSuccess()
                            },
                            onError = { message -> error = message },
                        )
                    }) { Text("Use fingerprint") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** Framework biometric prompt (no extra dependency); PIN entry always remains as fallback. */
internal fun promptBiometricUnlock(
    activity: Activity,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
) {
    val executor = activity.mainExecutor
    runCatching {
        val manager = activity.getSystemService(BiometricManager::class.java)
            ?: error("Biometrics unavailable")
        if (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) != BiometricManager.BIOMETRIC_SUCCESS) {
            onError("Fingerprint unlock isn't available right now. Use your PIN.")
            return
        }
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle("Unlock EZfinance")
            .setSubtitle("Confirm it's you")
            .setNegativeButton("Use PIN", executor) { _, _ -> }
            .build()
        prompt.authenticate(
            CancellationSignal(),
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    // User-cancelled / negative button is not an error worth shouting about.
                    // 5 = user canceled, 13 = negative button (framework BiometricPrompt;
                    // the named constant exists only in AndroidX biometric).
                    if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && errorCode != 13) {
                        onError(errString?.toString() ?: "Fingerprint unlock failed. Use your PIN.")
                    }
                }

                override fun onAuthenticationFailed() {
                    // Single failed match; the prompt stays up for another try.
                }
            },
        )
    }.onFailure {
        onError("Fingerprint unlock isn't available right now. Use your PIN.")
    }
}
