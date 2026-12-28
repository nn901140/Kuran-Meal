package org.kuranmeal.app.database

import org.junit.Assert.assertEquals
import org.junit.Test
import org.kuranmeal.app.data.AyahRow

class BookmarkQueriesTest {

    private fun row(sura: Int, ayah: Int, trId: Int) = AyahRow(
        suraNo = sura,
        verseNo = ayah,
        translatorId = trId,
        text = "text $sura:$ayah@$trId"
    )

    @Test
    fun filterAndDeduplicateBookmarks_skipsExistingAndFileDuplicates() {
        val existing = hashSetOf("2:255@4")
        val input = listOf(
            row(2, 255, 4),
            row(1, 1, 4),
            row(2, 86, 12),
            row(1, 1, 4)
        )
        val filtered = BookmarkQueries.filterAndDeduplicateBookmarks(input, existing)
        assertEquals(listOf(row(1, 1, 4), row(2, 86, 12)), filtered)
    }

    @Test
    fun filterAndDeduplicateBookmarks_replaceMode_deduplicatesWithinFileAndPreservesOrder() {
        val existing = hashSetOf<String>()
        val input = listOf(
            row(2, 255, 50),
            row(1, 1, 4),
            row(2, 255, 50),
            row(3, 18, 12)
        )
        val filtered = BookmarkQueries.filterAndDeduplicateBookmarks(input, existing)
        assertEquals(listOf(row(2, 255, 50), row(1, 1, 4), row(3, 18, 12)), filtered)
    }
}
