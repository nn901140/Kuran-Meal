package org.kuranmeal.app.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.data.BookmarkDO
import org.kuranmeal.app.data.InfoDO
import org.kuranmeal.app.data.PhraseDO
import org.kuranmeal.app.data.TranslationDO
import org.kuranmeal.app.data.VerseDO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe, leak-free SQLite manager replacing the legacy per-fragment DB handlers.
 * Keeps all 47 original databases intact while ensuring:
 *  - App-private storage under context.filesDir (works on Android 5..16 without storage permissions)
 *  - Pooled SQLiteDatabase instances with safe Cursor .use {} handling
 *  - Automatic index creation on unindexed meal_*.db files (meal_020, meal_021, meal_040, meal_050)
 *  - Batch single-query sura loading and coroutine-offloaded search/comparison
 */
object QuranDatabaseManager {

    private val initMutex = Mutex()
    private val dbPool = ConcurrentHashMap<String, SQLiteDatabase>()

    @Volatile
    private var initialized = false

    @Volatile
    private var cachedTranslations: List<TranslationDO>? = null

    @Volatile
    private var cachedIndex: List<PhraseDO>? = null

    @Volatile
    private var cachedAsmaulHusna: List<PhraseDO>? = null

    private fun getDatabaseDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "kuranmeal/databases")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun openDb(context: Context, dbName: String, readOnly: Boolean): SQLiteDatabase {
        val key = "$dbName:$readOnly"
        dbPool[key]?.let { existing ->
            if (existing.isOpen) return existing
        }
        synchronized(dbPool) {
            dbPool[key]?.let { existing ->
                if (existing.isOpen) return existing
            }
            val dbFile = File(getDatabaseDir(context), dbName)
            val flags = if (readOnly) {
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            } else {
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            }
            val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, flags)
            dbPool[key] = db
            return db
        }
    }

    private fun copyAssetIfMissing(context: Context, dbDir: File, assetName: String, overwrite: Boolean) {
        val target = File(dbDir, assetName)
        if (target.exists() && !overwrite && target.length() > 0L) return
        context.assets.open(assetName).use { input ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }
    }

    private fun ensureVerseIndex(context: Context, dbName: String) {
        val dbFile = File(getDatabaseDir(context), dbName)
        if (!dbFile.exists()) return
        var hasPkOrIndex = false
        val roDb = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        )
        try {
            roDb.rawQuery("PRAGMA index_list(verses)", null).use { c ->
                hasPkOrIndex = c.count > 0
            }
        } finally {
            roDb.close()
        }
        if (!hasPkOrIndex) {
            val rwDb = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
            try {
                rwDb.execSQL("CREATE INDEX IF NOT EXISTS idx_verses_sura_ayah ON verses(sura, ayah)")
            } finally {
                rwDb.close()
            }
        }
    }

    suspend fun ensureInitialized(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext
        initMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                val dbDir = getDatabaseDir(appCtx)
                copyAssetIfMissing(appCtx, dbDir, Constants.INFO_DB_NAME, overwrite = false)
                copyAssetIfMissing(appCtx, dbDir, Constants.BOOKMARK_DB_NAME, overwrite = false)

                var info = getInfoRowSync(appCtx)
                var forceUpdateAll = false
                if (info.firstDbCheck != Constants.DB_FILE_VERSION) {
                    closeInfoPoolEntry()
                    copyAssetIfMissing(appCtx, dbDir, Constants.INFO_DB_NAME, overwrite = true)
                    cachedTranslations = null
                    cachedIndex = null
                    cachedAsmaulHusna = null
                    forceUpdateAll = true
                    info = getInfoRowSync(appCtx).copy(
                        firstDbCheck = Constants.DB_FILE_VERSION,
                        activeTranslationForRead = Constants.ACTIVE_TR_FOR_READ
                    )
                    updateInfoRowSync(appCtx, info)
                }

                val translations = getAllTranslationsSync(appCtx)
                for (tr in translations) {
                    val existedBefore = File(dbDir, tr.dbFileName).exists()
                    copyAssetIfMissing(appCtx, dbDir, tr.dbFileName, overwrite = forceUpdateAll)
                    if (!existedBefore || forceUpdateAll) {
                        ensureVerseIndex(appCtx, tr.dbFileName)
                    }
                }
                // Also ensure indices for all bundled meal_*.db files on first setup
                for (tr in translations) {
                    if (!File(dbDir, tr.dbFileName).exists()) {
                        copyAssetIfMissing(appCtx, dbDir, tr.dbFileName, overwrite = true)
                    }
                    ensureVerseIndex(appCtx, tr.dbFileName)
                }

                initialized = true
            }
        }
    }

    private fun closeInfoPoolEntry() {
        listOf("${Constants.INFO_DB_NAME}:false", "${Constants.INFO_DB_NAME}:true").forEach { key ->
            dbPool.remove(key)?.let {
                if (it.isOpen) it.close()
            }
        }
    }

    suspend fun getInfoRow(context: Context): InfoDO = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        getInfoRowSync(context)
    }

    private fun getInfoRowSync(context: Context): InfoDO {
        val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
        db.query(
            Constants.TABLE_INFO,
            arrayOf(
                Constants.COL_READ_POINT_VERSE,
                Constants.COL_READ_POINT_SURA,
                Constants.COL_READ_POINT_VIEW_MODE,
                Constants.COL_FIRST_DB_CHECK,
                Constants.COL_ACTIVE_TRANSLATION_FOR_READ
            ),
            null, null, null, null, null
        ).use { c ->
            if (c.moveToFirst()) {
                return InfoDO(
                    lastReadPointVerse = c.getInt(0),
                    lastReadPointSura = c.getInt(1),
                    lastReadPointViewMode = c.getInt(2),
                    firstDbCheck = c.getInt(3),
                    activeTranslationForRead = c.getInt(4)
                )
            }
        }
        return InfoDO()
    }

    suspend fun updateInfoRow(context: Context, row: InfoDO) = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        updateInfoRowSync(context, row)
    }

    private fun updateInfoRowSync(context: Context, row: InfoDO) {
        val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
        val values = ContentValues().apply {
            put(Constants.COL_READ_POINT_SURA, row.lastReadPointSura)
            put(Constants.COL_READ_POINT_VERSE, row.lastReadPointVerse)
            put(Constants.COL_READ_POINT_VIEW_MODE, row.lastReadPointViewMode)
            put(Constants.COL_FIRST_DB_CHECK, row.firstDbCheck)
            put(Constants.COL_ACTIVE_TRANSLATION_FOR_READ, row.activeTranslationForRead)
        }
        db.update(Constants.TABLE_INFO, values, null, null)
    }

    suspend fun updateActiveTranslationForRead(context: Context, translatorId: Int) =
        withContext(Dispatchers.IO) {
            ensureInitialized(context)
            val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
            val values = ContentValues().apply {
                put(Constants.COL_ACTIVE_TRANSLATION_FOR_READ, translatorId)
            }
            db.update(Constants.TABLE_INFO, values, null, null)
        }

    suspend fun getAllTranslations(context: Context, forceReload: Boolean = false): List<TranslationDO> =
        withContext(Dispatchers.IO) {
            ensureInitialized(context)
            if (forceReload) cachedTranslations = null
            getAllTranslationsSync(context)
        }

    private fun getAllTranslationsSync(context: Context): List<TranslationDO> {
        cachedTranslations?.let { return it }
        val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
        val result = mutableListOf<TranslationDO>()
        db.query(
            Constants.TABLE_PROPERTIES,
            arrayOf(
                Constants.COL_ID,
                Constants.COL_TRANSLATOR,
                Constants.COL_DB_FILE_NAME,
                Constants.COL_IS_ACTIVE,
                Constants.COL_LANGUAGE
            ),
            "${Constants.COL_ID} > 0",
            null, null, null,
            "${Constants.COL_ID} ASC"
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    TranslationDO(
                        id = c.getInt(0),
                        translator = c.getString(1),
                        dbFileName = c.getString(2),
                        isActive = c.getInt(3) == 1,
                        language = c.getString(4)
                    )
                )
            }
        }
        cachedTranslations = result
        return result
    }

    suspend fun getTranslationById(context: Context, id: Int): TranslationDO? =
        getAllTranslations(context).firstOrNull { it.id == id }

    suspend fun updateActiveTranslations(context: Context, translations: List<TranslationDO>) =
        withContext(Dispatchers.IO) {
            ensureInitialized(context)
            val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
            db.beginTransaction()
            try {
                for (tr in translations) {
                    val values = ContentValues().apply {
                        put(Constants.COL_IS_ACTIVE, if (tr.isActive) 1 else 0)
                    }
                    db.update(
                        Constants.TABLE_PROPERTIES,
                        values,
                        "${Constants.COL_ID} = ?",
                        arrayOf(tr.id.toString())
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            cachedTranslations = null
        }

    suspend fun getIndex(context: Context): List<PhraseDO> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        cachedIndex?.let { return@withContext it }
        val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
        val result = mutableListOf<PhraseDO>()
        db.query(
            Constants.TABLE_INDEX,
            arrayOf(Constants.COL_ID, Constants.COL_PHRASE, Constants.COL_VERSES, Constants.COL_LEVEL),
            null, null, null, null, null
        ).use { c ->
            while (c.moveToNext()) {
                val raw = c.getString(1) ?: ""
                val parts = raw.split(":", limit = 2)
                result.add(
                    PhraseDO(
                        id = c.getInt(0),
                        phrase = parts[0],
                        description = if (parts.size > 1) parts[1] else "",
                        verses = c.getString(2) ?: "",
                        level = c.getInt(3)
                    )
                )
            }
        }
        cachedIndex = result
        result
    }

    suspend fun getAsmaulHusna(context: Context): List<PhraseDO> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        cachedAsmaulHusna?.let { return@withContext it }
        val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
        val result = mutableListOf<PhraseDO>()
        db.query(
            Constants.TABLE_ASMAULHUSNA,
            arrayOf(Constants.COL_ID, Constants.COL_NAME, Constants.COL_DESCRIPTION, Constants.COL_VERSES),
            null, null, null, null, null
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    PhraseDO(
                        id = c.getInt(0),
                        phrase = c.getString(1) ?: "",
                        description = c.getString(2) ?: "",
                        verses = c.getString(3) ?: ""
                    )
                )
            }
        }
        cachedAsmaulHusna = result
        result
    }

    private fun querySingleVerse(
        context: Context,
        tr: TranslationDO,
        sura: Int,
        ayah: Int
    ): String {
        val db = openDb(context, tr.dbFileName, readOnly = true)
        db.query(
            Constants.TABLE_VERSES,
            arrayOf(Constants.COL_TEXT),
            "${Constants.COL_SURA} = ? AND ${Constants.COL_AYAH} = ?",
            arrayOf(sura.toString(), ayah.toString()),
            null, null, null
        ).use { c ->
            if (c.moveToFirst()) {
                return c.getString(0) ?: ""
            }
        }
        return ""
    }

    private fun buildAyahRow(
        tr: TranslationDO,
        suraNo: Int,
        verseNo: Int,
        title: String,
        text: String,
        viewMode: Int,
        searchWord: String = ""
    ): AyahRow = AyahRow(
        title = title,
        text = text,
        isArabic = tr.dbFileName == Constants.ARABIC_ORIGINAL_DB_NAME,
        suraNo = suraNo,
        verseNo = verseNo,
        isTransliteration = tr.dbFileName == Constants.TURKISH_TRANSLITERATION_DB_NAME,
        isEnglishWordByWord = tr.dbFileName == Constants.ENGLISH_WORDBYWORD_TRANSLATION_DB_NAME,
        isTurkishWordByWord = tr.dbFileName == Constants.TURKISH_WORDBYWORD_TRANSLATION_DB_NAME,
        viewMode = viewMode,
        translatorId = tr.id,
        translator = tr.translator,
        language = tr.language,
        searchWord = searchWord
    )

    suspend fun loadComparisonForVerse(
        context: Context,
        suraNumber: Int,
        ayahNumber: Int
    ): List<AyahRow> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val activeTranslations = getAllTranslationsSync(context).filter { it.isActive }
        val isBasmala = ayahNumber == 0
        val querySura = if (isBasmala) 1 else suraNumber
        val queryAyah = if (isBasmala) 1 else ayahNumber
        val viewMode = if (isBasmala) Constants.BASMALA_VIEW_MODE else Constants.COMPARE_VIEW_MODE

        activeTranslations.map { tr ->
            val text = querySingleVerse(context, tr, querySura, queryAyah)
            buildAyahRow(
                tr = tr,
                suraNo = suraNumber,
                verseNo = ayahNumber,
                title = "$suraNumber:$ayahNumber ${tr.translator}",
                text = text,
                viewMode = viewMode
            )
        }
    }

    suspend fun loadWholeSura(
        context: Context,
        tr: TranslationDO,
        suraNumber: Int
    ): List<AyahRow> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val rows = mutableListOf<AyahRow>()
        if (suraNumber != 1 && suraNumber != 9) {
            val basmalaText = querySingleVerse(context, tr, 1, 1)
            rows.add(
                buildAyahRow(
                    tr = tr,
                    suraNo = suraNumber,
                    verseNo = 0,
                    title = "$suraNumber:0",
                    text = basmalaText,
                    viewMode = Constants.BASMALA_VIEW_MODE
                )
            )
        }
        val db = openDb(context, tr.dbFileName, readOnly = true)
        db.query(
            Constants.TABLE_VERSES,
            arrayOf(Constants.COL_AYAH, Constants.COL_TEXT),
            "${Constants.COL_SURA} = ?",
            arrayOf(suraNumber.toString()),
            null, null,
            "${Constants.COL_AYAH} ASC"
        ).use { c ->
            while (c.moveToNext()) {
                val ayah = c.getInt(0)
                val text = c.getString(1) ?: ""
                rows.add(
                    buildAyahRow(
                        tr = tr,
                        suraNo = suraNumber,
                        verseNo = ayah,
                        title = "$suraNumber:$ayah",
                        text = text,
                        viewMode = Constants.READ_VIEW_MODE
                    )
                )
            }
        }
        rows
    }

    suspend fun loadVersesFromSpec(
        context: Context,
        tr: TranslationDO,
        versesSpec: String,
        suraNames: Array<String>,
        viewMode: Int
    ): List<AyahRow> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val result = mutableListOf<AyahRow>()
        val groups = versesSpec.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        for (group in groups) {
            val parts = group.split(":")
            if (parts.size < 2) continue
            val sura = parts[0].trim().toIntOrNull() ?: continue
            val rangePart = parts[1].trim()
            val (begin, end) = if (rangePart.contains("-")) {
                val bounds = rangePart.split("-")
                val b = bounds.getOrNull(0)?.trim()?.toIntOrNull() ?: continue
                val e = bounds.getOrNull(1)?.trim()?.toIntOrNull() ?: b
                b to e
            } else {
                val single = rangePart.toIntOrNull() ?: continue
                single to single
            }
            val suraName = suraNames.getOrElse(sura - 1) { "" }
            for (ayah in begin..end) {
                val text = querySingleVerse(context, tr, sura, ayah)
                result.add(
                    buildAyahRow(
                        tr = tr,
                        suraNo = sura,
                        verseNo = ayah,
                        title = "$sura:$ayah $suraName",
                        text = text,
                        viewMode = viewMode
                    )
                )
            }
        }
        result
    }

    suspend fun searchWord(
        context: Context,
        tr: TranslationDO,
        rawQuery: String,
        suraNumber: Int,
        searchType: Constants.SearchTypes,
        suraNames: Array<String>
    ): List<AyahRow> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val db = openDb(context, tr.dbFileName, readOnly = true)
        val isTranslit = tr.dbFileName == Constants.TURKISH_TRANSLITERATION_DB_NAME
        val searchCol = if (isTranslit) Constants.COL_TEXT_TRANSLITERATION else Constants.COL_TEXT

        val words = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val selectionBuilder = StringBuilder()
        val args = mutableListOf<String>()

        if (suraNumber > 0) {
            selectionBuilder.append("${Constants.COL_SURA} = ?")
            args.add(suraNumber.toString())
        }

        val locale = Locale.getDefault()
        val loweredQuery = trimmed.lowercase(locale)
        val loweredWords = words.map { it.lowercase(locale) }

        val cursor = db.query(
            Constants.TABLE_VERSES,
            arrayOf(Constants.COL_SURA, Constants.COL_AYAH, Constants.COL_TEXT, searchCol),
            if (selectionBuilder.isNotEmpty()) selectionBuilder.toString() else null,
            if (args.isNotEmpty()) args.toTypedArray() else null,
            null, null,
            "${Constants.COL_SURA} ASC, ${Constants.COL_AYAH} ASC"
        )

        val result = mutableListOf<AyahRow>()
        cursor.use { c ->
            while (c.moveToNext()) {
                val sura = c.getInt(0)
                val ayah = c.getInt(1)
                val displayText = c.getString(2) ?: ""
                val targetText = (c.getString(3) ?: displayText).lowercase(locale)
                val matches = when (searchType) {
                    Constants.SearchTypes.EXACT_PHRASE -> targetText.contains(loweredQuery)
                    Constants.SearchTypes.ANY_WORDS -> loweredWords.any { targetText.contains(it) }
                    Constants.SearchTypes.ALL_WORDS -> loweredWords.all { targetText.contains(it) }
                }
                if (matches) {
                    val suraName = suraNames.getOrElse(sura - 1) { "" }
                    result.add(
                        buildAyahRow(
                            tr = tr,
                            suraNo = sura,
                            verseNo = ayah,
                            title = "$sura:$ayah $suraName",
                            text = displayText,
                            viewMode = Constants.SEARCH_VIEW_MODE,
                            searchWord = trimmed
                        )
                    )
                }
            }
        }
        result
    }

    suspend fun getBookmarks(context: Context): List<BookmarkDO> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val db = openDb(context, Constants.BOOKMARK_DB_NAME, readOnly = false)
        val list = mutableListOf<BookmarkDO>()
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
            null, null, null, null, null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    BookmarkDO(
                        suraNo = c.getInt(0),
                        verseNo = c.getInt(1),
                        text = c.getString(2) ?: "",
                        translatorId = c.getInt(3),
                        translator = c.getString(4) ?: "",
                        language = c.getString(5) ?: ""
                    )
                )
            }
        }
        list
    }

    suspend fun insertBookmark(context: Context, row: AyahRow) = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val db = openDb(context, Constants.BOOKMARK_DB_NAME, readOnly = false)
        val alreadyExists = db.query(
            Constants.TABLE_BOOKMARK,
            arrayOf(Constants.COL_SURA),
            "${Constants.COL_AYAH} = ? AND ${Constants.COL_SURA} = ? AND ${Constants.COL_TRANSLATOR_ID} = ?",
            arrayOf(row.verseNo.toString(), row.suraNo.toString(), row.translatorId.toString()),
            null, null, null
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
    }

    suspend fun removeBookmark(context: Context, row: AyahRow) = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val db = openDb(context, Constants.BOOKMARK_DB_NAME, readOnly = false)
        db.delete(
            Constants.TABLE_BOOKMARK,
            "${Constants.COL_AYAH} = ? AND ${Constants.COL_SURA} = ? AND ${Constants.COL_TRANSLATOR_ID} = ?",
            arrayOf(row.verseNo.toString(), row.suraNo.toString(), row.translatorId.toString())
        )
    }
}
