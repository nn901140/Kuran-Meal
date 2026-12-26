package org.kuranmeal.app.widgets

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.preference.Preference
import org.kuranmeal.app.R
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranSettings

class ColorThemeDialogPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : Preference(context, attrs) {

    private var activeDialog: AlertDialog? = null

    override fun onAttached() {
        super.onAttached()
        updateSummary()
    }

    override fun onDetached() {
        activeDialog?.dismiss()
        activeDialog = null
        super.onDetached()
    }

    fun updateSummary() {
        val entries = context.resources.getStringArray(R.array.array_color_style)
        val idx = (QuranSettings.getColorStyle(context) - 1).coerceIn(0, entries.lastIndex)
        val uiLabel = if (QuranSettings.getUiTheme(context) == "dark") {
            context.getString(R.string.ui_theme_dark)
        } else {
            context.getString(R.string.ui_theme_light)
        }
        val contextMenuThemeLabel = if (QuranSettings.getContextMenuTheme(context) == "dark") {
            context.getString(R.string.ui_theme_dark)
        } else {
            context.getString(R.string.ui_theme_light)
        }
        summary = "${entries[idx]} • $uiLabel • ${context.getString(R.string.context_menu_theme_title)}: $contextMenuThemeLabel"
    }

    override fun onClick() {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_color_theme, null)
        val tabColors = view.findViewById<TextView>(R.id.tabColors)
        val tabOther = view.findViewById<TextView>(R.id.tabOther)
        val indColors = view.findViewById<View>(R.id.indicatorColors)
        val indOther = view.findViewById<View>(R.id.indicatorOther)
        val rgColors = view.findViewById<RadioGroup>(R.id.rgColors)
        val rgOther = view.findViewById<RadioGroup>(R.id.rgOther)
        val rgContextMenuTheme = view.findViewById<RadioGroup>(R.id.rgContextMenuTheme)
        val scrollColors = view.findViewById<View>(R.id.scrollColors)
        val scrollOther = view.findViewById<View>(R.id.scrollOther)

        val teal = ContextCompat.getColor(context, R.color.teal_accent)
        val white = ContextCompat.getColor(context, R.color.white_color)
        val muted = 0xFFB0B0B0.toInt()

        var selectedColorStyle = QuranSettings.getColorStyle(context)
        var selectedUiTheme = QuranSettings.getUiTheme(context)
        var selectedContextMenuTheme = QuranSettings.getContextMenuTheme(context)
        val density = context.resources.displayMetrics.density
        val padH = (8 * density).toInt()
        val padV = (10 * density).toInt()

        fun populateRadioGroup(
            group: RadioGroup,
            options: List<Pair<Any, String>>,
            currentValue: Any,
            onSelected: (Any) -> Unit
        ) {
            options.forEach { (value, label) ->
                val rb = RadioButton(context).apply {
                    id = View.generateViewId()
                    text = label
                    setTextColor(white)
                    buttonTintList = android.content.res.ColorStateList.valueOf(teal)
                    setPadding(padH, padV, 0, padV)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    tag = value
                }
                group.addView(rb)
                if (value == currentValue) group.check(rb.id)
            }
            group.setOnCheckedChangeListener { rg, checkedId ->
                rg.findViewById<RadioButton>(checkedId)?.tag?.let(onSelected)
            }
        }

        val colorEntries = context.resources.getStringArray(R.array.array_color_style)
        val colorValues = context.resources.getStringArray(R.array.array_color_style_values)
        val colorOptions = colorEntries.mapIndexed { index, label ->
            (colorValues.getOrNull(index)?.toIntOrNull() ?: (index + 1)) to label
        }
        populateRadioGroup(rgColors, colorOptions, selectedColorStyle) { v ->
            (v as? Int)?.let { selectedColorStyle = it }
        }

        val uiOptions = listOf(
            "light" to context.getString(R.string.ui_theme_light),
            "dark" to context.getString(R.string.ui_theme_dark)
        )
        populateRadioGroup(rgOther, uiOptions, selectedUiTheme) { m ->
            (m as? String)?.let { selectedUiTheme = it }
        }
        val contextMenuThemeOptions = listOf(
            "light" to context.getString(R.string.ui_theme_light),
            "dark" to context.getString(R.string.ui_theme_dark)
        )
        populateRadioGroup(rgContextMenuTheme, contextMenuThemeOptions, selectedContextMenuTheme) { mode ->
            (mode as? String)?.let { selectedContextMenuTheme = it }
        }

        fun selectTab(showColors: Boolean) {
            scrollColors.visibility = if (showColors) View.VISIBLE else View.GONE
            scrollOther.visibility = if (showColors) View.GONE else View.VISIBLE
            indColors.visibility = if (showColors) View.VISIBLE else View.INVISIBLE
            indOther.visibility = if (showColors) View.INVISIBLE else View.VISIBLE
            tabColors.setTextColor(if (showColors) white else muted)
            tabOther.setTextColor(if (showColors) muted else white)
        }

        tabColors.setOnClickListener { selectTab(true) }
        tabOther.setOnClickListener { selectTab(false) }
        selectTab(true)

        activeDialog?.dismiss()
        val dialog = AlertDialog.Builder(context)
            .setView(view)
            .setPositiveButton(R.string.string_btn_ok) { _, _ ->
                QuranSettings.setColorStyle(context, selectedColorStyle)
                QuranSettings.setUiTheme(context, selectedUiTheme)
                QuranSettings.setContextMenuTheme(context, selectedContextMenuTheme)
                QuranSettings.applyUiTheme(selectedUiTheme)
                updateSummary()
                callChangeListener(selectedColorStyle)
            }
            .setNegativeButton(R.string.string_btn_cancel, null)
            .create()
        dialog.setOnDismissListener { if (activeDialog === dialog) activeDialog = null }
        activeDialog = dialog
        EdgeToEdgeHelper.applyDialogInsets(dialog)
        dialog.show()
    }
}
