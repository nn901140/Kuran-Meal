@file:Suppress("DEPRECATION")

package org.kuranmeal.app.fragment

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentStatePagerAdapter
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.CompareTabMainBinding
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranPageNavigation
import org.kuranmeal.app.ui.helper.PagerTitleStyleHelper

class CompareVerseTabActivity : AppCompatActivity() {

    private lateinit var binding: CompareTabMainBinding
    private var currentSuraNumber: Int = 1
    private var currentInitialAyah: Int = 1
    private var currentGotoBasmala: Boolean = false
    val sharedViewPool = RecyclerView.RecycledViewPool().apply {
        setMaxRecycledViews(0, 20)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = CompareTabMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(this, binding.root, applyBottom = false)

        currentSuraNumber = savedInstanceState?.getInt(STATE_SURA)
            ?: intent.getIntExtra(QuranPageNavigation.EXTRA_SURA, 1)
        currentSuraNumber = currentSuraNumber.coerceIn(1, Constants.SURAS_COUNT)
        currentInitialAyah = savedInstanceState?.getInt(STATE_AYAH)
            ?: intent.getIntExtra(QuranPageNavigation.EXTRA_AYAH, 1)
        currentGotoBasmala = savedInstanceState?.getBoolean(STATE_GOTO_BASMALA, false)
            ?: intent.getBooleanExtra(QuranPageNavigation.EXTRA_GOTO_BASMALA, false)

        val suraNumber = currentSuraNumber
        val hasBasmala = QuranInfo.hasBasmalaAyah(suraNumber)
        val totalAyahs = QuranInfo.getNumAyahs(suraNumber)
        val pageCount = if (hasBasmala) totalAyahs + 1 else totalAyahs
        var initialPos = currentInitialAyah
        if (!hasBasmala) initialPos -= 1
        if (currentGotoBasmala) {
            initialPos -= 1
            currentGotoBasmala = false
        }
        initialPos = initialPos.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        val initialAyah = if (hasBasmala) initialPos else initialPos + 1
        currentInitialAyah = initialAyah

        if (QuranDatabaseManager.getCachedComparison(this, suraNumber, initialAyah) != null) {
            setupPager(suraNumber, hasBasmala, totalAyahs, pageCount, initialPos)
        } else {
            lifecycleScope.launch {
                QuranDatabaseManager.loadComparisonForVerse(
                    this@CompareVerseTabActivity,
                    suraNumber,
                    initialAyah
                )
                setupPager(suraNumber, hasBasmala, totalAyahs, pageCount, initialPos)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val ayah = if (binding.comparePager.adapter != null) {
            val hasBasmala = QuranInfo.hasBasmalaAyah(currentSuraNumber)
            val currentPos = binding.comparePager.currentItem
            if (hasBasmala) currentPos else currentPos + 1
        } else {
            currentInitialAyah
        }
        outState.putInt(STATE_SURA, currentSuraNumber)
        outState.putInt(STATE_AYAH, ayah.coerceAtLeast(0))
        outState.putBoolean(STATE_GOTO_BASMALA, false)
    }

    companion object {
        private const val STATE_SURA = "state_sura"
        private const val STATE_AYAH = "state_ayah"
        private const val STATE_GOTO_BASMALA = "state_goto_basmala"
    }

    override fun onResume() {
        super.onResume()
        PagerTitleStyleHelper.apply(this, binding.comparePagerTitleStrip)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.compare_nav_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val count = binding.comparePager.adapter?.count ?: return super.onOptionsItemSelected(item)
        val current = binding.comparePager.currentItem
        return when (item.itemId) {
            R.id.nav_next_menu_item -> {
                val next = (current + Constants.NO_OF_FRAGMENTS_TO_FAST_NAVIGATION)
                    .coerceAtMost(count - 1)
                binding.comparePager.setCurrentItem(next, true)
                true
            }
            R.id.nav_previous_menu_item -> {
                val prev = (current - Constants.NO_OF_FRAGMENTS_TO_FAST_NAVIGATION)
                    .coerceAtLeast(0)
                binding.comparePager.setCurrentItem(prev, true)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun setupPager(
        suraNumber: Int,
        hasBasmala: Boolean,
        totalAyahs: Int,
        pageCount: Int,
        initialPos: Int
    ) {
        val suraName = resources.getStringArray(R.array.sura_names_tr)
            .getOrElse(suraNumber - 1) { "" }

        binding.comparePager.adapter = object : FragmentStatePagerAdapter(
            supportFragmentManager,
            BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT
        ) {
            override fun getCount(): Int = pageCount

            override fun getItem(position: Int): Fragment {
                val ayah = if (hasBasmala) position else position + 1
                return CompareVerseFragment.newInstance(suraNumber, ayah)
            }

            override fun getPageTitle(position: Int): CharSequence {
                val displayAyah = if (hasBasmala) position else position + 1
                return "$suraName $displayAyah / $totalAyahs"
            }
        }

        binding.comparePager.setCurrentItem(initialPos, false)
        PagerTitleStyleHelper.apply(this, binding.comparePagerTitleStrip)
    }
}
