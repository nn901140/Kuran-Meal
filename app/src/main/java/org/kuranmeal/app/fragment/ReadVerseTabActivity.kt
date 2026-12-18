@file:Suppress("DEPRECATION")

package org.kuranmeal.app.fragment

import android.os.Bundle
import android.util.TypedValue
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
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranSettings
import kotlinx.coroutines.launch

class ReadVerseTabActivity : AppCompatActivity() {

    private lateinit var binding: ReadTabMainBinding
    val sharedViewPool = RecyclerView.RecycledViewPool().apply {
        setMaxRecycledViews(0, 20)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ReadTabMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(this, binding.root, applyBottom = false)

        if (QuranInfo.suraNames == null) {
            QuranInfo.suraNames = resources.getStringArray(R.array.sura_names_tr)
        }

        val cachedInfo = QuranDatabaseManager.getCachedInfoRow()
        if (cachedInfo != null &&
            QuranDatabaseManager.getCachedWholeSura(
                QuranInfo.suraNumber,
                cachedInfo.activeTranslationForRead
            ) != null
        ) {
            QuranInfo.activeTranslationForRead = cachedInfo.activeTranslationForRead
            setupPager()
        } else {
            lifecycleScope.launch {
                val info = QuranDatabaseManager.getInfoRow(this@ReadVerseTabActivity)
                QuranInfo.activeTranslationForRead = info.activeTranslationForRead
                QuranDatabaseManager.prewarmWholeSura(
                    this@ReadVerseTabActivity,
                    QuranInfo.suraNumber
                )
                setupPager()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyTabStripStyle()
    }

    private fun setupPager() {
        val suraNames = QuranInfo.suraNames ?: resources.getStringArray(R.array.sura_names_tr)
        binding.readPager.adapter = object : FragmentStatePagerAdapter(
            supportFragmentManager,
            BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT
        ) {
            override fun getCount(): Int = Constants.SURAS_COUNT

            override fun getItem(position: Int): Fragment {
                return ReadVerseFragment.newInstance(position + 1)
            }

            override fun getPageTitle(position: Int): CharSequence {
                val suraNum = position + 1
                return "$suraNum. ${suraNames.getOrElse(position) { "" }}"
            }
        }
        binding.readPager.setCurrentItem((QuranInfo.suraNumber - 1).coerceIn(0, 113), false)
        applyTabStripStyle()
    }

    private fun applyTabStripStyle() {
        val tabBg = QuranSettings.getTabBackgroundDrawable(this)
        val textColor = QuranSettings.getTextColor(this)
        val textSize = (QuranSettings.getTranslationTextSize(this) - 3).toFloat()

        binding.readPagerTitleStrip.apply {
            setBackgroundResource(tabBg)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
            tabIndicatorColor = textColor
        }
    }
}
