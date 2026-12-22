package org.kuranmeal.app.ui.helper

import android.graphics.Color
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.database.SearchTextNormalizer

/** Text-only formatting used by [AyahAdapter]. */
internal class AyahTextFormatter {

    fun applyTacveed(text: String): SpannableStringBuilder {
        val output = CharArray(text.length)
        var kinds: ByteArray? = null
        for (index in text.indices) {
            val character = text[index]
            val replacement = replacementFor(character)
            if (replacement == NO_CHAR) {
                output[index] = character
            } else {
                output[index] = replacement
                if (kinds == null) kinds = ByteArray(text.length)
                kinds[index] = if (isUnderlined(character)) 1 else 2
            }
        }

        val formatted = SpannableStringBuilder(String(output))
        kinds?.let { spanKinds ->
            for (index in spanKinds.indices) {
                when (spanKinds[index].toInt()) {
                    1 -> formatted.setSpan(
                        UnderlineSpan(), index, index + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    2 -> formatted.setSpan(
                        StyleSpan(Typeface.BOLD), index, index + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
        }
        return formatted
    }

    fun highlightSearchTerms(
        text: SpannableStringBuilder,
        query: String,
        searchType: Constants.SearchTypes,
        language: String
    ) {
        val locale = QuranDatabaseManager.resolveLocaleForLanguage(language)
        val queryWords = SearchTextNormalizer.normalize(query, locale)
            .split(WHITESPACE_REGEX)
            .filter(String::isNotEmpty)
            .distinct()
        if (queryWords.isEmpty()) return

        val tokens = WORD_REGEX.findAll(text).map { match ->
            Triple(match.range.first, match.range.last + 1, SearchTextNormalizer.normalize(match.value, locale))
        }.toList()
        if (searchType == Constants.SearchTypes.EXACT_PHRASE && queryWords.size > 1) {
            for (start in 0..tokens.size - queryWords.size) {
                if (queryWords.indices.all { offset -> tokens[start + offset].third == queryWords[offset] }) {
                    text.setSpan(
                        ForegroundColorSpan(Color.RED),
                        tokens[start].first,
                        tokens[start + queryWords.lastIndex].second,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
        } else {
            for ((start, end, word) in tokens) {
                if (queryWords.any { term -> word.contains(term) }) {
                    text.setSpan(
                        ForegroundColorSpan(Color.RED),
                        start,
                        end,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
        }
    }

    private fun replacementFor(character: Char): Char = when (character.code) {
        349 -> 's'
        380 -> 'z'
        7693 -> 'd'
        7717 -> 'h'
        7723 -> 'h'
        7731 -> 'k'
        7779 -> 's'
        7789 -> 't'
        7829 -> 'z'
        else -> NO_CHAR
    }

    private fun isUnderlined(character: Char): Boolean = when (character.code) {
        349, 7717, 7829 -> true
        else -> false
    }

    private companion object {
        const val NO_CHAR = '\u0000'
        val WHITESPACE_REGEX = Regex("\\s+")
        val WORD_REGEX = Regex("[\\p{L}\\p{N}]+")
    }
}
