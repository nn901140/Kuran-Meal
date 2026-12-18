package org.kuranmeal.app.ui

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.R
import org.kuranmeal.app.data.TranslationDO
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.SetActiveTrsOnCmpScreenBinding
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SetActiveTrsOnCmpScreenActivity : AppCompatActivity() {

    private lateinit var binding: SetActiveTrsOnCmpScreenBinding
    private var translationsList: List<TranslationDO> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = SetActiveTrsOnCmpScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(
            this,
            binding.root,
            scrollTarget = binding.translationCheckboxListView
        )
        supportActionBar?.show()

        lifecycleScope.launch {
            showTranslationsList()
        }
    }

    override fun onPause() {
        super.onPause()
        saveSettings()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.compare_translations_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.reset_translation_selection_menu_item -> {
                resetSelection()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun resetSelection() {
        val listView = binding.translationCheckboxListView
        for (i in 0 until listView.count) {
            listView.setItemChecked(i, false)
        }
    }

    private suspend fun showTranslationsList() {
        translationsList = QuranDatabaseManager.getAllTranslations(this)
        val titles = translationsList.map { it.translationTitle }
        val listView = binding.translationCheckboxListView
        listView.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_multiple_choice,
            titles
        )
        listView.itemsCanFocus = false
        translationsList.forEachIndexed { index, tr ->
            listView.setItemChecked(index, tr.isActive)
        }
    }

    private fun saveSettings() {
        if (translationsList.isEmpty()) return
        val listView = binding.translationCheckboxListView
        translationsList.forEachIndexed { index, tr ->
            tr.isActive = listView.isItemChecked(index)
        }
        CoroutineScope(Dispatchers.IO).launch {
            QuranDatabaseManager.updateActiveTranslations(
                applicationContext,
                translationsList.map { it.copy() }
            )
        }
    }
}
