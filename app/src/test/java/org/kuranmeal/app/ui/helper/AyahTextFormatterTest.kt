package org.kuranmeal.app.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Test
import org.kuranmeal.app.common.Constants
import java.util.Locale

class AyahTextFormatterTest {

    private val formatter = AyahTextFormatter()

    @Test
    fun findHighlightRanges_exactPhrase_preservesDuplicateWords() {
        val text = "In the name of the Most Merciful, in the name of Allah"
        val ranges = formatter.findHighlightRanges(
            text = text,
            query = "in the name of the",
            searchType = Constants.SearchTypes.EXACT_PHRASE,
            locale = Locale.ENGLISH
        )
        assertEquals(1, ranges.size)
        val (start, end) = ranges.single()
        assertEquals("In the name of the", text.substring(start, end))
    }

    @Test
    fun findHighlightRanges_exactPhrase_matchesBoundarySubstringLikeMatchScore() {
        val text = "Praise be to Allah, Lord of the worlds"
        val ranges = formatter.findHighlightRanges(
            text = text,
            query = "of the world",
            searchType = Constants.SearchTypes.EXACT_PHRASE,
            locale = Locale.ENGLISH
        )
        assertEquals(1, ranges.size)
        val (start, end) = ranges.single()
        assertEquals("of the worlds", text.substring(start, end))
    }

    @Test
    fun findHighlightRanges_allWords_highlightsIndividualDistinctTerms() {
        val text = "Во имя Аллаха, во имя Создателя"
        val ranges = formatter.findHighlightRanges(
            text = text,
            query = "во имя",
            searchType = Constants.SearchTypes.ALL_WORDS,
            locale = Locale.forLanguageTag("ru")
        )
        assertEquals(listOf("Во", "имя", "во", "имя"), ranges.map { (s, e) -> text.substring(s, e) })
    }

    @Test
    fun findHighlightRanges_arabicWithDiacritics_matchesUnvocalizedQuery() {
        val text = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"
        val ranges = formatter.findHighlightRanges(
            text = text,
            query = "بسم",
            searchType = Constants.SearchTypes.ALL_WORDS,
            locale = Locale.forLanguageTag("ar")
        )
        assertEquals(1, ranges.size)
        val (start, end) = ranges.single()
        assertEquals("بِسْمِ", text.substring(start, end))
    }
}
