package org.kuranmeal.app.widgets

import android.content.Context
import android.util.AttributeSet
import org.kuranmeal.app.utils.QuranSettings

class ArabicFontSizeSeekBarPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FontSizeSeekBarPreference(context, attrs) {

    override fun getCurrentSize(): Int = QuranSettings.getArabicTextSize(context)
    override fun saveSize(size: Int) = QuranSettings.setArabicTextSize(context, size)
}
