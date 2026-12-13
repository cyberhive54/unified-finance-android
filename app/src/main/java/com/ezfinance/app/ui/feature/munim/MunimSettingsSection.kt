package com.ezfinance.app.ui.feature.munim

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.munim.MunimClient
import com.ezfinance.app.data.munim.MunimFormatMode
import com.ezfinance.app.data.munim.MunimPreset
import com.ezfinance.app.data.munim.MunimProfile
import com.ezfinance.app.data.munim.MunimSettings
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.GlassButton
import com.ezfinance.app.ui.common.GlassButtonKind
import com.ezfinance.app.ui.common.GlassCard
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.ThemeStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class MunimProfileUi(
    val profile: MunimProfile,
    val hasKey: Boolean,
    val toolsOk: Boolean? = null,
    val visionOk: Boolean? = null,
)

data class MunimSettingsUiState(
    val enabled: Boolean = false,
    val profiles: List<MunimProfileUi> = emptyList(),
    val formPreset: MunimPreset = MunimPreset.OPENAI,
    val formBaseUrl: String = MunimPreset.OPENAI.baseUrl,
    val formModel: String = MunimPreset.OPENAI.defaultModel,
    val formCustomModel: Boolean = false,
    val formModelCustomText: String = "",
    val formKey: String = "",
    val maxSteps: String = "8",
    val maxToolCalls: String = "10",
    val formatMode: MunimFormatMode = MunimFormatMode.AUTO,
    val openRouterModels: List<String> = emptyList(),
    val testResults: Map<String, String> = emptyMap(),
    val savedNote: String? = null,
    val isBusy: Boolean = false,
    /** Profile being edited in place (Phase 4); null = add mode. */
    val editingId: String? = null,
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
            store.settings.collect { config ->
                val enriched = config.profiles.map { profile ->
                    val probe = runCatching { store.probeFor(profile.id) }.getOrNull()
                    MunimProfileUi(
                        profile = profile,
                        hasKey = store.hasKeyFor(profile.id),
                        toolsOk = probe?.toolsOk,
                        visionOk = probe?.visionOk,
                    )
                }
                _uiState.update {
                    it.copy(
                        profiles = enriched,
                        maxSteps = config.maxSteps.toString(),
                        maxToolCalls = config.maxToolCallsPerMessage.toString(),
                        formatMode = config.formatMode,
                    )
                }
            }
        }
        viewModelScope.launch {
            val cached = store.cachedOpenRouterModels()
            if (cached.isNotEmpty()) _uiState.update { it.copy(openRouterModels = cached) }
        }
    }

    fun setEnabled(enabled: Boolean) = viewModelScope.launch { themeStore.setMunimEnabled(enabled) }

    fun selectFormat(mode: MunimFormatMode) {
        _uiState.update { it.copy(formatMode = mode) }
        viewModelScope.launch { store.setFormatMode(mode) }
    }

    fun selectFormPreset(preset: MunimPreset) {
        _uiState.update {
            it.copy(
                formPreset = preset,
                formBaseUrl = preset.baseUrl,
                formModel = preset.defaultModel,
                formCustomModel = false,
                formModelCustomText = "",
                savedNote = null,
            )
        }
        if (preset == MunimPreset.OPENROUTER && _uiState.value.openRouterModels.isEmpty()) fetchOpenRouterModels()
    }

    fun onFormBaseUrl(value: String) = _uiState.update { it.copy(formBaseUrl = value, savedNote = null) }
    fun onFormKey(value: String) = _uiState.update { it.copy(formKey = value, savedNote = null) }
    fun onFormModelText(value: String) = _uiState.update { it.copy(formModel = value, savedNote = null) }
    fun onFormCustomText(value: String) = _uiState.update { it.copy(formModelCustomText = value, savedNote = null) }
    fun onMaxSteps(value: String) = _uiState.update { it.copy(maxSteps = value.filter { c -> c.isDigit() }) }
    fun onMaxToolCalls(value: String) = _uiState.update { it.copy(maxToolCalls = value.filter { c -> c.isDigit() }) }

    fun selectFormModel(value: String) {
        if (value == CUSTOM_MODEL) {
            _uiState.update { it.copy(formCustomModel = true) }
        } else {
            _uiState.update { it.copy(formCustomModel = false, formModel = value) }
        }
    }

    private fun fetchOpenRouterModels() = viewModelScope.launch {
        val models = runCatching { client.fetchOpenRouterModels() }.getOrDefault(emptyList())
        if (models.isNotEmpty()) {
            store.cacheOpenRouterModels(models)
            _uiState.update { it.copy(openRouterModels = models) }
        } else {
            _uiState.update { it.copy(savedNote = "Couldn't load the OpenRouter model list — type the exact slug below.") }
        }
    }

    /** Phase 4: load a profile into the form for in-place editing. */
    fun startEdit(id: String) {
        val item = _uiState.value.profiles.firstOrNull { it.profile.id == id } ?: return
        val profile = item.profile
        val preset = profile.preset
        val knownModel = profile.model in preset.models
        _uiState.update {
            it.copy(
                editingId = id,
                formPreset = preset,
                formBaseUrl = profile.baseUrl,
                formModel = if (preset.dynamicModels || knownModel) profile.model else preset.defaultModel,
                formCustomModel = !preset.dynamicModels && !preset.custom && !knownModel,
                formModelCustomText = if (!preset.dynamicModels && !preset.custom && !knownModel) profile.model else "",
                formKey = "",
                savedNote = null,
            )
        }
        if (preset == MunimPreset.OPENROUTER && _uiState.value.openRouterModels.isEmpty()) fetchOpenRouterModels()
    }

    fun cancelEdit() {
        _uiState.update { it.copy(editingId = null, formKey = "", formModelCustomText = "", savedNote = null) }
    }

    fun addProfile() {
        val state = _uiState.value
        val editingId = state.editingId
        val key = state.formKey.trim()
        if (editingId == null && key.isBlank()) {
            _uiState.update { it.copy(savedNote = "Paste an API key for this profile first.") }
            return
        }
        val baseUrl = state.formBaseUrl.trim()
        val endpointError = runCatching { client.endpoint(baseUrl, "models") }.exceptionOrNull()
        if (endpointError != null) {
            _uiState.update { it.copy(savedNote = endpointError.message ?: "Base URL must use HTTPS.") }
            return
        }
        val model = if (state.formPreset.dynamicModels || state.formPreset.custom || state.formCustomModel) {
            if (state.formPreset.dynamicModels) state.formModel.trim() else state.formModelCustomText.trim()
        } else {
            state.formModel.trim()
        }
        if (model.isBlank()) {
            _uiState.update { it.copy(savedNote = "Choose or type a model.") }
            return
        }
        val profile = MunimProfile(
            id = editingId ?: UUID.randomUUID().toString(),
            presetId = state.formPreset.name,
            baseUrl = baseUrl,
            model = model,
        )
        viewModelScope.launch {
            if (key.isNotBlank()) store.saveKeyFor(profile.id, key)
            if (editingId != null) store.clearProbe(profile.id)
            val updated = if (editingId == null) {
                state.profiles.map { it.profile } + profile
            } else {
                state.profiles.map { if (it.profile.id == editingId) profile else it.profile }
            }
            store.saveProfiles(updated)
            _uiState.update {
                it.copy(
                    editingId = null,
                    formKey = "",
                    formModelCustomText = "",
                    savedNote = if (editingId == null) {
                        "Profile added. Order is the fallback chain — first profile is the default."
                    } else {
                        "Profile updated. Re-run Test to refresh Tools/Vision."
                    },
                )
            }
        }
    }

    fun moveProfile(id: String, direction: Int) {
        val current = _uiState.value.profiles.map { it.profile }
        val index = current.indexOfFirst { it.id == id }
        val target = index + direction
        if (index < 0 || target !in current.indices) return
        val reordered = current.toMutableList().apply {
            val item = removeAt(index)
            add(target, item)
        }
        viewModelScope.launch { store.saveProfiles(reordered) }
    }

    fun deleteProfile(id: String) = viewModelScope.launch {
        store.deleteKeyFor(id)
        store.saveProfiles(_uiState.value.profiles.map { it.profile }.filterNot { it.id == id })
        _uiState.update { state ->
            state.copy(
                testResults = state.testResults - id,
                editingId = if (state.editingId == id) null else state.editingId,
                savedNote = "Profile removed.",
            )
        }
    }

    fun testProfile(id: String) {
        val profile = _uiState.value.profiles.firstOrNull { it.profile.id == id }?.profile ?: return
        _uiState.update { it.copy(testResults = it.testResults + (id to "Testing…")) }
        viewModelScope.launch {
            val key = store.loadKeyFor(id)
            val result = if (key.isNullOrBlank()) {
                "Failed: no key saved for this profile"
            } else {
                val conn = client.testConnection(profile, key)
                if (conn.isFailure) {
                    "Failed: ${conn.exceptionOrNull()?.message}"
                } else {
                    // Phase 2 capability probe: cached per profile; the agent
                    // chain uses probed vision over the preset heuristic.
                    val tools = runCatching { client.probeTools(profile, key) }.getOrDefault(false)
                    val vision = runCatching { client.probeVision(profile, key) }.getOrDefault(false)
                    store.saveProbe(id, tools, vision)
                    "${conn.getOrThrow()} Tools: ${if (tools) "supported" else "unsupported"} · Vision: ${if (vision) "supported" else "unsupported"}"
                }
            }
            _uiState.update { it.copy(testResults = it.testResults + (id to result)) }
        }
    }

    fun clearAllKeys() = viewModelScope.launch {
        store.clearKey()
        _uiState.update { state ->
            state.copy(
                profiles = state.profiles.map { it.copy(hasKey = false) },
                savedNote = "All keys removed from this device. Profiles were kept.",
            )
        }
    }

    fun saveCaps() = viewModelScope.launch {
        val state = _uiState.value
        store.saveConfig(
            MunimSettings(
                profiles = state.profiles.map { it.profile },
                maxSteps = state.maxSteps.toIntOrNull() ?: 8,
                maxToolCallsPerMessage = state.maxToolCalls.toIntOrNull() ?: 10,
                formatMode = state.formatMode,
            ),
        )
        _uiState.update { it.copy(savedNote = "Step/tool caps saved.") }
    }

    private companion object {
        const val CUSTOM_MODEL = "__custom"
    }
}

/** Settings → Munim: BYOK provider profiles + fallbacks, Keystore keys, format, caps, kill switch. */
@Composable
fun MunimSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val viewModel: MunimSettingsViewModel = viewModel {
        MunimSettingsViewModel(MunimStore(context), ThemeStore(context))
    }
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current

    GlassCard(modifier = modifier) {
        Text("Munim (BYOK AI)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            "Optional AI assistant with your own provider key. Keys are stored only on this device (Android Keystore), never synced or logged. Prompts — including financial summaries you ask about — go to your chosen provider. Every write asks you first with a before/after diff. Add several profiles (even several keys for one provider): Munim tries them in order and falls back on errors — the first profile is the default.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Enable Munim", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Switch(checked = state.enabled, onCheckedChange = viewModel::setEnabled)
        }

        Spacer(Modifier.height(16.dp))
        Text("ANSWER FORMAT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        EZPillRow(
            options = MunimFormatMode.entries,
            selected = state.formatMode,
            onSelect = viewModel::selectFormat,
            label = { it.label },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Instructed to the model on every turn. The chat also formats tables, JSON and CSV whichever way a model answers.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(16.dp))
        Text("PROFILES — FALLBACK ORDER", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        if (state.profiles.isEmpty()) {
            Text(
                "No profiles yet — add one below. Until then Munim has no provider to call.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.profiles.forEachIndexed { index, item ->
            val profile = item.profile
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        profile.preset.label.take(2).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.accent,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            profile.preset.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        if (index == 0) {
                            Text(
                                "Default",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.accent,
                                modifier = Modifier.clip(CircleShape).background(colors.accentSoft).padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        "${profile.model} · ${if (item.hasKey) "key saved" else "no key"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        if (item.toolsOk == null && item.visionOk == null) {
                            "Not tested — tap ▶ to probe"
                        } else {
                            "Tools: ${if (item.toolsOk == true) "✓" else if (item.toolsOk == false) "✗" else "?"} · Vision: ${if (item.visionOk == true) "✓" else if (item.visionOk == false) "✗" else "?"}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.toolsOk == true && item.visionOk == true) colors.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                GlassButton("↑", onClick = { viewModel.moveProfile(profile.id, -1) }, kind = GlassButtonKind.Secondary, enabled = index > 0)
                GlassButton("↓", onClick = { viewModel.moveProfile(profile.id, 1) }, kind = GlassButtonKind.Secondary, enabled = index < state.profiles.lastIndex)
                GlassButton("✎", onClick = { viewModel.startEdit(profile.id) }, kind = GlassButtonKind.Secondary)
                GlassButton("▶", onClick = { viewModel.testProfile(profile.id) }, kind = GlassButtonKind.Secondary)
                GlassButton("✕", onClick = { viewModel.deleteProfile(profile.id) }, kind = GlassButtonKind.Secondary)
            }
            state.testResults[profile.id]?.let { result ->
                Text(
                    result,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 44.dp, bottom = 4.dp),
                )
            }
        }
        if (state.profiles.any { it.hasKey }) {
            Spacer(Modifier.height(4.dp))
            EZButton("Clear all keys from device", onClick = viewModel::clearAllKeys, enabled = !state.isBusy, modifier = Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(16.dp))
        Text(
            if (state.editingId == null) "ADD PROFILE" else "EDIT PROFILE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        EZPillRow(
            options = MunimPreset.entries,
            selected = state.formPreset,
            onSelect = viewModel::selectFormPreset,
            label = { it.label },
        )
        Spacer(Modifier.height(8.dp))
        EZField("Base URL", state.formBaseUrl, viewModel::onFormBaseUrl)
        when (state.formPreset) {
            MunimPreset.QWEN -> Text(
                "Workspace domain preferred (…maas.aliyuncs.com/compatible-mode/v1) — the key's region must match the endpoint region.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MunimPreset.OPENROUTER -> Text(
                if (state.openRouterModels.isEmpty()) {
                    "Loading the live model list…"
                } else {
                    "${state.openRouterModels.size} models available — type the exact slug (e.g. openai/gpt-6.2-sol)."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> Unit
        }
        Spacer(Modifier.height(8.dp))
        when {
            state.formPreset.dynamicModels -> {
                EZField("Model (OpenRouter slug)", state.formModel, viewModel::onFormModelText)
            }
            state.formPreset.custom -> {
                EZField("Model", state.formModelCustomText, viewModel::onFormCustomText)
            }
            else -> {
                EZPillRow(
                    options = state.formPreset.models + CUSTOM_MODEL_SENTINEL,
                    selected = if (state.formCustomModel) CUSTOM_MODEL_SENTINEL else state.formModel,
                    onSelect = viewModel::selectFormModel,
                    label = { if (it == CUSTOM_MODEL_SENTINEL) "Custom…" else it },
                )
                if (state.formCustomModel) {
                    Spacer(Modifier.height(8.dp))
                    EZField("Custom model", state.formModelCustomText, viewModel::onFormCustomText)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        EZField("API key", state.formKey, viewModel::onFormKey, password = true)
        Spacer(Modifier.height(8.dp))
        EZButton(
            if (state.editingId == null) "Add profile" else "Save profile",
            onClick = viewModel::addProfile,
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.editingId != null) {
            Spacer(Modifier.height(8.dp))
            GlassButton(
                "Cancel edit",
                onClick = viewModel::cancelEdit,
                kind = GlassButtonKind.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { EZField("Max steps / turn", state.maxSteps, viewModel::onMaxSteps) }
            Box(Modifier.weight(1f)) { EZField("Max tool calls / msg", state.maxToolCalls, viewModel::onMaxToolCalls) }
        }
        Spacer(Modifier.height(8.dp))
        EZButton("Save step/tool caps", onClick = viewModel::saveCaps, modifier = Modifier.fillMaxWidth())
        state.savedNote?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private const val CUSTOM_MODEL_SENTINEL = "__custom"
