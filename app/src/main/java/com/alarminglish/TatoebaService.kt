package com.alarminglish

import android.util.Log
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

data class TatoebaSearchResponse(
    val results: List<TatoebaSentence>?
)

data class TatoebaSentence(
    val text: String?,
    val translations: List<List<TatoebaTranslation>>?
)

data class TatoebaTranslation(
    val text: String?,
    val lang: String?
)

interface TatoebaApi {
    @GET("search")
    suspend fun searchExamples(
        @Query("from") from: String = "eng",
        @Query("to") to: String = "spa",
        @Query("query") query: String
    ): TatoebaSearchResponse
}

object TatoebaService {
    private val retrofit = Retrofit.Builder()
        .baseUrl("https://tatoeba.org/en/api_v0/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val api = retrofit.create(TatoebaApi::class.java)

    suspend fun getBilingualExamples(word: String, limit: Int = 2): List<Pair<String, String>> {
        return try {
            api.searchExamples(query = word)
                .results
                .orEmpty()
                .mapNotNull { sentence ->
                    val english = sentence.text?.takeIf { it.isNotBlank() }
                    val spanish = sentence.translations
                        .orEmpty()
                        .flatten()
                        .firstOrNull { it.lang == "spa" && !it.text.isNullOrBlank() }
                        ?.text

                    if (english != null && spanish != null) english to spanish else null
                }
                .take(limit)
        } catch (e: Exception) {
            Log.e("TatoebaService", "Error buscando ejemplos: ${e.message}")
            emptyList()
        }
    }
}
