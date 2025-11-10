package com.example.skyoverseer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.tasks.await
import java.util.Locale

class DeviceLocationManager(private val context: Context) {
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
    private var locationResultListener: LocationResultListener? = null

    interface LocationResultListener {
        fun onLocationReceived(location: Location)
        fun onLocationDisabled()
        fun onCityNameReceived(cityName: String)
        fun onRequestLocationPermission()
        fun onLocationError(message: String)
    }

    fun setLocationResultListener(listener: LocationResultListener) {
        this.locationResultListener = listener
    }

    suspend fun requestLocation() {
        if (!hasPermissions()) {
            locationResultListener?.onRequestLocationPermission()
            return
        }

        if (!isLocationEnabled()) {
            locationResultListener?.onLocationDisabled()
            return
        }

        if (ActivityCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            locationResultListener?.onRequestLocationPermission()
            return
        }

        try {
            val location = fusedLocationClient.lastLocation.await()

            if (location == null) {
                locationResultListener?.onLocationError("We could not get your location")
            } else {
                locationResultListener?.onLocationReceived(location)
                getCityNameFromLocation(location)
            }
        } catch (_: Exception) {
            locationResultListener?.onLocationError("We could not get your location")
        }
    }

    private fun getCityNameFromLocation(location: Location) {
        val geocoder = Geocoder(context, Locale.US)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                geocoder.getFromLocation(
                    location.latitude,
                    location.longitude,
                    1,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: List<Address?>) {
                            if (addresses.isNotEmpty()) {
                                val address = addresses.first()
                                val city = address?.locality ?: address?.countryName ?: "Unknown"
                                locationResultListener?.onCityNameReceived(city)
                            }
                        }

                        override fun onError(errorMessage: String?) {
                            super.onError(errorMessage)
                            Log.e("DeviceLocationManager", "Geocoder error: $errorMessage")
                            locationResultListener?.onCityNameReceived("Unknown")
                        }
                    })
            } else {
                @Suppress("DEPRECATION")
                val address = geocoder.getFromLocation(
                    location.latitude, location.longitude, 1
                )?.first()

                val city = address?.locality ?: address?.countryName ?: "Unknown"
                locationResultListener?.onCityNameReceived(city)
            }
        } catch (e: Exception) {
            Log.e("DeviceLocationManager", "Error getting city name: ${e.message}")
            locationResultListener?.onCityNameReceived("Unknown")
        }
    }

    fun hasPermissions(): Boolean {
        return ActivityCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isLocationEnabled(): Boolean {
        val locationManager: LocationManager =
            context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) || locationManager.isProviderEnabled(
            LocationManager.NETWORK_PROVIDER
        )
    }
}