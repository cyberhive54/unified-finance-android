package com.ezfinance.app.ui.feature.munim

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.munim.MunimClient
import com.ezfinance.app.data.munim.MunimPreset
import com.ezfinance.app.data.munim.MunimSettings
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.GlassCard
import com.ezfinance.app.ui.theme.ThemeStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MunimSettingsUiState(
    val enabled: Boolean = false,
    val preset: MunimPreset = MunimPreset.OPENAI,
    val baseUrl: String = MunimPreset.OPENAI.baseUrl,
    val model: String = MunimPreset.OPENAI.defaultModel,
    val maxSteps: String = "8",
    val maxToolCalls: String = "10",
    val apiKeyInput: String = "",
    val hasKey: Boolean = false,
    val testResult: String? = null,
    val savedNote: String? = null,
    val isBusy: Boolean = false,
)

class MunimSettingsViewModel(
    private val store: MunimStore,
    private val themeStore: ThemeStore,
    private val client: MunimClient = MunimClient(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(MunimSettingsUiState())
    val uiState: StateFlow<MunimSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            themeStore.preferences.collect { prefs ->
                _uiState.update { it.copy(enabled = prefs.munimEnabled) }
            }
        }
        viewModelScope.launch {
            store.settings.collect { settings ->
                _uiState.update {
                    it.copy(
                        preset = settings.preset,
                        baseUrl = settings.baseUrl,
                        model = settings.model,
                        maxSteps = settings.maxSteps.toString(),
                        maxToolCalls = settings.maxToolCallsPerMessage.toString(),
                        hasKey = store.hasKey(),
                    )
                }
            }
        }
    }

    fun setEnabled(enabled: Boolean) = viewModelScope.launch { themeStore.setMunimEnabled(enabled) }

    fun selectPreset(preset: MunimPreset) = _uiState.update {
        it.copy(
            preset = preset,
            baseUrl = preset.baseUrl,
            model = preset.defaultModel,
        )
    }

    fun onBaseUrl(value: String) = _uiState.update { it.copy(baseUrl = value, savedNote = null) }
    fun onModel(value: String) = _uiState.update { it.copy(model = value, savedNote = null) }
    fun onApiKey(value: String) = _uiState.update { it.copy(apiKeyInput = value, savedNote = null) }
    fun onMaxSteps(value: String) = _uiState.update { it.copy(maxSteps = value.filter { c -> c.isDigit() }) }
    fun onMaxToolCalls(value: String) = _uiState.update { it.copy(maxToolCalls = value.filter { c -> c.isDigit() }) }

    private fun currentSettings(): MunimSettings {
        val s = _uiState.value
        return MunimSettings(
            preset = s.preset,
            baseUrl = s.baseUrl,
            model = s.model,
            maxSteps = s.maxSteps.toIntOrNull() ?: 8,
            maxToolCallsPerMessage = s.maxToolCalls.toIntOrNull() ?: 10,
        )
    }

    fun saveSettings() = viewModelScope.launch {
        store.setSettings(currentSettings())
        _uiState.update { it.copy(savedNote = "Provider settings saved.") }
    }

    fun saveKey() {
        val key = _uiState.value.apiKeyInput.trim()
        if (key.isBlank()) {
            _uiState.update { it.copy(savedNote = "Paste a key first.") }
            return
        }
        viewModelScope.launch {
            store.saveKey(key)
            _uiState.update {
                it.copy(apiKeyInput = "", hasKey = true, savedNote = "Key saved on this device only (encrypted).")
            }
        }
    }

    fun clearKey() = viewModelScope.launch {
        store.clearKey()
        _uiState.update { it.copy(hasKey = false, apiKeyInput = "", savedNote = "Key removed from this device.") }
    }

    fun testConnection() {
        _uiState.update { it.copy(isBusy = true, testResult = null) }
        viewModelScope.launch {
            val key = _uiState.value.apiKeyInput.trim().ifBlank { store.loadKey().orEmpty() }
            if (key.isBlank()) {
                _uiState.update { it.copy(isBusy = false, testResult = "Add a key first (or save one, then test).") }
                return@launch
            }
            val result = client.testConnection(currentSettings(), key)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    testResult = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { e -> "Failed: ${e.message}" },
                    ),
                )
            }
        }
    }
}

/** Settings → Munim: BYOK provider, Keystore key, caps, kill switch (plan §5.6). */
@Composable
fun MunimSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val viewModel: MunimSettingsViewModel = viewModel {
        MunimSettingsViewModel(MunimStore(context), ThemeStore(context))
    }
    val state by viewModel.uiState.collectAsState()

    GlassCard(modifier = modifier) {
        Text("Munim (BYOK AI)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            "Optional AI assistant with your own provider key. The key is stored only on this device (Android Keystore), never synced or logged. Prompts — including financial summaries you ask about — go to your chosen provider. Editing or deleting anything always asks you first with a before/after diff.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Enable Munim", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Switch(checked = state.enabled, onCheckedChange = viewModel::setEnabled)
        }
        Spacer(Modifier.height(8.dp))
        EZPillRow(
            options = MunimPreset.entries,
            selected = state.preset,
            onSelect = viewModel::selectPreset,
            label = { it.label },
        )
        Spacer(Modifier.height(8.dp))
        EZField("Base URL", state.baseUrl, viewModel::onBaseUrl)
        EZField("Model", state.model, viewModel::onModel)
        EZField(
            if (state.hasKey) "API key (saved — paste to replace)" else "API key",
            state.apiKeyInput,
            viewModel::onApiKey,
            password = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZButton("Save key", onClick = viewModel::saveKey, enabled = !state.isBusy, modifier = Modifier.weight(1f))
            EZButton("Test connection", onClick = viewModel::testConnection, enabled = !state.isBusy, modifier = Modifier.weight(1f))
        }
        if (state.hasKey) {
            Spacer(Modifier.height(8.dp))
            EZButton("Clear key from device", onClick = viewModel::clearKey, enabled = !state.isBusy, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { EZField("Max steps / turn", state.maxSteps, viewModel::onMaxSteps) }
            Box(Modifier.weight(1f)) { EZField("Max tool calls / msg", state.maxToolCalls, viewModel::onMaxToolCalls) }
        }
        Spacer(Modifier.height(8.dp))
        EZButton("Save provider settings", onClick = viewModel::saveSettings, modifier = Modifier.fillMaxWidth())
        state.testResult?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.savedNote?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}
