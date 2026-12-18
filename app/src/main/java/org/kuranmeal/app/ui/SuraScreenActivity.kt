package org.kuranmeal.app.ui

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.SuraRow
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.SuraScreenBinding
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.ui.helper.SuraAdapter
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranPageNavigation
import org.kuranmeal.app.utils.QuranSettings
import kotlinx.coroutines.launch

class SuraScreenActivity : AppCompatActivity() {

    private lateinit var binding: SuraScreenBinding
    private lateinit var adapter: SuraAdapter
    private var lastScrollPosition = 0
    private var dbReady = false
    private var isOpeningSura = false

    override fun onCreate(savedInstanceState: Bundle?) {
        QuranSettings.applyAppLanguage(QuranSettings.getAppLanguage(this))
        super.onCreate(savedInstanceState)
        binding = SuraScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(
            this,
            binding.root,
            scrollTarget = binding.suraRecyclerView
        )

        supportActionBar?.apply {
            setTitle(R.string.sura_screen)
            show()
        }

        adapter = SuraAdapter { position, _ ->
            if (!dbReady || isOpeningSura) return@SuraAdapter
            val suraOrder = QuranSettings.getSuraOrder(applicationContext)
            val suraNo = QuranInfo.resolveSuraNumber(position + 1, suraOrder)
            val readMode = QuranSettings.getReadMode(applicationContext)
            QuranInfo.gotoBasmalaAyah = true

            val isCompare = readMode == Constants.COMPARE_VIEW_MODE
            val targetAyah = if (QuranInfo.hasBasmalaAyah(suraNo)) 0 else 1
            val isCached = if (isCompare) {
                QuranDatabaseManager.getCachedComparison(this, suraNo, targetAyah) != null
            } else {
                val trId = QuranDatabaseManager.getCachedInfoRow()?.activeTranslationForRead
                trId != null && QuranDatabaseManager.getCachedWholeSura(suraNo, trId) != null
            }
            if (isCached) {
                QuranPageNavigation.openGotoReadPoint(this, suraNo, 1, readMode)
                return@SuraAdapter
            }

            isOpeningSura = true
            lifecycleScope.launch {
                try {
                    if (isCompare) {
                        QuranDatabaseManager.loadComparisonForVerse(
                            this@SuraScreenActivity,
                            suraNo,
                            targetAyah
                        )
                    } else {
                        QuranDatabaseManager.prewarmWholeSura(this@SuraScreenActivity, suraNo)
                    }
                    QuranPageNavigation.openGotoReadPoint(this@SuraScreenActivity, suraNo, 1, readMode)
                } finally {
                    isOpeningSura = false
                }
            }
        }
        binding.suraRecyclerView.adapter = adapter

        initializeDatabasesAndShow()
    }

    private fun initializeDatabasesAndShow() {
        binding.progressContainer.visibility = View.VISIBLE
        lifecycleScope.launch {
            QuranDatabaseManager.ensureInitialized(this@SuraScreenActivity)
            dbReady = true
            binding.progressContainer.visibility = View.GONE
            showSuraList()
        }
    }

    override fun onPause() {
        super.onPause()
        val lm = binding.suraRecyclerView.layoutManager as? LinearLayoutManager
        if (lm != null) {
            lastScrollPosition = lm.findFirstVisibleItemPosition().coerceAtLeast(0)
        }
    }

    override fun onResume() {
        super.onResume()
        if (dbReady) {
            showSuraList()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (!dbReady) return super.onOptionsItemSelected(item)
        return when (item.itemId) {
            R.id.settings_menu_item -> {
                QuranPageNavigation.openSettingsScreen(this)
                true
            }
            R.id.goto_ayah_menu_item -> {
                QuranPageNavigation.openGotoScreen(this)
                true
            }
            R.id.goto_lastreadpoint_menu_item -> {
                lifecycleScope.launch {
                    val info = QuranDatabaseManager.getInfoRow(this@SuraScreenActivity)
                    QuranPageNavigation.openGotoReadPoint(
                        this@SuraScreenActivity,
                        info.lastReadPointSura,
                        info.lastReadPointVerse,
                        info.lastReadPointViewMode
                    )
                }
                true
            }
            R.id.search_menu_item -> {
                QuranPageNavigation.openSearchScreen(this)
                true
            }
            R.id.bookmark_menu_item -> {
                QuranPageNavigation.openBookmarksScreen(this)
                true
            }
            R.id.index_menu_item -> {
                QuranPageNavigation.openIndexPhrasesScreen(this)
                true
            }
            R.id.asmaulhusna_menu_item -> {
                QuranPageNavigation.openAsmaulHusnaNamesScreen(this)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showSuraList() {
        val suraNames = resources.getStringArray(R.array.sura_names_tr)
        QuranInfo.suraNames = suraNames
        val suraMeanings = resources.getStringArray(R.array.sura_meanings)
        val suraArabicNames = resources.getStringArray(R.array.sura_names_arabic)
        val suraOrder = QuranSettings.getSuraOrder(applicationContext)

        val suraList = (1..114).map { idx ->
            val suraNo = QuranInfo.resolveSuraNumber(idx, suraOrder)
            SuraRow(
                suraNo = suraNo,
                name = suraNames[suraNo - 1],
                meaning = suraMeanings[suraNo - 1],
                arabicName = suraArabicNames[suraNo - 1],
                isMakki = QuranInfo.getSuraIsMakki(suraNo - 1),
                numberOfVerse = QuranInfo.getNumAyahs(suraNo),
                pageNo = QuranInfo.getSuraPageStart(suraNo)
            )
        }

        ListStyleHelper.setupStyledRecyclerView(
            this,
            binding.suraRecyclerView,
            binding.linearLayoutSuraScreen
        )
        adapter.submitList(suraList)
        binding.suraRecyclerView.scrollToPosition(lastScrollPosition)
    }
}
