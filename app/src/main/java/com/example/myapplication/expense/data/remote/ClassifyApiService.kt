package com.example.myapplication.expense.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

@Serializable
data class ClassifyRequestDto(
    @SerialName("description")
    val description: String,
)

@Serializable
data class ClassifyResponseDto(
    @SerialName("category")
    val category: String,
)

interface ClassifyApiService {
    @POST("v1/classify")
    suspend fun classify(@Body request: ClassifyRequestDto): ClassifyResponseDto
}
