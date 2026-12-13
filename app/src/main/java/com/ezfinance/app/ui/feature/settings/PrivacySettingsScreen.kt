package com.ezfinance.app.ui.feature.settings

import android.hardware.biometrics.BiometricManager
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.PrivacyPrefs
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.data.validatePin
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import kotlinx.coroutines.launch

private val LOCK_TIMEOUTS = listOf(0, 1, 5, 15)

private fun timeoutLabel(minutes: Int): String = when (minutes) {
    0 -> "Immediately"
    1 -> "After 1 min"
    5 -> "After 5 min"
    else -> "After 15 min"
}

/** True when the device offers a usable fingerprint/face biometric. */
fun biometricAvailable(context: android.content.Context): Boolean = runCatching {
    val manager = context.getSystemService(BiometricManager::class.java) ?: return false
    manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS
}.getOrDefault(false)

/** Privacy & Lock sub-screen (Settings redesign): device-local PIN, timeout, biometric. */
@Composable
fun PrivacySettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { PrivacyStore(context) }
    val prefs by store.preferences.collectAsState(PrivacyPrefs())
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val sound = rememberFeedbackSound()
    val biometricOk = remember(context) { biometricAvailable(context) }

    fun fail(text: String) {
        error = text
        message = null
        sound(FeedbackSound.Error)
    }

    fun done(text: String) {
        message = text
        error = null
        currentPin = ""
        newPin = ""
        confirmPin = ""
        sound(FeedbackSound.Success)
    }

    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Text(
                    "Privacy Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "When on, amounts are masked everywhere in the app — Home, accounts, transactions, ledger and reports. Turn it off to show balances again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    "Hide balances",
                    prefs.privacyModeEnabled,
                    subtitle = "Mask amounts app-wide while Privacy Mode is on",
                ) { scope.launch { store.setPrivacyModeEnabled(it) } }
            }
        }
        item {
            SettingsInsetCard {
                Text(
                    "PIN lock",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "A PIN you enter when the app opens and after it has been in the background. The PIN is hashed (salted SHA-256) and stored only on this device — it is a convenience lock over your sign-in, not encryption. Forgotten PIN? The lock screen offers sign-out-and-reset recovery.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                if (!prefs.pinEnabled) {
                    EZField("New PIN (4–6 digits)", newPin, { newPin = it.filter { c -> c.isDigit() }; error = null }, password = true)
                    EZField("Confirm PIN", confirmPin, { confirmPin = it.filter { c -> c.isDigit() }; error = null }, password = true)
                    EZButton(
                        "Turn on PIN lock",
                        {
                            val validation = validatePin(newPin)
                            when {
                                validation != null -> fail(validation)
                                newPin != confirmPin -> fail("PINs do not match.")
                                else -> scope.launch {
                                    runCatching { store.setPin(newPin) }.fold(
                                        onSuccess = { done("PIN lock is on.") },
                                        onFailure = { fail(it.message ?: "The PIN could not be saved.") },
                                    )
                                }
                            }
                        },
                    )
                } else {
                    ToggleRow("PIN lock", true) {
                        // Disabling needs the current PIN (below) so a stray tap can't open the app up.
                        fail("Enter your current PIN below, then turn PIN lock off.")
                    }
                    EZField("Current PIN", currentPin, { currentPin = it.filter { c -> c.isDigit() }; error = null }, password = true)
                    EZField("New PIN (leave blank to keep)", newPin, { newPin = it.filter { c -> c.isDigit() }; error = null }, password = true)
                    EZField("Confirm new PIN", confirmPin, { confirmPin = it.filter { c -> c.isDigit() }; error = null }, password = true)
                    EZButton(
                        "Change PIN",
                        {
                            scope.launch {
                                if (!store.verifyPin(currentPin)) {
                                    fail("Current PIN is incorrect.")
                                } else if (newPin.isBlank()) {
                                    done("PIN unchanged.")
                                } else {
                                    val validation = validatePin(newPin)
                                    when {
                                        validation != null -> fail(validation)
                                        newPin != confirmPin -> fail("New PINs do not match.")
                                        else -> {
                                            store.setPin(newPin)
                                            done("PIN changed.")
                                        }
                                    }
                                }
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    Pressable(onClick = {
                        scope.launch {
                            if (store.verifyPin(currentPin)) {
                                store.setPinEnabled(false)
                                store.setBiometricEnabled(false)
                                done("PIN lock is off.")
                            } else {
                                fail("Current PIN is incorrect.")
                            }
                        }
                    }) {
                        Text(
                            "Turn off PIN lock",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
                message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        item {
            SettingsInsetCard {
                Text(
                    "Require PIN",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                EZPillRow(
                    options = LOCK_TIMEOUTS,
                    selected = prefs.lockTimeoutMinutes,
                    onSelect = { scope.launch { store.setLockTimeoutMinutes(it) } },
                    label = { timeoutLabel(it) },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Immediately locks every time you leave and return. Longer times forgive quick switches between apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                ToggleRow("Fingerprint unlock", prefs.biometricEnabled && prefs.pinEnabled) {
                    if (prefs.pinEnabled && biometricOk) {
                        scope.launch { store.setBiometricEnabled(it) }
                    } else if (!biometricOk) {
                        fail("No fingerprint is set up on this device yet.")
                    }
                }
                Text(
                    when {
                        !biometricOk -> "No biometric is available on this device, so PIN entry is the only unlock."
                        prefs.pinEnabled -> "Uses your device fingerprint after the PIN is set. PIN entry always remains available."
                        else -> "Set a PIN first, then fingerprint unlock can be turned on."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                ToggleRow(
                    "Block screenshots on lock screens",
                    prefs.screenshotBlockEnabled,
                    subtitle = "PIN entry screens cannot be captured or recorded",
                ) { scope.launch { store.setScreenshotBlockEnabled(it) } }
                Text(
                    "Separate from Privacy Mode: only lock/PIN screens are blocked. The rest of the app stays screenshotable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
