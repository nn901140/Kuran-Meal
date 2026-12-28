package org.kuranmeal.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.kuranmeal.app.common.Constants

class BackupCodecTest {

    @Test
    fun encodeAndDecode_roundTripsAllSections() {
        val original = BackupData(
            lang = "ru",
            uiTheme = "dark",
            ctxTheme = "light",
            colorStyle = 5,
            readMode = 1,
            suraOrder = 1,
            trSize = 18,
            trAuto = false,
            arSize = 20,
            arAuto = true,
            searchType = Constants.SearchTypes.ALL_WORDS,
            trOrder = listOf(4, 12, 7),
            trSelected = listOf(4, 12, 7),
            trRead = 4,
            lastReadSura = 2,
            lastReadAyah = 86,
            lastReadViewMode = 1,
            bookmarks = listOf(BookmarkRef(2, 255, 4), BookmarkRef(2, 86, 12))
        )

        val encoded = BackupCodec.encode(original, BackupExportOptions())
        val parsed = BackupCodec.decode(encoded.asSequence())

        assertEquals(0, parsed.skippedEntries)
        assertEquals(original, parsed.data)
    }

    @Test
    fun decode_skipsInvalidValuesAndAppliesValidOnes() {
        val lines = listOf(
            "v=1",
            "lang=xx",
            "ui=dark",
            "color=99",
            "trSize=22",
            "lr=999:1:1",
            "b=2:255@4",
            "b=1:999@4",
            "unknown=123"
        )
        val parsed = BackupCodec.decode(lines.asSequence())
        assertEquals("dark", parsed.data.uiTheme)
        assertEquals(22, parsed.data.trSize)
        assertNull(parsed.data.lang)
        assertNull(parsed.data.colorStyle)
        assertNull(parsed.data.lastReadSura)
        assertEquals(listOf(BookmarkRef(2, 255, 4)), parsed.data.bookmarks)
        assertEquals(5, parsed.skippedEntries)
    }

    @Test
    fun decode_preservesBookmarkOrderAcrossTranslatorsAndKeepsInputList() {
        val lines = listOf(
            "b=2:255@4",
            "b=2:86@12",
            "b=1:1@4",
            "b=2:255@4"
        )
        val parsed = BackupCodec.decode(lines.asSequence())
        assertEquals(
            listOf(
                BookmarkRef(2, 255, 4),
                BookmarkRef(2, 86, 12),
                BookmarkRef(1, 1, 4),
                BookmarkRef(2, 255, 4)
            ),
            parsed.data.bookmarks
        )
        assertNull(parsed.data.lang)
        assertNull(parsed.data.trSelected)
        assertNull(parsed.data.lastReadSura)
    }

    @Test
    fun decode_emptyFile_returnsZeroValidAndSkipped() {
        val parsed = BackupCodec.decode(emptySequence())
        assertEquals(0, parsed.validEntries)
        assertEquals(0, parsed.skippedEntries)
        assertEquals(emptyList<BookmarkRef>(), parsed.data.bookmarks)
    }

    @Test
    fun encodeAndDecode_handles6236BookmarksLoad() {
        val allRefs = ArrayList<BookmarkRef>(6236)
        var sura = 1
        var ayah = 1
        for (i in 0 until 6236) {
            allRefs += BookmarkRef(sura, ayah, if (i % 2 == 0) 4 else 12)
            ayah++
            if (ayah > QuranInfo.getNumAyahs(sura)) {
                sura++
                ayah = 1
                if (sura > 114) break
            }
        }
        val data = BackupData(bookmarks = allRefs)
        val encoded = BackupCodec.encode(
            data,
            BackupExportOptions(
                includeUi = false,
                includeTranslations = false,
                includeLastRead = false,
                includeBookmarks = true
            )
        )
        assertEquals(6237, encoded.size) // v=1 + 6236 bookmarks
        val parsed = BackupCodec.decode(encoded.asSequence())
        assertEquals(6236, parsed.data.bookmarks.size)
        assertEquals(allRefs, parsed.data.bookmarks)
        assertEquals(0, parsed.skippedEntries)
    }

    @Test
    fun decode_stripsUtf8BomOnFirstLine() {
        val lines = listOf("\uFEFFv=1", "lang=de", "b=1:1@4")
        val parsed = BackupCodec.decode(lines.asSequence())
        assertEquals(3, parsed.validEntries)
        assertEquals(0, parsed.skippedEntries)
        assertEquals("de", parsed.data.lang)
        assertEquals(listOf(BookmarkRef(1, 1, 4)), parsed.data.bookmarks)
    }
}
