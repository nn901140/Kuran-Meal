package org.kuranmeal.app.database

import android.database.sqlite.SQLiteDatabase
import org.kuranmeal.app.common.Constants
import java.util.Locale

internal data class VerseText(val ayah: Int, val text: String)

/** SQL reads for verse text and word-search vocabulary. */
internal object QuranVerseQueries {
    private val wordRegex = Regex("[\\p{L}\\p{M}]{2,}")
    private val letterRegex = Regex("\\p{L}")

    fun readSura(db: SQLiteDatabase, sura: Int): List<VerseText> = readRange(db, sura, null, null)

    fun readRange(db: SQLiteDatabase, sura: Int, firstAyah: Int?, lastAyah: Int?): List<VerseText> {
        val selection = if (firstAyah != null && lastAyah != null) {
            "${Constants.COL_SURA} = ? AND ${Constants.COL_AYAH} BETWEEN ? AND ?"
        } else {
            "${Constants.COL_SURA} = ?"
        }
        val args = if (firstAyah != null && lastAyah != null) {
            arrayOf(sura.toString(), firstAyah.toString(), lastAyah.toString())
        } else {
            arrayOf(sura.toString())
        }
        val verses = mutableListOf<VerseText>()
        db.query(
            Constants.TABLE_VERSES,
            arrayOf(Constants.COL_AYAH, Constants.COL_TEXT),
            selection,
            args,
            null,
            null,
            "${Constants.COL_AYAH} ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                verses += VerseText(cursor.getInt(0), cursor.getString(1).orEmpty())
            }
        }
        return verses
    }

    fun readVocabulary(
        db: SQLiteDatabase,
        locale: Locale,
        searchColumn: String = Constants.COL_TEXT
    ): TranslationWordIndex {
        val counts = LinkedHashMap<String, Int>(4096)
        val originals = LinkedHashMap<String, String>(4096)
        val originalCounts = HashMap<String, Int>(4096)
        db.query(
            Constants.TABLE_VERSES,
            arrayOf(searchColumn),
            null,
            null,
            null,
            null,
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val line = cursor.getString(0) ?: continue
                for (match in wordRegex.findAll(line)) {
                    val original = match.value
                    if (!letterRegex.containsMatchIn(original)) continue
                    val normalized = SearchTextNormalizer.normalize(original, locale)
                    if (normalized.isEmpty()) continue
                    counts[normalized] = (counts[normalized] ?: 0) + 1
                    val formKey = "$normalized\u0000$original"
                    val formCount = (originalCounts[formKey] ?: 0) + 1
                    originalCounts[formKey] = formCount
                    if (formCount > (originalCounts["$normalized\u0000${originals[normalized]}"] ?: 0)) {
                        originals[normalized] = original
                    }
                }
            }
        }
        originalCounts.clear()
        val words = counts.map { (normalized, frequency) ->
            val form = originals[normalized].orEmpty()
            IndexedWord(
                normalized = normalized,
                frequency = frequency,
                original = form,
                stem = TranslationAutoCorrector.stem(normalized, locale.language)
            )
        }
        return TranslationWordIndex(
            wordFrequency = counts,
            originalForms = originals,
            wordsByLength = words.groupBy { it.normalized.length },
            wordsByStem = words.groupBy { it.stem }.mapNotNull { (stem, variants) ->
                val best = variants.maxWithOrNull(compareBy<IndexedWord> { it.frequency }.thenBy { it.normalized })
                if (best != null) stem to best else null
            }.toMap()
        )
    }
}
