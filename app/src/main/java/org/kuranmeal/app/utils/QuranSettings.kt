package org.kuranmeal.app.utils

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.preference.PreferenceManager
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.TranslationDO

object QuranSettings {

    private const val KEY_CMP_TRANSLATION_ORDER = "cmp_translation_order_ids"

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

    fun getCmpTranslationOrder(context: Context): List<Int> {
        val raw = prefs(context).getString(KEY_CMP_TRANSLATION_ORDER, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }
    }

    fun setCmpTranslationOrder(context: Context, orderedIds: List<Int>) {
        prefs(context).edit()
            .putString(KEY_CMP_TRANSLATION_ORDER, orderedIds.joinToString(","))
            .apply()
    }

    fun sortTranslations(context: Context, list: List<TranslationDO>): List<TranslationDO> {
        val order = getCmpTranslationOrder(context)
        if (order.isEmpty()) return list
        val posMap = order.withIndex().associate { it.value to it.index }
        // Переводы из сохранённого порядка идут первыми в нужном порядке;
        // остальные (например, новые) остаются в конце в исходном порядке.
        return list.sortedBy { posMap[it.id] ?: Int.MAX_VALUE }
    }

    fun removeCmpTranslationOrderId(context: Context, id: Int) {
        val updated = getCmpTranslationOrder(context).filter { it != id }
        setCmpTranslationOrder(context, updated)
    }

    fun clearCmpTranslationOrder(context: Context) {
        prefs(context).edit()
            .remove(KEY_CMP_TRANSLATION_ORDER)
            .apply()
    }
}
