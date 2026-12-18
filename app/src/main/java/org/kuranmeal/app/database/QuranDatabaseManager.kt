package org.kuranmeal.app.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import android.util.LruCache
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.utils.QuranSettings
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.data.BookmarkDO
import org.kuranmeal.app.data.InfoDO
import org.kuranmeal.app.data.PhraseDO
import org.kuranmeal.app.data.TranslationDO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

object QuranDatabaseManager {

    private const val TAG = "QuranDatabaseManager"
    private const val MEALS_ZIP_ASSET = "meals.zip"
    private val WHITESPACE_REGEX = Regex("\\s+")

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initMutex = Mutex()
    private val settingsMutex = Mutex()
    @Volatile
    private var pendingSettingsJob: Job? = null
    private val fileExtractLocks = ConcurrentHashMap<String, Any>()
    private val dbPool = ConcurrentHashMap<String, SQLiteDatabase>()
    private val verifiedDbs = ConcurrentHashMap.newKeySet<String>()

    private data class ComparisonCacheKey(
        val sura: Int,
        val ayah: Int,
        val activeIds: List<Int>
    )

    private val comparisonCache = LruCache<ComparisonCacheKey, List<AyahRow>>(64)

    private data class WholeSuraCacheKey(
        val sura: Int,
        val translatorId: Int
    )

    private val wholeSuraCache = LruCache<WholeSuraCacheKey, List<AyahRow>>(16)

    @Volatile
    private var initialized = false

    @Volatile
    private var cachedInfo: InfoDO? = null

    @Volatile
    private var cachedTranslations: List<TranslationDO>? = null

    @Volatile
    private var cachedTranslationsById: Map<Int, TranslationDO>? = null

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

    private fun deleteDbFiles(dbDir: File, dbName: String) {
        listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
            val f = File(dbDir, "$dbName$suffix")
            if (f.exists()) f.delete()
        }
    }

    private fun extractBatchFromZip(context: Context, dbDir: File, dbNames: Set<String>) {
        val missing = mutableSetOf<String>()
        for (name in dbNames) {
            if (verifiedDbs.contains(name)) continue
            val target = File(dbDir, name)
            if (target.exists() && target.length() > 0L) {
                ensureVerseIndex(context, name)
                verifiedDbs.add(name)
            } else {
                missing.add(name)
            }
        }

        if (missing.isEmpty()) return

        context.assets.open(MEALS_ZIP_ASSET).use { rawStream ->
            ZipInputStream(rawStream.buffered(64 * 1024)).use { zis ->
                val buffer = ByteArray(64 * 1024)
                while (missing.isNotEmpty()) {
                    val entry = zis.nextEntry ?: break
                    val entryName = entry.name.substringAfterLast('/')
                    if (!entry.isDirectory && missing.contains(entryName)) {
                        val lock = fileExtractLocks.getOrPut(entryName) { Any() }
                        synchronized(lock) {
                            val target = File(dbDir, entryName)
                            if (!target.exists() || target.length() == 0L) {
                                val tmpFile = File(dbDir, "$entryName.tmp")
                                FileOutputStream(tmpFile).use { output ->
                                    while (true) {
                                        val read = zis.read(buffer)
                                        if (read < 0) break
                                        output.write(buffer, 0, read)
                                    }
                                    output.flush()
                                }
                                deleteDbFiles(dbDir, entryName)
                                if (!tmpFile.renameTo(target)) {
                                    tmpFile.delete()
                                    throw IOException("Failed to rename ${tmpFile.name} to ${target.name}")
                                }
                                ensureVerseIndex(context, entryName)
                                verifiedDbs.add(entryName)
                            }
                        }
                        missing.remove(entryName)
                    }
                    zis.closeEntry()
                }
            }
        }
    }

    private fun prepareTranslationDb(context: Context, dbName: String) {
        if (verifiedDbs.contains(dbName)) return
        val dbDir = getDatabaseDir(context)
        val target = File(dbDir, dbName)
        if (target.exists() && target.length() > 0L) {
            ensureVerseIndex(context, dbName)
            verifiedDbs.add(dbName)
            return
        }
        extractBatchFromZip(context, dbDir, setOf(dbName))
        if (!target.exists() || target.length() == 0L) {
            throw IllegalStateException("Database '$dbName' not found inside $MEALS_ZIP_ASSET")
        }
        verifiedDbs.add(dbName)
    }

    fun unloadTranslationDb(context: Context, dbName: String, deleteFile: Boolean = true) {
        verifiedDbs.remove(dbName)
        synchronized(dbPool) {
            listOf("$dbName:true", "$dbName:false").forEach { key ->
                dbPool.remove(key)?.let { db ->
                    if (db.isOpen) {
                        try {
                            db.close()
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
        if (deleteFile) {
            val lock = fileExtractLocks.getOrPut(dbName) { Any() }
            synchronized(lock) {
                deleteDbFiles(getDatabaseDir(context), dbName)
            }
        }
    }

    private fun openDb(context: Context, dbName: String, readOnly: Boolean): SQLiteDatabase {
        val key = "$dbName:$readOnly"
        dbPool[key]?.let { existing ->
            if (existing.isOpen) return existing
        }

        if (dbName != Constants.INFO_DB_NAME && dbName != Constants.BOOKMARK_DB_NAME) {
            prepareTranslationDb(context, dbName)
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
        val tmpFile = File(dbDir, "$assetName.tmp")
        context.assets.open(assetName).use { input ->
            FileOutputStream(tmpFile).use { output ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }
        deleteDbFiles(dbDir, assetName)
        if (!tmpFile.renameTo(target)) {
            tmpFile.delete()
            throw IOException("Failed to rename ${tmpFile.name} to ${target.name}")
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
                if (c.count > 0) hasPkOrIndex = true
            }
            if (!hasPkOrIndex) {
                roDb.rawQuery("PRAGMA table_info(verses)", null).use { c ->
                    while (c.moveToNext()) {
                        if (c.getInt(5) > 0) {
                            hasPkOrIndex = true
                            break
                        }
                    }
                }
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
                if (info.firstDbCheck != Constants.DB_FILE_VERSION) {
                    val oldTranslations = runCatching { getAllTranslationsSync(appCtx) }.getOrDefault(emptyList())
                    closeInfoPoolEntry()
                    oldTranslations.forEach { unloadTranslationDb(appCtx, it.dbFileName, deleteFile = true) }

                    copyAssetIfMissing(appCtx, dbDir, Constants.INFO_DB_NAME, overwrite = true)
                    cachedInfo = null
                    cachedTranslations = null
                    cachedTranslationsById = null
                    cachedIndex = null
                    cachedAsmaulHusna = null
                    comparisonCache.evictAll()
                    wholeSuraCache.evictAll()
                    verifiedDbs.clear()
                    info = getInfoRowSync(appCtx).copy(
                        firstDbCheck = Constants.DB_FILE_VERSION,
                        activeTranslationForRead = Constants.ACTIVE_TR_FOR_READ
                    )
                    updateInfoRowSync(appCtx, info)
                }

                val allTr = getAllTranslationsSync(appCtx)
                val primaryDb = allTr.firstOrNull { it.id == info.activeTranslationForRead }?.dbFileName
                if (primaryDb != null) {
                    runCatching { extractBatchFromZip(appCtx, dbDir, setOf(primaryDb)) }
                        .onFailure { e -> Log.e(TAG, "Failed to extract primary DB: $primaryDb", e) }
                }

                initialized = true

                val bgDbs = allTr
                    .filter { it.isActive && it.dbFileName != primaryDb }
                    .map { it.dbFileName }
                    .toSet()
                val activeTrs = allTr.filter { it.isActive }
                val primaryTr = allTr.firstOrNull { it.id == info.activeTranslationForRead }
                applicationScope.launch {
                    if (bgDbs.isNotEmpty()) {
                        runCatching { extractBatchFromZip(appCtx, dbDir, bgDbs) }
                            .onFailure { e -> Log.e(TAG, "Failed to extract background DBs", e) }
                    }
                    // Pre-open SQLite connections for all active translations + primary read DB
                    activeTrs.forEach { tr ->
                        runCatching { openDb(appCtx, tr.dbFileName, readOnly = true) }
                    }
                    if (primaryTr != null && !primaryTr.isActive) {
                        runCatching { openDb(appCtx, primaryTr.dbFileName, readOnly = true) }
                    }
                    // Pre-warm initial verses into comparisonCache
                    if (activeTrs.isNotEmpty()) {
                        runCatching { loadComparisonForVerse(appCtx, 1, 1) }
                        runCatching { loadComparisonForVerse(appCtx, 2, 0) }
                        runCatching { loadComparisonForVerse(appCtx, 2, 1) }
                        val lastSura = info.lastReadPointSura
                        if (lastSura in 1..Constants.SURAS_COUNT) {
                            if (lastSura != 1 && lastSura != 9) {
                                runCatching { loadComparisonForVerse(appCtx, lastSura, 0) }
                            }
                            runCatching {
                                loadComparisonForVerse(
                                    appCtx,
                                    lastSura,
                                    info.lastReadPointVerse.coerceAtLeast(1)
                                )
                            }
                        }
                    }
                    // Pre-warm initial surah into wholeSuraCache for read mode
                    if (primaryTr != null) {
                        runCatching { loadWholeSura(appCtx, primaryTr, 1) }
                        val lastSura = info.lastReadPointSura
                        if (lastSura in 2..Constants.SURAS_COUNT) {
                            runCatching { loadWholeSura(appCtx, primaryTr, lastSura) }
                        }
                    }
                }
            }
        }
    }

    private fun closeInfoPoolEntry() {
        synchronized(dbPool) {
            listOf("${Constants.INFO_DB_NAME}:false", "${Constants.INFO_DB_NAME}:true").forEach { key ->
                dbPool.remove(key)?.let {
                    if (it.isOpen) {
                        try {
                            it.close()
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    fun getCachedInfoRow(): InfoDO? = if (initialized) cachedInfo else null

    suspend fun getInfoRow(context: Context): InfoDO = withContext(Dispatchers.IO) {
        pendingSettingsJob?.join()
        ensureInitialized(context)
        getInfoRowSync(context)
    }

    private fun getInfoRowSync(context: Context): InfoDO {
        cachedInfo?.let { return it }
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
                val info = InfoDO(
                    lastReadPointVerse = c.getInt(0),
                    lastReadPointSura = c.getInt(1),
                    lastReadPointViewMode = c.getInt(2),
                    firstDbCheck = c.getInt(3),
                    activeTranslationForRead = c.getInt(4)
                )
                cachedInfo = info
                return info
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
        cachedInfo = row
    }

    fun updateActiveTranslationForReadAsync(context: Context, translatorId: Int) {
        val appCtx = context.applicationContext
        cachedInfo = cachedInfo?.copy(activeTranslationForRead = translatorId)
        org.kuranmeal.app.utils.QuranInfo.activeTranslationForRead = translatorId
        val prevJob = pendingSettingsJob
        pendingSettingsJob = applicationScope.launch {
            prevJob?.join()
            settingsMutex.withLock {
                updateActiveTranslationForRead(appCtx, translatorId)
            }
        }
    }

    suspend fun updateActiveTranslationForRead(context: Context, translatorId: Int) =
        withContext(Dispatchers.IO) {
            ensureInitialized(context)
            val prevInfo = getInfoRowSync(context)
            val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
            val values = ContentValues().apply {
                put(Constants.COL_ACTIVE_TRANSLATION_FOR_READ, translatorId)
            }
            db.update(Constants.TABLE_INFO, values, null, null)
            cachedInfo = prevInfo.copy(activeTranslationForRead = translatorId)

            if (prevInfo.activeTranslationForRead != translatorId) {
                val all = getAllTranslationsSync(context)
                val oldTr = all.firstOrNull { it.id == prevInfo.activeTranslationForRead }
                if (oldTr != null && !oldTr.isActive) {
                    unloadTranslationDb(context, oldTr.dbFileName, deleteFile = true)
                }
            }
        }

    suspend fun getAllTranslations(context: Context, forceReload: Boolean = false): List<TranslationDO> =
        withContext(Dispatchers.IO) {
            pendingSettingsJob?.join()
            ensureInitialized(context)
            if (forceReload) {
                cachedTranslations = null
                cachedTranslationsById = null
            }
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
        cachedTranslationsById = result.associateBy { it.id }
        return result
    }

    suspend fun getTranslationById(context: Context, id: Int): TranslationDO? =
        withContext(Dispatchers.IO) {
            pendingSettingsJob?.join()
            ensureInitialized(context)
            cachedTranslationsById?.let { return@withContext it[id] }
            getAllTranslationsSync(context)
            cachedTranslationsById?.get(id)
        }

    fun updateActiveTranslationsAsync(context: Context, translations: List<TranslationDO>) {
        val appCtx = context.applicationContext
        cachedTranslations = translations
        cachedTranslationsById = translations.associateBy { it.id }
        comparisonCache.evictAll()
        val prevJob = pendingSettingsJob
        pendingSettingsJob = applicationScope.launch {
            prevJob?.join()
            settingsMutex.withLock {
                updateActiveTranslations(appCtx, translations)
            }
        }
    }

    suspend fun updateActiveTranslations(context: Context, translations: List<TranslationDO>) =
        withContext(Dispatchers.IO) {
            ensureInitialized(context)
            val info = getInfoRowSync(context)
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
            cachedTranslationsById = null
            comparisonCache.evictAll()

            val newlyActive = translations.filter { it.isActive }.map { it.dbFileName }.toSet()
            if (newlyActive.isNotEmpty()) {
                extractBatchFromZip(context, getDatabaseDir(context), newlyActive)
            }
            for (tr in translations) {
                if (!tr.isActive && tr.id != info.activeTranslationForRead) {
                    unloadTranslationDb(context, tr.dbFileName, deleteFile = true)
                }
            }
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
    ): AyahRow {
        val isEnglishWbw = tr.dbFileName == Constants.ENGLISH_WORDBYWORD_TRANSLATION_DB_NAME
        val isTurkishWbw = tr.dbFileName == Constants.TURKISH_WORDBYWORD_TRANSLATION_DB_NAME
        val wbwTokens = when {
            isEnglishWbw -> text.split("\n")
            isTurkishWbw -> text.split("@")
            else -> null
        }
        return AyahRow(
            title = title,
            text = text,
            isArabic = tr.dbFileName == Constants.ARABIC_ORIGINAL_DB_NAME,
            suraNo = suraNo,
            verseNo = verseNo,
            isTransliteration = tr.dbFileName == Constants.TURKISH_TRANSLITERATION_DB_NAME,
            isEnglishWordByWord = isEnglishWbw,
            isTurkishWordByWord = isTurkishWbw,
            viewMode = viewMode,
            translatorId = tr.id,
            translator = tr.translator,
            language = tr.language,
            searchWord = searchWord,
            wordByWordTokens = wbwTokens
        )
    }

    fun getCachedComparison(
        context: Context,
        suraNumber: Int,
        ayahNumber: Int
    ): List<AyahRow>? {
        if (!initialized) return null
        val translations = cachedTranslations ?: return null
        val activeIds = QuranSettings.sortTranslations(
            context,
            translations.filter { it.isActive }
        ).map { it.id }
        return comparisonCache.get(ComparisonCacheKey(suraNumber, ayahNumber, activeIds))
    }

    suspend fun loadComparisonForVerse(
        context: Context,
        suraNumber: Int,
        ayahNumber: Int
    ): List<AyahRow> = withContext(Dispatchers.IO) {
        pendingSettingsJob?.join()
        ensureInitialized(context)
        val activeTranslations = QuranSettings.sortTranslations(
            context,
            getAllTranslationsSync(context).filter { it.isActive }
        )
        val cacheKey = ComparisonCacheKey(
            sura = suraNumber,
            ayah = ayahNumber,
            activeIds = activeTranslations.map { it.id }
        )
        comparisonCache.get(cacheKey)?.let { return@withContext it }

        val unverifiedDbs = activeTranslations
            .map { it.dbFileName }
            .filterNot { verifiedDbs.contains(it) }
            .toSet()
        if (unverifiedDbs.isNotEmpty()) {
            extractBatchFromZip(context, getDatabaseDir(context), unverifiedDbs)
        }

        val isBasmala = ayahNumber == 0
        val querySura = if (isBasmala) 1 else suraNumber
        val queryAyah = if (isBasmala) 1 else ayahNumber
        val viewMode = if (isBasmala) Constants.BASMALA_VIEW_MODE else Constants.COMPARE_VIEW_MODE

        val rows = coroutineScope {
            activeTranslations.map { tr ->
                async(Dispatchers.IO) {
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
            }.awaitAll()
        }
        comparisonCache.put(cacheKey, rows)
        rows
    }

    fun getCachedWholeSura(suraNumber: Int, translatorId: Int): List<AyahRow>? {
        if (!initialized) return null
        return wholeSuraCache.get(WholeSuraCacheKey(suraNumber, translatorId))
    }

    suspend fun prewarmWholeSura(context: Context, suraNumber: Int) {
        val tr = getTranslationById(context, getInfoRow(context).activeTranslationForRead)
            ?: getAllTranslations(context).firstOrNull()
            ?: return
        loadWholeSura(context, tr, suraNumber)
    }

    suspend fun loadWholeSura(
        context: Context,
        tr: TranslationDO,
        suraNumber: Int
    ): List<AyahRow> = withContext(Dispatchers.IO) {
        pendingSettingsJob?.join()
        ensureInitialized(context)
        val cacheKey = WholeSuraCacheKey(suraNumber, tr.id)
        wholeSuraCache.get(cacheKey)?.let { return@withContext it }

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
        wholeSuraCache.put(cacheKey, rows)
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
        val db = openDb(context, tr.dbFileName, readOnly = true)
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
            db.query(
                Constants.TABLE_VERSES,
                arrayOf(Constants.COL_AYAH, Constants.COL_TEXT),
                "${Constants.COL_SURA} = ? AND ${Constants.COL_AYAH} BETWEEN ? AND ?",
                arrayOf(sura.toString(), begin.toString(), end.toString()),
                null, null,
                "${Constants.COL_AYAH} ASC"
            ).use { c ->
                while (c.moveToNext()) {
                    val ayah = c.getInt(0)
                    val text = c.getString(1) ?: ""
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

        val info = getInfoRowSync(context)
        val db = openDb(context, tr.dbFileName, readOnly = true)
        val isTranslit = tr.dbFileName == Constants.TURKISH_TRANSLITERATION_DB_NAME
        val searchCol = if (isTranslit) Constants.COL_TEXT_TRANSLITERATION else Constants.COL_TEXT

        val locale = Locale.getDefault()
        val loweredQuery = trimmed.lowercase(locale)
        val loweredWords = trimmed.split(WHITESPACE_REGEX)
            .filter { it.isNotEmpty() }
            .map { it.lowercase(locale) }

        val selection = if (suraNumber > 0) "${Constants.COL_SURA} = ?" else null
        val selectionArgs = if (suraNumber > 0) arrayOf(suraNumber.toString()) else null

        val result = mutableListOf<AyahRow>()
        db.query(
            Constants.TABLE_VERSES,
            arrayOf(Constants.COL_SURA, Constants.COL_AYAH, Constants.COL_TEXT, searchCol),
            selection,
            selectionArgs,
            null, null,
            "${Constants.COL_SURA} ASC, ${Constants.COL_AYAH} ASC"
        ).use { c ->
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

        if (!tr.isActive && tr.id != info.activeTranslationForRead) {
            unloadTranslationDb(context, tr.dbFileName, deleteFile = true)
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
