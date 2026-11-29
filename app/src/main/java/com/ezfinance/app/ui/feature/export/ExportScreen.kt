package com.ezfinance.app.ui.feature.export

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.ExportRepository
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExportUiState(
    val isLoading: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

class ExportViewModel(private val repository: ExportRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    fun exportZip(onReady: (ByteArray) -> Unit) {
        _uiState.update { it.copy(isLoading = true, error = null, message = null) }
        viewModelScope.launch {
            repository.exportZip().fold(
                onSuccess = { bytes -> onReady(bytes); _uiState.update { it.copy(isLoading = false, message = "ZIP saved") } },
                onFailure = { failure ->
                    _uiState.update { it.copy(isLoading = false, error = failure.message ?: "Export failed") }
                },
            )
        }
    }
}

@Composable
fun ExportScreen(viewModel: ExportViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.exportZip { bytes -> context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Export ZIP", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        EZCard {
            Text(
                "Writes personal.csv, ledger.csv, groups.csv and snapshot.json from your unified data.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "Values without a stored rate stay empty rather than being converted 1:1.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.error?.let { EZErrorState(it, onRetry = { picker.launch("ezfinance-export.zip") }) }
        state.message?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
        if (state.isLoading) EZSkeleton(rows = 2)
        EZButton(
            "Choose destination and export",
            { picker.launch("ezfinance-export.zip") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isLoading,
        )
    }
}
