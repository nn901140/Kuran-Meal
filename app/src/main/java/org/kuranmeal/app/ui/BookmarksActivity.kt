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
import org.kuranmeal.app.ui.helper.VerseContextActions
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranSettings
import kotlinx.coroutines.launch

class BookmarksActivity : AppCompatActivity() {

    private lateinit var binding: BookmarkScreenBinding
    private lateinit var adapter: AyahAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = BookmarkScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(
            this,
            binding.root,
            scrollTarget = binding.bookmarkVersesListView
        )
        supportActionBar?.show()

        if (QuranInfo.suraNames == null) {
            QuranInfo.suraNames = resources.getStringArray(R.array.sura_names_tr)
        }

        val widthPx = resources.displayMetrics.widthPixels
        adapter = AyahAdapter(widthPx) { anchor, item, rawX, rawY ->
            VerseContextActions.showPopupMenu(this, anchor, item, rawX, rawY, lifecycleScope) {
                loadBookmarks()
            }
        }
        binding.bookmarkVersesListView.adapter = adapter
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
            val suraNames = QuranInfo.suraNames ?: resources.getStringArray(R.array.sura_names_tr)
            val bookmarks = QuranDatabaseManager.getBookmarks(this@BookmarksActivity)
            val rows = bookmarks.map { b ->
                val suraName = suraNames.getOrElse(b.suraNo - 1) { "" }
                AyahRow(
                    title = "${b.suraNo}:${b.verseNo} $suraName / ${b.translator}",
                    text = b.text,
                    isArabic = false,
                    suraNo = b.suraNo,
                    verseNo = b.verseNo,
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
