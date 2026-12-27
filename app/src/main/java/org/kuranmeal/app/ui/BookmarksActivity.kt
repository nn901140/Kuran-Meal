package org.kuranmeal.app.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.BookmarkScreenBinding
import org.kuranmeal.app.ui.helper.AyahAdapter
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.utils.QuranSettings
import kotlinx.coroutines.launch

class BookmarksActivity : AppCompatActivity() {

    private lateinit var binding: BookmarkScreenBinding
    private lateinit var adapter: AyahAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = BookmarkScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        adapter = ListStyleHelper.initAyahListScreen(
            this,
            binding.root,
            binding.bookmarkVersesListView
        ) { loadBookmarks() }
    }

    override fun onResume() {
        super.onResume()
        ListStyleHelper.setupStyledRecyclerView(
            this,
            binding.bookmarkVersesListView,
            binding.linearLayoutBookmarkScreen
        )
        binding.tvBookmarksEmpty.setTextColor(QuranSettings.getTextColor(this))
        loadBookmarks()
    }

    private fun loadBookmarks() {
        lifecycleScope.launch {
            val suraNames = resources.getStringArray(R.array.sura_names)
            val translationsById = QuranDatabaseManager.getAllTranslations(this@BookmarksActivity)
                .associateBy { it.id }
            val bookmarks = QuranDatabaseManager.getBookmarks(this@BookmarksActivity)
            val rows = bookmarks.map { b ->
                val suraName = suraNames.getOrElse(b.suraNo - 1) { "" }
                val dbFileName = translationsById[b.translatorId]?.dbFileName
                AyahRow(
                    title = "${b.suraNo}:${b.verseNo} $suraName / ${b.translator}",
                    text = b.text,
                    isArabic = dbFileName == Constants.ARABIC_ORIGINAL_DB_NAME,
                    suraNo = b.suraNo,
                    verseNo = b.verseNo,
                    isTransliteration = dbFileName == Constants.TURKISH_TRANSLITERATION_DB_NAME,
                    isEnglishWordByWord = dbFileName == Constants.ENGLISH_WORDBYWORD_TRANSLATION_DB_NAME,
                    isTurkishWordByWord = dbFileName == Constants.TURKISH_WORDBYWORD_TRANSLATION_DB_NAME,
                    viewMode = Constants.BOOKMARK_VIEW_MODE,
                    translatorId = b.translatorId,
                    translator = b.translator,
                    language = b.language
                )
            }
            binding.tvBookmarksEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
            adapter.submitList(rows)
        }
    }
}
