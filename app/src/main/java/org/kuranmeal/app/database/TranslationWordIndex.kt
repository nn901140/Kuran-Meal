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
    )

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
        return index.wordsByLength.asSequence()
            .filter { (length, _) -> kotlin.math.abs(length - target.length) <= maxDistance }
            .flatMap { it.value.asSequence() }
            .mapNotNull { candidate ->
                if (candidate.normalized == target) return@mapNotNull null
                val distance = WeightedDamerau.distance(target, candidate.normalized, lang, maxDistance)
                if (distance <= maxDistance) candidate to distance else null
            }
            .sortedWith(
                compareBy<Pair<IndexedWord, Double>> { it.second }
                    .thenByDescending { it.first.normalized.firstOrNull() == target.firstOrNull() }
                    .thenByDescending { it.first.frequency }
            )
            .firstOrNull()?.first
    }

    private fun findByStem(target: String, lang: String, index: TranslationWordIndex): IndexedWord? {
        val languageSuffixes = suffixes[lang] ?: return null
        for (suffix in languageSuffixes.sortedByDescending(String::length)) {
            if (!target.endsWith(suffix) || target.length - suffix.length < 3) continue
            val candidate = index.wordsByStem[target.dropLast(suffix.length)] ?: continue
            return candidate
        }
        return null
    }

    fun stem(word: String, lang: String): String {
        val suffix = suffixes[lang].orEmpty().asSequence()
            .filter { word.endsWith(it) && word.length - it.length >= 3 }
            .maxByOrNull(String::length)
        return if (suffix == null) word else word.dropLast(suffix.length)
    }
}

private object WeightedDamerau {
    private val similarPairs = mapOf(
        "ru" to listOf("её", "ий", "оа", "ьъ", "щш", "тд", "кг", "бп", "зс", "фв"),
        "az" to listOf("əae", "xh", "qk", "ıi", "öo", "üu", "şs", "çc", "ğg"),
        "tr" to listOf("ıi", "öo", "üu", "şs", "çc", "ğg", "âa", "îi", "ûu"),
        "en" to listOf("ck", "cs", "ks", "yi"),
        "de" to listOf("äa", "öo", "üu", "ßs", "dt", "fv", "ck")
    )

    fun distance(a: String, b: String, lang: String, limit: Double): Double {
        if (kotlin.math.abs(a.length - b.length) > limit) return Double.POSITIVE_INFINITY
        val rows = Array(a.length + 1) { DoubleArray(b.length + 1) { Double.POSITIVE_INFINITY } }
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
                        similar(a[i], b[j], lang) -> 0.5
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

    private fun similar(a: Char, b: Char, lang: String): Boolean =
        similarPairs[lang].orEmpty().any { a in it && b in it }
}
