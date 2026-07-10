package com.alarminglish

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path

data class DictionaryResponse(
    val word: String,
    val phonetic: String?,
    val phonetics: List<Phonetic>?,
    val meanings: List<Meaning>?
)

data class Phonetic(
    val text: String?,
    val audio: String?
)

data class Meaning(
    val partOfSpeech: String,
    val definitions: List<Definition>
)

data class Definition(
    val definition: String,
    val example: String?
)

interface FreeDictionaryApi {
    @GET("entries/en/{word}")
    suspend fun searchWord(@Path("word") word: String): List<DictionaryResponse>
}

data class WordData(
    val phonetic: String?,
    val definition: String?,
    val examples: List<String>,
    val audioUrl: String?
)

object FreeDictionaryService {
    private val retrofit = Retrofit.Builder()
        .baseUrl("https://api.dictionaryapi.dev/api/v2/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val api = retrofit.create(FreeDictionaryApi::class.java)

    suspend fun getWordData(word: String): WordData? {
        return try {
            val response = api.searchWord(word.lowercase())
            if (response.isEmpty()) return null

            val firstResult = response[0]
            val firstMeaning = firstResult.meanings?.firstOrNull()
            val firstDefinition = firstMeaning?.definitions?.firstOrNull()
            val phoneticFromList = firstResult.phonetics
                ?.firstOrNull { !it.text.isNullOrBlank() }
                ?.text
            val audioUrl = firstResult.phonetics
                ?.firstOrNull { !it.audio.isNullOrBlank() }
                ?.audio
                ?.let { if (it.startsWith("//")) "https:$it" else it }

            val examples = mutableListOf<String>()
            firstResult.meanings?.forEach { meaning ->
                meaning.definitions.forEach { definition ->
                    definition.example?.let { example ->
                        if (example.isNotEmpty() && example.length <= 100) {
                            examples.add(example)
                        }
                    }
                }
            }

            WordData(
                phonetic = firstResult.phonetic ?: phoneticFromList,
                definition = firstDefinition?.definition,
                examples = examples.take(2),
                audioUrl = audioUrl
            )
        } catch (e: Exception) {
            android.util.Log.e("FreeDictionaryService", "Error: ${e.message}")
            null
        }
    }
}
