package com.example.skyoverseer.repositories

import android.content.Context
import android.location.Location
import com.example.skyoverseer.WeatherDataProto
import com.example.skyoverseer.DailyWeatherDataProto
import com.example.skyoverseer.HourlyWeatherDataProto
import com.example.skyoverseer.LocationProto
import com.example.skyoverseer.WeatherAppCacheProto
import com.example.skyoverseer.serializers.toDomainModel
import com.example.skyoverseer.serializers.weatherDataStore
import com.example.skyoverseer.services.DailyWeatherApiResponse
import com.example.skyoverseer.services.HourlyWeatherApiResponse
import com.example.skyoverseer.services.WeatherApiService
import com.google.protobuf.Timestamp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

data class WeatherData(
    val yesterday: List<HourlyWeatherData>,
    val today: List<HourlyWeatherData>,
    val tomorrow: List<HourlyWeatherData>,
) {
    val threats: List<HourlyWeatherData>
        get() {
            val threats: MutableList<HourlyWeatherData> = mutableListOf()

            if (today.isEmpty() || tomorrow.isEmpty()) return threats

            val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val indexOfCurrentHourFromWeather = today.indexOfFirst { it.time.hour == currentHour }
            val todayAndTomorrow = today + tomorrow

            val next13Hours = todayAndTomorrow.subList(
                indexOfCurrentHourFromWeather,
                minOf(indexOfCurrentHourFromWeather + 13, todayAndTomorrow.size)
            )

            for (h in next13Hours) {
                if (h.isThreat) {
                    threats.add(h)
                }
            }

            return threats
        }
}

fun convertWindSpeedToBeaufortAndSaffirSimpsonScale(speed: Float): String {
    // Assuming speed is in km/h
    return when {
        speed < 2 -> "Calm"
        speed < 5 -> "Light air"
        speed < 11 -> "Light air"
        speed < 19 -> "Gentle breeze"
        speed < 28 -> "Moderate breeze"
        speed < 38 -> "Fresh breeze"
        speed < 49 -> "Strong breeze"
        speed < 61 -> "Near gale"
        speed < 74 -> "Gale"
        speed < 88 -> "Strong gale"
        speed < 102 -> "Storm"
        speed < 117 -> "Violent storm"
        speed < 153 -> "Hurricane Cat. 1"
        speed < 177 -> "Hurricane Cat. 2"
        speed < 208 -> "Hurricane Cat. 3"
        speed < 251 -> "Hurricane Cat. 4"
        else -> "Hurricane Cat. 5"
    }
}

fun convertTemperatureToOutdoorTemperatures(temperature: Float): String {
    // Assuming temperature is in Celsius
    return when {
        temperature <= 0 -> "Freezing"
        temperature <= 10 -> "Cold"
        temperature <= 15 -> "Cool"
        temperature <= 20 -> "Mild"
        temperature <= 25 -> "Warm"
        temperature <= 30 -> "Warm to Hot"
        temperature <= 35 -> "Hot"
        temperature <= 40 -> "Very Hot"
        else -> "Extremely Hot"
    }
}

data class HourlyWeatherData(
    val weatherCode: Int,
    val time: LocalDateTime,
    val temperature: Float,
    val feltTemperature: Float,
    val windSpeed: Float,
    val windGustSpeed: Float,
    val windDirection: Int,
    val humidity: Int,
    val isDay: Boolean
) {
    val isThreat: Boolean
        get() {
            return weatherCode >= 30
        }

    val temperatureStatus: String
        get() {
            return convertTemperatureToOutdoorTemperatures(temperature)
        }

    val feltTemperatureStatus: String
        get() {
            return convertTemperatureToOutdoorTemperatures(feltTemperature)
        }

    val windSpeedStatus: String
        get() {
            return convertWindSpeedToBeaufortAndSaffirSimpsonScale(windSpeed)
        }

    val windGustSpeedStatus: String
        get() {
            return convertWindSpeedToBeaufortAndSaffirSimpsonScale(windGustSpeed)
        }

    val humidityStatus: String
        get() {
            return when {
                humidity <= 20 -> "Very Dry"
                humidity <= 40 -> "Dry"
                humidity <= 60 -> "Normal"
                humidity <= 80 -> "Humid"
                else -> "Very Humid"
            }
        }
}

data class DailyWeatherData(
    val weatherCode: Int,
    val time: ZonedDateTime,
    val temperature: Float,
    val feltTemperature: Float,
)

data class WeatherAppCache(
    val showCurrentWeather: Boolean,
    val currentLocation: Location?,
    val currentCity: String?,
    val currentWeather: WeatherData?,
    val weekWeather: List<DailyWeatherData>?,
    val updatedAt: LocalDateTime,
)

fun LocalDateTime.toTimestamp(): Timestamp {
    val instant = this.toInstant(ZoneOffset.UTC)

    return Timestamp.newBuilder()
        .setSeconds(instant.epochSecond)
        .setNanos(instant.nano)
        .build()
}

fun ZonedDateTime.toTimestamp(): Timestamp {
    val instant = this.toInstant()

    return Timestamp.newBuilder()
        .setSeconds(instant.epochSecond)
        .setNanos(instant.nano)
        .build()
}

fun Location.toProto(): LocationProto = LocationProto.newBuilder()
    .setLatitude(this.latitude)
    .setLongitude(this.longitude)
    .build()

fun HourlyWeatherData.toProto(): HourlyWeatherDataProto =
    HourlyWeatherDataProto.newBuilder()
        .setWeatherCode(this.weatherCode)
        .setTime(this.time.toTimestamp())
        .setTemperature(this.temperature)
        .setFeltTemperature(this.feltTemperature)
        .setWindSpeed(this.windSpeed)
        .setWindGustSpeed(this.windGustSpeed)
        .setWindDirection(this.windDirection)
        .setHumidity(this.humidity)
        .setIsDay(this.isDay)
        .build()

fun DailyWeatherData.toProto(): DailyWeatherDataProto =
    DailyWeatherDataProto.newBuilder()
        .setWeatherCode(this.weatherCode)
        .setTime(this.time.toTimestamp())
        .setTemperature(this.temperature)
        .setFeltTemperature(this.feltTemperature)
        .build()

fun WeatherData.toProto(): WeatherDataProto =
    WeatherDataProto.newBuilder()
        .addAllYesterday(this.yesterday.map { it.toProto() })
        .addAllToday(this.today.map { it.toProto() })
        .addAllTomorrow(this.tomorrow.map { it.toProto() })
        .build()

fun HourlyWeatherApiResponse.toDomainModel(): WeatherData {
    val isoFormatter = DateTimeFormatter.ISO_DATE_TIME

    val hourlyWeatherDataByDays: MutableList<MutableList<HourlyWeatherData>> = mutableListOf()

    for (i in 0 until hourly.times.size) {
        val hourlyWeatherData =
            HourlyWeatherData(
                weatherCode = hourly.weatherCodes[i],
                time = LocalDateTime.parse(hourly.times[i], isoFormatter),
                temperature = hourly.temperatures[i],
                feltTemperature = hourly.feltTemperatures[i],
                windSpeed = hourly.windSpeeds[i],
                windGustSpeed = hourly.windGustSpeeds[i],
                windDirection = hourly.windDirections[i],
                humidity = hourly.humidities[i],
                isDay = hourly.isDays[i] == 1,
            )

        if (i % 24 == 0) {
            hourlyWeatherDataByDays.add(mutableListOf(hourlyWeatherData))
        } else {
            hourlyWeatherDataByDays.last().add(hourlyWeatherData)
        }
    }

    val (yesterday, today, tomorrow) = hourlyWeatherDataByDays
    return WeatherData(yesterday, today, tomorrow)
}

fun DailyWeatherApiResponse.toDomainModel(): List<DailyWeatherData> {
    val dailyWeatherData: MutableList<DailyWeatherData> = mutableListOf()

    for (i in 0 until daily.times.size) {
        dailyWeatherData.add(
            DailyWeatherData(
                weatherCode = daily.weatherCodes[i],
                time = LocalDate.parse(daily.times[i]).atStartOfDay(ZoneId.systemDefault()),
                temperature = daily.temperatures[i],
                feltTemperature = daily.feltTemperatures[i],
            )
        )
    }

    return dailyWeatherData
}

@Singleton
class WeatherRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val apiService: WeatherApiService,
) {
    private val timezoneId = TimeZone.getDefault().id

    suspend fun getWeatherForDisplay(latitude: Double, longitude: Double): WeatherData {
        val apiResponse = apiService.getHourlyWeather(latitude, longitude, timezoneId)
        return apiResponse.toDomainModel()
    }

    suspend fun getWeekWeatherForDisplay(
        latitude: Double,
        longitude: Double
    ): List<DailyWeatherData> {
        val apiResponse = apiService.getDailyWeather(latitude, longitude, timezoneId)
        return apiResponse.toDomainModel()
    }

    fun getWeatherAppCacheFlow(): Flow<WeatherAppCache> {
        return context.weatherDataStore.data.map { it.toDomainModel() }
    }

    suspend fun getWeatherAppCache(): WeatherAppCache {
        val data = context.weatherDataStore.data.first()
        return data.toDomainModel()
    }

    suspend fun setWeatherAppCacheProto(newData: WeatherAppCache) {
        context.weatherDataStore.updateData {
            WeatherAppCacheProto.newBuilder().apply {
                setShowCurrentWeather(newData.showCurrentWeather)
                if (newData.currentLocation != null) {
                    setCurrentLocation(newData.currentLocation.toProto())
                } else {
                    clearCurrentLocation()
                }

                if (newData.currentCity != null) {
                    setCurrentCity(newData.currentCity)
                } else {
                    clearCurrentCity()
                }

                if (newData.currentWeather != null) {
                    setCurrentWeather(newData.currentWeather.toProto())
                } else {
                    clearCurrentWeather()
                }

                if (newData.weekWeather != null) {
                    addAllWeekWeather(newData.weekWeather.map { it.toProto() })
                } else {
                    clearWeekWeather()
                }

                setUpdatedAt(newData.updatedAt.toTimestamp())
            }.build()
        }
    }
}