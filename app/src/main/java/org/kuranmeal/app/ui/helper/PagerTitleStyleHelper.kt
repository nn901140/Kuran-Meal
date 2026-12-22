package org.kuranmeal.app.ui.helper

import android.util.TypedValue
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager.widget.PagerTabStrip
import org.kuranmeal.app.utils.QuranSettings

object PagerTitleStyleHelper {
    fun apply(activity: AppCompatActivity, titleStrip: PagerTabStrip) {
        titleStrip.apply {
            setBackgroundResource(QuranSettings.getTabBackgroundDrawable(activity))
            setTextColor(QuranSettings.getTextColor(activity))
            setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                (QuranSettings.getTranslationTextSize(activity) - 3).toFloat()
            )
            tabIndicatorColor = QuranSettings.getTextColor(activity)
        }
    }
}
