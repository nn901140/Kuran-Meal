package org.kuranmeal.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.TranslationDO
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.SearchInputBinding
import org.kuranmeal.app.ui.helper.BaseThemedActivity
import org.kuranmeal.app.ui.helper.DropdownController
import org.kuranmeal.app.ui.helper.VoiceInputHelper
import org.kuranmeal.app.utils.QuranPageNavigation
import org.kuranmeal.app.utils.QuranSettings

class SearchScreenActivity : BaseThemedActivity() {

    private lateinit var binding: SearchInputBinding
    private var translationsList: List<TranslationDO> = emptyList()
    private lateinit var searchResultLauncher: ActivityResultLauncher<Intent>

    private lateinit var translatorDropdown: DropdownController
    private lateinit var suraDropdown: DropdownController
    private lateinit var typeDropdown: DropdownController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = SearchInputBinding.inflate(layoutInflater)
        setupThemedBackScreen(binding.root)
        searchResultLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val corrected = result.data?.getStringExtra(QuranPageNavigation.EXTRA_CORRECTED_QUERY)
            if (result.resultCode == RESULT_OK && !corrected.isNullOrBlank()) {
                binding.searchedWordsTextInput.setText(corrected)
                binding.searchedWordsTextInput.setSelection(corrected.length)
            }
        }

        translatorDropdown = DropdownController(this, binding.spinnerSearchedTranslator) {}
        suraDropdown = DropdownController(this, binding.spinnerSearchedSura) {}
        typeDropdown = DropdownController(this, binding.spinnerSearchType) { pos ->
            val selectedType = Constants.SearchTypes.entries
                .getOrElse(pos) { Constants.SearchTypes.ALL_WORDS }
            QuranSettings.setSearchType(this, selectedType)
        }

        VoiceInputHelper.bind(
            activity = this,
            button = binding.btnVoiceSearch,
            targetInput = binding.searchedWordsTextInput,
            languageTagProvider = {
                selectedTranslator()?.let {
                    QuranDatabaseManager.resolveLocaleForLanguage(it.language).toLanguageTag()
                }.orEmpty()
            }
        )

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

    override fun onDestroy() {
        translatorDropdown.dismiss()
        suraDropdown.dismiss()
        typeDropdown.dismiss()
        super.onDestroy()
    }

    private fun selectedTranslator(): TranslationDO? {
        if (translationsList.isEmpty()) return null
        val idx = translatorDropdown.getSelectedIndex().coerceIn(0, translationsList.lastIndex)
        return translationsList[idx]
    }

    private suspend fun fillSuraAndTranslators() {
        val info = QuranDatabaseManager.getInfoRow(this)
        translationsList = QuranDatabaseManager.getAllTranslations(this)
        val activeIdx = translationsList.indexOfFirst { it.id == info.activeTranslationForRead }
            .takeIf { it >= 0 } ?: 0
        translatorDropdown.setItems(translationsList.map { it.translationTitle }, activeIdx)

        val suraList = mutableListOf(getString(R.string.string_search_allSura))
        val suraNames = resources.getStringArray(R.array.sura_names_tr)
        suraList.addAll(suraNames.mapIndexed { index, name -> "${index + 1}. $name" })
        suraDropdown.setItems(suraList, 0)

        val searchTypes = listOf(
            getString(R.string.string_search_exactWord),
            getString(R.string.string_search_anyWords),
            getString(R.string.string_search_allWords)
        )
        val savedType = QuranSettings.getSearchType(this)
        val savedIdx = Constants.SearchTypes.entries.indexOf(savedType)
            .takeIf { it >= 0 } ?: Constants.SearchTypes.ALL_WORDS.ordinal
        typeDropdown.setItems(searchTypes, savedIdx)
    }

    private fun triggerSearch() {
        val query = binding.searchedWordsTextInput.text.toString().trim()
        if (query.isEmpty()) {
            Toast.makeText(this, R.string.msg_enter_search_word, Toast.LENGTH_SHORT).show()
            return
        }

        val tr = selectedTranslator()
        if (tr == null) {
            Toast.makeText(this, R.string.msg_searching, Toast.LENGTH_SHORT).show()
            return
        }
        val sura = suraDropdown.getSelectedIndex()
        val typeIdx = typeDropdown.getSelectedIndex().coerceIn(0, Constants.SearchTypes.entries.lastIndex)
        val searchType = Constants.SearchTypes.entries[typeIdx]
        val intent = Intent(this, SearchResultScreenActivity::class.java).apply {
            putExtra(QuranPageNavigation.EXTRA_SEARCH_WORD, query)
            putExtra(QuranPageNavigation.EXTRA_SEARCH_SURA, sura)
            putExtra(QuranPageNavigation.EXTRA_SEARCH_TRANSLATOR_ID, tr.id)
            putExtra(QuranPageNavigation.EXTRA_SEARCH_TYPE, searchType.name)
        }
        searchResultLauncher.launch(intent)
    }
}