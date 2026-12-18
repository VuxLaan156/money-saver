package com.example.myapplication.expense.di

import com.example.myapplication.BuildConfig
import com.example.myapplication.expense.data.remote.ClassifyApiService
import com.example.myapplication.expense.data.remote.GeminiDirectService
import com.example.myapplication.expense.data.remote.OkHttpGeminiDirectService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ExpenseNetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideClassifyApiService(
        okHttpClient: OkHttpClient,
        json: Json,
    ): ClassifyApiService {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(BuildConfig.CLASSIFY_API_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(ClassifyApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideGeminiDirectService(
        okHttpClient: OkHttpClient,
        json: Json,
    ): GeminiDirectService = OkHttpGeminiDirectService(
        okHttpClient = okHttpClient,
        json = json,
    )
}
