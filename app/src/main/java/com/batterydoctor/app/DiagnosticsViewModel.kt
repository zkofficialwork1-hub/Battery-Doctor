package com.batterydoctor.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.batterydoctor.app.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class DiagnosticsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = BatteryRepository(app)
    private val _state = MutableStateFlow(DiagnosticState())
    val state: StateFlow<DiagnosticState> = _state.asStateFlow()
    init {
        refresh()
        viewModelScope.launch {
            repo.batteryFlow()
                .catch { throwable -> _state.update { it.copy(isLoading = false, errorMessage = throwable.message ?: "Battery updates are unavailable") } }
                .collect { battery ->
                    _state.update { it.copy(battery = battery, isLoading = false, errorMessage = null, lastUpdated = System.currentTimeMillis()) }
                    repo.record(battery)
                }
        }
        viewModelScope.launch {
            repo.samples.collect { list -> _state.update { it.copy(history = list.reversed().map(BatterySample::level)) } }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            runCatching { repo.read() to repo.device() }
                .onSuccess { (battery, device) ->
                    _state.update { it.copy(battery = battery, device = device, isLoading = false, errorMessage = null, lastUpdated = System.currentTimeMillis()) }
                }
                .onFailure { error -> _state.update { it.copy(isLoading = false, errorMessage = error.message ?: "Unable to read device data") } }
        }
    }
}
