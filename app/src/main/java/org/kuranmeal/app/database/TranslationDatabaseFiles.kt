package org.kuranmeal.app.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/** Owns translation database files, archive extraction, and their verse indexes. */
internal object TranslationDatabaseFiles {

    private const val MEALS_ZIP_ASSET = "meals.zip"
    private const val PREFS_VERIFIED_DBS = "kuranmeal_verified_dbs"
    private const val KEY_VERIFIED_SET = "verified_db_names"
    private val extractionLocks = ConcurrentHashMap<String, Any>()
    private val prefsLock = Any()
    private val verifiedDbs = ConcurrentHashMap.newKeySet<String>()

    fun getDatabaseDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "kuranmeal/databases")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun isVerified(dbName: String): Boolean = verifiedDbs.contains(dbName)

    fun clearPersistedIndexes(context: Context) {
        verifiedDbs.clear()
        synchronized(prefsLock) {
            context.applicationContext.getSharedPreferences(PREFS_VERIFIED_DBS, Context.MODE_PRIVATE)
                .edit().remove(KEY_VERIFIED_SET).apply()
        }
    }

    fun onDatabaseClosed(context: Context?, dbName: String, deleteFile: Boolean) {
        verifiedDbs.remove(dbName)
        if (!deleteFile || context == null) return
        unmarkIndexPersisted(context, dbName)
        val lock = extractionLocks.getOrPut(dbName) { Any() }
        synchronized(lock) { deleteDbFiles(getDatabaseDir(context), dbName) }
    }

    fun prepareTranslationDb(context: Context, dbName: String) {
        if (verifiedDbs.contains(dbName)) return
        val dbDir = getDatabaseDir(context)
        val lock = extractionLocks.getOrPut(dbName) { Any() }
        synchronized(lock) {
            if (verifiedDbs.contains(dbName)) return
            val target = File(dbDir, dbName)
            if (target.exists() && target.length() > 0L) {
                if (!isIndexPersisted(context, dbName)) {
                    ensureVerseIndex(context, dbName)
                    markIndexPersisted(context, dbName)
                }
                verifiedDbs.add(dbName)
                return
            }
        }
        extractBatchFromZip(context, dbDir, setOf(dbName))
        val target = File(dbDir, dbName)
        if (!target.exists() || target.length() == 0L) {
            throw IllegalStateException("Database '$dbName' not found inside $MEALS_ZIP_ASSET")
        }
        verifiedDbs.add(dbName)
    }

    fun extractBatchFromZip(context: Context, dbNames: Set<String>) {
        extractBatchFromZip(context, getDatabaseDir(context), dbNames)
    }

    fun copyAssetIfMissing(context: Context, dbDir: File, assetName: String, overwrite: Boolean) {
        val target = File(dbDir, assetName)
        if (target.exists() && !overwrite && target.length() > 0L) return
        val tmpFile = File(dbDir, "$assetName.tmp")
        try {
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
                throw IOException("Failed to rename ${tmpFile.name} to ${target.name}")
            }
        } catch (e: IOException) {
            tmpFile.delete()
            throw e
        }
    }

    private fun extractBatchFromZip(context: Context, dbDir: File, dbNames: Set<String>) {
        val missing = mutableSetOf<String>()
        for (name in dbNames) {
            if (verifiedDbs.contains(name)) continue
            val lock = extractionLocks.getOrPut(name) { Any() }
            synchronized(lock) {
                if (verifiedDbs.contains(name)) return@synchronized
                val target = File(dbDir, name)
                if (target.exists() && target.length() > 0L) {
                    if (!isIndexPersisted(context, name)) {
                        ensureVerseIndex(context, name)
                        markIndexPersisted(context, name)
                    }
                    verifiedDbs.add(name)
                } else {
                    missing.add(name)
                }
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
                        val lock = extractionLocks.getOrPut(entryName) { Any() }
                        synchronized(lock) {
                            val target = File(dbDir, entryName)
                            if (!target.exists() || target.length() == 0L) {
                                val tmpFile = File(dbDir, "$entryName.tmp")
                                try {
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
                                        throw IOException("Failed to rename ${tmpFile.name} to ${target.name}")
                                    }
                                } catch (e: IOException) {
                                    tmpFile.delete()
                                    throw e
                                }
                                ensureVerseIndex(context, entryName)
                                markIndexPersisted(context, entryName)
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

    private fun isIndexPersisted(context: Context, dbName: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_VERIFIED_DBS, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_VERIFIED_SET, emptySet())?.contains(dbName) == true
    }

    private fun markIndexPersisted(context: Context, dbName: String) {
        synchronized(prefsLock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_VERIFIED_DBS, Context.MODE_PRIVATE)
            val current = prefs.getStringSet(KEY_VERIFIED_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
            if (current.add(dbName)) prefs.edit().putStringSet(KEY_VERIFIED_SET, current).apply()
        }
    }

    private fun unmarkIndexPersisted(context: Context, dbName: String) {
        synchronized(prefsLock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_VERIFIED_DBS, Context.MODE_PRIVATE)
            val current = prefs.getStringSet(KEY_VERIFIED_SET, emptySet()) ?: return
            if (dbName in current) {
                val updated = current.toMutableSet().apply { remove(dbName) }
                prefs.edit().putStringSet(KEY_VERIFIED_SET, updated).apply()
            }
        }
    }

    private fun ensureVerseIndex(context: Context, dbName: String) {
        val dbFile = File(getDatabaseDir(context), dbName)
        if (!dbFile.exists()) return
        var hasPkOrIndex = false
        val readDb = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        )
        try {
            readDb.rawQuery("PRAGMA index_list(verses)", null).use { cursor ->
                if (cursor.count > 0) hasPkOrIndex = true
            }
            if (!hasPkOrIndex) {
                readDb.rawQuery("PRAGMA table_info(verses)", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        if (cursor.getInt(5) > 0) {
                            hasPkOrIndex = true
                            break
                        }
                    }
                }
            }
        } finally {
            readDb.close()
        }
        if (!hasPkOrIndex) {
            val writeDb = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
            try {
                writeDb.execSQL("CREATE INDEX IF NOT EXISTS idx_verses_sura_ayah ON verses(sura, ayah)")
            } finally {
                writeDb.close()
            }
        }
    }

    private fun deleteDbFiles(dbDir: File, dbName: String) {
        listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
            val file = File(dbDir, "$dbName$suffix")
            if (file.exists()) file.delete()
        }
    }
}
