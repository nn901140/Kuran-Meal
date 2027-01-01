package org.kuranmeal.app.ui

import android.content.res.Configuration
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.databinding.GotoScreenBinding
import org.kuranmeal.app.ui.helper.BaseThemedActivity
import org.kuranmeal.app.ui.helper.DropdownController
import org.kuranmeal.app.ui.helper.VoiceInputHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranPageNavigation
import org.kuranmeal.app.utils.QuranSettings
import org.kuranmeal.app.utils.VerseReferenceParser
import java.util.Locale

class GotoScreenActivity : BaseThemedActivity() {

    private lateinit var binding: GotoScreenBinding
    private var selectedSuraNumber = 1
    private var selectedVerseNumber = 1
    private var selectedReadMode = 1
    private var currentOrder = 1
    private var orderedSuraNumbers: List<Int> = (1..Constants.SURAS_COUNT).toList()

    private lateinit var suraOrderDropdown: DropdownController
    private lateinit var suraDropdown: DropdownController
    private lateinit var ayahDropdown: DropdownController
    private lateinit var readModeDropdown: DropdownController

    private lateinit var suraNames: Array<String>
    private lateinit var suraNamesTr: Array<String>
    @Volatile
    private var allSuraNames: List<Array<String>> = emptyList()
    @Volatile
    private var allSuraMeanings: List<Array<String>> = emptyList()
    private lateinit var suraNamesArabic: Array<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = GotoScreenBinding.inflate(layoutInflater)
        setupThemedBackScreen(binding.root)

        suraNames = resources.getStringArray(R.array.sura_names)
        suraNamesTr = resources.getStringArray(R.array.sura_names_tr)
        suraNamesArabic = resources.getStringArray(R.array.sura_names_arabic)
        allSuraNames = cachedAllSuraNames ?: listOf(suraNames)
        allSuraMeanings = cachedAllSuraMeanings ?: listOf(resources.getStringArray(R.array.sura_meanings))
        if (cachedAllSuraNames == null || cachedAllSuraMeanings == null) {
            lifecycleScope.launch(Dispatchers.IO) {
                val loadedNames = cachedAllSuraNames ?: loadAllLanguageSuraNames().also {
                    cachedAllSuraNames = it
                }
                val loadedMeanings = cachedAllSuraMeanings ?: loadAllLanguageSuraMeanings().also {
                    cachedAllSuraMeanings = it
                }
                allSuraNames = loadedNames
                allSuraMeanings = loadedMeanings
            }
        }
        currentOrder = QuranSettings.getSuraOrder(applicationContext)
        selectedReadMode = QuranSettings.getReadMode(applicationContext)

        suraOrderDropdown = DropdownController(this, binding.spinnerGotoSuraOrders) { pos ->
            currentOrder = pos + 1
            populateSuraList(currentOrder, preserveSura = selectedSuraNumber)
        }
        suraDropdown = DropdownController(this, binding.spinnerGotoSuraNames) { pos ->
            selectedSuraNumber = orderedSuraNumbers.getOrElse(pos) { 1 }
            fillVerseNumbers(targetVerse = 1)
        }
        ayahDropdown = DropdownController(this, binding.spinnerGotoAyahNumber) { pos ->
            selectedVerseNumber = pos + 1
        }
        readModeDropdown = DropdownController(this, binding.spinnerGotoReadMode) { pos ->
            selectedReadMode = pos + 1
        }

        binding.showVersesButton.setOnClickListener { openSelectedVerse() }
        VoiceInputHelper.bind(
            activity = this,
            button = binding.btnVoiceGoto,
            targetInput = binding.etGotoQuickInput,
            languageTagProvider = {
                (AppCompatDelegate.getApplicationLocales().get(0) ?: Locale.getDefault()).toLanguageTag()
            }
        )

        binding.etGotoQuickInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                openSelectedVerse()
                true
            } else {
                false
            }
        }
        binding.etGotoQuickInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.etGotoQuickInput.error = null
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        initializeSelectors(currentOrder)
    }

    override fun onDestroy() {
        suraOrderDropdown.dismiss()
        suraDropdown.dismiss()
        ayahDropdown.dismiss()
        readModeDropdown.dismiss()
        super.onDestroy()
    }

    private fun loadAllLanguageArrays(arrayResId: Int): List<Array<String>> {
        val result = mutableListOf<Array<String>>()
        listOf("tr", "az", "en", "ru", "de").forEach { tag ->
            val cfg = Configuration(resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            }
            val localizedRes = createConfigurationContext(cfg).resources
            result.add(localizedRes.getStringArray(arrayResId))
        }
        return result
    }

    private fun loadAllLanguageSuraNames(): List<Array<String>> =
        loadAllLanguageArrays(R.array.sura_names)

    private fun loadAllLanguageSuraMeanings(): List<Array<String>> =
        loadAllLanguageArrays(R.array.sura_meanings)

    private var isOpening = false

    override fun onResume() {
        super.onResume()
        isOpening = false
    }

    private fun openSelectedVerse() {
        if (isOpening) return
        val query = binding.etGotoQuickInput.text?.toString()?.trim().orEmpty()
        if (query.isNotEmpty()) {
            isOpening = true
            lifecycleScope.launch {
                try {
                    val names = cachedAllSuraNames ?: withContext(Dispatchers.IO) {
                        loadAllLanguageSuraNames().also { cachedAllSuraNames = it }
                    }
                    val meanings = cachedAllSuraMeanings ?: withContext(Dispatchers.IO) {
                        loadAllLanguageSuraMeanings().also { cachedAllSuraMeanings = it }
                    }
                    allSuraNames = names
                    allSuraMeanings = meanings
                    val parsed = withContext(Dispatchers.Default) {
                        VerseReferenceParser.parseForGoto(
                            query,
                            suraNamesTr,
                            meanings,
                            suraNamesArabic,
                            names
                        )
                    }
                    if (parsed == null) {
                        binding.etGotoQuickInput.error = getString(R.string.go_to_screen)
                        return@launch
                    }
                    applyParsedSelection(parsed.sura, parsed.ayah)
                    binding.etGotoQuickInput.setText("")
                    QuranPageNavigation.openGotoReadPoint(
                        this@GotoScreenActivity,
                        selectedSuraNumber,
                        selectedVerseNumber,
                        selectedReadMode
                    )
                } finally {
                    isOpening = false
                }
            }
            return
        }
        QuranPageNavigation.openGotoReadPoint(
            this,
            selectedSuraNumber,
            selectedVerseNumber,
            selectedReadMode
        )
    }

    companion object {
        @Volatile
        private var cachedAllSuraNames: List<Array<String>>? = null
        @Volatile
        private var cachedAllSuraMeanings: List<Array<String>>? = null
    }

    private fun applyParsedSelection(sura: Int, ayah: Int) {
        val suraPos = orderedSuraNumbers.indexOf(sura)
        if (suraPos < 0) return
        selectedSuraNumber = sura
        suraDropdown.setSelectedIndex(suraPos, notify = false)
        fillVerseNumbers(targetVerse = ayah)
    }

    private fun initializeSelectors(suraOrder: Int) {
        val orders = listOf(
            getString(R.string.prefs_sura_order_number),
            getString(R.string.prefs_sura_order_revelation),
            getString(R.string.prefs_sura_order_alphabetical)
        )
        suraOrderDropdown.setItems(orders, (suraOrder - 1).coerceIn(0, 2))
        populateSuraList(suraOrder, preserveSura = null)

        val readModes = listOf(
            getString(R.string.prefs_read_mode_compare),
            getString(R.string.prefs_read_mode_whole_sura)
        )
        readModeDropdown.setItems(readModes, (selectedReadMode - 1).coerceIn(0, 1))
    }

    private fun populateSuraList(suraOrder: Int, preserveSura: Int?) {
        val locale = resources.configuration.locales[0]
        orderedSuraNumbers = QuranInfo.getOrderedSuraNumbers(suraOrder, suraNames, locale)
        val suraItems = orderedSuraNumbers.map { suraNo ->
            "$suraNo-${suraNames[suraNo - 1]}"
        }
        val targetPos = preserveSura?.let { orderedSuraNumbers.indexOf(it) }?.takeIf { it >= 0 } ?: 0
        suraDropdown.setItems(suraItems, targetPos)
        selectedSuraNumber = orderedSuraNumbers.getOrElse(targetPos) { 1 }
        fillVerseNumbers(targetVerse = if (preserveSura != null) selectedVerseNumber else 1)
    }

    private fun fillVerseNumbers(targetVerse: Int) {
        val maxVerse = QuranInfo.getNumAyahs(selectedSuraNumber)
        val clamped = targetVerse.coerceIn(1, maxVerse)
        val items = (1..maxVerse).map { it.toString() }
        ayahDropdown.setItems(items, clamped - 1)
        selectedVerseNumber = clamped
    }
}
