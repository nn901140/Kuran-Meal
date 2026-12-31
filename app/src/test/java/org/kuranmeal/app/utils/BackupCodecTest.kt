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
            trOrder = listOf("ar_1", "ru_1", "az_1"),
            trSelected = listOf("ar_1", "ru_1", "az_1"),
            trRead = "ru_1",
            lastReadSura = 2,
            lastReadAyah = 86,
            lastReadViewMode = 1,
            bookmarks = listOf(BookmarkRef(2, 255, "ru_1"), BookmarkRef(2, 86, "az_1"))
        )

        val encoded = BackupCodec.encode(original, BackupExportOptions())
        assertEquals("v=2", encoded.first())
        val parsed = BackupCodec.decode(encoded.asSequence())

        assertEquals(0, parsed.skippedEntries)
        assertEquals(original, parsed.data)
    }

    @Test
    fun decode_skipsInvalidValuesAndAppliesValidOnes() {
        val lines = listOf(
            "v=2",
            "lang=xx",
            "ui=dark",
            "color=99",
            "trSize=22",
            "lr=999:1:1",
            "b=2:255@ru_1",
            "b=1:999@ru_1",
            "b=2:255@INVALID!",
            "unknown=123"
        )
        val parsed = BackupCodec.decode(lines.asSequence())
        assertEquals("dark", parsed.data.uiTheme)
        assertEquals(22, parsed.data.trSize)
        assertNull(parsed.data.lang)
        assertNull(parsed.data.colorStyle)
        assertNull(parsed.data.lastReadSura)
        assertEquals(listOf(BookmarkRef(2, 255, "ru_1")), parsed.data.bookmarks)
        assertEquals(6, parsed.skippedEntries)
    }

    @Test
    fun decode_preservesBookmarkOrderAcrossTranslatorsAndKeepsInputList() {
        val lines = listOf(
            "b=2:255@ru_1",
            "b=2:86@az_1",
            "b=1:1@ru_1",
            "b=2:255@ru_1"
        )
        val parsed = BackupCodec.decode(lines.asSequence())
        assertEquals(
            listOf(
                BookmarkRef(2, 255, "ru_1"),
                BookmarkRef(2, 86, "az_1"),
                BookmarkRef(1, 1, "ru_1"),
                BookmarkRef(2, 255, "ru_1")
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
            allRefs += BookmarkRef(sura, ayah, if (i % 2 == 0) "ru_1" else "az_1")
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
        assertEquals(6237, encoded.size) // v=2 + 6236 bookmarks
        val parsed = BackupCodec.decode(encoded.asSequence())
        assertEquals(6236, parsed.data.bookmarks.size)
        assertEquals(allRefs, parsed.data.bookmarks)
        assertEquals(0, parsed.skippedEntries)
    }

    @Test
    fun decode_stripsUtf8BomOnFirstLine() {
        val lines = listOf("\uFEFFv=2", "lang=de", "b=1:1@de_1")
        val parsed = BackupCodec.decode(lines.asSequence())
        assertEquals(3, parsed.validEntries)
        assertEquals(0, parsed.skippedEntries)
        assertEquals("de", parsed.data.lang)
        assertEquals(listOf(BookmarkRef(1, 1, "de_1")), parsed.data.bookmarks)
    }
}
