package com.example.skyoverseer.models

import androidx.lifecycle.ViewModel
import com.example.skyoverseer.repositories.CityLookupData
import com.example.skyoverseer.repositories.LocationLookupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class LocationLookupUiState(
    val isLoading: Boolean = false,
    val isTimeout: Boolean = false,
    val lastLookup: String? = null,
    val results: List<CityLookupData>? = null,
)

@HiltViewModel
class LocationLookupViewModel @Inject constructor(
    private val locationLookupRepository: LocationLookupRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(LocationLookupUiState())
    val uiState = _uiState.asStateFlow()

    private fun setIsLoading(value: Boolean) {
        _uiState.update { currentState ->
            currentState.copy(isLoading = value)
        }
    }

    private fun setIsTimeout(value: Boolean) {
        _uiState.update { currentState ->
            currentState.copy(isTimeout = value)
        }
    }

    private suspend fun setTimeout(duration: Long) {
        setIsTimeout(true)
        delay(duration)
        setIsTimeout(false)
    }

    private fun setLastLookup(value: String?) {
        _uiState.update { currentState ->
            currentState.copy(lastLookup = value)
        }
    }

    private fun setResults(value: List<CityLookupData>?) {
        _uiState.update { currentState ->
            currentState.copy(results = value)
        }
    }

    fun reset() {
        setLastLookup(null)
        setResults(null)
    }

    suspend fun lookupCity(input: String) {
        setResults(null)
        setIsLoading(true)

        setResults(locationLookupRepository.lookupCity(input))
        setLastLookup(input)

        setIsLoading(false)
        setTimeout(1000L)
    }
}
