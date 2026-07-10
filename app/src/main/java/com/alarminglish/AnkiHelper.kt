package com.alarminglish

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.alarminglish.data.VocabularyItem
import com.ichi2.anki.api.AddContentApi
import java.io.File
import java.net.URL
import kotlinx.coroutines.runBlocking

object AnkiHelper {
    private const val MODEL_NAME = "QuickAnki Styled Audio v2"

    private val questionTemplate = arrayOf(
        "<div class=\"front\">{{Front}}</div><div class=\"sound\">{{Sound}}</div>"
    )

    private val answerTemplate = arrayOf(
        "{{FrontSide}}<hr id=\"answer\"><div class=\"phrasehead\"><span class=\"tran\"><span class=\"chn_tran\">{{Back}}</span></span></div>{{Examples}}"
    )

    private val cardCss = """
        .card {
            background: #202124;
            color: #f1f3f4;
            font-family: Arial, Helvetica, sans-serif;
            font-size: 22px;
            line-height: 1.35;
            text-align: left;
            padding: 18px;
        }
        .front {
            font-size: 1.45em;
            font-weight: 700;
            text-align: center;
            margin: 8px 0 8px;
        }
        .sound {
            text-align: center;
            margin: 0 0 14px;
        }
        #answer {
            border: 0;
            border-top: 1px solid rgba(255,255,255,0.22);
            margin: 12px 0;
        }
        div.phrasehead { margin: 2px 0 10px; font-weight: bold; }
        span.star { color: #FFBB00; }
        span.pos {
            text-transform: lowercase;
            font-size: 0.9em;
            margin-right: 5px;
            padding: 2px 4px;
            color: white;
            display: none;
            background-color: #64b5f6;
            border-radius: 3px;
        }
        span.tran { margin: 0; padding: 0; }
        span.eng_tran { margin-right: 3px; padding: 0; }
        span.chn_tran { color: #90caf9; }
        ul.sents {
            font-size: 0.86em;
            list-style: square inside;
            margin: 8px 0;
            padding: 8px;
            background: rgba(144,202,249,0.12);
            border-radius: 7px;
        }
        li.sent { margin: 0; padding: 0; }
        span.eng_sent { margin-right: 5px; color: #f1f3f4; }
        span.chn_sent { color: #90caf9; }
    """.trimIndent()

    private fun String.toFieldHtml(): String = this
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    fun addWrongCard(context: Context, item: VocabularyItem): Boolean = runBlocking {
        try {
            val wordData = FreeDictionaryService.getWordData(item.word)
            val audioUrl = wordData?.audioUrl ?: fallbackAudioUrl(item.word)
            val examplesHtml = buildExamplesHtml(item, wordData)
            addBasicCard(
                context = context,
                deckName = "QuickAnki",
                front = item.word,
                back = item.correct,
                examples = examplesHtml,
                audioUrl = audioUrl
            )
        } catch (e: Exception) {
            Log.e("AnkiHelper", "Error creating card: ${e.message}")
            false
        }
    }

    private suspend fun fallbackAudioUrl(word: String): String? {
        val firstToken = word.trim().split(Regex("\\s+|[-_/]")).firstOrNull()?.takeIf { it.isNotBlank() }
        if (firstToken.isNullOrBlank() || firstToken.equals(word, ignoreCase = true)) return null
        return FreeDictionaryService.getWordData(firstToken)?.audioUrl
    }

    private suspend fun buildExamplesHtml(item: VocabularyItem, wordData: WordData?): String {
        val examplePairs = mutableListOf<Pair<String, String>>()

        val dictExamples = wordData?.examples.orEmpty()
        if (dictExamples.isNotEmpty()) {
            examplePairs.addAll(examplesWithSpanish(dictExamples))
        } else {
            val tatoebaPairs = TatoebaService.getBilingualExamples(item.word)
            if (tatoebaPairs.isNotEmpty()) {
                examplePairs.addAll(tatoebaPairs.map { (english, spanish) ->
                    val cleanSpanish = spanish.takeIf { it.isNotBlank() && !it.equals(english, ignoreCase = true) }
                        ?: TranslationService.translateEnglishToSpanish(english)
                        ?: "Traducción no disponible"
                    english to cleanSpanish
                })
            }
        }

        if (item.example.isNotBlank() && examplePairs.size < 2) {
            val spanish = TranslationService.translateEnglishToSpanish(item.example)
                ?.takeIf { it.isNotBlank() && !it.equals(item.example, ignoreCase = true) }
                ?: "Traducción no disponible"
            examplePairs.add(item.example to spanish)
        }

        if (examplePairs.isEmpty()) {
            val fallback = "Try to use ${item.word} in your own sentence."
            val spanish = TranslationService.translateEnglishToSpanish(fallback)
                ?.takeIf { it.isNotBlank() && !it.equals(fallback, ignoreCase = true) }
                ?: "Traducción no disponible"
            examplePairs.add(fallback to spanish)
        }

        return formatCardExamples(examplePairs.take(2))
    }

    private suspend fun examplesWithSpanish(englishExamples: List<String>): List<Pair<String, String>> {
        return englishExamples.map { english ->
            val spanish = TranslationService.translateEnglishToSpanish(english)
                ?.takeIf { it.isNotBlank() && !it.equals(english, ignoreCase = true) }
                ?: "Traducción no disponible"
            english to spanish
        }
    }

    private fun formatCardExamples(examples: List<Pair<String, String>>): String {
        return examples.joinToString("") { (eng, esp) ->
            "<ul class=\"sents\"><li class=\"sent\">" +
                "<span class=\"eng_sent\">EN: ${eng.toFieldHtml()}</span>" +
                "<span class=\"chn_sent\"><br>ES: ${esp.toFieldHtml()}</span>" +
                "</li></ul>"
        }
    }

    private fun addBasicCard(
        context: Context,
        deckName: String,
        front: String,
        back: String,
        examples: String = "",
        audioUrl: String? = null
    ): Boolean {
        val cleanFront = front.trim()
        val cleanBack = back.trim()
        val cleanExamples = examples.trim()

        if (cleanFront.isBlank() || cleanBack.isBlank()) return false
        if (AddContentApi.getAnkiDroidPackageName(context) == null) return false

        val api = AddContentApi(context)
        val deckId = getOrCreateDeckId(api, deckName) ?: return false
        val modelId = api.addNewCustomModel(
            MODEL_NAME,
            arrayOf("Front", "Back", "Examples", "Sound"),
            arrayOf("Card 1"),
            questionTemplate,
            answerTemplate,
            cardCss,
            deckId,
            0
        ) ?: return false

        val soundField = downloadAudioToAnkiMedia(api, context, cleanFront, audioUrl)
        val fields = arrayOf(cleanFront.toFieldHtml(), cleanBack.toFieldHtml(), cleanExamples, soundField)
        val duplicates = api.findDuplicateNotes(modelId, cleanFront)
        if (duplicates.isNotEmpty()) {
            val noteId = duplicates.first().id
            val updated = api.updateNoteFields(noteId, fields)
            if (updated) {
                api.updateNoteTags(noteId, setOf("QuickAnki", "AlarmInglish", "WrongAnswer"))
            }
            Log.d("AnkiHelper", "duplicate updated=$updated noteId=$noteId audio=${soundField.isNotBlank()} front='$cleanFront'")
            return updated
        }

        val noteId = api.addNote(
            modelId,
            deckId,
            fields,
            setOf("QuickAnki", "AlarmInglish", "WrongAnswer")
        )

        Log.d("AnkiHelper", "addNote result: noteId=$noteId audio=${soundField.isNotBlank()} front='$cleanFront'")
        return noteId > 0
    }

    private fun getOrCreateDeckId(api: AddContentApi, deckName: String): Long? {
        for ((id, name) in api.deckList) {
            if (name == deckName) return id
        }
        return api.addNewDeck(deckName)
    }

    private fun downloadAudioToAnkiMedia(api: AddContentApi, context: Context, front: String, audioUrl: String?): String {
        if (audioUrl.isNullOrBlank()) return ""

        return try {
            val safeName = front
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "word" }
                .take(40)
            val fileName = "quickanki_${safeName}_${audioUrl.hashCode().toUInt()}.mp3"
            val audioFile = File(context.cacheDir, fileName)

            URL(audioUrl).openStream().use { input ->
                audioFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            if (!audioFile.exists() || audioFile.length() == 0L) {
                Log.e("AnkiHelper", "Audio descargado vacío: $audioUrl")
                return ""
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                audioFile
            )
            AddContentApi.getAnkiDroidPackageName(context)?.let { packageName ->
                context.grantUriPermission(packageName, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val ankiFileName = api.addMediaFromUri(contentUri, fileName, "audio")
            Log.d("AnkiHelper", "Audio importado a Anki: url=$audioUrl file=$ankiFileName size=${audioFile.length()}")
            ankiFileName.orEmpty()
        } catch (e: Exception) {
            Log.e("AnkiHelper", "No se pudo guardar audio: ${e.message}")
            ""
        }
    }
}
