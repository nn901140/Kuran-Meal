package org.kuranmeal.app.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.AsmaulHusnaNamesScreenBinding
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.ui.helper.PhraseAdapter
import org.kuranmeal.app.utils.QuranPageNavigation
import kotlinx.coroutines.launch

class AsmaulHusnaNamesActivity : AppCompatActivity() {

    private lateinit var binding: AsmaulHusnaNamesScreenBinding
    private lateinit var adapter: PhraseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = AsmaulHusnaNamesScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        adapter = ListStyleHelper.initPhraseListScreen(
            this,
            binding.root,
            binding.asmaulHusnaNamesListView
        ) { item ->
            QuranPageNavigation.openAsmaulHusnaVersesScreen(this, item.phrase, item.verses)
        }
    }

    override fun onResume() {
        super.onResume()
        ListStyleHelper.refreshPhraseListScreen(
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
