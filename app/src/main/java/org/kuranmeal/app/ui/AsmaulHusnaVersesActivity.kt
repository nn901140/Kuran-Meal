package org.kuranmeal.app.ui

import android.os.Bundle
import android.util.TypedValue
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.AsmaulHusnaVersesScreenBinding
import org.kuranmeal.app.ui.helper.AyahAdapter
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.ui.helper.VerseContextActions
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranSettings
import kotlinx.coroutines.launch

class AsmaulHusnaVersesActivity : AppCompatActivity() {

    private lateinit var binding: AsmaulHusnaVersesScreenBinding
    private lateinit var adapter: AyahAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = AsmaulHusnaVersesScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(
            this,
            binding.root,
            scrollTarget = binding.asmaulHusnaVersesListView
        )
        supportActionBar?.show()

        if (QuranInfo.suraNames == null) {
            QuranInfo.suraNames = resources.getStringArray(R.array.sura_names_tr)
        }

        val widthPx = resources.displayMetrics.widthPixels
        adapter = AyahAdapter(widthPx) { anchor, item, rawX, rawY ->
            VerseContextActions.showPopupMenu(this, anchor, item, rawX, rawY, lifecycleScope)
        }
        binding.asmaulHusnaVersesListView.adapter = adapter
        ListStyleHelper.setupStyledRecyclerView(
            this,
            binding.asmaulHusnaVersesListView,
            binding.linearLayoutEsmaulHusnaVersesScreen
        )

        loadVerses()
    }

    private fun loadVerses() {
        val item = QuranInfo.selectedAsmaulHusna ?: return
        supportActionBar?.title = item.phrase

        val textSize = QuranSettings.getTranslationTextSize(applicationContext).toFloat()
        val textColor = QuranSettings.getTextColor(this)
        binding.tvEsmaulHusnaSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, (textSize - 3f).coerceAtLeast(11f))
        binding.tvEsmaulHusnaSummary.setTextColor(textColor)
        binding.vwSeparatorLineEsmaulHusnaVersesScreen.setBackgroundColor(textColor)

        lifecycleScope.launch {
            val info = QuranDatabaseManager.getInfoRow(this@AsmaulHusnaVersesActivity)
            val tr = QuranDatabaseManager.getTranslationById(
                this@AsmaulHusnaVersesActivity,
                info.activeTranslationForRead
            ) ?: return@launch
            val suraNames = QuranInfo.suraNames ?: resources.getStringArray(R.array.sura_names_tr)
            val rows = QuranDatabaseManager.loadVersesFromSpec(
                context = this@AsmaulHusnaVersesActivity,
                tr = tr,
                versesSpec = item.verses,
                suraNames = suraNames,
                viewMode = Constants.ASMAULHUSNA_VIEW_MODE
            )
            binding.tvEsmaulHusnaSummary.text =
                "${rows.size} ${getString(R.string.string_esmaulhusna_result)}"
            adapter.submitList(rows)
        }
    }
}
