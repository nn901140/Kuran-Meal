package org.kuranmeal.app.database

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
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object QuranDatabaseManager {

    private const val TAG = "QuranDatabaseManager"
    private const val INDEX_TOPIC_TRANSLATIONS_ASSET = "thematic_index_titles.json"

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initMutex = Mutex()
    private val settingsMutex = Mutex()
    private val pendingSettingsLock = Any()
    @Volatile
    private var pendingSettingsJob: Job? = null
    private val activeDbUses = ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
    private val pendingUnloads = ConcurrentHashMap.newKeySet<String>()
    private val dbLifecycleLocks = ConcurrentHashMap<String, Any>()
    private val dbPool = ConcurrentHashMap<String, SQLiteDatabase>()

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
    private val wordVocabCache = LruCache<Int, TranslationWordIndex>(4)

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
    private val localizedIndexCache = ConcurrentHashMap<String, List<PhraseDO>>()

    @Volatile
    private var cachedAsmaulHusna: List<PhraseDO>? = null

    private fun dbLockFor(dbName: String): Any = dbLifecycleLocks.getOrPut(dbName) { Any() }

    private inline fun <T> withDbInUse(dbName: String, block: () -> T): T {
        val lock = dbLockFor(dbName)
        val counter = activeDbUses.getOrPut(dbName) { java.util.concurrent.atomic.AtomicInteger(0) }
        synchronized(lock) {
            counter.incrementAndGet()
        }
        return try {
            block()
        } finally {
            val shouldClose = synchronized(lock) {
                val remaining = counter.decrementAndGet()
                remaining <= 0 && pendingUnloads.remove(dbName)
            }
            if (shouldClose) {
                closeAndOptionallyDelete(lastAppContext, dbName, deleteFile = true)
            }
        }
    }

    @Volatile
    private var lastAppContext: Context? = null

    @Volatile
    private var initPrewarmJob: kotlinx.coroutines.Job? = null

    private fun closeAndOptionallyDelete(context: Context?, dbName: String, deleteFile: Boolean) {
        synchronized(dbLockFor(dbName)) {
            if ((activeDbUses[dbName]?.get() ?: 0) > 0) {
                if (deleteFile) {
                    pendingUnloads.add(dbName)
                }
                return
            }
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
            TranslationDatabaseFiles.onDatabaseClosed(context, dbName, deleteFile)
        }
    }

    fun unloadTranslationDb(context: Context, dbName: String, deleteFile: Boolean = true) {
        val appCtx = context.applicationContext
        lastAppContext = appCtx
        synchronized(dbLockFor(dbName)) {
            val inUse = activeDbUses[dbName]?.get() ?: 0
            if (inUse > 0) {
                if (deleteFile) {
                    pendingUnloads.add(dbName)
                }
            } else {
                pendingUnloads.remove(dbName)
                closeAndOptionallyDelete(appCtx, dbName, deleteFile)
            }
        }
    }

    private fun openDb(context: Context, dbName: String, readOnly: Boolean): SQLiteDatabase {
        val key = "$dbName:$readOnly"
        val isTranslationDb = dbName != Constants.INFO_DB_NAME && dbName != Constants.BOOKMARK_DB_NAME
        if (!isTranslationDb) {
            dbPool[key]?.let { existing ->
                if (existing.isOpen) return existing
            }
            return openDbLocked(context, dbName, key, readOnly)
        }

        synchronized(dbLockFor(dbName)) {
            dbPool[key]?.let { existing ->
                if (existing.isOpen) return existing
            }
            TranslationDatabaseFiles.prepareTranslationDb(context, dbName)
            return openDbLocked(context, dbName, key, readOnly)
        }
    }

    private fun openDbLocked(
        context: Context,
        dbName: String,
        key: String,
        readOnly: Boolean
    ): SQLiteDatabase {
        synchronized(dbPool) {
            dbPool[key]?.let { existing ->
                if (existing.isOpen) return existing
            }
            val dbFile = File(TranslationDatabaseFiles.getDatabaseDir(context), dbName)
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

    suspend fun ensureInitialized(context: Context) {
        val appCtx = context.applicationContext
        lastAppContext = appCtx
        if (initialized) return
        initMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                val dbDir = TranslationDatabaseFiles.getDatabaseDir(appCtx)
                TranslationDatabaseFiles.copyAssetIfMissing(appCtx, dbDir, Constants.INFO_DB_NAME, overwrite = false)
                TranslationDatabaseFiles.copyAssetIfMissing(appCtx, dbDir, Constants.BOOKMARK_DB_NAME, overwrite = false)

                var info = getInfoRowSync(appCtx)
                if (info.firstDbCheck != Constants.DB_FILE_VERSION) {
                    val savedSura = info.lastReadPointSura.takeIf { it in 1..Constants.SURAS_COUNT }
                    val savedVerse = if (savedSura != null && info.lastReadPointVerse in 1..org.kuranmeal.app.utils.QuranInfo.getNumAyahs(savedSura)) {
                        info.lastReadPointVerse
                    } else null
                    val savedViewMode = info.lastReadPointViewMode.takeIf {
                        it == Constants.COMPARE_VIEW_MODE || it == Constants.READ_VIEW_MODE
                    }

                    var savedReadCode: String? = null
                    var savedActiveCodes: Set<String> = emptySet()
                    try {
                        val oldTranslations = getAllTranslationsSync(appCtx)
                        savedReadCode = oldTranslations
                            .firstOrNull { it.id == info.activeTranslationForRead }
                            ?.code
                            ?.takeIf { it.isNotEmpty() }
                        savedActiveCodes = oldTranslations
                            .filter { it.isActive && it.code.isNotEmpty() }
                            .map { it.code }
                            .toSet()
                    } catch (_: Exception) {
                    }

                    closeInfoPoolEntry()
                    dbDir.listFiles { file ->
                        file.isFile && file.name.startsWith("meal_") && file.name.endsWith(".db") && file.name != Constants.INFO_DB_NAME
                    }?.forEach { file ->
                        unloadTranslationDb(appCtx, file.name, deleteFile = true)
                    }

                    TranslationDatabaseFiles.copyAssetIfMissing(appCtx, dbDir, Constants.INFO_DB_NAME, overwrite = true)
                    cachedInfo = null
                    cachedTranslations = null
                    cachedTranslationsById = null
                    cachedIndex = null
                    localizedIndexCache.clear()
                    cachedAsmaulHusna = null
                    comparisonCache.evictAll()
                    wholeSuraCache.evictAll()
                    wordVocabCache.evictAll()
                    TranslationDatabaseFiles.clearPersistedIndexes(appCtx)
                    val newTranslations = getAllTranslationsSync(appCtx)
                    val restoredReadId = savedReadCode
                        ?.let { code -> newTranslations.firstOrNull { it.code == code }?.id }
                        ?: Constants.ACTIVE_TR_FOR_READ
                    if (savedActiveCodes.isNotEmpty() && newTranslations.any { it.code in savedActiveCodes }) {
                        val updatedTranslations = newTranslations.map { tr ->
                            tr.copy(isActive = tr.code in savedActiveCodes)
                        }
                        val db = openDb(appCtx, Constants.INFO_DB_NAME, readOnly = false)
                        QuranSettingsQueries.writeTranslationActivation(db, updatedTranslations)
                        cachedTranslations = null
                        cachedTranslationsById = null
                    }

                    val newInfo = getInfoRowSync(appCtx)
                    info = newInfo.copy(
                        firstDbCheck = Constants.DB_FILE_VERSION,
                        activeTranslationForRead = restoredReadId,
                        lastReadPointSura = savedSura ?: newInfo.lastReadPointSura,
                        lastReadPointVerse = savedVerse ?: newInfo.lastReadPointVerse,
                        lastReadPointViewMode = savedViewMode ?: newInfo.lastReadPointViewMode
                    )
                    updateInfoRowSync(appCtx, info)
                }

                val allTr = getAllTranslationsSync(appCtx)
                initialized = true

                val primaryTr = allTr.firstOrNull { it.id == info.activeTranslationForRead }
                val activeTrs = allTr.filter { it.isActive }
                val bgDbs = buildSet {
                    primaryTr?.dbFileName?.let { add(it) }
                    activeTrs.forEach { add(it.dbFileName) }
                }
                initPrewarmJob = applicationScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                    if (bgDbs.isNotEmpty()) {
                        runCatching { TranslationDatabaseFiles.extractBatchFromZip(appCtx, bgDbs) }
                            .onFailure { e ->
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                Log.e(TAG, "Failed to extract background DBs", e)
                            }
                    }
                    // Pre-open SQLite connections for all active translations + primary read DB
                    activeTrs.forEach { tr ->
                        if (this.coroutineContext[kotlinx.coroutines.Job]?.isActive != true) return@launch
                        runCatching { openDb(appCtx, tr.dbFileName, readOnly = true) }
                            .onFailure { e -> if (e is kotlinx.coroutines.CancellationException) throw e }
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
                initPrewarmJob?.start()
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
        return QuranSettingsQueries.readInfo(db).also { cachedInfo = it }
    }

    suspend fun updateInfoRow(context: Context, row: InfoDO) = withContext(Dispatchers.IO) {
        pendingSettingsJob?.join()
        ensureInitialized(context)
        settingsMutex.withLock {
            val current = getInfoRowSync(context)
            val merged = current.copy(
                lastReadPointSura = row.lastReadPointSura,
                lastReadPointVerse = row.lastReadPointVerse,
                lastReadPointViewMode = row.lastReadPointViewMode,
                firstDbCheck = row.firstDbCheck,
                activeTranslationForRead = current.activeTranslationForRead
            )
            updateInfoRowSync(context, merged)
        }
    }

    private fun updateInfoRowSync(context: Context, row: InfoDO) {
        val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
        QuranSettingsQueries.writeInfo(db, row)
        cachedInfo = row.copy()
    }

    fun updateActiveTranslationForReadAsync(context: Context, translatorId: Int) {
        val appCtx = context.applicationContext
        lastAppContext = appCtx
        val prevTranslatorId = cachedInfo?.activeTranslationForRead
        cachedInfo = cachedInfo?.copy(activeTranslationForRead = translatorId)
        synchronized(pendingSettingsLock) {
            val prevJob = pendingSettingsJob
            pendingSettingsJob = applicationScope.launch {
                prevJob?.join()
                settingsMutex.withLock {
                    updateActiveTranslationForRead(appCtx, translatorId, prevTranslatorId)
                }
            }
        }
    }

    suspend fun updateActiveTranslationForRead(
        context: Context,
        translatorId: Int,
        prevTranslatorIdOverride: Int? = null
    ) =
        withContext(Dispatchers.IO) {
            ensureInitialized(context)
            initPrewarmJob?.let { it.cancel(); it.join() }
            val prevInfo = getInfoRowSync(context)
            val oldTranslatorId = prevTranslatorIdOverride ?: prevInfo.activeTranslationForRead
            val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
            QuranSettingsQueries.writeActiveTranslation(db, translatorId)
            cachedInfo = prevInfo.copy(activeTranslationForRead = translatorId)

            if (oldTranslatorId != translatorId) {
                val all = getAllTranslationsSync(context)
                val oldTr = all.firstOrNull { it.id == oldTranslatorId }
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
        val result = QuranMetadataQueries.readTranslations(db)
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
        lastAppContext = appCtx
        val snapshot = translations.map { it.copy() }
        cachedTranslations = snapshot
        cachedTranslationsById = snapshot.associateBy { it.id }
        comparisonCache.evictAll()
        synchronized(pendingSettingsLock) {
            val prevJob = pendingSettingsJob
            pendingSettingsJob = applicationScope.launch {
                prevJob?.join()
                settingsMutex.withLock {
                    updateActiveTranslations(appCtx, snapshot)
                }
            }
        }
    }

    suspend fun updateActiveTranslations(context: Context, translations: List<TranslationDO>) =
        withContext(Dispatchers.IO) {
            ensureInitialized(context)
            initPrewarmJob?.let { it.cancel(); it.join() }
            val info = getInfoRowSync(context)
            val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
            QuranSettingsQueries.writeTranslationActivation(db, translations)
            cachedTranslations = null
            cachedTranslationsById = null
            comparisonCache.evictAll()

            val newlyActive = translations.filter { it.isActive }.map { it.dbFileName }.toSet()
            if (newlyActive.isNotEmpty()) {
                TranslationDatabaseFiles.extractBatchFromZip(context, newlyActive)
            }
            for (tr in translations) {
                if (!tr.isActive && tr.id != info.activeTranslationForRead) {
                    unloadTranslationDb(context, tr.dbFileName, deleteFile = true)
                }
            }
        }

    suspend fun getIndex(context: Context): List<PhraseDO> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val source = cachedIndex ?: run {
            val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
            QuranMetadataQueries.readIndex(db).also { cachedIndex = it }
        }
        localizeIndexTopics(context, source)
    }

    private fun localizeIndexTopics(context: Context, topics: List<PhraseDO>): List<PhraseDO> {
        val language = context.resources.configuration.locales[0].language.lowercase(Locale.ROOT)
        if (language !in setOf("ru", "az", "en", "de")) return topics

        localizedIndexCache[language]?.let { return it }

        val root = context.assets.open(INDEX_TOPIC_TRANSLATIONS_ASSET).bufferedReader().use {
            org.json.JSONObject(it.readText())
        }
        val translatedTitles = root.optJSONObject(language) ?: return topics
        val localized = topics.map { topic ->
            val title = translatedTitles.optString(topic.id.toString(), topic.phrase)
            topic.copy(phrase = title)
        }
        val collator = Collator.getInstance(Locale.forLanguageTag(language))
        return localized
            .sortedWith { first, second -> collator.compare(first.phrase, second.phrase) }
            .also { localizedIndexCache[language] = it }
    }

    suspend fun getAsmaulHusna(context: Context): List<PhraseDO> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        cachedAsmaulHusna?.let { return@withContext it }
        val db = openDb(context, Constants.INFO_DB_NAME, readOnly = false)
        val result = QuranMetadataQueries.readAsmaulHusna(db)
        cachedAsmaulHusna = result
        result
    }

    fun resolveLocaleForLanguage(language: String): Locale {
        val norm = language.trim().lowercase(Locale.ROOT)
        return when {
            norm.startsWith("türk") || norm.startsWith("turk") || norm == "tr" -> Locale.forLanguageTag("tr")
            norm.startsWith("azər") || norm.startsWith("azer") || norm == "az" -> Locale.forLanguageTag("az")
            norm.startsWith("рус") || norm.startsWith("rus") || norm == "ru" -> Locale.forLanguageTag("ru")
            norm.startsWith("eng") || norm.startsWith("ing") || norm == "en" -> Locale.ENGLISH
            norm.startsWith("deu") || norm.startsWith("ger") || norm.startsWith("alman") || norm.startsWith("немец") || norm == "de" -> Locale.GERMAN
            norm.startsWith("arab") || norm.startsWith("араб") || norm.startsWith("arap") || norm == "ar" -> Locale.forLanguageTag("ar")
            else -> Locale.ROOT
        }
    }

    private fun querySingleVerse(
        context: Context,
        tr: TranslationDO,
        sura: Int,
        ayah: Int
    ): String = withDbInUse(tr.dbFileName) {
        val db = openDb(context, tr.dbFileName, readOnly = true)
        db.query(
            Constants.TABLE_VERSES,
            arrayOf(Constants.COL_TEXT),
            "${Constants.COL_SURA} = ? AND ${Constants.COL_AYAH} = ?",
            arrayOf(sura.toString(), ayah.toString()),
            null, null, null
        ).use { c ->
            if (c.moveToFirst()) {
                return@withDbInUse c.getString(0) ?: ""
            }
        }
        ""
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
            .filterNot { TranslationDatabaseFiles.isVerified(it) }
            .toSet()
        if (unverifiedDbs.isNotEmpty()) {
            TranslationDatabaseFiles.extractBatchFromZip(context, unverifiedDbs)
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
        withDbInUse(tr.dbFileName) {
            val db = openDb(context, tr.dbFileName, readOnly = true)
            QuranVerseQueries.readSura(db, suraNumber).forEach { verse ->
                rows.add(
                    buildAyahRow(
                        tr = tr,
                        suraNo = suraNumber,
                        verseNo = verse.ayah,
                        title = "$suraNumber:${verse.ayah}",
                        text = verse.text,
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
        val result = mutableListOf<AyahRow>()
        val groups = versesSpec.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        withDbInUse(tr.dbFileName) {
            val db = openDb(context, tr.dbFileName, readOnly = true)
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
                QuranVerseQueries.readRange(db, sura, begin, end).forEach { verse ->
                    result.add(
                        buildAyahRow(
                            tr = tr,
                            suraNo = sura,
                            verseNo = verse.ayah,
                            title = "$sura:${verse.ayah} $suraName",
                            text = verse.text,
                            viewMode = viewMode
                        )
                    )
                }
            }
        }
        result
    }

    private fun unloadIfUnused(context: Context, tr: TranslationDO, deleteFile: Boolean) {
        val activeReadId = cachedInfo?.activeTranslationForRead ?: getInfoRowSync(context).activeTranslationForRead
        if (!tr.isActive && tr.id != activeReadId) {
            unloadTranslationDb(context, tr.dbFileName, deleteFile = deleteFile)
        }
    }

    suspend fun releaseUnusedTranslation(context: Context, tr: TranslationDO) = withContext(Dispatchers.IO) {
        if (!initialized) return@withContext
        unloadIfUnused(context, tr, deleteFile = true)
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

        try {
            withDbInUse(tr.dbFileName) {
                val db = openDb(context, tr.dbFileName, readOnly = true)
                TranslationSearchQuery.findMatches(db, tr, trimmed, suraNumber, searchType)
                    .map { match ->
                        val suraName = suraNames.getOrElse(match.sura - 1) { "" }
                        buildAyahRow(
                            tr = tr,
                            suraNo = match.sura,
                            verseNo = match.ayah,
                            title = "${match.sura}:${match.ayah} $suraName",
                            text = match.text,
                            viewMode = Constants.SEARCH_VIEW_MODE,
                            searchWord = trimmed
                        )
                    }
            }
        } finally {
            unloadIfUnused(context, tr, deleteFile = false)
        }
    }

    suspend fun autoCorrectSearchQuery(
        context: Context,
        tr: TranslationDO,
        rawQuery: String
    ): String = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        if (rawQuery.isBlank()) return@withContext rawQuery
        val locale = resolveLocaleForLanguage(tr.language)
        try {
            val index = getOrBuildWordIndex(context, tr, locale)
            TranslationAutoCorrector.correctQuery(rawQuery, locale, index)
        } finally {
            unloadIfUnused(context, tr, deleteFile = false)
        }
    }

    private fun getOrBuildWordIndex(context: Context, tr: TranslationDO, locale: Locale): TranslationWordIndex {
        val cacheKey = tr.id
        wordVocabCache.get(cacheKey)?.let { return it }

        val words = withDbInUse(tr.dbFileName) {
            val db = openDb(context, tr.dbFileName, readOnly = true)
            val searchColumn = if (tr.dbFileName == Constants.TURKISH_TRANSLITERATION_DB_NAME) {
                Constants.COL_TEXT_TRANSLITERATION
            } else {
                Constants.COL_TEXT
            }
            QuranVerseQueries.readVocabulary(db, locale, searchColumn)
        }
        wordVocabCache.put(cacheKey, words)
        return words
    }

    suspend fun getBookmarks(context: Context): List<BookmarkDO> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        BookmarkQueries.readAll(openDb(context, Constants.BOOKMARK_DB_NAME, readOnly = false))
    }

    suspend fun insertBookmark(context: Context, row: AyahRow) = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val db = openDb(context, Constants.BOOKMARK_DB_NAME, readOnly = false)
        BookmarkQueries.insertIfMissing(db, row)
    }

    suspend fun insertBookmarks(
        context: Context,
        rows: List<AyahRow>,
        replaceExisting: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val db = openDb(context, Constants.BOOKMARK_DB_NAME, readOnly = false)
        BookmarkQueries.insertAllIfMissing(db, rows, replaceExisting)
    }

    suspend fun removeBookmark(context: Context, row: AyahRow) = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        val db = openDb(context, Constants.BOOKMARK_DB_NAME, readOnly = false)
        BookmarkQueries.remove(db, row)
    }
}
