package com.example.skyoverseer.workers

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.skyoverseer.data.WMO_WEATHER_CODES
import com.example.skyoverseer.data.WMO_WEATHER_CODE_ICONS
import com.example.skyoverseer.repositories.HourlyWeatherData
import com.example.skyoverseer.repositories.WeatherAppCache
import com.example.skyoverseer.repositories.WeatherRepository
import com.example.skyoverseer.toDisplayString
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

@HiltWorker
class WeatherWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val weatherRepository: WeatherRepository
) : CoroutineWorker(context, params) {
    companion object {
        const val CHANNEL_ID = "WeatherWorkerChannel"
        const val NOTIFICATION_ID = 1
    }

    override suspend fun doWork(): Result {
        val cache = weatherRepository.getWeatherAppCache()

        if (cache.currentLocation != null) {
            val showCurrentWeather = cache.showCurrentWeather
            val currentCity = cache.currentCity
            val currentLocation = cache.currentLocation

            val currentWeather = weatherRepository.getWeatherForDisplay(
                currentLocation.latitude, currentLocation.longitude
            )
            val weekWeather = weatherRepository.getWeekWeatherForDisplay(
                currentLocation.latitude, currentLocation.longitude
            )

            val updatedAt = LocalDateTime.now()

            weatherRepository.setWeatherAppCacheProto(
                WeatherAppCache(
                    showCurrentWeather,
                    currentLocation,
                    currentCity,
                    currentWeather,
                    weekWeather,
                    updatedAt,
                )
            )

            val isAppInForeground = withContext(Dispatchers.Main) {
                ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            }

            if (!isAppInForeground && currentWeather.threats.isNotEmpty()) {
                sendThreatsNotification(currentWeather.threats)
            }
        }

        return Result.success()
    }

    private fun sendThreatsNotification(threats: List<HourlyWeatherData>) {
        if (ActivityCompat.checkSelfPermission(
                applicationContext, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        createNotificationChannel()

        val firstThreat = threats.first()
        val firstThreatIconPair = WMO_WEATHER_CODE_ICONS[firstThreat.weatherCode]!!

        val icon = if (firstThreat.isDay) firstThreatIconPair.first else firstThreatIconPair.second
        val title = "Weather"

        val timeDisplay = firstThreat.time.toDisplayString()
        val weatherCodeStatusMessage = WMO_WEATHER_CODES[firstThreat.weatherCode]!!
        val content = "$timeDisplay - $weatherCodeStatusMessage"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID).setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(content)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        with(NotificationManagerCompat.from(context)) {
            notify(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val name = "Weather Worker Notifications"
        val description = "Notifications for relevant weather conditions"
        val importance = NotificationManager.IMPORTANCE_DEFAULT

        val channel = NotificationChannel(CHANNEL_ID, name, importance).apply { description }

        val notificationManager: NotificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        notificationManager.createNotificationChannel(channel)
    }
}