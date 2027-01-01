package org.kuranmeal.app.utils

import android.content.Context
import android.net.Uri
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.database.QuranDatabaseManager
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.CodingErrorAction

data class ExportSummary(val lineCount: Int)

data class ImportSummary(
    val appliedCount: Int,
    val skippedCount: Int,
    val appliedLang: String?,
    val appliedUiTheme: String?
)

object BackupManager {

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        options: BackupExportOptions,
        onProgress: suspend (current: Int, total: Int) -> Unit
    ): ExportSummary = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val info = if (options.includeLastRead || options.includeTranslations) {
            QuranDatabaseManager.getInfoRow(appCtx)
        } else {
            null
        }
        val translations = if (options.includeTranslations || options.includeBookmarks) {
            QuranDatabaseManager.getAllTranslations(appCtx)
        } else {
            emptyList()
        }
        val codeById = translations.associate { it.id to it.code }
        val bookmarks = if (options.includeBookmarks) {
            QuranDatabaseManager.getBookmarks(appCtx).mapNotNull { b ->
                val code = codeById[b.translatorId]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                BookmarkRef(b.suraNo, b.verseNo, code)
            }
        } else {
            emptyList()
        }

        val data = BackupData(
            lang = if (options.includeUi) QuranSettings.getAppLanguage(appCtx) else null,
            uiTheme = if (options.includeUi) QuranSettings.getUiTheme(appCtx) else null,
            ctxTheme = if (options.includeUi) QuranSettings.getContextMenuTheme(appCtx) else null,
            colorStyle = if (options.includeUi) QuranSettings.getColorStyle(appCtx) else null,
            readMode = if (options.includeUi) QuranSettings.getReadMode(appCtx) else null,
            suraOrder = if (options.includeUi) QuranSettings.getSuraOrder(appCtx) else null,
            trSize = if (options.includeUi) QuranSettings.getRawTranslationTextSize(appCtx) else null,
            trAuto = if (options.includeUi) QuranSettings.isTranslationFontAdaptive(appCtx) else null,
            arSize = if (options.includeUi) QuranSettings.getRawArabicTextSize(appCtx) else null,
            arAuto = if (options.includeUi) QuranSettings.isArabicFontAdaptive(appCtx) else null,
            searchType = if (options.includeUi) QuranSettings.getSearchType(appCtx) else null,
            trOrder = if (options.includeTranslations) {
                QuranSettings.getCmpTranslationOrder(appCtx).mapNotNull { codeById[it]?.takeIf { c -> c.isNotEmpty() } }
            } else null,
            trSelected = if (options.includeTranslations) {
                translations.filter { it.isActive && it.code.isNotEmpty() }.map { it.code }
            } else null,
            trRead = if (options.includeTranslations) {
                info?.activeTranslationForRead?.let { codeById[it]?.takeIf { c -> c.isNotEmpty() } }
            } else null,
            lastReadSura = if (options.includeLastRead) info?.lastReadPointSura else null,
            lastReadAyah = if (options.includeLastRead) info?.lastReadPointVerse else null,
            lastReadViewMode = if (options.includeLastRead) info?.lastReadPointViewMode else null,
            bookmarks = bookmarks
        )

        val lines = BackupCodec.encode(data, options)
        val total = lines.size.coerceAtLeast(1)
        val outStream = runCatching { appCtx.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: appCtx.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Unable to open output stream")

        outStream.use { stream ->
            BufferedWriter(OutputStreamWriter(stream, Charsets.UTF_8)).use { writer ->
                for ((index, line) in lines.withIndex()) {
                    writer.write(line)
                    writer.newLine()
                    val step = index + 1
                    if (step % 25 == 0 || step == lines.size) {
                        onProgress(step, total)
                    }
                }
                writer.flush()
            }
        }
        ExportSummary(lines.size)
    }

    private const val MAX_IMPORT_BYTES = 2 * 1024 * 1024
    private const val MAX_IMPORT_LINES = 20_000

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        replaceBookmarks: Boolean = false,
        onProgress: suspend (current: Int, total: Int) -> Unit
    ): ImportSummary = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val rawLines = appCtx.contentResolver.openInputStream(uri)?.use { stream ->
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            BufferedReader(InputStreamReader(LimitedInputStream(stream, MAX_IMPORT_BYTES), decoder)).use { reader ->
                val list = ArrayList<String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.indexOf('\u0000') >= 0) {
                        throw IllegalArgumentException("Binary file is not supported")
                    }
                    if (list.size >= MAX_IMPORT_LINES) {
                        throw IllegalArgumentException("Backup file exceeds line limit")
                    }
                    list.add(line)
                }
                list
            }
        } ?: throw IllegalStateException("Unable to open input stream")

        val parsed = BackupCodec.decode(rawLines.asSequence())
        val data = parsed.data
        var applied = 0
        var skipped = parsed.skippedEntries

        val totalSteps = (if (data.bookmarks.isNotEmpty()) data.bookmarks.size else 1) + 3
        var currentStep = 0
        onProgress(currentStep, totalSteps)

        val prefs = PreferenceManager.getDefaultSharedPreferences(appCtx)
        val editor = prefs.edit()
        if (data.lang != null) {
            editor.putString(appCtx.getString(R.string.prefs_app_language), data.lang)
            applied++
        }
        if (data.uiTheme != null) {
            editor.putString("prefs_ui_theme_mode", data.uiTheme)
            applied++
        }
        if (data.ctxTheme != null) {
            editor.putString("prefs_context_menu_theme", data.ctxTheme)
            applied++
        }
        if (data.colorStyle != null) {
            editor.putString(appCtx.getString(R.string.prefs_color_style), data.colorStyle.toString())
            applied++
        }
        if (data.readMode != null) {
            editor.putString(appCtx.getString(R.string.prefs_read_mode), data.readMode.toString())
            applied++
        }
        if (data.suraOrder != null) {
            editor.putString(appCtx.getString(R.string.prefs_sura_order), data.suraOrder.toString())
            applied++
        }
        if (data.trSize != null) {
            editor.putString(appCtx.getString(R.string.prefs_translation_text_size), data.trSize.toString())
            applied++
        }
        if (data.trAuto != null) {
            editor.putBoolean("prefs_adaptive_translation_font", data.trAuto)
            applied++
        }
        if (data.arSize != null) {
            editor.putString(appCtx.getString(R.string.prefs_arabic_text_size), data.arSize.toString())
            applied++
        }
        if (data.arAuto != null) {
            editor.putBoolean("prefs_adaptive_arabic_font", data.arAuto)
            applied++
        }
        if (data.searchType != null) {
            editor.putString("prefs_search_type", data.searchType.name)
            applied++
        }
        withContext(NonCancellable) {
            editor.commit()
        }
        currentStep++
        onProgress(currentStep, totalSteps)

        if (data.trOrder != null || data.trSelected != null || data.trRead != null) {
            val allTranslations = QuranDatabaseManager.getAllTranslations(appCtx)
            val translationsByCode = allTranslations.filter { it.code.isNotEmpty() }.associateBy { it.code }

            if (data.trOrder != null) {
                val filteredOrder = data.trOrder.mapNotNull { translationsByCode[it]?.id }.distinct()
                if (filteredOrder.isNotEmpty() || data.trOrder.isEmpty()) {
                    QuranSettings.setCmpTranslationOrder(appCtx, filteredOrder, commit = true)
                    applied++
                } else {
                    skipped++
                }
            }

            if (data.trSelected != null) {
                val selectedSet = data.trSelected.mapNotNull { translationsByCode[it]?.id }.toSet()
                if (selectedSet.isNotEmpty()) {
                    val updated = allTranslations.map { tr -> tr.copy(isActive = tr.id in selectedSet) }
                    QuranDatabaseManager.updateActiveTranslations(appCtx, updated)
                    applied++
                } else {
                    skipped++
                }
            }
            if (data.trRead != null) {
                val readId = translationsByCode[data.trRead]?.id
                if (readId != null) {
                    QuranDatabaseManager.updateActiveTranslationForRead(appCtx, readId)
                    applied++
                } else {
                    skipped++
                }
            }
        }
        currentStep++
        onProgress(currentStep, totalSteps)

        if (data.lastReadSura != null && data.lastReadAyah != null && data.lastReadViewMode != null) {
            val currentInfo = QuranDatabaseManager.getInfoRow(appCtx)
            QuranDatabaseManager.updateInfoRow(
                appCtx,
                currentInfo.copy(
                    lastReadPointSura = data.lastReadSura,
                    lastReadPointVerse = data.lastReadAyah,
                    lastReadPointViewMode = data.lastReadViewMode
                )
            )
            applied++
        }
        currentStep++
        onProgress(currentStep, totalSteps)

        if (data.bookmarks.isNotEmpty()) {
            val translationsByCode = QuranDatabaseManager.getAllTranslations(appCtx)
                .filter { it.code.isNotEmpty() }
                .associateBy { it.code }
            val rowsByKey = HashMap<BookmarkRef, AyahRow>(data.bookmarks.size)
            val refsByTranslator = data.bookmarks.groupBy { it.translatorCode }
            val openedTranslations = mutableListOf<String>()

            try {
                val neededDbNames = refsByTranslator.keys
                    .mapNotNull { translationsByCode[it]?.dbFileName }
                    .toSet()
                if (neededDbNames.isNotEmpty()) {
                    org.kuranmeal.app.database.TranslationDatabaseFiles.extractBatchFromZip(appCtx, neededDbNames)
                }
                for ((trCode, refs) in refsByTranslator) {
                    val tr = translationsByCode[trCode]
                    if (tr == null) {
                        currentStep += refs.size
                        onProgress(currentStep.coerceAtMost(totalSteps), totalSteps)
                        continue
                    }
                    openedTranslations += trCode
                    for (batch in refs.chunked(50)) {
                        val spec = batch.asSequence()
                            .distinct()
                            .joinToString(",") { "${it.sura}:${it.ayah}" }
                        val loadedRows = QuranDatabaseManager.loadVersesFromSpec(
                            context = appCtx,
                            tr = tr,
                            versesSpec = spec,
                            suraNames = emptyArray(),
                            viewMode = Constants.BOOKMARK_VIEW_MODE
                        )
                        for (row in loadedRows) {
                            rowsByKey[BookmarkRef(row.suraNo, row.verseNo, trCode)] = row
                        }
                        currentStep += batch.size
                        onProgress(currentStep.coerceAtMost(totalSteps), totalSteps)
                    }
                }

                val orderedRows = ArrayList<AyahRow>(data.bookmarks.size)
                for (ref in data.bookmarks) {
                    val row = rowsByKey[ref]
                    if (row != null) {
                        orderedRows += row
                    } else {
                        skipped++
                    }
                }
                val inserted = QuranDatabaseManager.insertBookmarks(
                    appCtx,
                    orderedRows,
                    replaceExisting = replaceBookmarks && orderedRows.isNotEmpty()
                )
                applied += inserted
                skipped += (orderedRows.size - inserted)
            } finally {
                withContext(NonCancellable) {
                    for (trCode in openedTranslations) {
                        translationsByCode[trCode]?.let { QuranDatabaseManager.releaseUnusedTranslation(appCtx, it) }
                    }
                }
            }
        }

        ImportSummary(
            appliedCount = applied,
            skippedCount = skipped,
            appliedLang = data.lang,
            appliedUiTheme = data.uiTheme
        )
    }

    private class LimitedInputStream(
        input: InputStream,
        private val maxBytes: Int
    ) : FilterInputStream(input) {
        private var bytesRead = 0

        override fun read(): Int {
            val b = super.read()
            if (b != -1 && ++bytesRead > maxBytes) {
                throw IllegalArgumentException("Backup file exceeds byte limit")
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = super.read(b, off, len)
            if (count > 0) {
                bytesRead += count
                if (bytesRead > maxBytes) {
                    throw IllegalArgumentException("Backup file exceeds byte limit")
                }
            }
            return count
        }
    }
}
