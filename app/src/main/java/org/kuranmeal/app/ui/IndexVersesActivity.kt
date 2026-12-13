package org.kuranmeal.app.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.IndexVersesScreenBinding
import org.kuranmeal.app.ui.helper.AyahAdapter
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.ui.helper.VerseContextActions
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import kotlinx.coroutines.launch

class IndexVersesActivity : AppCompatActivity() {

    private lateinit var binding: IndexVersesScreenBinding
    private lateinit var adapter: AyahAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = IndexVersesScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(
            this,
            binding.root,
            scrollTarget = binding.indexVersesListView
        )
        supportActionBar?.show()

        if (QuranInfo.suraNames == null) {
            QuranInfo.suraNames = resources.getStringArray(R.array.sura_names_tr)
        }

        val widthPx = resources.displayMetrics.widthPixels
        adapter = AyahAdapter(widthPx) { anchor, item, rawX, rawY ->
            VerseContextActions.showPopupMenu(this, anchor, item, rawX, rawY, lifecycleScope)
        }
        binding.indexVersesListView.adapter = adapter
        ListStyleHelper.setupStyledRecyclerView(
            this,
            binding.indexVersesListView,
            binding.linearLayoutIndexVersesScreen
        )

        loadIndexVerses()
    }

    private fun loadIndexVerses() {
        val phrase = QuranInfo.selectedIndexPhrase ?: return
        supportActionBar?.title = phrase.phrase

        lifecycleScope.launch {
            val info = QuranDatabaseManager.getInfoRow(this@IndexVersesActivity)
            val tr = QuranDatabaseManager.getTranslationById(
                this@IndexVersesActivity,
                info.activeTranslationForRead
            ) ?: return@launch
            val suraNames = QuranInfo.suraNames ?: resources.getStringArray(R.array.sura_names_tr)
            val rows = QuranDatabaseManager.loadVersesFromSpec(
                context = this@IndexVersesActivity,
                tr = tr,
                versesSpec = phrase.verses,
                suraNames = suraNames,
                viewMode = Constants.INDEX_VIEW_MODE
            )
            adapter.submitList(rows)
        }
    }
}
