package org.kuranmeal.app.ui

import android.os.Bundle
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.data.TranslationDO
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.SetActiveTrOnReadScreenBinding
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SetActiveTrOnReadScreenActivity : AppCompatActivity() {

    private lateinit var binding: SetActiveTrOnReadScreenBinding
    private var translationsList: List<TranslationDO> = emptyList()
    private var selectedTranslatorId: Int = 4

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = SetActiveTrOnReadScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(
            this,
            binding.root,
            scrollTarget = binding.translationForReadRadioListView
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

    private suspend fun showTranslationsList() {
        translationsList = QuranDatabaseManager.getAllTranslations(this)
        val info = QuranDatabaseManager.getInfoRow(this)
        selectedTranslatorId = info.activeTranslationForRead

        val titles = translationsList.map { it.translationTitle }
        val listView = binding.translationForReadRadioListView
        listView.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_single_choice,
            titles
        )
        listView.itemsCanFocus = false

        val currentIdx = translationsList.indexOfFirst { it.id == selectedTranslatorId }
        if (currentIdx >= 0) {
            listView.setItemChecked(currentIdx, true)
            listView.setSelection(currentIdx)
        } else if (translationsList.isNotEmpty()) {
            listView.setItemChecked(0, true)
            selectedTranslatorId = translationsList[0].id
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            if (position in translationsList.indices) {
                selectedTranslatorId = translationsList[position].id
            }
        }
    }

    private fun saveSettings() {
        if (translationsList.isEmpty()) return
        CoroutineScope(Dispatchers.IO).launch {
            QuranDatabaseManager.updateActiveTranslationForRead(
                applicationContext,
                selectedTranslatorId
            )
        }
    }
}
