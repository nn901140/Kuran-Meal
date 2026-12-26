package org.kuranmeal.app.widgets

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.preference.Preference
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranSettings

class FontSizeSeekBarPreference @JvmOverloads constructor(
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
        val tr = QuranSettings.getTranslationTextSize(context)
        val ar = QuranSettings.getArabicTextSize(context)
        summary = "${context.getString(R.string.dialog_tab_general)}: $tr • ${context.getString(R.string.dialog_tab_arabic)}: $ar"
    }

    override fun onClick() {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_font_size, null)
        val tabGeneral = view.findViewById<TextView>(R.id.tabGeneral)
        val tabArabic = view.findViewById<TextView>(R.id.tabArabic)
        val indGeneral = view.findViewById<View>(R.id.indicatorGeneral)
        val indArabic = view.findViewById<View>(R.id.indicatorArabic)
        val switchAdaptive = view.findViewById<SwitchCompat>(R.id.switchAdaptive)
        val valueText = view.findViewById<TextView>(R.id.tvFontSizeValue)
        val seekBar = view.findViewById<SeekBar>(R.id.seekBarFontSize)

        val teal = ContextCompat.getColor(context, R.color.teal_accent)
        val white = ContextCompat.getColor(context, R.color.white_color)
        val muted = 0xFFB0B0B0.toInt()
        seekBar.thumbTintList = ColorStateList.valueOf(teal)
        seekBar.progressTintList = ColorStateList.valueOf(teal)
        seekBar.max = Constants.MAX_TEXT_SIZE - Constants.MIN_TEXT_SIZE

        var isArabicTab = false
        var manualTr = QuranSettings.getRawTranslationTextSize(context)
        var manualAr = QuranSettings.getRawArabicTextSize(context)
        var adaptiveTr = QuranSettings.isTranslationFontAdaptive(context)
        var adaptiveAr = QuranSettings.isArabicFontAdaptive(context)
        val autoTr = QuranSettings.computeAdaptiveFontSize(context, isArabic = false)
        val autoAr = QuranSettings.computeAdaptiveFontSize(context, isArabic = true)

        var updatingUi = false

        fun refreshTabUi() {
            updatingUi = true
            val adaptive = if (isArabicTab) adaptiveAr else adaptiveTr
            val effectiveSize = if (isArabicTab) {
                if (adaptiveAr) autoAr else manualAr
            } else {
                if (adaptiveTr) autoTr else manualTr
            }
            switchAdaptive.isChecked = adaptive
            seekBar.isEnabled = !adaptive
            seekBar.alpha = if (adaptive) 0.45f else 1.0f
            seekBar.progress = (effectiveSize - Constants.MIN_TEXT_SIZE)
                .coerceIn(0, Constants.MAX_TEXT_SIZE - Constants.MIN_TEXT_SIZE)
            valueText.text = effectiveSize.toString()

            indGeneral.visibility = if (isArabicTab) View.INVISIBLE else View.VISIBLE
            indArabic.visibility = if (isArabicTab) View.VISIBLE else View.INVISIBLE
            tabGeneral.setTextColor(if (isArabicTab) muted else white)
            tabArabic.setTextColor(if (isArabicTab) white else muted)
            updatingUi = false
        }

        switchAdaptive.setOnCheckedChangeListener { _, isChecked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (isArabicTab) {
                adaptiveAr = isChecked
            } else {
                adaptiveTr = isChecked
            }
            refreshTabUi()
        }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (updatingUi || !fromUser) return
                val size = Constants.MIN_TEXT_SIZE + progress
                if (isArabicTab) {
                    manualAr = size
                } else {
                    manualTr = size
                }
                valueText.text = size.toString()
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        tabGeneral.setOnClickListener {
            if (isArabicTab) {
                isArabicTab = false
                refreshTabUi()
            }
        }
        tabArabic.setOnClickListener {
            if (!isArabicTab) {
                isArabicTab = true
                refreshTabUi()
            }
        }

        refreshTabUi()

        activeDialog?.dismiss()
        val dialog = AlertDialog.Builder(context)
            .setView(view)
            .setPositiveButton(R.string.string_btn_ok) { _, _ ->
                QuranSettings.setTranslationFontAdaptive(context, adaptiveTr)
                QuranSettings.setArabicFontAdaptive(context, adaptiveAr)
                QuranSettings.setTranslationTextSize(context, manualTr)
                QuranSettings.setArabicTextSize(context, manualAr)
                updateSummary()
                callChangeListener(manualTr)
            }
            .setNegativeButton(R.string.string_btn_cancel, null)
            .create()
        dialog.setOnDismissListener { if (activeDialog === dialog) activeDialog = null }
        activeDialog = dialog
        EdgeToEdgeHelper.applyDialogInsets(dialog)
        dialog.show()
    }
}
