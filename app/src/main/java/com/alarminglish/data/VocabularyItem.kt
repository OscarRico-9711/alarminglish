package com.alarminglish.data

data class VocabularyItem(
    val word: String,
    val type: String,
    val correct: String,
    val level: String,
    val hint: String,
    val options: List<String>,
    val example: String
)
