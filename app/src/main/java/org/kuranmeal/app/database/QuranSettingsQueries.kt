package org.kuranmeal.app.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.InfoDO
import org.kuranmeal.app.data.TranslationDO

/** SQL persistence for reading position and translation activation settings. */
internal object QuranSettingsQueries {
    fun readInfo(db: SQLiteDatabase): InfoDO {
        db.query(
            Constants.TABLE_INFO,
            arrayOf(
                Constants.COL_READ_POINT_VERSE,
                Constants.COL_READ_POINT_SURA,
                Constants.COL_READ_POINT_VIEW_MODE,
                Constants.COL_FIRST_DB_CHECK,
                Constants.COL_ACTIVE_TRANSLATION_FOR_READ
            ),
            null,
            null,
            null,
            null,
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return InfoDO(
                    lastReadPointVerse = cursor.getInt(0),
                    lastReadPointSura = cursor.getInt(1),
                    lastReadPointViewMode = cursor.getInt(2),
                    firstDbCheck = cursor.getInt(3),
                    activeTranslationForRead = cursor.getInt(4)
                )
            }
        }
        return InfoDO()
    }

    fun writeInfo(db: SQLiteDatabase, row: InfoDO) {
        val values = ContentValues().apply {
            put(Constants.COL_READ_POINT_SURA, row.lastReadPointSura)
            put(Constants.COL_READ_POINT_VERSE, row.lastReadPointVerse)
            put(Constants.COL_READ_POINT_VIEW_MODE, row.lastReadPointViewMode)
            put(Constants.COL_FIRST_DB_CHECK, row.firstDbCheck)
            put(Constants.COL_ACTIVE_TRANSLATION_FOR_READ, row.activeTranslationForRead)
        }
        db.update(Constants.TABLE_INFO, values, null, null)
    }

    fun writeActiveTranslation(db: SQLiteDatabase, translatorId: Int) {
        val values = ContentValues().apply {
            put(Constants.COL_ACTIVE_TRANSLATION_FOR_READ, translatorId)
        }
        db.update(Constants.TABLE_INFO, values, null, null)
    }

    fun writeTranslationActivation(db: SQLiteDatabase, translations: List<TranslationDO>) {
        db.beginTransaction()
        try {
            for (translation in translations) {
                val values = ContentValues().apply {
                    put(Constants.COL_IS_ACTIVE, if (translation.isActive) 1 else 0)
                }
                db.update(
                    Constants.TABLE_PROPERTIES,
                    values,
                    "${Constants.COL_ID} = ?",
                    arrayOf(translation.id.toString())
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
