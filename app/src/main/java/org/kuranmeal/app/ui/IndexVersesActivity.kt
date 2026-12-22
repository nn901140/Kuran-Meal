package org.kuranmeal.app.ui

import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.IndexVersesScreenBinding
import org.kuranmeal.app.ui.helper.AyahAdapter
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranPageNavigation

class IndexVersesActivity : AppCompatActivity() {

    private lateinit var binding: IndexVersesScreenBinding
    private lateinit var adapter: AyahAdapter
    private var phraseTitle: String = ""
    private var phraseVerses: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = IndexVersesScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        adapter = ListStyleHelper.initAyahListScreen(
            this,
            binding.root,
            binding.indexVersesListView,
            binding.linearLayoutIndexVersesScreen
        )

        phraseTitle = savedInstanceState?.getString(QuranPageNavigation.EXTRA_PHRASE_TITLE)
            ?: intent.getStringExtra(QuranPageNavigation.EXTRA_PHRASE_TITLE)
            .orEmpty()
        phraseVerses = savedInstanceState?.getString(QuranPageNavigation.EXTRA_PHRASE_VERSES)
            ?: intent.getStringExtra(QuranPageNavigation.EXTRA_PHRASE_VERSES)
            .orEmpty()

        loadIndexVerses()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(QuranPageNavigation.EXTRA_PHRASE_TITLE, phraseTitle)
        outState.putString(QuranPageNavigation.EXTRA_PHRASE_VERSES, phraseVerses)
    }

    private fun loadIndexVerses() {
        if (phraseVerses.isBlank()) {
            showLoadError()
            return
        }
        supportActionBar?.title = phraseTitle

        lifecycleScope.launch {
            try {
                val info = QuranDatabaseManager.getInfoRow(this@IndexVersesActivity)
                val tr = QuranDatabaseManager.getTranslationById(
                    this@IndexVersesActivity,
                    info.activeTranslationForRead
                ) ?: run {
                    showLoadError()
                    return@launch
                }
                val suraNames = resources.getStringArray(R.array.sura_names_tr)
                val rows = QuranDatabaseManager.loadVersesFromSpec(
                    context = this@IndexVersesActivity,
                    tr = tr,
                    versesSpec = phraseVerses,
                    suraNames = suraNames,
                    viewMode = Constants.INDEX_VIEW_MODE
                )
                adapter.submitList(rows)
                binding.tvIndexVersesStatus.visibility = View.GONE
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Could not load verses for selected index phrase", error)
                adapter.submitList(emptyList())
                showLoadError()
            }
        }
    }

    private fun showLoadError() {
        binding.tvIndexVersesStatus.setText(R.string.msg_data_load_failed)
        binding.tvIndexVersesStatus.visibility = View.VISIBLE
    }

    private companion object {
        const val TAG = "IndexVerses"
    }
}
