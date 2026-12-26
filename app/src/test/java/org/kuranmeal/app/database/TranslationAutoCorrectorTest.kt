package org.kuranmeal.app.database

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class TranslationAutoCorrectorTest {

    private fun buildIndex(lang: String, words: List<Pair<String, Int>>): TranslationWordIndex {
        val locale = Locale.forLanguageTag(lang)
        val indexed = words.map { (orig, freq) ->
            val norm = SearchTextNormalizer.normalize(orig, locale)
            IndexedWord(
                normalized = norm,
                frequency = freq,
                original = orig,
                stem = TranslationAutoCorrector.stem(norm, lang)
            )
        }
        return TranslationWordIndex(
            wordFrequency = indexed.associate { it.normalized to it.frequency },
            originalForms = indexed.associate { it.normalized to it.original },
            wordsByLength = indexed.groupBy { it.normalized.length },
            wordsByStem = indexed.groupBy { it.stem }.mapNotNull { (stem, list) ->
                list.maxByOrNull { it.frequency }?.let { stem to it }
            }.toMap()
        )
    }

    @Test
    fun correctQuery_reusesThreadLocalMatrixSafelyAcrossDifferentLengths() {
        val enIndex = buildIndex(
            "en",
            listOf(
                "mercy" to 50,
                "guidance" to 40,
                "forgiveness" to 30,
                "paradise" to 25,
                "prophet" to 20,
                "lord" to 60
            )
        )

        // Long word first, then short, then long again, then exact, then another typo
        assertEquals("forgiveness", TranslationAutoCorrector.correctQuery("forgivness", Locale.ENGLISH, enIndex))
        assertEquals("lord", TranslationAutoCorrector.correctQuery("lrod", Locale.ENGLISH, enIndex))
        assertEquals("paradise", TranslationAutoCorrector.correctQuery("paradies", Locale.ENGLISH, enIndex))
        assertEquals("mercy", TranslationAutoCorrector.correctQuery("mercy", Locale.ENGLISH, enIndex))
        assertEquals("prophet", TranslationAutoCorrector.correctQuery("profet", Locale.ENGLISH, enIndex))
        assertEquals("guidance", TranslationAutoCorrector.correctQuery("giudance", Locale.ENGLISH, enIndex))
    }

    @Test
    fun correctQuery_worksForGermanAndRussianWithStemmingAndSimilarPairs() {
        val deIndex = buildIndex("de", listOf("Barmherzigkeit" to 30, "Glaube" to 25, "Gebet" to 20))
        assertEquals("Barmherzigkeit", TranslationAutoCorrector.correctQuery("Barmherzigket", Locale.GERMAN, deIndex))
        assertEquals("Gebet", TranslationAutoCorrector.correctQuery("Gepet", Locale.GERMAN, deIndex))

        val ruIndex = buildIndex("ru", listOf("милость" to 30, "молитва" to 25, "терпение" to 20))
        assertEquals("милость", TranslationAutoCorrector.correctQuery("миласть", Locale.forLanguageTag("ru"), ruIndex))
        assertEquals("молитва", TranslationAutoCorrector.correctQuery("малитва", Locale.forLanguageTag("ru"), ruIndex))
    }
}
