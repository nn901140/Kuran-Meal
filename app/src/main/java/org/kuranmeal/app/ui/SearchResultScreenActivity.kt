package org.kuranmeal.app.ui

import android.os.Bundle
import android.util.TypedValue
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.R
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.SearchScreenBinding
import org.kuranmeal.app.ui.helper.AyahAdapter
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.ui.helper.VerseContextActions
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranSettings
import kotlinx.coroutines.launch

class SearchResultScreenActivity : AppCompatActivity() {

    private lateinit var binding: SearchScreenBinding
    private lateinit var adapter: AyahAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = SearchScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(
            this,
            binding.root,
            scrollTarget = binding.searchResultslistView
        )
        supportActionBar?.show()

        if (QuranInfo.suraNames == null) {
            QuranInfo.suraNames = resources.getStringArray(R.array.sura_names_tr)
        }

        val widthPx = resources.displayMetrics.widthPixels
        adapter = AyahAdapter(widthPx) { anchor, item, rawX, rawY ->
            VerseContextActions.showPopupMenu(this, anchor, item, rawX, rawY, lifecycleScope)
        }
        binding.searchResultslistView.adapter = adapter
        ListStyleHelper.setupStyledRecyclerView(
            this,
            binding.searchResultslistView,
            binding.linearLayoutSearchResultScreen
        )

        performSearch()
    }

    private fun performSearch() {
        val textSize = QuranSettings.getTranslationTextSize(applicationContext).toFloat()
        val textColor = QuranSettings.getTextColor(this)
        binding.tvSearchResultSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, (textSize - 3f).coerceAtLeast(11f))
        binding.tvSearchResultSummary.setTextColor(textColor)
        binding.tvSearchResultSummary.text = getString(R.string.msg_searching)
        binding.vwSeparatorLineSearch.setBackgroundColor(textColor)
        binding.searchProgressBar.visibility = View.VISIBLE

        lifecycleScope.launch {
            val tr = QuranDatabaseManager.getTranslationById(
                this@SearchResultScreenActivity,
                QuranInfo.searchedTranslatorId
            )
            if (tr == null) {
                binding.searchProgressBar.visibility = View.GONE
                return@launch
            }
            val suraNames = QuranInfo.suraNames ?: resources.getStringArray(R.array.sura_names_tr)
            val rows = QuranDatabaseManager.searchWord(
                context = this@SearchResultScreenActivity,
                tr = tr,
                rawQuery = QuranInfo.searchedWord,
                suraNumber = QuranInfo.searchedSura,
                searchType = QuranInfo.searchType,
                suraNames = suraNames
            )
            binding.searchProgressBar.visibility = View.GONE
            binding.tvSearchResultSummary.text =
                "${rows.size} ${getString(R.string.string_search_result)} '${QuranInfo.searchedWord}' :"
            adapter.submitList(rows)
        }
    }
}
