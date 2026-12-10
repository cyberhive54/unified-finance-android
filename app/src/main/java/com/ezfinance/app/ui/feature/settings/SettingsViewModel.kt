package com.ezfinance.app.ui.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.AuthOutcome
import com.ezfinance.app.data.repository.NotificationPreferences
import com.ezfinance.app.data.repository.SettingsRepository
import com.ezfinance.app.data.repository.validatePasswordChange
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val theme: ThemePreferences = ThemePreferences(),
    val notifications: NotificationPreferences = NotificationPreferences(),
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isSaving: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.themePreferences.collect { theme -> _uiState.update { it.copy(theme = theme) } }
        }
        viewModelScope.launch {
            repository.notificationPreferences.collect { prefs -> _uiState.update { it.copy(notifications = prefs) } }
        }
    }

    fun setPalette(palette: Palette) = viewModelScope.launch { repository.setPalette(palette) }
    fun setMode(mode: ThemeMode) = viewModelScope.launch { repository.setMode(mode) }
    fun setAmoled(enabled: Boolean) = viewModelScope.launch { repository.setAmoled(enabled) }
    fun setReduceMotion(enabled: Boolean) = viewModelScope.launch { repository.setReduceMotion(enabled) }
    fun setReduceTransparency(enabled: Boolean) = viewModelScope.launch { repository.setReduceTransparency(enabled) }
    fun setMunimEnabled(enabled: Boolean) = viewModelScope.launch { repository.setMunimEnabled(enabled) }
    fun setGlassRefraction(enabled: Boolean) = viewModelScope.launch { repository.setGlassRefraction(enabled) }
    fun setGlassBlurPct(pct: Int) = viewModelScope.launch { repository.setGlassBlurPct(pct) }
    fun setGlassRimDp(dp: Float) = viewModelScope.launch { repository.setGlassRimDp(dp) }
    fun setGlassTintPct(pct: Int) = viewModelScope.launch { repository.setGlassTintPct(pct) }
    fun setDockMaterial(material: com.ezfinance.app.ui.theme.DockMaterial) = viewModelScope.launch { repository.setDockMaterial(material) }
    fun setMunimEdgeThicknessDp(dp: Float) = viewModelScope.launch { repository.setMunimEdgeThicknessDp(dp) }
    fun setMunimEdgeHeightDp(dp: Float) = viewModelScope.launch { repository.setMunimEdgeHeightDp(dp) }
    fun setMunimEdgeLeftEnabled(enabled: Boolean) = viewModelScope.launch { repository.setMunimEdgeLeftEnabled(enabled) }
    fun setMunimEdgeRightEnabled(enabled: Boolean) = viewModelScope.launch { repository.setMunimEdgeRightEnabled(enabled) }
    fun setNotification(category: String, enabled: Boolean) = viewModelScope.launch {
        repository.setNotification(category, enabled)
    }

    fun onCurrentPasswordChange(value: String) = _uiState.update { it.copy(currentPassword = value, error = null) }
    fun onNewPasswordChange(value: String) = _uiState.update { it.copy(newPassword = value, error = null) }
    fun onConfirmPasswordChange(value: String) = _uiState.update { it.copy(confirmPassword = value, error = null) }

    fun changePassword() {
        val state = _uiState.value
        val error = validatePasswordChange(state.currentPassword, state.newPassword, state.confirmPassword)
        if (error != null) {
            _uiState.update { it.copy(error = error, message = null) }
            return
        }
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            val outcome = repository.changePassword(
                state.currentPassword,
                state.newPassword,
                state.confirmPassword,
            )
            _uiState.update { current ->
                when (outcome) {
                    is AuthOutcome.Success -> current.copy(
                        isSaving = false,
                        message = "Password updated",
                        currentPassword = "",
                        newPassword = "",
                        confirmPassword = "",
                    )
                    is AuthOutcome.Failure -> current.copy(
                        isSaving = false,
                        error = outcome.detail ?: outcome.reason.name.lowercase().replace('_', ' '),
                    )
                }
            }
        }
    }

    fun signOut() = viewModelScope.launch {
        repository.signOut()
    }
}
