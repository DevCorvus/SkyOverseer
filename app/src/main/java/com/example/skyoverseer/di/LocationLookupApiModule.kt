package com.example.skyoverseer.di

import com.example.skyoverseer.services.LocationLookupApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Qualifier
import javax.inject.Singleton

class AppHeadersInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        val newRequest = originalRequest.newBuilder()
            .header("User-Agent", "SkyOverseer/1.0.0 (Android; build-123)")
            .build()

        return chain.proceed(newRequest)
    }
}

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class LocationLookupRetrofit

@Module
@InstallIn(SingletonComponent::class)
object LocationLookupApiModule {
    @LocationLookupRetrofit
    @Provides
    @Singleton
    fun provideRetrofit(): Retrofit {
        val okHttpClient = OkHttpClient.Builder().addInterceptor(AppHeadersInterceptor()).build()

        return Retrofit.Builder()
            .baseUrl("https://nominatim.openstreetmap.org/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideLocationLookupApiService(@LocationLookupRetrofit retrofit: Retrofit): LocationLookupApiService {
        return retrofit.create(LocationLookupApiService::class.java)
    }
}