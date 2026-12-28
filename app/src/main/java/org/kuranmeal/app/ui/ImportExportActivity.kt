package org.kuranmeal.app.ui

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.kuranmeal.app.R
import org.kuranmeal.app.databinding.ImportExportScreenBinding
import org.kuranmeal.app.utils.BackupExportOptions
import org.kuranmeal.app.utils.BackupManager
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranSettings

class ImportExportActivity : AppCompatActivity() {

    private lateinit var binding: ImportExportScreenBinding
    private var isBusy = false
    private var statusCode: String? = null
    private var statusArg1: Int = 0
    private var statusArg2: Int = 0

    private val backPressedCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = Unit
    }

    private val createDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val options = BackupExportOptions(
            includeUi = binding.cbOptionUi.isChecked,
            includeTranslations = binding.cbOptionTranslations.isChecked,
            includeLastRead = binding.cbOptionLastRead.isChecked,
            includeBookmarks = binding.cbOptionBookmarks.isChecked
        )
        runOperation(isExport = true) {
            val summary = BackupManager.exportToUri(this, uri, options) { current, total ->
                withContext(Dispatchers.Main) {
                    binding.tvIeProgress.text = getString(R.string.ie_progress_exporting, current, total)
                }
            }
            showStatus(STATUS_EXPORT_DONE, summary.lineCount)
        }
    }

    private val openDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val replaceBookmarks = binding.cbOptionReplaceBookmarks.isChecked
        runOperation(isExport = false) {
            val summary = BackupManager.importFromUri(this, uri, replaceBookmarks) { current, total ->
                withContext(Dispatchers.Main) {
                    binding.tvIeProgress.text = getString(R.string.ie_progress_importing, current, total)
                }
            }
            if (replaceBookmarks) {
                binding.cbOptionReplaceBookmarks.isChecked = false
            }
            if (summary.appliedCount == 0 && summary.skippedCount == 0) {
                showStatus(STATUS_EMPTY)
            } else {
                showStatus(STATUS_IMPORT_DONE, summary.appliedCount, summary.skippedCount)
            }
            summary.appliedUiTheme?.let { QuranSettings.applyUiTheme(it) }
            summary.appliedLang?.let { QuranSettings.applyAppLanguage(it) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ImportExportScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(this, binding.root, scrollTarget = binding.ieScrollView)

        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.import_export_screen)
            setBackgroundDrawable(ColorDrawable(0xFF1F1F1F.toInt()))
            show()
        }

        binding.rowOptionUi.setOnClickListener { binding.cbOptionUi.toggle() }
        binding.rowOptionTranslations.setOnClickListener { binding.cbOptionTranslations.toggle() }
        binding.rowOptionLastRead.setOnClickListener { binding.cbOptionLastRead.toggle() }
        binding.rowOptionBookmarks.setOnClickListener { binding.cbOptionBookmarks.toggle() }
        binding.rowOptionReplaceBookmarks.setOnClickListener { binding.cbOptionReplaceBookmarks.toggle() }

        binding.btnExportTxt.setOnClickListener {
            if (isBusy) return@setOnClickListener
            val anyChecked = binding.cbOptionUi.isChecked ||
                binding.cbOptionTranslations.isChecked ||
                binding.cbOptionLastRead.isChecked ||
                binding.cbOptionBookmarks.isChecked
            if (!anyChecked) {
                showStatus(STATUS_SELECT_SECTION)
                return@setOnClickListener
            }
            createDocumentLauncher.launch("kuran_meal_backup.txt")
        }

        binding.btnChooseImportTxt.setOnClickListener {
            if (isBusy) return@setOnClickListener
            openDocumentLauncher.launch(arrayOf("text/plain", "text/*"))
        }

        onBackPressedDispatcher.addCallback(this, backPressedCallback)

        val savedCode = savedInstanceState?.getString(STATE_STATUS_CODE)
        if (!savedCode.isNullOrEmpty()) {
            showStatus(
                savedCode,
                savedInstanceState.getInt(STATE_STATUS_ARG1, 0),
                savedInstanceState.getInt(STATE_STATUS_ARG2, 0)
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        statusCode?.let { code ->
            outState.putString(STATE_STATUS_CODE, code)
            outState.putInt(STATE_STATUS_ARG1, statusArg1)
            outState.putInt(STATE_STATUS_ARG2, statusArg2)
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            if (!isBusy) finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun runOperation(isExport: Boolean, block: suspend () -> Unit) {
        setBusy(true, isExport)
        lifecycleScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showStatus(STATUS_ERROR)
            } finally {
                setBusy(false, isExport)
            }
        }
    }

    private fun setBusy(busy: Boolean, isExport: Boolean) {
        isBusy = busy
        backPressedCallback.isEnabled = busy
        binding.btnExportTxt.isEnabled = !busy
        binding.btnChooseImportTxt.isEnabled = !busy
        binding.cbOptionUi.isEnabled = !busy
        binding.cbOptionTranslations.isEnabled = !busy
        binding.cbOptionLastRead.isEnabled = !busy
        binding.cbOptionBookmarks.isEnabled = !busy
        binding.cbOptionReplaceBookmarks.isEnabled = !busy
        binding.rowOptionUi.isEnabled = !busy
        binding.rowOptionTranslations.isEnabled = !busy
        binding.rowOptionLastRead.isEnabled = !busy
        binding.rowOptionBookmarks.isEnabled = !busy
        binding.rowOptionReplaceBookmarks.isEnabled = !busy
        binding.ieLoadingOverlay.visibility = if (busy) View.VISIBLE else View.GONE
        if (busy) {
            binding.tvIeProgress.text = getString(
                if (isExport) R.string.ie_progress_exporting else R.string.ie_progress_importing,
                0,
                1
            )
        }
    }

    private fun showStatus(code: String, arg1: Int = 0, arg2: Int = 0) {
        statusCode = code
        statusArg1 = arg1
        statusArg2 = arg2
        binding.tvIeStatus.text = when (code) {
            STATUS_EXPORT_DONE -> getString(R.string.ie_status_export_done, arg1)
            STATUS_IMPORT_DONE -> getString(R.string.ie_status_import_done, arg1, arg2)
            STATUS_SELECT_SECTION -> getString(R.string.ie_status_select_section)
            STATUS_EMPTY -> getString(R.string.ie_status_empty_file)
            else -> getString(R.string.ie_status_error)
        }
        binding.tvIeStatus.visibility = View.VISIBLE
    }

    private companion object {
        const val STATE_STATUS_CODE = "state_status_code"
        const val STATE_STATUS_ARG1 = "state_status_arg1"
        const val STATE_STATUS_ARG2 = "state_status_arg2"
        const val STATUS_EXPORT_DONE = "EXPORT_DONE"
        const val STATUS_IMPORT_DONE = "IMPORT_DONE"
        const val STATUS_SELECT_SECTION = "SELECT_SECTION"
        const val STATUS_EMPTY = "EMPTY"
        const val STATUS_ERROR = "ERROR"
    }
}
