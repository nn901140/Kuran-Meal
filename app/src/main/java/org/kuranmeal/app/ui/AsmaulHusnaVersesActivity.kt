package org.kuranmeal.app.ui

import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.AsmaulHusnaVersesScreenBinding
import org.kuranmeal.app.ui.helper.AyahAdapter
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranPageNavigation
import org.kuranmeal.app.utils.QuranSettings

class AsmaulHusnaVersesActivity : AppCompatActivity() {

    private lateinit var binding: AsmaulHusnaVersesScreenBinding
    private lateinit var adapter: AyahAdapter
    private var itemTitle: String = ""
    private var itemVerses: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = AsmaulHusnaVersesScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        adapter = ListStyleHelper.initAyahListScreen(
            this,
            binding.root,
            binding.asmaulHusnaVersesListView,
            binding.linearLayoutEsmaulHusnaVersesScreen
        )

        itemTitle = savedInstanceState?.getString(QuranPageNavigation.EXTRA_PHRASE_TITLE)
            ?: intent.getStringExtra(QuranPageNavigation.EXTRA_PHRASE_TITLE)
            .orEmpty()
        itemVerses = savedInstanceState?.getString(QuranPageNavigation.EXTRA_PHRASE_VERSES)
            ?: intent.getStringExtra(QuranPageNavigation.EXTRA_PHRASE_VERSES)
            .orEmpty()

        loadVerses()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(QuranPageNavigation.EXTRA_PHRASE_TITLE, itemTitle)
        outState.putString(QuranPageNavigation.EXTRA_PHRASE_VERSES, itemVerses)
    }

    private fun loadVerses() {
        if (itemVerses.isBlank()) {
            binding.tvEsmaulHusnaSummary.setText(R.string.msg_data_load_failed)
            adapter.submitList(emptyList())
            return
        }
        supportActionBar?.title = itemTitle

        val textSize = QuranSettings.getTranslationTextSize(applicationContext).toFloat()
        val textColor = QuranSettings.getTextColor(this)
        binding.tvEsmaulHusnaSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, (textSize - 3f).coerceAtLeast(11f))
        binding.tvEsmaulHusnaSummary.setTextColor(textColor)
        binding.vwSeparatorLineEsmaulHusnaVersesScreen.setBackgroundColor(textColor)

        lifecycleScope.launch {
            try {
                val info = QuranDatabaseManager.getInfoRow(this@AsmaulHusnaVersesActivity)
                val tr = QuranDatabaseManager.getTranslationById(
                    this@AsmaulHusnaVersesActivity,
                    info.activeTranslationForRead
                ) ?: run {
                    binding.tvEsmaulHusnaSummary.setText(R.string.msg_data_load_failed)
                    adapter.submitList(emptyList())
                    return@launch
                }
                val suraNames = resources.getStringArray(R.array.sura_names_tr)
                val rows = QuranDatabaseManager.loadVersesFromSpec(
                    context = this@AsmaulHusnaVersesActivity,
                    tr = tr,
                    versesSpec = itemVerses,
                    suraNames = suraNames,
                    viewMode = Constants.ASMAULHUSNA_VIEW_MODE
                )
                binding.tvEsmaulHusnaSummary.text = getString(
                    R.string.string_esmaulhusna_result,
                    rows.size
                )
                adapter.submitList(rows)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Could not load verses for selected name", error)
                binding.tvEsmaulHusnaSummary.text = getString(R.string.msg_data_load_failed)
                adapter.submitList(emptyList())
            }
        }
    }

    private companion object {
        const val TAG = "AsmaulHusnaVerses"
    }
}
