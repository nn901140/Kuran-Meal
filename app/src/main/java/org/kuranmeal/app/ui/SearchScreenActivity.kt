package org.kuranmeal.app.ui

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.TranslationDO
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.SearchInputBinding
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranPageNavigation
import kotlinx.coroutines.launch

class SearchScreenActivity : AppCompatActivity() {

    private lateinit var binding: SearchInputBinding
    private var translationsList: List<TranslationDO> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = SearchInputBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(this, binding.root, applyIme = true)
        supportActionBar?.show()

        if (QuranInfo.suraNames == null) {
            QuranInfo.suraNames = resources.getStringArray(R.array.sura_names_tr)
        }

        binding.searchButton.setOnClickListener { triggerSearch() }
        binding.searchedWordsTextInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                triggerSearch()
                true
            } else {
                false
            }
        }

        lifecycleScope.launch {
            fillSuraAndTranslators()
        }
    }

    private suspend fun fillSuraAndTranslators() {
        val info = QuranDatabaseManager.getInfoRow(this)
        translationsList = QuranDatabaseManager.getAllTranslations(this)
        val activeTr = translationsList.firstOrNull { it.id == info.activeTranslationForRead }
            ?: translationsList.firstOrNull()

        val titles = translationsList.map { it.translationTitle }
        val trAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, titles)
        binding.spinnerSearchedTranslator.adapter = trAdapter
        if (activeTr != null) {
            val pos = trAdapter.getPosition(activeTr.translationTitle)
            if (pos >= 0) binding.spinnerSearchedTranslator.setSelection(pos)
        }

        val suraList = mutableListOf(getString(R.string.string_search_allSura))
        val suraNames = QuranInfo.suraNames ?: resources.getStringArray(R.array.sura_names_tr)
        suraList.addAll(suraNames.mapIndexed { index, name -> "${index + 1}. $name" })
        binding.spinnerSearchedSura.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, suraList)

        val searchTypes = listOf(
            getString(R.string.string_search_exactWord),
            getString(R.string.string_search_anyWords),
            getString(R.string.string_search_allWords)
        )
        binding.spinnerSearchType.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, searchTypes)
    }

    private fun triggerSearch() {
        val query = binding.searchedWordsTextInput.text.toString().trim()
        if (query.isEmpty()) {
            Toast.makeText(this, R.string.msg_enter_search_word, Toast.LENGTH_SHORT).show()
            return
        }
        if (translationsList.isEmpty()) return

        QuranInfo.searchedWord = query
        QuranInfo.searchedSura = binding.spinnerSearchedSura.selectedItemPosition
        val trIdx = binding.spinnerSearchedTranslator.selectedItemPosition
            .coerceIn(0, translationsList.lastIndex)
        QuranInfo.searchedTranslatorId = translationsList[trIdx].id
        val typeIdx = binding.spinnerSearchType.selectedItemPosition
            .coerceIn(0, Constants.SearchTypes.entries.lastIndex)
        QuranInfo.searchType = Constants.SearchTypes.entries[typeIdx]

        QuranPageNavigation.openSearchResultScreen(this)
    }
}
