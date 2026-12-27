package org.kuranmeal.app.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import org.kuranmeal.app.common.Constants
import java.util.Locale

class QuranInfoTest {

    @Test
    fun getOrderedSuraNumbers_standardAndRevelationOrder() {
        val dummyNames = Array(114) { "Sura ${it + 1}" }
        val standard = QuranInfo.getOrderedSuraNumbers(1, dummyNames, Locale.ENGLISH)
        assertEquals(114, standard.size)
        assertEquals(1, standard.first())
        assertEquals(114, standard.last())

        val revelation = QuranInfo.getOrderedSuraNumbers(Constants.REVELATION_ORDER, dummyNames, Locale.ENGLISH)
        assertEquals(114, revelation.size)
        assertEquals(96, revelation.first()) // Al-Alaq
        assertEquals(110, revelation.last()) // An-Nasr
    }

    @Test
    fun getOrderedSuraNumbers_alphabeticStripsArticlesAcrossAll5Languages() {
        fun namesWith(entries: Map<Int, String>): Array<String> =
            Array(114) { idx -> entries[idx + 1] ?: "Zzz${idx + 1}" }

        // English: Al-Baqarah (2) -> B, Al-Fatihah (1) -> F, At-Tawbah (9) -> T, Yunus (10) -> Y
        val enNames = namesWith(mapOf(1 to "Al-Fatihah", 2 to "Al-Baqarah", 9 to "At-Tawbah", 10 to "Yunus"))
        val enOrder = QuranInfo.getOrderedSuraNumbers(Constants.ALPHABETIC_ORDER, enNames, Locale.ENGLISH)
        assertEquals(listOf(2, 1, 9, 10), enOrder.take(4))

        // German: Al-Baqara (2) -> B, Al-Fatiha (1) -> F, Asch-Schura (42) -> S, At-Tauba (9) -> T
        val deNames = namesWith(mapOf(1 to "Al-Fatiha", 2 to "Al-Baqara", 9 to "At-Tauba", 42 to "Asch-Schura"))
        val deOrder = QuranInfo.getOrderedSuraNumbers(Constants.ALPHABETIC_ORDER, deNames, Locale.GERMAN)
        assertEquals(listOf(2, 1, 42, 9), deOrder.take(4))

        // Russian: Аль-Бакара (2) -> Б, Ат-Тауба (9) -> Т, Аль-Фатиха (1) -> Ф, Юнус (10) -> Ю
        val ruNames = namesWith(mapOf(1 to "Аль-Фатиха", 2 to "Аль-Бакара", 9 to "Ат-Тауба", 10 to "Юнус"))
        val ruOrder = QuranInfo.getOrderedSuraNumbers(Constants.ALPHABETIC_ORDER, ruNames, Locale.forLanguageTag("ru"))
        assertEquals(listOf(2, 9, 1, 10), ruOrder.filter { it in setOf(1, 2, 9, 10) })

        // Azerbaijani: Bəqərə (2), Fatihə (1), Tövbə (9), Yunus (10)
        val azNames = namesWith(mapOf(1 to "Fatihə", 2 to "Bəqərə", 9 to "Tövbə", 10 to "Yunus"))
        val azOrder = QuranInfo.getOrderedSuraNumbers(Constants.ALPHABETIC_ORDER, azNames, Locale.forLanguageTag("az"))
        assertEquals(listOf(2, 1, 9, 10), azOrder.take(4))

        // Turkish: Bakara (2), Fâtiha (1), Tevbe (9), Yûnus (10)
        val trNames = namesWith(mapOf(1 to "Fâtiha", 2 to "Bakara", 9 to "Tevbe", 10 to "Yûnus"))
        val trOrder = QuranInfo.getOrderedSuraNumbers(Constants.ALPHABETIC_ORDER, trNames, Locale.forLanguageTag("tr"))
        assertEquals(listOf(2, 1, 9, 10), trOrder.take(4))
    }
}
