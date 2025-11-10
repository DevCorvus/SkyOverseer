package com.example.skyoverseer.services

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Query

data class CityLookupApiData(
    val name: String,
    @SerializedName("display_name")
    val displayName: String,
    @SerializedName("lat")
    val latitude: String,
    @SerializedName("lon")
    val longitude: String,
)

interface LocationLookupApiService {
    @GET("search?format=jsonv2&accept-language=en&limit=5")
    suspend fun lookupCity(@Query("city") city: String): List<CityLookupApiData>
}