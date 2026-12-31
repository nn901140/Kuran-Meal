package org.kuranmeal.app.database

import android.database.sqlite.SQLiteDatabase
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.PhraseDO
import org.kuranmeal.app.data.TranslationDO

/** Queries for the app's small, non-translation catalogs in meal_info.db. */
internal object QuranMetadataQueries {
    fun readTranslations(db: SQLiteDatabase): List<TranslationDO> {
        val translations = mutableListOf<TranslationDO>()
        db.query(
            Constants.TABLE_PROPERTIES,
            arrayOf(
                Constants.COL_ID,
                Constants.COL_TRANSLATOR,
                Constants.COL_DB_FILE_NAME,
                Constants.COL_IS_ACTIVE,
                Constants.COL_LANGUAGE,
                Constants.COL_CODE,
                Constants.COL_SORT_ORDER
            ),
            "${Constants.COL_ID} > 0",
            null,
            null,
            null,
            "${Constants.COL_ID} ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                translations += TranslationDO(
                    id = cursor.getInt(0),
                    translator = cursor.getString(1).orEmpty(),
                    dbFileName = cursor.getString(2).orEmpty(),
                    isActive = cursor.getInt(3) == 1,
                    language = cursor.getString(4).orEmpty(),
                    code = cursor.getString(5).orEmpty(),
                    sortOrder = cursor.getInt(6)
                )
            }
        }
        return translations
    }

    fun readIndex(db: SQLiteDatabase): List<PhraseDO> {
        val phrases = mutableListOf<PhraseDO>()
        db.query(
            Constants.TABLE_INDEX,
            arrayOf(Constants.COL_ID, Constants.COL_PHRASE, Constants.COL_VERSES, Constants.COL_LEVEL),
            null, null, null, null, null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val parts = cursor.getString(1).orEmpty().split(":", limit = 2)
                phrases += PhraseDO(
                    id = cursor.getInt(0),
                    phrase = parts[0],
                    description = parts.getOrElse(1) { "" },
                    verses = cursor.getString(2).orEmpty(),
                    level = cursor.getInt(3)
                )
            }
        }
        return phrases
    }

    fun readAsmaulHusna(db: SQLiteDatabase): List<PhraseDO> {
        val names = mutableListOf<PhraseDO>()
        db.query(
            Constants.TABLE_ASMAULHUSNA,
            arrayOf(Constants.COL_ID, Constants.COL_NAME, Constants.COL_DESCRIPTION, Constants.COL_VERSES),
            null, null, null, null, null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                names += PhraseDO(
                    id = cursor.getInt(0),
                    phrase = cursor.getString(1).orEmpty(),
                    description = cursor.getString(2).orEmpty(),
                    verses = cursor.getString(3).orEmpty()
                )
            }
        }
        return names
    }
}
