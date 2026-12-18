@file:Suppress("DEPRECATION")

package org.kuranmeal.app.fragment

import android.os.Bundle
import android.util.TypedValue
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
import org.kuranmeal.app.utils.QuranSettings

class CompareVerseTabActivity : AppCompatActivity() {

    private lateinit var binding: CompareTabMainBinding
    val sharedViewPool = RecyclerView.RecycledViewPool().apply {
        setMaxRecycledViews(0, 20)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = CompareTabMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(this, binding.root, applyBottom = false)

        if (QuranInfo.suraNames == null) {
            QuranInfo.suraNames = resources.getStringArray(R.array.sura_names_tr)
        }

        val suraNumber = QuranInfo.suraNumber
        val hasBasmala = QuranInfo.hasBasmalaAyah(suraNumber)
        val totalAyahs = QuranInfo.getNumAyahs(suraNumber)
        val pageCount = if (hasBasmala) totalAyahs + 1 else totalAyahs
        var initialPos = QuranInfo.ayahNumber
        if (!hasBasmala) initialPos -= 1
        if (QuranInfo.gotoBasmalaAyah) {
            initialPos -= 1
            QuranInfo.gotoBasmalaAyah = false
        }
        initialPos = initialPos.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        val initialAyah = if (hasBasmala) initialPos else initialPos + 1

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

    override fun onResume() {
        super.onResume()
        applyTabStripStyle()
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
        val suraName = (QuranInfo.suraNames ?: resources.getStringArray(R.array.sura_names_tr))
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
        applyTabStripStyle()
    }

    private fun applyTabStripStyle() {
        val tabBg = QuranSettings.getTabBackgroundDrawable(this)
        val textColor = QuranSettings.getTextColor(this)
        val textSize = (QuranSettings.getTranslationTextSize(this) - 3).toFloat()

        binding.comparePagerTitleStrip.apply {
            setBackgroundResource(tabBg)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
            tabIndicatorColor = textColor
        }
    }
}
