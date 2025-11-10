package com.example.skyoverseer.models

import android.location.Location
import androidx.lifecycle.ViewModel
import com.example.skyoverseer.repositories.DailyWeatherData
import com.example.skyoverseer.repositories.HourlyWeatherData
import com.example.skyoverseer.repositories.WeatherAppCache
import com.example.skyoverseer.repositories.WeatherData
import com.example.skyoverseer.repositories.WeatherRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime
import java.util.Calendar
import java.util.NoSuchElementException
import javax.inject.Inject

data class WeatherUiState(
    val isRefreshing: Boolean = false,
    val showCurrentWeather: Boolean = true,
    val currentLocation: Location? = null,
    val currentCity: String? = null,
    val currentWeather: WeatherData? = null,
    val currentHourWeatherDisplayed: HourlyWeatherData? = null,
    val weekWeather: List<DailyWeatherData>? = null,
    val updatedAt: LocalDateTime? = null,
) {
    val currentHourWeather: HourlyWeatherData?
        get() {
            if (currentWeather == null) return null
            val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            return currentWeather.today.firstOrNull { it.time.hour == currentHour }
        }

    val combinedHours: List<HourlyWeatherData>?
        get() {
            if (currentWeather == null) return null
            return currentWeather.yesterday + currentWeather.today + currentWeather.tomorrow
        }

    val rangeOfHours: List<HourlyWeatherData>?
        get() {
            if (currentWeather == null) return null
            val combinedHours = combinedHours ?: return null

            val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

            val nowIndex = currentWeather.today.indexOfFirst { it.time.hour == currentHour }
            val now = currentWeather.today[nowIndex]

            val nowIndexInCombinedHours = nowIndex + (currentWeather.yesterday.size - 1)
            val desiredRangeBackAndForth = 12

            val rangeOfHours = combinedHours.subList(
                nowIndexInCombinedHours - (desiredRangeBackAndForth - 1),
                (nowIndexInCombinedHours + 1),
            ) + listOf(now) + combinedHours.subList(
                nowIndexInCombinedHours + 2,
                nowIndexInCombinedHours + (desiredRangeBackAndForth + 2)
            )

            return rangeOfHours
        }
}

@HiltViewModel
class WeatherViewModel @Inject constructor(
    private val weatherRepository: WeatherRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(WeatherUiState())
    val uiState = _uiState.asStateFlow()

    fun getCacheAsFlow(): Flow<WeatherAppCache> {
        return weatherRepository.getWeatherAppCacheFlow()
    }

    fun setIsRefreshing(value: Boolean) {
        _uiState.update { currentState ->
            currentState.copy(isRefreshing = value)
        }
    }

    fun setShowCurrentWeather(value: Boolean) {
        _uiState.update { currentState ->
            currentState.copy(showCurrentWeather = value)
        }
    }

    fun setCurrentLocation(value: Location?) {
        _uiState.update { currentState ->
            currentState.copy(currentLocation = value)
        }
    }

    fun setCurrentCity(value: String?) {
        _uiState.update { currentState ->
            currentState.copy(currentCity = value)
        }
    }

    private fun setCurrentWeather(value: WeatherData?) {
        _uiState.update { currentState ->
            currentState.copy(currentWeather = value)
        }

        val showCurrentWeather = _uiState.value.showCurrentWeather
        val hasThreats = value?.threats.isNullOrEmpty()
        setShowCurrentWeather(showCurrentWeather || !hasThreats)
    }

    fun setCurrentHourWeatherDisplayed(value: HourlyWeatherData?) {
        _uiState.update { currentState ->
            currentState.copy(currentHourWeatherDisplayed = value)
        }
    }

    private fun setWeekWeather(value: List<DailyWeatherData>?) {
        _uiState.update { currentState ->
            currentState.copy(weekWeather = value)
        }
    }

    private fun setUpdatedAt(value: LocalDateTime?) {
        _uiState.update { currentState ->
            currentState.copy(updatedAt = value)
        }
    }

    suspend fun fetchAndUpdateWeather() {
        val location = _uiState.value.currentLocation

        if (location == null) return

        setCurrentWeather(
            weatherRepository.getWeatherForDisplay(
                location.latitude, location.longitude
            )
        )
    }

    suspend fun fetchAndUpdateWeekWeather() {
        val location = _uiState.value.currentLocation

        if (location == null) return

        setWeekWeather(
            weatherRepository.getWeekWeatherForDisplay(
                location.latitude, location.longitude
            )
        )
    }

    fun setStateFromCacheIfValid(cache: WeatherAppCache): Boolean {
        val isValid = isCacheValid(cache)

        if (isValid) {
            setShowCurrentWeather(cache.showCurrentWeather)
            setCurrentLocation(cache.currentLocation)
            setCurrentCity(cache.currentCity)
            setCurrentWeather(cache.currentWeather)
            setWeekWeather(cache.weekWeather)
            setUpdatedAt(cache.updatedAt)
        }

        return isValid
    }

    suspend fun updateCacheFromCurrentStateIfValid(): Boolean {
        val isValid = isCurrentStateValid()

        if (isValid) {
            val updatedAt = LocalDateTime.now()

            weatherRepository.setWeatherAppCacheProto(
                WeatherAppCache(
                    showCurrentWeather = _uiState.value.showCurrentWeather,
                    currentLocation = _uiState.value.currentLocation,
                    currentCity = _uiState.value.currentCity,
                    currentWeather = _uiState.value.currentWeather,
                    weekWeather = _uiState.value.weekWeather,
                    updatedAt = updatedAt,
                )
            )

            setUpdatedAt(updatedAt)
        }

        return isValid
    }

    private suspend fun getFreshStateCache(): WeatherAppCache? {
        try {
            val cache = weatherRepository.getWeatherAppCache()

            if (isStale(cache.updatedAt)) {
                return null
            }

            return WeatherAppCache(
                showCurrentWeather = cache.currentWeather != null && cache.showCurrentWeather,
                currentLocation = cache.currentLocation,
                currentCity = cache.currentCity,
                currentWeather = cache.currentWeather,
                weekWeather = cache.weekWeather,
                updatedAt = cache.updatedAt
            )
        } catch (e: Exception) {
            if (e is NoSuchElementException) {
                return null
            } else {
                throw e
            }
        }
    }

    suspend fun updateCurrentStateIfStaleFromFreshCache(): Boolean {
        val updatedAt = _uiState.value.updatedAt
        if (updatedAt != null && !isStale(updatedAt)) return false

        val cache = getFreshStateCache()

        if (cache != null) {
            setStateFromCacheIfValid(cache)
        }

        return cache != null
    }

    private fun isCurrentStateValid(): Boolean {
        return _uiState.value.currentLocation != null && _uiState.value.currentCity != null && _uiState.value.currentWeather != null && !_uiState.value.weekWeather.isNullOrEmpty()
    }

    private fun isCacheValid(cache: WeatherAppCache): Boolean {
        return cache.currentLocation != null && cache.currentCity != null && cache.currentWeather != null && !cache.weekWeather.isNullOrEmpty()
    }

    private fun isStale(updatedAt: LocalDateTime): Boolean {
        return updatedAt < LocalDateTime.now().minusMinutes(30)
    }

    fun isCurrentStateFresh(): Boolean {
        val updatedAt = _uiState.value.updatedAt
        return updatedAt != null && !isStale(updatedAt)
    }
}