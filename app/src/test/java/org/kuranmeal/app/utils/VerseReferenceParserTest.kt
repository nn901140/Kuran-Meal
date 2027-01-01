package org.kuranmeal.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerseReferenceParserTest {

    private val suraNamesTr = Array(114) { "" }.apply {
        this[0] = "Fâtiha"
        this[1] = "Bakara"
        this[17] = "Kehf"
        this[35] = "Yâsîn"
        this[111] = "İhlâs"
    }

    private val allSuraNames = listOf(
        suraNamesTr,
        Array(114) { "" }.apply {
            this[0] = "Fatihə"
            this[1] = "Bəqərə"
            this[111] = "İxlas"
        },
        Array(114) { "" }.apply {
            this[0] = "Al-Fatihah"
            this[1] = "Al-Baqarah"
            this[111] = "Al-Ikhlas"
        },
        Array(114) { "" }.apply {
            this[0] = "Al-Fatiha"
            this[1] = "Al-Baqara"
            this[111] = "Al-Ichlas"
        },
        Array(114) { "" }.apply {
            this[0] = "Аль-Фатиха"
            this[1] = "Аль-Бакара"
            this[111] = "Аль-Ихляс"
        }
    )

    private val allSuraMeanings = listOf(
        Array(114) { "" }.apply {
            this[1] = "Die Kuh"
            this[17] = "Die Höhle"
        }
    )

    private val suraNamesArabic = Array(114) { "" }.apply {
        this[0] = "الفاتحة"
        this[1] = "البقرة"
    }

    private fun parse(query: String): ParsedVerseRef? = VerseReferenceParser.parseForGoto(
        raw = query,
        suraNamesTr = suraNamesTr,
        allSuraMeanings = allSuraMeanings,
        suraNamesArabic = suraNamesArabic,
        allSuraNames = allSuraNames
    )

    @Test
    fun parseForGoto_numericFormats() {
        assertEquals(ParsedVerseRef(2, 255), parse("2:255"))
        assertEquals(ParsedVerseRef(2, 255), parse("2 255"))
        assertEquals(ParsedVerseRef(18, 1), parse("18"))
        assertEquals(ParsedVerseRef(2, 286), parse("2:999"))
        assertEquals(ParsedVerseRef(1, 7), parse("1:10"))
        assertEquals(ParsedVerseRef(1, 1), parse("1:0"))
        assertEquals(ParsedVerseRef(114, 1), parse("116"))
        assertEquals(ParsedVerseRef(114, 6), parse("116:10"))
    }

    @Test
    fun parseForGoto_urls() {
        assertEquals(ParsedVerseRef(2, 255), parse("https://quran.com/2/255"))
        assertEquals(ParsedVerseRef(2, 255), parse("quran.com/de/al-baqara/255"))
        assertEquals(ParsedVerseRef(18, 10), parse("https://acikkuran.com/18#10"))
    }

    @Test
    fun parseForGoto_surahNamesAcrossLanguages() {
        assertEquals(ParsedVerseRef(2, 255), parse("Аль-Бакара 255"))
        assertEquals(ParsedVerseRef(2, 255), parse("255-ci ayə bəqərə"))
        assertEquals(ParsedVerseRef(2, 255), parse("Bakara 255"))
        assertEquals(ParsedVerseRef(2, 255), parse("Al-Baqarah 255"))
        assertEquals(ParsedVerseRef(2, 255), parse("255 vers al-baqara"))
        assertEquals(ParsedVerseRef(18, 1), parse("Die Höhle"))
        assertEquals(ParsedVerseRef(112, 1), parse("Al-Ichlas"))
    }

    @Test
    fun parseForGoto_auditCases_numberWordsCommandsAndEdgeCases() {
        assertEquals(ParsedVerseRef(2, 6), parse("Аль-Бакара шесть"))
        assertEquals(ParsedVerseRef(2, 6), parse("Bakara altı"))
        assertEquals(ParsedVerseRef(2, 6), parse("Bəqərə altı"))
        assertEquals(ParsedVerseRef(2, 6), parse("Al-Baqarah six"))
        assertEquals(ParsedVerseRef(2, 6), parse("Al-Baqara sechs"))
        assertEquals(ParsedVerseRef(2, 6), parse("6 бакара"))
        assertEquals(ParsedVerseRef(2, 6), parse("шесть бакара"))
        assertEquals(ParsedVerseRef(2, 6), parse("altı bakara"))
        assertEquals(ParsedVerseRef(1, 1), parse("сура Фатиха"))
        assertEquals(ParsedVerseRef(2, 1), parse("открой суру бакара"))
        assertEquals(ParsedVerseRef(2, 6), parse("6-cı ayə bəqərə"))
        assertEquals(ParsedVerseRef(2, 6), parse("2-я сура 6-й аят"))
        assertEquals(ParsedVerseRef(2, 6), parse("шестой аят бакары"))
        assertEquals(ParsedVerseRef(2, 255), parse("2-я сура 255"))
        assertEquals(ParsedVerseRef(2, 255), parse("2:255 сура бакара"))
        assertEquals(ParsedVerseRef(2, 255), parse("2:255,"))
        assertEquals(ParsedVerseRef(2, 255), parse("Аль-Бакара двести 55"))
        assertEquals(ParsedVerseRef(2, 110), parse("Аль-Бакара сто десять"))
        assertEquals(ParsedVerseRef(110, 3), parse("сто десять пять"))
        assertEquals(ParsedVerseRef(2, 255), parse("Аль-Бакара 2 255"))
        assertEquals(ParsedVerseRef(2, 255), parse("Al-Baqarah two hundred and fifty five"))
        assertEquals(ParsedVerseRef(2, 255), parse("Al-Baqara zweihundert fünf und fünfzig"))
        assertEquals(ParsedVerseRef(2, 6), parse("два шесть"))
        assertEquals(ParsedVerseRef(26, 1), parse("двадцать шесть"))
        assertEquals(ParsedVerseRef(2, 100), parse("два сто"))
        assertEquals(ParsedVerseRef(112, 1), parse("İhlâs"))
        assertNull(parse("a"))
        assertNull(parse("-5"))
        assertNull(parse("-2:5"))
        assertNull(parse("2:-5"))
        assertEquals(ParsedVerseRef(2, 5), parse("2-5"))
        assertEquals(ParsedVerseRef(2, 255), parse("https://acikkuran.com/2/bakara/255"))
        assertEquals(ParsedVerseRef(2, 255), parse("https://quran.com/2?startingVerse=255"))
        assertEquals(ParsedVerseRef(2, 255), parse("https://quran.com/2?translations=20&startingVerse=255"))
        assertNull(parse("https://quran.com/not-a-surah/255"))
        assertEquals(ParsedVerseRef(18, 1), parse("восемнадцатая сура"))
        assertEquals(ParsedVerseRef(1, 1), parse("erste sure"))
    }
}
