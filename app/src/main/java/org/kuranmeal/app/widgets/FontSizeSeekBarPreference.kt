package org.kuranmeal.app.widgets

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.preference.Preference
import org.kuranmeal.app.R
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.utils.QuranSettings

open class FontSizeSeekBarPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : Preference(context, attrs) {

    protected open fun getCurrentSize(): Int = QuranSettings.getTranslationTextSize(context)
    protected open fun saveSize(size: Int) = QuranSettings.setTranslationTextSize(context, size)

    override fun onClick() {
        val initial = getCurrentSize().coerceIn(Constants.MIN_TEXT_SIZE, Constants.MAX_TEXT_SIZE)
        var current = initial

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (24 * context.resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
        }

        val valueText = TextView(context).apply {
            gravity = Gravity.CENTER
            textSize = 28f
            text = current.toString()
        }

        val seekBar = SeekBar(context).apply {
            max = Constants.MAX_TEXT_SIZE - Constants.MIN_TEXT_SIZE
            progress = current - Constants.MIN_TEXT_SIZE
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    current = Constants.MIN_TEXT_SIZE + progress
                    valueText.text = current.toString()
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        container.addView(valueText)
        container.addView(seekBar)

        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(container)
            .setPositiveButton(R.string.string_btn_ok) { _, _ ->
                saveSize(current)
                callChangeListener(current)
            }
            .setNegativeButton(R.string.string_btn_cancel, null)
            .create()
        EdgeToEdgeHelper.applyDialogInsets(dialog)
        dialog.show()
    }
}
