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
    private var displayedListSettings: SuraListSettings? = null
    private var dbReady = false
    private var popupUsesDarkTheme = false

    private data class SuraListSettings(
        val order: Int,
        val colorStyle: Int,
        val textSize: Int
    )
    private var isOpeningSura = false

    override fun onCreate(savedInstanceState: Bundle?) {
        QuranSettings.applyAppLanguage(QuranSettings.getAppLanguage(this))
        popupUsesDarkTheme = QuranSettings.getContextMenuTheme(this) == "dark"
        setTheme(QuranSettings.getMainMenuPopupTheme(this))
        super.onCreate(savedInstanceState)
        lastScrollPosition = savedInstanceState?.getInt(STATE_LAST_SCROLL_POSITION) ?: 0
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

        adapter = SuraAdapter { _, item ->
            if (!dbReady || isOpeningSura) return@SuraAdapter
            val suraNo = item.suraNo
            val readMode = QuranSettings.getReadMode(applicationContext)

            val isCompare = readMode == Constants.COMPARE_VIEW_MODE
            val targetAyah = if (QuranInfo.hasBasmalaAyah(suraNo)) 0 else 1
            val isCached = if (isCompare) {
                QuranDatabaseManager.getCachedComparison(this, suraNo, targetAyah) != null
            } else {
                val trId = QuranDatabaseManager.getCachedInfoRow()?.activeTranslationForRead
                trId != null && QuranDatabaseManager.getCachedWholeSura(suraNo, trId) != null
            }
            if (isCached) {
                QuranPageNavigation.openGotoReadPoint(this, suraNo, 1, readMode, gotoBasmala = true)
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
                    QuranPageNavigation.openGotoReadPoint(
                        this@SuraScreenActivity, suraNo, 1, readMode, gotoBasmala = true
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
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
            try {
                QuranDatabaseManager.ensureInitialized(this@SuraScreenActivity)
                dbReady = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                binding.progressContainer.visibility = View.GONE
            }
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

    override fun onSaveInstanceState(outState: Bundle) {
        val lm = binding.suraRecyclerView.layoutManager as? LinearLayoutManager
        outState.putInt(
            STATE_LAST_SCROLL_POSITION,
            lm?.findFirstVisibleItemPosition()?.coerceAtLeast(0) ?: lastScrollPosition
        )
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        val currentDarkTheme = QuranSettings.getContextMenuTheme(this) == "dark"
        if (currentDarkTheme != popupUsesDarkTheme) {
            popupUsesDarkTheme = currentDarkTheme
            recreate()
            return
        }
        if (dbReady) {
            val currentSettings = readSuraListSettings()
            val previousSettings = displayedListSettings
            if (currentSettings != previousSettings) {
                showSuraList(
                    disableAnimations = previousSettings != null &&
                        currentSettings.order != previousSettings.order
                )
            }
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
                    try {
                        val info = QuranDatabaseManager.getInfoRow(this@SuraScreenActivity)
                        QuranPageNavigation.openGotoReadPoint(
                            this@SuraScreenActivity,
                            info.lastReadPointSura,
                            info.lastReadPointVerse,
                            info.lastReadPointViewMode
                        )
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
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

    private fun readSuraListSettings() = SuraListSettings(
        order = QuranSettings.getSuraOrder(applicationContext),
        colorStyle = QuranSettings.getColorStyle(applicationContext),
        textSize = QuranSettings.getTranslationTextSize(applicationContext)
    )

    private fun showSuraList(disableAnimations: Boolean = false) {
        val listSettings = readSuraListSettings()
        val suraNames = resources.getStringArray(R.array.sura_names)
        val suraMeanings = resources.getStringArray(R.array.sura_meanings)
        val suraArabicNames = resources.getStringArray(R.array.sura_names_arabic)
        val locale = resources.configuration.locales[0]
        val orderedSuraNumbers = QuranInfo.getOrderedSuraNumbers(listSettings.order, suraNames, locale)
        val suraList = orderedSuraNumbers.map { suraNo ->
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
        val recyclerView = binding.suraRecyclerView
        if (disableAnimations) {
            val itemAnimator = recyclerView.itemAnimator
            recyclerView.itemAnimator = null
            adapter.submitList(suraList)
            recyclerView.scrollToPosition(lastScrollPosition)
            recyclerView.post {
                if (!isFinishing && recyclerView.itemAnimator == null) {
                    recyclerView.itemAnimator = itemAnimator
                }
            }
        } else {
            adapter.submitList(suraList)
            recyclerView.scrollToPosition(lastScrollPosition)
        }
        displayedListSettings = listSettings
    }

    private companion object {
        const val STATE_LAST_SCROLL_POSITION = "state_last_scroll_position"
    }
}
