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
            repo.samples.collect { list ->
                val ordered = list.reversed()
                val screenOnPairs = ordered.zipWithNext().filter { (a, b) -> a.screenOn && b.timestamp > a.timestamp && b.timestamp - a.timestamp <= 30 * 60 * 1000L }
                val minutes = screenOnPairs.sumOf { (a, b) -> (b.timestamp - a.timestamp) / 60_000L }
                val drop = screenOnPairs.sumOf { (a, b) -> (a.level - b.level).coerceAtLeast(0) }
                val rate = if (minutes >= 10 && drop > 0) drop * 60.0 / minutes else null
                val capacity = CapacityAnalyzer.analyze(ordered, repo.userDesignCapacityMah())
                _state.update { it.copy(history = ordered, screenOnMinutes = minutes, screenOnDrainPerHour = rate, capacity = capacity) }
            }
        }
    }

    fun saveDesignCapacityMah(value: Double?) {
        repo.saveUserDesignCapacityMah(value)
        _state.update { it.copy(capacity = CapacityAnalyzer.analyze(it.history, value)) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repo.clearHistory()
            _state.update { it.copy(history = emptyList(), screenOnMinutes = 0, screenOnDrainPerHour = null, capacity = CapacityAnalyzer.analyze(emptyList(), repo.userDesignCapacityMah())) }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            runCatching { Triple(repo.read(), repo.device(), repo.mostUsedApps()) }
                .onSuccess { (battery, device, apps) ->
                    _state.update { it.copy(battery = battery, device = device, usageAccessGranted = repo.hasUsageAccess(), mostUsedApps = apps, isLoading = false, errorMessage = null, lastUpdated = System.currentTimeMillis()) }
                }
                .onFailure { error -> _state.update { it.copy(isLoading = false, errorMessage = error.message ?: "Unable to read device data") } }
        }
    }
}
