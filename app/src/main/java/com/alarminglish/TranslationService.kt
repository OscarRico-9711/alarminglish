package com.alarminglish

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

data class TranslationResponse(
    val responseData: ResponseData,
    val responseStatus: Int
)

data class ResponseData(
    val translatedText: String
)

interface MyMemoryApi {
    @GET("get")
    suspend fun translate(
        @Query("q") text: String,
        @Query("langpair") langPair: String = "en|es"
    ): TranslationResponse
}

object TranslationService {
    private val retrofit = Retrofit.Builder()
        .baseUrl("https://api.mymemory.translated.net/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val api = retrofit.create(MyMemoryApi::class.java)

    suspend fun translateEnglishToSpanish(text: String): String? {
        return try {
            val response = api.translate(text, "en|es")
            if (response.responseStatus == 200) response.responseData.translatedText else null
        } catch (e: Exception) {
            android.util.Log.e("TranslationService", "Error translating: ${e.message}")
            null
        }
    }
}
