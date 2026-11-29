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
    init { refresh(); viewModelScope.launch { repo.samples.collect { list -> _state.update { it.copy(history = list.reversed().map(BatterySample::level)) } } } }
    fun refresh() { viewModelScope.launch { val b = repo.read(); _state.update { it.copy(battery = b, device = repo.device(), isLoading = false) }; repo.record(b) } }
}
