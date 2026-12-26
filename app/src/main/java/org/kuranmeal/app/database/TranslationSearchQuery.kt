package org.kuranmeal.app.database

import android.database.sqlite.SQLiteDatabase
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.TranslationDO

internal data class VerseSearchMatch(val sura: Int, val ayah: Int, val text: String, val score: Int)

/** SQL and text matching for translation search, kept separate from database lifecycle management. */
internal object TranslationSearchQuery {
    private val whitespaceRegex = Regex("\\s+")

    fun findMatches(
        db: SQLiteDatabase,
        translation: TranslationDO,
        query: String,
        suraNumber: Int,
        searchType: Constants.SearchTypes
    ): List<VerseSearchMatch> {
        val isTransliteration = translation.dbFileName == Constants.TURKISH_TRANSLITERATION_DB_NAME
        val searchColumn = if (isTransliteration) Constants.COL_TEXT_TRANSLITERATION else Constants.COL_TEXT
        val locale = QuranDatabaseManager.resolveLocaleForLanguage(translation.language)
        val normalizedQuery = SearchTextNormalizer.normalize(query, locale)
        val queryWords = normalizedQuery.split(whitespaceRegex).filter(String::isNotEmpty).distinct()
        val selection = if (suraNumber > 0) "${Constants.COL_SURA} = ?" else null
        val selectionArgs = if (suraNumber > 0) arrayOf(suraNumber.toString()) else null
        val columns = if (isTransliteration) {
            arrayOf(Constants.COL_SURA, Constants.COL_AYAH, Constants.COL_TEXT, searchColumn)
        } else {
            arrayOf(Constants.COL_SURA, Constants.COL_AYAH, Constants.COL_TEXT)
        }
        val matches = mutableListOf<VerseSearchMatch>()

        db.query(
            Constants.TABLE_VERSES,
            columns,
            selection,
            selectionArgs,
            null,
            null,
            "${Constants.COL_SURA} ASC, ${Constants.COL_AYAH} ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val sura = cursor.getInt(0)
                val ayah = cursor.getInt(1)
                val displayText = cursor.getString(2).orEmpty()
                val searchableText = if (isTransliteration) {
                    cursor.getString(3) ?: displayText
                } else {
                    displayText
                }
                val normalizedText = SearchTextNormalizer.normalize(searchableText, locale)
                val score = matchScore(normalizedText, normalizedQuery, queryWords, searchType)
                if (score != null) matches += VerseSearchMatch(sura, ayah, displayText, score)
            }
        }
        return matches.sortedWith(
            compareByDescending<VerseSearchMatch> { it.score }
                .thenBy { it.sura }
                .thenBy { it.ayah }
        )
    }

    internal fun matchScore(
        text: String,
        query: String,
        words: List<String>,
        searchType: Constants.SearchTypes
    ): Int? {
        if (query.isEmpty() || words.isEmpty()) return null
        if (searchType == Constants.SearchTypes.EXACT_PHRASE) {
            if (!text.contains(query)) return null
            var count = 0
            var idx = text.indexOf(query)
            while (idx >= 0) {
                count++
                idx = text.indexOf(query, idx + query.length)
            }
            return 1000 + count
        }
        if (searchType == Constants.SearchTypes.ALL_WORDS && words.any { !text.contains(it) }) return null
        if (searchType == Constants.SearchTypes.ANY_WORDS && words.none { text.contains(it) }) return null

        val wordCounts = text.split(whitespaceRegex).groupingBy { it }.eachCount()
        var matchedWordTypes = 0
        var exactWordCount = 0
        var occurrenceCount = 0
        for (word in words) {
            val exact = wordCounts[word] ?: 0
            if (exact > 0) {
                exactWordCount++
                matchedWordTypes++
                occurrenceCount += exact
            } else {
                var partialHits = 0
                for ((key, cnt) in wordCounts) {
                    if (key.contains(word)) partialHits += cnt
                }
                if (partialHits > 0) {
                    matchedWordTypes++
                    occurrenceCount += partialHits
                }
            }
        }
        return when (searchType) {
            Constants.SearchTypes.ANY_WORDS -> {
                if (matchedWordTypes == 0) null
                else exactWordCount * 100 + (matchedWordTypes - exactWordCount) * 20 + occurrenceCount
            }
            Constants.SearchTypes.ALL_WORDS -> {
                if (matchedWordTypes != words.size) null
                else 500 + exactWordCount * 100 + occurrenceCount + if (text.contains(query)) 200 else 0
            }
            Constants.SearchTypes.EXACT_PHRASE -> null
        }
    }
}
