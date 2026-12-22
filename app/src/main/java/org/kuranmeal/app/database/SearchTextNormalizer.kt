package org.kuranmeal.app.database

import java.text.Normalizer
import java.util.Locale

internal object SearchTextNormalizer {
    private val marks = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val whitespace = Regex("\\s+")

    fun normalize(value: String, locale: Locale): String = Normalizer
        .normalize(value.lowercase(locale), Normalizer.Form.NFD)
        .replace(marks, "")
        .replace(separators, " ")
        .replace(whitespace, " ")
        .trim()
}
