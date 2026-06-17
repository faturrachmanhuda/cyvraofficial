package com.cyvra.experiment.ui.scan

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyvra.experiment.data.remote.ScanResponse
import com.cyvra.experiment.data.repository.ScanRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val repository: ScanRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    fun scanFile(uri: Uri) {
        _uiState.value = ScanUiState.Scanning
        viewModelScope.launch {
            val result = repository.scanApk(uri)
            result.onSuccess { response ->
                _uiState.value = ScanUiState.Success(response)
            }.onFailure { error ->
                _uiState.value = ScanUiState.Error(error.message ?: "Unknown Error")
            }
        }
    }
}

sealed class ScanUiState {
    object Idle : ScanUiState()
    object Scanning : ScanUiState()
    data class Success(val result: ScanResponse) : ScanUiState()
    data class Error(val message: String) : ScanUiState()
}
