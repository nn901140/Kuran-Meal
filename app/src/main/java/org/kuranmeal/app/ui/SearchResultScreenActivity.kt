package org.kuranmeal.app.ui

import android.os.Bundle
import android.content.Intent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.util.Log
import android.util.TypedValue
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.data.TranslationDO
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.SearchScreenBinding
import org.kuranmeal.app.ui.helper.AyahAdapter
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.utils.QuranPageNavigation
import org.kuranmeal.app.utils.QuranSettings

class SearchResultScreenActivity : AppCompatActivity() {

    private lateinit var binding: SearchScreenBinding
    private lateinit var adapter: AyahAdapter
    private var queryText: String = ""
    private var searchedSura: Int = 0
    private var searchedTranslatorId: Int = 0
    private var searchType: Constants.SearchTypes = Constants.SearchTypes.EXACT_PHRASE
    private var correctedQuery: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = SearchScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        queryText = savedInstanceState?.getString(QuranPageNavigation.EXTRA_SEARCH_WORD)
            ?: intent.getStringExtra(QuranPageNavigation.EXTRA_SEARCH_WORD)
            .orEmpty()
        searchedSura = savedInstanceState?.getInt(QuranPageNavigation.EXTRA_SEARCH_SURA)
            ?: intent.getIntExtra(QuranPageNavigation.EXTRA_SEARCH_SURA, 0)
        searchedTranslatorId = savedInstanceState?.getInt(QuranPageNavigation.EXTRA_SEARCH_TRANSLATOR_ID)
            ?: intent.getIntExtra(QuranPageNavigation.EXTRA_SEARCH_TRANSLATOR_ID, 0)
        val typeName = savedInstanceState?.getString(QuranPageNavigation.EXTRA_SEARCH_TYPE)
            ?: intent.getStringExtra(QuranPageNavigation.EXTRA_SEARCH_TYPE)
        searchType = typeName?.let { runCatching { Constants.SearchTypes.valueOf(it) }.getOrNull() }
            ?: Constants.SearchTypes.EXACT_PHRASE
        correctedQuery = savedInstanceState?.getString(STATE_CORRECTED_QUERY)

        adapter = ListStyleHelper.initAyahListScreen(
            this,
            binding.root,
            binding.searchResultslistView,
            binding.linearLayoutSearchResultScreen,
            searchType = searchType,
            searchedWord = correctedQuery ?: queryText
        )

        performSearch()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(QuranPageNavigation.EXTRA_SEARCH_WORD, queryText)
        outState.putInt(QuranPageNavigation.EXTRA_SEARCH_SURA, searchedSura)
        outState.putInt(QuranPageNavigation.EXTRA_SEARCH_TRANSLATOR_ID, searchedTranslatorId)
        outState.putString(QuranPageNavigation.EXTRA_SEARCH_TYPE, searchType.name)
        outState.putString(STATE_CORRECTED_QUERY, correctedQuery)
    }

    private fun performSearch() {
        val textSize = QuranSettings.getTranslationTextSize(applicationContext).toFloat()
        val textColor = QuranSettings.getTextColor(this)
        binding.tvSearchResultSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, (textSize - 3f).coerceAtLeast(11f))
        binding.tvSearchResultSummary.setTextColor(textColor)
        binding.tvSearchResultSummary.text = getString(R.string.msg_searching)
        binding.vwSeparatorLineSearch.setBackgroundColor(textColor)
        binding.searchProgressBar.visibility = View.VISIBLE

        lifecycleScope.launch { runSearch() }
    }

    private suspend fun runSearch() {
        try {
            val tr = QuranDatabaseManager.getTranslationById(this, searchedTranslatorId)
            if (tr == null) {
                showSearchLoadFailure()
                return
            }
            val result = queryWithAutocorrection(tr)
            if (result.correctedQuery != null && result.rows.isNotEmpty()) {
                correctedQuery = result.correctedQuery
                adapter.updateSearchQuery(result.correctedQuery)
                setResult(
                    RESULT_OK,
                    Intent().putExtra(QuranPageNavigation.EXTRA_CORRECTED_QUERY, result.correctedQuery)
                )
            }
            showSearchResults(result)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(TAG, "Could not load search results", error)
            binding.searchProgressBar.visibility = View.GONE
            binding.tvSearchResultSummary.text = getString(R.string.msg_data_load_failed)
        }
    }

    private data class SearchOutcome(
        val rows: List<AyahRow>,
        val displayQuery: String,
        val correctedQuery: String?
    )

    private suspend fun queryWithAutocorrection(
        translation: TranslationDO
    ): SearchOutcome {
        try {
            val suraNames = resources.getStringArray(R.array.sura_names)
            val initialQuery = correctedQuery ?: queryText
            val initialRows = QuranDatabaseManager.searchWord(
                context = this,
                tr = translation,
                rawQuery = initialQuery,
                suraNumber = searchedSura,
                searchType = searchType,
                suraNames = suraNames
            )
            if (initialRows.isNotEmpty() || correctedQuery != null) {
                return SearchOutcome(initialRows, initialQuery, correctedQuery)
            }

            val correction = QuranDatabaseManager.autoCorrectSearchQuery(this, translation, queryText)
            if (correction.equals(queryText, ignoreCase = true)) {
                return SearchOutcome(initialRows, initialQuery, null)
            }
            val correctedRows = QuranDatabaseManager.searchWord(
                context = this,
                tr = translation,
                rawQuery = correction,
                suraNumber = searchedSura,
                searchType = searchType,
                suraNames = suraNames
            )
            return if (correctedRows.isNotEmpty()) {
                SearchOutcome(correctedRows, initialQuery, correction)
            } else {
                SearchOutcome(initialRows, initialQuery, null)
            }
        } finally {
            withContext(NonCancellable) {
                QuranDatabaseManager.releaseUnusedTranslation(applicationContext, translation)
            }
        }
    }

    private fun showSearchResults(result: SearchOutcome) {
        binding.searchProgressBar.visibility = View.GONE
        binding.tvSearchResultSummary.text = getString(
            R.string.string_search_result,
            result.rows.size,
            result.displayQuery
        )
        val correction = result.correctedQuery
        if (result.rows.isNotEmpty() && correction != null) {
            binding.tvCorrectedQuery.text = buildCorrectionMessage(queryText, correction)
            binding.tvCorrectedQuery.visibility = View.VISIBLE
        } else {
            binding.tvCorrectedQuery.visibility = View.GONE
        }
        adapter.submitList(result.rows)
    }

    private fun showSearchLoadFailure() {
        binding.searchProgressBar.visibility = View.GONE
        binding.tvSearchResultSummary.text = getString(R.string.msg_data_load_failed)
    }

    private fun buildCorrectionMessage(original: String, corrected: String): CharSequence {
        val message = getString(R.string.search_corrected_query, corrected)
        val result = SpannableString(message)
        val phraseStart = message.lastIndexOf(corrected)
        if (phraseStart < 0) return result
        val originalWords = Regex("\\p{L}{2,}").findAll(original).map { it.value }.toList()
        val correctedWords = Regex("\\p{L}{2,}").findAll(corrected).toList()
        correctedWords.forEachIndexed { index, match ->
            val old = originalWords.getOrNull(index)
            if (old != null && old.equals(match.value, ignoreCase = true)) return@forEachIndexed
            result.setSpan(
                StyleSpan(Typeface.BOLD),
                phraseStart + match.range.first,
                phraseStart + match.range.last + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return result
    }

    private companion object {
        const val TAG = "SearchResultScreen"
        const val STATE_CORRECTED_QUERY = "state_corrected_query"
    }
}
