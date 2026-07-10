package com.alarminglish.data

import android.content.Context
import org.json.JSONArray

object VocabularyBank {

    private var items: MutableList<VocabularyItem> = mutableListOf()
    private var usedIndices = mutableSetOf<Int>()

    fun load(context: Context) {
        val json = context.assets.open("vocabulary.json")
            .bufferedReader().use { it.readText() }
        val arr = JSONArray(json)
        items.clear()
        usedIndices.clear()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val opts = mutableListOf<String>()
            val optArr = obj.getJSONArray("options")
            for (j in 0 until optArr.length()) {
                opts.add(optArr.getString(j))
            }
            items.add(
                VocabularyItem(
                    word = obj.getString("word"),
                    type = obj.getString("type"),
                    correct = obj.getString("correct"),
                    level = obj.optString("level", "B1"),
                    hint = obj.optString("hint", ""),
                    options = opts,
                    example = obj.optString("example", "")
                )
            )
        }
    }

    fun getRandomQuestion(): VocabularyItem? {
        if (items.isEmpty()) return null
        if (usedIndices.size >= items.size) usedIndices.clear()
        var idx: Int
        do {
            idx = (0 until items.size).random()
        } while (idx in usedIndices)
        usedIndices.add(idx)
        return items[idx]
    }

    fun size(): Int = items.size
}
