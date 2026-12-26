package org.kuranmeal.app.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kuranmeal.app.common.Constants

class TranslationSearchQueryTest {

    @Test
    fun matchScore_exactPhrase_matchesAndCountsOccurrences() {
        val score = TranslationSearchQuery.matchScore(
            text = "in the name of allah in the name of allah",
            query = "name of allah",
            words = listOf("name", "of", "allah"),
            searchType = Constants.SearchTypes.EXACT_PHRASE
        )
        assertEquals(1002, score)
    }

    @Test
    fun matchScore_exactPhrase_returnsNullWhenMissing() {
        val score = TranslationSearchQuery.matchScore(
            text = "praise be to allah",
            query = "name of allah",
            words = listOf("name", "of", "allah"),
            searchType = Constants.SearchTypes.EXACT_PHRASE
        )
        assertNull(score)
    }

    @Test
    fun matchScore_allWords_matchesAndRespectsMissingWord() {
        val matched = TranslationSearchQuery.matchScore(
            text = "all praise is due to allah lord of the worlds",
            query = "allah lord",
            words = listOf("allah", "lord"),
            searchType = Constants.SearchTypes.ALL_WORDS
        )
        assertNotNull(matched)
        assertTrue(matched!! >= 500)

        val missing = TranslationSearchQuery.matchScore(
            text = "all praise is due to allah",
            query = "allah lord",
            words = listOf("allah", "lord"),
            searchType = Constants.SearchTypes.ALL_WORDS
        )
        assertNull(missing)
    }

    @Test
    fun matchScore_anyWords_matchesPartialAndReturnsNullOnNoMatch() {
        val matched = TranslationSearchQuery.matchScore(
            text = "truly allah is merciful",
            query = "merciful wise",
            words = listOf("merciful", "wise"),
            searchType = Constants.SearchTypes.ANY_WORDS
        )
        assertNotNull(matched)
        assertTrue(matched!! > 0)

        val noMatch = TranslationSearchQuery.matchScore(
            text = "truly allah is merciful",
            query = "paradise garden",
            words = listOf("paradise", "garden"),
            searchType = Constants.SearchTypes.ANY_WORDS
        )
        assertNull(noMatch)
    }
}
