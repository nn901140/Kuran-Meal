package org.kuranmeal.app.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.IndexPhrasesScreenBinding
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.ui.helper.PhraseAdapter
import org.kuranmeal.app.utils.QuranPageNavigation
import kotlinx.coroutines.launch

class IndexPhrasesActivity : AppCompatActivity() {

    private lateinit var binding: IndexPhrasesScreenBinding
    private lateinit var adapter: PhraseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = IndexPhrasesScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        adapter = ListStyleHelper.initPhraseListScreen(
            this,
            binding.root,
            binding.indexPhrasesListView
        ) { phrase ->
            QuranPageNavigation.openIndexVersesScreen(this, phrase.phrase, phrase.verses)
        }
    }

    override fun onResume() {
        super.onResume()
        ListStyleHelper.refreshPhraseListScreen(
            this,
            binding.indexPhrasesListView,
            binding.linearLayoutIndexPhrasesScreen
        )
        lifecycleScope.launch {
            val items = QuranDatabaseManager.getIndex(this@IndexPhrasesActivity)
            adapter.submitList(items)
        }
    }
}
