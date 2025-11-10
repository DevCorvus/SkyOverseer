package com.example.skyoverseer.repositories

import android.location.Location
import com.example.skyoverseer.services.CityLookupApiData
import com.example.skyoverseer.services.LocationLookupApiService
import javax.inject.Inject
import javax.inject.Singleton

data class CityLookupData(
    val name: String,
    val descriptiveName: String,
    val location: Location,
)

fun CityLookupApiData.toDomainModel(): CityLookupData {
    val location = Location("manual")
    location.latitude = this.latitude.toDouble()
    location.longitude = this.longitude.toDouble()

    return CityLookupData(
        name = this.name,
        descriptiveName = this.displayName,
        location = location,
    )
}

@Singleton
class LocationLookupRepository @Inject constructor(
    private val apiService: LocationLookupApiService
) {
    suspend fun lookupCity(input: String): List<CityLookupData> {
        return apiService.lookupCity(input).map { it.toDomainModel() }
    }
}