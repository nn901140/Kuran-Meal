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
import java.util.Locale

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
        for ((start, end) in findHighlightRanges(text, query, searchType, locale)) {
            text.setSpan(
                ForegroundColorSpan(Color.RED),
                start,
                end,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    internal fun findHighlightRanges(
        text: CharSequence,
        query: String,
        searchType: Constants.SearchTypes,
        locale: Locale
    ): List<Pair<Int, Int>> {
        val rawQueryWords = SearchTextNormalizer.normalize(query, locale)
            .split(WHITESPACE_REGEX)
            .filter(String::isNotEmpty)
        if (rawQueryWords.isEmpty()) return emptyList()

        val queryWords = if (searchType == Constants.SearchTypes.EXACT_PHRASE) {
            rawQueryWords
        } else {
            rawQueryWords.distinct()
        }

        val tokens = WORD_REGEX.findAll(text).map { match ->
            Triple(match.range.first, match.range.last + 1, SearchTextNormalizer.normalize(match.value, locale))
        }.toList()
        val ranges = mutableListOf<Pair<Int, Int>>()
        if (searchType == Constants.SearchTypes.EXACT_PHRASE && queryWords.size > 1) {
            val lastOffset = queryWords.lastIndex
            for (start in 0..tokens.size - queryWords.size) {
                val firstMatches = tokens[start].third.endsWith(queryWords[0])
                val middleMatches = (1 until lastOffset).all { offset ->
                    tokens[start + offset].third == queryWords[offset]
                }
                val lastMatches = tokens[start + lastOffset].third.startsWith(queryWords[lastOffset])
                if (firstMatches && middleMatches && lastMatches) {
                    ranges += tokens[start].first to tokens[start + lastOffset].second
                }
            }
        } else {
            for ((start, end, word) in tokens) {
                if (queryWords.any { term -> word.contains(term) }) {
                    ranges += start to end
                }
            }
        }
        return ranges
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
        val WORD_REGEX = Regex("[\\p{L}\\p{M}\\p{N}]+")
    }
}
