package org.kuranmeal.app.ui.helper

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranSettings

abstract class BaseThemedActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        QuranSettings.applyUiTheme(QuranSettings.getUiTheme(this))
        super.onCreate(savedInstanceState)
    }

    protected fun setupThemedBackScreen(root: View, applyIme: Boolean = true) {
        setContentView(root)
        EdgeToEdgeHelper.applySystemBarInsets(this, root, applyIme = applyIme)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            show()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
