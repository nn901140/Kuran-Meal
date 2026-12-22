package org.kuranmeal.app.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.data.BookmarkDO

/** SQL operations for the user's bookmark database. */
internal object BookmarkQueries {
    fun readAll(db: SQLiteDatabase): List<BookmarkDO> {
        val bookmarks = mutableListOf<BookmarkDO>()
        db.query(
            Constants.TABLE_BOOKMARK,
            arrayOf(
                Constants.COL_SURA,
                Constants.COL_AYAH,
                Constants.COL_TEXT,
                Constants.COL_TRANSLATOR_ID,
                Constants.COL_TRANSLATOR,
                Constants.COL_LANGUAGE
            ),
            null,
            null,
            null,
            null,
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                bookmarks += BookmarkDO(
                    suraNo = cursor.getInt(0),
                    verseNo = cursor.getInt(1),
                    text = cursor.getString(2).orEmpty(),
                    translatorId = cursor.getInt(3),
                    translator = cursor.getString(4).orEmpty(),
                    language = cursor.getString(5).orEmpty()
                )
            }
        }
        return bookmarks
    }

    fun insertIfMissing(db: SQLiteDatabase, row: AyahRow) {
        db.beginTransaction()
        try {
            val alreadyExists = db.query(
                Constants.TABLE_BOOKMARK,
                arrayOf(Constants.COL_SURA),
                "${Constants.COL_AYAH} = ? AND ${Constants.COL_SURA} = ? AND ${Constants.COL_TRANSLATOR_ID} = ?",
                arrayOf(row.verseNo.toString(), row.suraNo.toString(), row.translatorId.toString()),
                null,
                null,
                null
            ).use { it.moveToFirst() }
            if (!alreadyExists) {
                val values = ContentValues().apply {
                    put(Constants.COL_AYAH, row.verseNo)
                    put(Constants.COL_SURA, row.suraNo)
                    put(Constants.COL_TEXT, row.text)
                    put(Constants.COL_TRANSLATOR_ID, row.translatorId)
                    put(Constants.COL_TRANSLATOR, row.translator)
                    put(Constants.COL_LANGUAGE, row.language)
                }
                db.insert(Constants.TABLE_BOOKMARK, null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun remove(db: SQLiteDatabase, row: AyahRow) {
        db.delete(
            Constants.TABLE_BOOKMARK,
            "${Constants.COL_AYAH} = ? AND ${Constants.COL_SURA} = ? AND ${Constants.COL_TRANSLATOR_ID} = ?",
            arrayOf(row.verseNo.toString(), row.suraNo.toString(), row.translatorId.toString())
        )
    }
}
