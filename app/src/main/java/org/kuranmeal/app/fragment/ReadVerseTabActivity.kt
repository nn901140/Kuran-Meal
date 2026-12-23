@file:Suppress("DEPRECATION")

package org.kuranmeal.app.fragment

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentStatePagerAdapter
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.ReadTabMainBinding
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranPageNavigation
import org.kuranmeal.app.ui.helper.PagerTitleStyleHelper
import kotlinx.coroutines.launch

class ReadVerseTabActivity : AppCompatActivity() {

    private lateinit var binding: ReadTabMainBinding
    private var initialSuraNumber: Int = 1
    private var initialAyahNumber: Int = 1
    private var initialGotoBasmala: Boolean = false
    private var shouldScrollToInitial: Boolean = false
    private var activeTranslationId: Int = Constants.ACTIVE_TR_FOR_READ
    val sharedViewPool = RecyclerView.RecycledViewPool().apply {
        setMaxRecycledViews(0, 20)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ReadTabMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(this, binding.root, applyBottom = false)

        initialSuraNumber = (savedInstanceState?.getInt(STATE_SURA)
            ?: intent.getIntExtra(QuranPageNavigation.EXTRA_SURA, 1))
            .coerceIn(1, Constants.SURAS_COUNT)
        initialAyahNumber = savedInstanceState?.getInt(STATE_AYAH)
            ?: intent.getIntExtra(QuranPageNavigation.EXTRA_AYAH, 1)
        initialGotoBasmala = savedInstanceState?.getBoolean(STATE_GOTO_BASMALA, false)
            ?: intent.getBooleanExtra(QuranPageNavigation.EXTRA_GOTO_BASMALA, false)
        shouldScrollToInitial = savedInstanceState?.getBoolean(STATE_SCROLL, false)
            ?: intent.getBooleanExtra(QuranPageNavigation.EXTRA_LAST_READ_SELECTED, false)

        val cachedInfo = QuranDatabaseManager.getCachedInfoRow()
        if (cachedInfo != null &&
            QuranDatabaseManager.getCachedWholeSura(
                initialSuraNumber,
                cachedInfo.activeTranslationForRead
            ) != null
        ) {
            activeTranslationId = cachedInfo.activeTranslationForRead
            setupPager()
        } else {
            lifecycleScope.launch {
                val info = QuranDatabaseManager.getInfoRow(this@ReadVerseTabActivity)
                activeTranslationId = info.activeTranslationForRead
                QuranDatabaseManager.prewarmWholeSura(
                    this@ReadVerseTabActivity,
                    initialSuraNumber
                )
                setupPager()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val hasPager = binding.readPager.adapter != null
        val sura = if (hasPager) {
            (binding.readPager.currentItem + 1).coerceIn(1, Constants.SURAS_COUNT)
        } else {
            initialSuraNumber
        }
        outState.putInt(STATE_SURA, sura)
        outState.putInt(STATE_AYAH, initialAyahNumber)
        outState.putBoolean(STATE_GOTO_BASMALA, if (hasPager) false else initialGotoBasmala)
        outState.putBoolean(STATE_SCROLL, if (hasPager) false else shouldScrollToInitial)
    }
    companion object {
        private const val STATE_SURA = "state_sura"
        private const val STATE_AYAH = "state_ayah"
        private const val STATE_GOTO_BASMALA = "state_goto_basmala"
        private const val STATE_SCROLL = "state_scroll"
    }

    override fun onResume() {
        super.onResume()
        PagerTitleStyleHelper.apply(this, binding.readPagerTitleStrip)
    }

    private fun setupPager() {
        val suraNames = resources.getStringArray(R.array.sura_names_tr)
        binding.readPager.adapter = object : FragmentStatePagerAdapter(
            supportFragmentManager,
            BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT
        ) {
            override fun getCount(): Int = Constants.SURAS_COUNT

            override fun getItem(position: Int): Fragment {
                val sura = position + 1
                return ReadVerseFragment.newInstance(
                    suraNumber = sura,
                    translatorId = activeTranslationId,
                    targetAyah = initialAyahNumber,
                    gotoBasmala = initialGotoBasmala,
                    scrollToTarget = shouldScrollToInitial && sura == initialSuraNumber
                )
            }

            override fun getPageTitle(position: Int): CharSequence {
                val suraNum = position + 1
                return "$suraNum. ${suraNames.getOrElse(position) { "" }}"
            }
        }
        binding.readPager.setCurrentItem((initialSuraNumber - 1).coerceIn(0, 113), false)
        PagerTitleStyleHelper.apply(this, binding.readPagerTitleStrip)
    }
}
