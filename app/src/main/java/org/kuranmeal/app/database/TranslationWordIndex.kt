package org.kuranmeal.app.database

import java.util.Locale

internal data class IndexedWord(
    val normalized: String,
    val frequency: Int,
    val original: String,
    val stem: String
)

internal data class TranslationWordIndex(
    val wordFrequency: Map<String, Int>,
    val originalForms: Map<String, String>,
    val wordsByLength: Map<Int, List<IndexedWord>>,
    val wordsByStem: Map<String, IndexedWord>
)

internal object TranslationAutoCorrector {
    private const val ENABLE_STEMMING = true
    private val tokenRegex = Regex("\\p{L}{2,}")
    private val suffixes = mapOf(
        "ru" to listOf("иями", "ями", "ами", "ого", "ему", "ому", "ыми", "ими", "иях", "ах", "ях", "ов", "ев", "ей", "ью", "ия", "ый", "ий", "ая", "яя", "ое", "ее", "ы", "и", "а", "я", "у", "ю", "ом", "ем"),
        "az" to listOf("larından", "lərindən", "lardan", "lərdən", "lər", "lar", "ının", "inin", "unun", "ünün", "dan", "dən", "da", "də", "ın", "in", "un", "ün", "ı", "i", "u", "ü", "ya", "yə"),
        "tr" to listOf("larından", "lerinden", "lardan", "lerden", "ları", "leri", "lar", "ler", "ının", "inin", "unun", "ünün", "dan", "den", "nda", "nde", "da", "de", "ın", "in", "un", "ün", "ı", "i", "u", "ü", "ya", "ye"),
        "en" to listOf("ational", "fulness", "ousness", "iveness", "ments", "ation", "ition", "ing", "edly", "ness", "ment", "able", "ible", "ful", "less", "ous", "ly", "es", "ed", "s"),
        "de" to listOf("ungen", "heiten", "keiten", "schaft", "ischen", "ischem", "ischer", "isches", "ische", "lichen", "lichem", "licher", "liches", "liche", "lich", "ung", "heit", "keit", "ern", "ens", "ende", "enden", "end", "ten", "tet", "test", "en", "er", "es", "em", "et", "st", "te", "e", "n", "s")
    ).mapValues { (_, v) -> v.sortedByDescending(String::length) }

    fun correctQuery(query: String, locale: Locale, index: TranslationWordIndex): String {
        val lang = locale.language
        return tokenRegex.replace(query) { match ->
            val original = match.value
            val normalized = SearchTextNormalizer.normalize(original, locale)
            if (normalized.length < 3 || normalized in index.wordFrequency) return@replace original
            val replacement = findClosest(normalized, lang, index)?.original
                ?: if (ENABLE_STEMMING) findByStem(normalized, lang, index)?.original else null
            replacement ?: original
        }
    }

    private fun findClosest(target: String, lang: String, index: TranslationWordIndex): IndexedWord? {
        val maxDistance = when {
            target.length <= 4 -> 1.0
            target.length <= 6 -> 2.0
            target.length <= 8 -> 3.0
            target.length <= 11 -> 4.0
            target.length <= 14 -> 5.0
            else -> 6.0
        }
        val targetFirstChar = target.firstOrNull()
        var bestWord: IndexedWord? = null
        var bestDistance = Double.POSITIVE_INFINITY
        var bestFirstCharMatch = false
        var bestFrequency = Int.MIN_VALUE

        for ((length, bucket) in index.wordsByLength) {
            if (kotlin.math.abs(length - target.length) > maxDistance) continue
            for (candidate in bucket) {
                if (candidate.normalized == target) continue
                val distance = WeightedDamerau.distance(target, candidate.normalized, lang, maxDistance)
                if (distance > maxDistance) continue
                val firstCharMatch = candidate.normalized.firstOrNull() == targetFirstChar
                val isBetter = when {
                    bestWord == null -> true
                    distance != bestDistance -> distance < bestDistance
                    firstCharMatch != bestFirstCharMatch -> firstCharMatch
                    else -> candidate.frequency > bestFrequency
                }
                if (isBetter) {
                    bestWord = candidate
                    bestDistance = distance
                    bestFirstCharMatch = firstCharMatch
                    bestFrequency = candidate.frequency
                }
            }
        }
        return bestWord
    }

    private fun findByStem(target: String, lang: String, index: TranslationWordIndex): IndexedWord? {
        val languageSuffixes = suffixes[lang] ?: return null
        for (suffix in languageSuffixes) {
            if (!target.endsWith(suffix) || target.length - suffix.length < 3) continue
            val candidate = index.wordsByStem[target.dropLast(suffix.length)] ?: continue
            return candidate
        }
        return null
    }

    fun stem(word: String, lang: String): String {
        val suffix = suffixes[lang].orEmpty()
            .firstOrNull { word.endsWith(it) && word.length - it.length >= 3 }
        return if (suffix == null) word else word.dropLast(suffix.length)
    }
}

private object WeightedDamerau {
    private val similarPairs = mapOf(
        "ru" to listOf("оа", "ьъ", "щш", "тд", "кг", "бп", "зс", "фв"),
        "az" to listOf("əae", "xh", "qk", "ıi"),
        "tr" to listOf("ıi"),
        "en" to listOf("ck", "cs", "ks", "yi"),
        "de" to listOf("ßs", "dt", "fv", "ck")
    )

    private val similarPairCodes: Map<String, Set<Int>> = similarPairs.mapValues { (_, groups) ->
        buildSet {
            for (group in groups) {
                for (i in group.indices) {
                    for (j in group.indices) {
                        if (i != j) add((group[i].code shl 16) or group[j].code)
                    }
                }
            }
        }
    }

    private val rowBuffer = ThreadLocal<Array<DoubleArray>>()

    private fun borrowMatrix(neededRows: Int, neededCols: Int): Array<DoubleArray> {
        val existing = rowBuffer.get()
        val matrix = if (existing != null && existing.size >= neededRows && existing[0].size >= neededCols) {
            existing
        } else {
            val r = maxOf(neededRows, existing?.size ?: 0, 32)
            val c = maxOf(neededCols, existing?.firstOrNull()?.size ?: 0, 32)
            Array(r) { DoubleArray(c) }.also { rowBuffer.set(it) }
        }
        for (i in 0 until neededRows) {
            java.util.Arrays.fill(matrix[i], 0, neededCols, Double.POSITIVE_INFINITY)
        }
        return matrix
    }

    fun distance(a: String, b: String, lang: String, limit: Double): Double {
        if (kotlin.math.abs(a.length - b.length) > limit) return Double.POSITIVE_INFINITY
        val rows = borrowMatrix(a.length + 1, b.length + 1)
        val pairCodes = similarPairCodes[lang]
        rows[0][0] = 0.0
        for (i in 0..a.length) {
            val start = (i - limit.toInt() - 1).coerceAtLeast(0)
            val end = (i + limit.toInt() + 1).coerceAtMost(b.length)
            var rowMinimum = Double.POSITIVE_INFINITY
            for (j in start..end) {
                val current = rows[i][j]
                if (current > limit) continue
                rowMinimum = minOf(rowMinimum, current)
                if (i < a.length) rows[i + 1][j] = minOf(rows[i + 1][j], current + deletionCost(a, i, lang))
                if (j < b.length) rows[i][j + 1] = minOf(rows[i][j + 1], current + deletionCost(b, j, lang))
                if (i < a.length && j < b.length) {
                    val cost = when {
                        a[i] == b[j] -> 0.0
                        pairCodes != null && pairCodes.contains((a[i].code shl 16) or b[j].code) -> 0.5
                        else -> 1.0
                    }
                    rows[i + 1][j + 1] = minOf(rows[i + 1][j + 1], current + cost)
                }
                if (i + 1 < a.length && j + 1 < b.length && a[i] == b[j + 1] && a[i + 1] == b[j]) {
                    rows[i + 2][j + 2] = minOf(rows[i + 2][j + 2], current + 1.0)
                }
                if (lang == "en") {
                    if (a.startsWith("ph", i) && b.startsWith("f", j)) rows[i + 2][j + 1] = minOf(rows[i + 2][j + 1], current + 0.5)
                    if (a.startsWith("f", i) && b.startsWith("ph", j)) rows[i + 1][j + 2] = minOf(rows[i + 1][j + 2], current + 0.5)
                }
            }
            if (rowMinimum > limit && i > 1) return Double.POSITIVE_INFINITY
        }
        return rows[a.length][b.length]
    }

    private fun deletionCost(value: String, index: Int, lang: String): Double =
        if (lang == "en" && index > 0 && value[index] == value[index - 1] && value[index].isLetter()) 0.5 else 1.0
}
