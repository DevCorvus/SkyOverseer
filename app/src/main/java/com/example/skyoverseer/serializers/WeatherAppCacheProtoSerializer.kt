package com.example.skyoverseer.serializers

import android.content.Context
import android.location.Location
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import com.example.skyoverseer.WeatherDataProto
import com.example.skyoverseer.DailyWeatherDataProto
import com.example.skyoverseer.HourlyWeatherDataProto
import com.example.skyoverseer.LocationProto
import com.example.skyoverseer.WeatherAppCacheProto
import com.example.skyoverseer.repositories.DailyWeatherData
import com.example.skyoverseer.repositories.HourlyWeatherData
import com.example.skyoverseer.repositories.WeatherAppCache
import com.example.skyoverseer.repositories.WeatherData
import com.google.protobuf.InvalidProtocolBufferException
import com.google.protobuf.Timestamp
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

fun Timestamp.toLocalDateTime(): LocalDateTime {
    val instant = Instant.ofEpochSecond(this.seconds, this.nanos.toLong())
    return LocalDateTime.ofInstant(instant, ZoneOffset.UTC)
}

fun Timestamp.toZonedDateTime(): ZonedDateTime {
    val instant = Instant.ofEpochSecond(this.seconds, this.nanos.toLong())
    return instant.atZone(ZoneId.systemDefault())
}

fun LocationProto.toDomainModel(): Location {
    val location = Location("manual")
    location.latitude = this.latitude
    location.longitude = this.longitude
    return location
}

fun HourlyWeatherDataProto.toDomainModel(): HourlyWeatherData {
    return HourlyWeatherData(
        this.weatherCode,
        this.time.toLocalDateTime(),
        this.temperature,
        this.feltTemperature,
        this.windSpeed,
        this.windGustSpeed,
        this.windDirection,
        this.humidity,
        this.isDay
    )
}

fun DailyWeatherDataProto.toDomainModel(): DailyWeatherData {
    return DailyWeatherData(
        this.weatherCode,
        this.time.toZonedDateTime(),
        this.temperature,
        this.feltTemperature,
    )
}

fun WeatherDataProto.toDomainModel(): WeatherData {
    return WeatherData(
        this.yesterdayList.map { it.toDomainModel() },
        this.todayList.map { it.toDomainModel() },
        this.tomorrowList.map { it.toDomainModel() },
    )
}

fun WeatherAppCacheProto.toDomainModel(): WeatherAppCache {
    return WeatherAppCache(
        this.showCurrentWeather,
        this.currentLocation.toDomainModel(),
        this.currentCity,
        this.currentWeather.toDomainModel(),
        this.weekWeatherList.map { it.toDomainModel() },
        this.updatedAt.toLocalDateTime()
    )
}

object WeatherAppCacheProtoSerializer : Serializer<WeatherAppCacheProto> {
    override val defaultValue: WeatherAppCacheProto = WeatherAppCacheProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): WeatherAppCacheProto {
        try {
            return WeatherAppCacheProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot read proto.", exception)
        }
    }

    override suspend fun writeTo(
        t: WeatherAppCacheProto, output: OutputStream
    ) = t.writeTo(output)
}

val Context.weatherDataStore: DataStore<WeatherAppCacheProto> by dataStore(
    fileName = "weather.pb", serializer = WeatherAppCacheProtoSerializer
)