package org.kuranmeal.app.database

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class SearchTextNormalizerTest {

    @Test
    fun normalize_removesDiacriticsAndPunctuation_acrossAllLanguages() {
        assertEquals(
            "всемогущии аллах еж",
            SearchTextNormalizer.normalize("Всемогущий, Аллах! (ёж)", Locale.forLanguageTag("ru"))
        )
        assertEquals(
            "еж и и",
            SearchTextNormalizer.normalize("Ёж, и й!", Locale.forLanguageTag("ru"))
        )
        assertEquals(
            "bismilləh rəhman",
            SearchTextNormalizer.normalize("Bismilləh, Rəhmân!", Locale.forLanguageTag("az"))
        )
        assertEquals(
            "gokler ve yer ısık",
            SearchTextNormalizer.normalize("Gökler ve yer; ışık!", Locale.forLanguageTag("tr"))
        )
        assertEquals(
            "mercy guidance",
            SearchTextNormalizer.normalize("Mercy — & Guidance...", Locale.ENGLISH)
        )
        assertEquals(
            "eroffnung fur die glaubigen",
            SearchTextNormalizer.normalize("Eröffnung: für die Gläubigen!", Locale.GERMAN)
        )
    }

    @Test
    fun normalize_collapsesTurkishAndGermanUmlauts() {
        assertEquals("schopfer", SearchTextNormalizer.normalize("Schöpfer", Locale.GERMAN))
        assertEquals("kuh", SearchTextNormalizer.normalize("Küh", Locale.GERMAN))
        assertEquals("sukr", SearchTextNormalizer.normalize("Şükr!", Locale.forLanguageTag("tr")))
    }
}
