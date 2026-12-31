package org.kuranmeal.app.utils

import org.kuranmeal.app.common.Constants

data class BackupExportOptions(
    val includeUi: Boolean = true,
    val includeTranslations: Boolean = true,
    val includeLastRead: Boolean = true,
    val includeBookmarks: Boolean = true
)

data class BookmarkRef(
    val sura: Int,
    val ayah: Int,
    val translatorCode: String
)

data class BackupData(
    val lang: String? = null,
    val uiTheme: String? = null,
    val ctxTheme: String? = null,
    val colorStyle: Int? = null,
    val readMode: Int? = null,
    val suraOrder: Int? = null,
    val trSize: Int? = null,
    val trAuto: Boolean? = null,
    val arSize: Int? = null,
    val arAuto: Boolean? = null,
    val searchType: Constants.SearchTypes? = null,
    val trOrder: List<String>? = null,
    val trSelected: List<String>? = null,
    val trRead: String? = null,
    val lastReadSura: Int? = null,
    val lastReadAyah: Int? = null,
    val lastReadViewMode: Int? = null,
    val bookmarks: List<BookmarkRef> = emptyList()
)

data class ParsedBackupResult(
    val data: BackupData,
    val validEntries: Int,
    val skippedEntries: Int
)

object BackupCodec {

    private val SUPPORTED_LANGS = setOf("system", "tr", "ru", "en", "az", "de")
    private val CODE_REGEX = Regex("^[a-z0-9_]+$")

    fun encode(data: BackupData, options: BackupExportOptions): List<String> {
        val lines = ArrayList<String>(32)
        lines += "v=2"
        if (options.includeUi) {
            data.lang?.let { lines += "lang=$it" }
            data.uiTheme?.let { lines += "ui=$it" }
            data.ctxTheme?.let { lines += "ctx=$it" }
            data.colorStyle?.let { lines += "color=$it" }
            data.readMode?.let { lines += "readMode=$it" }
            data.suraOrder?.let { lines += "suraOrder=$it" }
            data.trSize?.let { lines += "trSize=$it" }
            data.trAuto?.let { lines += "trAuto=${if (it) 1 else 0}" }
            data.arSize?.let { lines += "arSize=$it" }
            data.arAuto?.let { lines += "arAuto=${if (it) 1 else 0}" }
            data.searchType?.let { lines += "search=${it.name}" }
        }
        if (options.includeTranslations) {
            data.trOrder?.let { lines += "trOrder=${it.joinToString(",")}" }
            data.trSelected?.let { lines += "trSelected=${it.joinToString(",")}" }
            data.trRead?.let { lines += "trRead=$it" }
        }
        if (options.includeLastRead &&
            data.lastReadSura != null &&
            data.lastReadAyah != null &&
            data.lastReadViewMode != null
        ) {
            lines += "lr=${data.lastReadSura}:${data.lastReadAyah}:${data.lastReadViewMode}"
        }
        if (options.includeBookmarks) {
            for (b in data.bookmarks) {
                lines += "b=${b.sura}:${b.ayah}@${b.translatorCode}"
            }
        }
        return lines
    }

    fun decode(lines: Sequence<String>): ParsedBackupResult {
        var lang: String? = null
        var uiTheme: String? = null
        var ctxTheme: String? = null
        var colorStyle: Int? = null
        var readMode: Int? = null
        var suraOrder: Int? = null
        var trSize: Int? = null
        var trAuto: Boolean? = null
        var arSize: Int? = null
        var arAuto: Boolean? = null
        var searchType: Constants.SearchTypes? = null
        var trOrder: List<String>? = null
        var trSelected: List<String>? = null
        var trRead: String? = null
        var lastReadSura: Int? = null
        var lastReadAyah: Int? = null
        var lastReadViewMode: Int? = null
        val bookmarks = mutableListOf<BookmarkRef>()

        var valid = 0
        var skipped = 0

        var isFirstLine = true
        for (rawLine in lines) {
            val cleaned = if (isFirstLine) {
                isFirstLine = false
                rawLine.removePrefix("\uFEFF")
            } else {
                rawLine
            }
            val line = cleaned.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) {
                skipped++
                continue
            }
            val key = line.substring(0, eqIdx).trim()
            val value = line.substring(eqIdx + 1).trim()

            when (key) {
                "v" -> {
                    if (value == "2") {
                        valid++
                    } else {
                        throw IllegalArgumentException("Unsupported backup version: $value")
                    }
                }
                "lang" -> if (value in SUPPORTED_LANGS) {
                    lang = value; valid++
                } else skipped++
                "ui" -> if (value == "light" || value == "dark") {
                    uiTheme = value; valid++
                } else skipped++
                "ctx" -> if (value == "light" || value == "dark") {
                    ctxTheme = value; valid++
                } else skipped++
                "color" -> {
                    val v = value.toIntOrNull()
                    if (v != null && v in 1..7) {
                        colorStyle = v; valid++
                    } else skipped++
                }
                "readMode" -> {
                    val v = value.toIntOrNull()
                    if (v == Constants.COMPARE_VIEW_MODE || v == Constants.READ_VIEW_MODE) {
                        readMode = v; valid++
                    } else skipped++
                }
                "suraOrder" -> {
                    val v = value.toIntOrNull()
                    if (v != null && v in 1..3) {
                        suraOrder = v; valid++
                    } else skipped++
                }
                "trSize" -> {
                    val v = value.toIntOrNull()
                    if (v != null && v in Constants.MIN_TEXT_SIZE..Constants.MAX_TEXT_SIZE) {
                        trSize = v; valid++
                    } else skipped++
                }
                "trAuto" -> when (value) {
                    "0" -> { trAuto = false; valid++ }
                    "1" -> { trAuto = true; valid++ }
                    else -> skipped++
                }
                "arSize" -> {
                    val v = value.toIntOrNull()
                    if (v != null && v in Constants.MIN_TEXT_SIZE..Constants.MAX_TEXT_SIZE) {
                        arSize = v; valid++
                    } else skipped++
                }
                "arAuto" -> when (value) {
                    "0" -> { arAuto = false; valid++ }
                    "1" -> { arAuto = true; valid++ }
                    else -> skipped++
                }
                "search" -> {
                    val parsed = runCatching { Constants.SearchTypes.valueOf(value) }.getOrNull()
                    if (parsed != null) {
                        searchType = parsed; valid++
                    } else skipped++
                }
                "trOrder" -> {
                    val parsed = parseCodeList(value)
                    if (parsed != null) {
                        trOrder = parsed; valid++
                    } else skipped++
                }
                "trSelected" -> {
                    val parsed = parseCodeList(value)
                    if (parsed != null) {
                        trSelected = parsed; valid++
                    } else skipped++
                }
                "trRead" -> {
                    if (CODE_REGEX.matches(value)) {
                        trRead = value; valid++
                    } else skipped++
                }
                "lr" -> {
                    val parts = value.split(":")
                    val s = parts.getOrNull(0)?.toIntOrNull()
                    val a = parts.getOrNull(1)?.toIntOrNull()
                    val m = parts.getOrNull(2)?.toIntOrNull()
                    if (parts.size == 3 &&
                        s != null && s in 1..Constants.SURAS_COUNT &&
                        a != null && a in 1..QuranInfo.getNumAyahs(s) &&
                        (m == Constants.COMPARE_VIEW_MODE || m == Constants.READ_VIEW_MODE)
                    ) {
                        lastReadSura = s
                        lastReadAyah = a
                        lastReadViewMode = m
                        valid++
                    } else {
                        skipped++
                    }
                }
                "b" -> {
                    val atIdx = value.indexOf('@')
                    val refPart = if (atIdx > 0) value.substring(0, atIdx) else ""
                    val trCode = if (atIdx > 0) value.substring(atIdx + 1).trim() else ""
                    val refParts = refPart.split(":")
                    val s = refParts.getOrNull(0)?.toIntOrNull()
                    val a = refParts.getOrNull(1)?.toIntOrNull()
                    if (refParts.size == 2 &&
                        s != null && s in 1..Constants.SURAS_COUNT &&
                        a != null && a in 1..QuranInfo.getNumAyahs(s) &&
                        CODE_REGEX.matches(trCode)
                    ) {
                        bookmarks += BookmarkRef(s, a, trCode)
                        valid++
                    } else {
                        skipped++
                    }
                }
                else -> skipped++
            }
        }

        return ParsedBackupResult(
            data = BackupData(
                lang = lang,
                uiTheme = uiTheme,
                ctxTheme = ctxTheme,
                colorStyle = colorStyle,
                readMode = readMode,
                suraOrder = suraOrder,
                trSize = trSize,
                trAuto = trAuto,
                arSize = arSize,
                arAuto = arAuto,
                searchType = searchType,
                trOrder = trOrder,
                trSelected = trSelected,
                trRead = trRead,
                lastReadSura = lastReadSura,
                lastReadAyah = lastReadAyah,
                lastReadViewMode = lastReadViewMode,
                bookmarks = bookmarks
            ),
            validEntries = valid,
            skippedEntries = skipped
        )
    }

    private fun parseCodeList(value: String): List<String>? {
        if (value.isEmpty()) return emptyList()
        val result = ArrayList<String>()
        for (part in value.split(",")) {
            val code = part.trim().lowercase(java.util.Locale.ROOT)
            if (code.isEmpty()) continue
            if (!CODE_REGEX.matches(code)) return null
            result += code
        }
        return result
    }
}
