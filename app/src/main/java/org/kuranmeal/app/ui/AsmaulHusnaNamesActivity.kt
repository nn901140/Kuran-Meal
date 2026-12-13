package org.kuranmeal.app.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.AsmaulHusnaNamesScreenBinding
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.ui.helper.PhraseAdapter
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranPageNavigation
import kotlinx.coroutines.launch

class AsmaulHusnaNamesActivity : AppCompatActivity() {

    private lateinit var binding: AsmaulHusnaNamesScreenBinding
    private lateinit var adapter: PhraseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = AsmaulHusnaNamesScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(
            this,
            binding.root,
            scrollTarget = binding.asmaulHusnaNamesListView
        )
        supportActionBar?.show()

        adapter = PhraseAdapter { item ->
            QuranInfo.selectedAsmaulHusna = item
            QuranPageNavigation.openAsmaulHusnaVersesScreen(this)
        }
        binding.asmaulHusnaNamesListView.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        ListStyleHelper.setupStyledRecyclerView(
            this,
            binding.asmaulHusnaNamesListView,
            binding.linearLayoutEsmaulHusnaNamesScreen
        )
        lifecycleScope.launch {
            val items = QuranDatabaseManager.getAsmaulHusna(this@AsmaulHusnaNamesActivity)
            adapter.submitList(items)
        }
    }
}
