package com.example.skyoverseer.services

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Query

data class HourlyWeatherApiResponse(
    val hourly: HourlyData
)

data class DailyWeatherApiResponse(
    val daily: DailyData
)

data class HourlyData(
    @SerializedName("weather_code")
    val weatherCodes: List<Int>,
    @SerializedName("temperature_2m")
    val temperatures: List<Float>,
    @SerializedName("apparent_temperature")
    val feltTemperatures: List<Float>,
    @SerializedName("wind_speed_10m")
    val windSpeeds: List<Float>,
    @SerializedName("wind_gusts_10m")
    val windGustSpeeds: List<Float>,
    @SerializedName("wind_direction_10m")
    val windDirections: List<Int>,
    @SerializedName("relative_humidity_2m")
    val humidities: List<Int>,
    @SerializedName("time")
    val times: List<String>,
    @SerializedName("is_day")
    val isDays: List<Int>,
)

data class DailyData(
    @SerializedName("weather_code")
    val weatherCodes: List<Int>,
    @SerializedName("temperature_2m_mean")
    val temperatures: List<Float>,
    @SerializedName("apparent_temperature_mean")
    val feltTemperatures: List<Float>,
    @SerializedName("time")
    val times: List<String>,
)

interface WeatherApiService {
    @GET("forecast?forecast_days=2&past_days=1&hourly=weather_code,temperature_2m,apparent_temperature,wind_speed_10m,wind_gusts_10m,wind_direction_10m,relative_humidity_2m,is_day")
    suspend fun getHourlyWeather(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("timezone") timezone: String,
    ): HourlyWeatherApiResponse

    @GET("forecast?forecast_days=7&daily=weather_code,temperature_2m_mean,apparent_temperature_mean")
    suspend fun getDailyWeather(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("timezone") timezone: String,
    ): DailyWeatherApiResponse
}