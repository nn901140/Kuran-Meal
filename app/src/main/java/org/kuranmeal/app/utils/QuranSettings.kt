package org.kuranmeal.app.utils

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.preference.PreferenceManager
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants

object QuranSettings {

    private fun prefs(context: Context) =
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    fun getColorStyle(context: Context): Int {
        val key = context.getString(R.string.prefs_color_style)
        return prefs(context).getString(key, "1")?.toIntOrNull() ?: 1
    }

    fun getBackgroundDrawable(context: Context): Int = when (getColorStyle(context)) {
        1 -> R.drawable.yellow_bg_drawable
        2 -> R.drawable.white_bg_drawable
        3, 4 -> R.drawable.grey_bg_drawable
        5, 6 -> R.drawable.black_bg_drawable
        7 -> R.drawable.green_bg_drawable
        else -> R.drawable.yellow_bg_drawable
    }

    fun getTabBackgroundDrawable(context: Context): Int = when (getColorStyle(context)) {
        1 -> R.drawable.orange_tab_bg_drawable
        2, 3, 4 -> R.drawable.lightgray_tab_bg_drawable
        5, 6 -> R.drawable.gray_tab_bg_drawable
        7 -> R.drawable.green_tab_bg_drawable
        else -> R.drawable.orange_tab_bg_drawable
    }

    fun getTextColor(context: Context): Int {
        val colorRes = when (getColorStyle(context)) {
            1, 2, 3 -> R.color.black_color
            4 -> R.color.blue_text_color
            5 -> R.color.white_color
            6 -> R.color.green_text_color
            7 -> R.color.white_color
            else -> R.color.black_color
        }
        return ContextCompat.getColor(context, colorRes)
    }

    fun getReadMode(context: Context): Int {
        val key = context.getString(R.string.prefs_read_mode)
        return prefs(context).getString(key, "1")?.toIntOrNull() ?: 1
    }

    fun getSuraOrder(context: Context): Int {
        val key = context.getString(R.string.prefs_sura_order)
        return prefs(context).getString(key, "1")?.toIntOrNull() ?: 1
    }

    fun getTranslationTextSize(context: Context): Int {
        val key = context.getString(R.string.prefs_translation_text_size)
        return (prefs(context).getString(key, "18")?.toIntOrNull() ?: 18)
            .coerceIn(Constants.MIN_TEXT_SIZE, Constants.MAX_TEXT_SIZE)
    }

    fun setTranslationTextSize(context: Context, value: Int) {
        val clamped = value.coerceIn(Constants.MIN_TEXT_SIZE, Constants.MAX_TEXT_SIZE)
        val key = context.getString(R.string.prefs_translation_text_size)
        prefs(context).edit().putString(key, clamped.toString()).apply()
    }

    fun getArabicTextSize(context: Context): Int {
        val key = context.getString(R.string.prefs_arabic_text_size)
        return (prefs(context).getString(key, "20")?.toIntOrNull() ?: 20)
            .coerceIn(Constants.MIN_TEXT_SIZE, Constants.MAX_TEXT_SIZE)
    }

    fun setArabicTextSize(context: Context, value: Int) {
        val clamped = value.coerceIn(Constants.MIN_TEXT_SIZE, Constants.MAX_TEXT_SIZE)
        val key = context.getString(R.string.prefs_arabic_text_size)
        prefs(context).edit().putString(key, clamped.toString()).apply()
    }

    fun getAppLanguage(context: Context): String {
        val key = context.getString(R.string.prefs_app_language)
        return prefs(context).getString(key, "system") ?: "system"
    }

    fun applyAppLanguage(langTag: String) {
        val locales = if (langTag == "system" || langTag.isBlank()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(langTag)
        }
        if (AppCompatDelegate.getApplicationLocales() != locales) {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
}
