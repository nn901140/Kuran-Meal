package org.kuranmeal.app.utils

import org.kuranmeal.app.common.Constants
import java.text.Collator
import java.util.Locale

object QuranInfo {
    private val LEADING_ARTICLE_REGEX = Regex(
        "^(?:Al-|An-|Ar-|As-|At-|Ash-|Asch-|Az-|Ad-|Adh-|Əl-|Аль-|Ан-|Ар-|Ас-|Ат-|Аш-|Аз-|Ад-)",
        RegexOption.IGNORE_CASE
    )
    private val SURA_NUM_AYAHS = intArrayOf(
        0, 7, 286, 200, 176, 120, 165, 206, 75, 129, 109,
        123, 111, 43, 52, 99, 128, 111, 110, 98, 135,
        112, 78, 118, 64, 77, 227, 93, 88, 69, 60,
        34, 30, 73, 54, 45, 83, 182, 88, 75, 85,
        54, 53, 89, 59, 37, 35, 38, 29, 18, 45,
        60, 49, 62, 55, 78, 96, 29, 22, 24, 13,
        14, 11, 11, 18, 12, 12, 30, 52, 52, 44,
        28, 28, 20, 56, 40, 31, 50, 40, 46, 42,
        29, 19, 36, 25, 22, 17, 19, 26, 30, 20,
        15, 21, 11, 8, 8, 19, 5, 8, 8, 11,
        11, 8, 3, 9, 5, 4, 7, 3, 6, 3,
        5, 4, 5, 6
    )

    val SURA_PAGE_START = intArrayOf(
        0, 1, 2, 50, 77, 106, 128, 151, 177, 187, 208,
        221, 235, 249, 255, 262, 267, 282, 293, 305, 312,
        322, 332, 342, 350, 359, 367, 377, 385, 396, 404,
        411, 415, 418, 428, 434, 440, 446, 453, 458, 467,
        477, 483, 489, 496, 499, 502, 507, 511, 515, 518,
        520, 523, 526, 528, 531, 534, 537, 542, 545, 549,
        551, 553, 554, 556, 558, 560, 562, 564, 566, 568,
        570, 572, 574, 575, 577, 578, 580, 582, 583, 585,
        586, 587, 587, 589, 590, 591, 591, 592, 593, 594,
        595, 595, 596, 596, 597, 597, 598, 598, 599, 599,
        600, 600, 601, 601, 601, 602, 602, 602, 603, 603,
        603, 604, 604, 604
    )

    private val SURA_REV_ORDER = intArrayOf(
        0, 96, 68, 73, 74, 1, 111, 81, 87, 92, 89,
        93, 94, 103, 100, 108, 102, 107, 109, 105, 113,
        114, 112, 53, 80, 97, 91, 85, 95, 106, 101,
        75, 104, 77, 50, 90, 86, 54, 38, 7, 72,
        36, 25, 35, 19, 20, 56, 26, 27, 28, 17,
        10, 11, 12, 15, 6, 37, 31, 34, 39, 40,
        41, 42, 43, 44, 45, 46, 51, 88, 18, 16,
        71, 14, 21, 23, 32, 52, 67, 69, 70, 78,
        79, 82, 84, 30, 29, 83, 2, 8, 3, 33,
        60, 4, 99, 57, 47, 13, 55, 76, 65, 98,
        59, 24, 22, 63, 58, 49, 66, 64, 61, 62,
        48, 5, 9, 110
    )

    private val SURA_IS_MAKKI = booleanArrayOf(
        true, false, false, false, false, true, true, false, false, true,
        true, true, false, true, true, true, true, true, true, true,
        true, false, true, false, true, true, true, true, true, true,
        true, true, false, true, true, true, true, true, true, true,
        true, true, true, true, true, true, false, false, false, true,
        true, true, true, true, false, true, false, false, false, false,
        false, false, false, false, false, false, true, true, true, true,
        true, true, true, true, true, false, true, true, true, true,
        true, true, true, true, true, true, true, true, true, true,
        true, true, true, true, true, true, true, false, false, true,
        true, true, true, true, true, true, true, true, true, false,
        true, true, true, true
    )

    fun getNumAyahs(sura: Int): Int = SURA_NUM_AYAHS[sura.coerceIn(1, 114)]
    fun getSuraPageStart(sura: Int): Int = SURA_PAGE_START[sura.coerceIn(1, 114)]
    fun getSuraIsMakki(zeroBasedIndex: Int): Boolean = SURA_IS_MAKKI[zeroBasedIndex.coerceIn(0, 113)]
    fun getSuraRevelationOrder(position: Int): Int = SURA_REV_ORDER[position.coerceIn(1, 114)]

    fun hasBasmalaAyah(sura: Int): Boolean = sura != 1 && sura != 9

    fun getOrderedSuraNumbers(
        suraOrder: Int,
        suraNames: Array<String>,
        locale: Locale
    ): List<Int> = when (suraOrder) {
        Constants.REVELATION_ORDER -> (1..Constants.SURAS_COUNT).map { getSuraRevelationOrder(it) }
        Constants.ALPHABETIC_ORDER -> {
            val collator = Collator.getInstance(locale)
            (1..Constants.SURAS_COUNT).sortedWith(
                compareBy<Int, String>(collator) { suraNo ->
                    val raw = suraNames.getOrElse(suraNo - 1) { "" }.trim()
                    LEADING_ARTICLE_REGEX.replace(raw, "").trimStart('\'', '’', ' ')
                }.thenBy { it }
            )
        }
        else -> (1..Constants.SURAS_COUNT).toList()
    }
}

