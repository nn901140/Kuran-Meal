package org.kuranmeal.app.ui

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import org.kuranmeal.app.R
import org.kuranmeal.app.databinding.GotoScreenBinding
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranPageNavigation

class GotoScreenActivity : AppCompatActivity() {

    private lateinit var binding: GotoScreenBinding
    private var selectedSuraNumber = 1
    private var selectedVerseNumber = 1
    private var selectedReadMode = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = GotoScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(this, binding.root)
        supportActionBar?.show()

        if (QuranInfo.suraNames == null) {
            QuranInfo.suraNames = resources.getStringArray(R.array.sura_names_tr)
        }

        binding.showVersesButton.setOnClickListener {
            QuranPageNavigation.openGotoReadPoint(
                this,
                selectedSuraNumber,
                selectedVerseNumber,
                selectedReadMode
            )
        }

        binding.spinnerGotoSuraOrders.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    fillSuraNames(pos + 1)
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }

        binding.spinnerGotoSuraNames.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    val order = binding.spinnerGotoSuraOrders.selectedItemPosition + 1
                    selectedSuraNumber = QuranInfo.resolveSuraNumber(pos + 1, order)
                    fillVerseNumbers()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }

        binding.spinnerGotoAyahNumber.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    selectedVerseNumber = pos + 1
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }

        binding.spinnerGotoReadMode.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    selectedReadMode = pos + 1
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }

        initializeSpinners()
    }

    private fun initializeSpinners() {
        val orders = listOf(
            getString(R.string.prefs_sura_order_number),
            getString(R.string.prefs_sura_order_revelation),
            getString(R.string.prefs_sura_order_alphabetical)
        )
        binding.spinnerGotoSuraOrders.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, orders)

        val readModes = listOf(
            getString(R.string.prefs_read_mode_compare),
            getString(R.string.prefs_read_mode_whole_sura)
        )
        binding.spinnerGotoReadMode.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, readModes)
    }

    private fun fillSuraNames(suraOrder: Int) {
        val suraNames = QuranInfo.suraNames ?: resources.getStringArray(R.array.sura_names_tr)
        val items = (1..114).map { idx ->
            val suraNo = QuranInfo.resolveSuraNumber(idx, suraOrder)
            "$suraNo-${suraNames[suraNo - 1]}"
        }
        binding.spinnerGotoSuraNames.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
    }

    private fun fillVerseNumbers() {
        val maxVerse = QuranInfo.getNumAyahs(selectedSuraNumber)
        val items = (1..maxVerse).map { it.toString() }
        binding.spinnerGotoAyahNumber.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        selectedVerseNumber = 1
    }
}
