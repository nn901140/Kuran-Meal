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
    private const val KEY_UI_THEME = "prefs_ui_theme_mode"
    private const val KEY_CONTEXT_MENU_THEME = "prefs_context_menu_theme"
    private const val KEY_ADAPTIVE_TR_FONT = "prefs_adaptive_translation_font"
    private const val KEY_ADAPTIVE_AR_FONT = "prefs_adaptive_arabic_font"
    private const val KEY_SEARCH_TYPE = "prefs_search_type"

    private fun prefs(context: Context) =
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    fun getColorStyle(context: Context): Int {
        val key = context.getString(R.string.prefs_color_style)
        return prefs(context).getString(key, "1")?.toIntOrNull() ?: 1
    }

    fun setColorStyle(context: Context, style: Int) {
        val key = context.getString(R.string.prefs_color_style)
        prefs(context).edit().putString(key, style.toString()).apply()
    }

    fun getContextMenuTheme(context: Context): String =
        prefs(context).getString(KEY_CONTEXT_MENU_THEME, "light") ?: "light"

    fun setContextMenuTheme(context: Context, mode: String) {
        val normalizedMode = if (mode == "dark") "dark" else "light"
        prefs(context).edit().putString(KEY_CONTEXT_MENU_THEME, normalizedMode).apply()
    }

    fun getContextMenuPopupTheme(context: Context): Int = if (getContextMenuTheme(context) == "dark") {
        R.style.ThemeOverlay_KuranMealleri_ContextPopupDark
    } else {
        R.style.ThemeOverlay_KuranMealleri_ContextPopupLight
    }

    fun getMainMenuPopupTheme(context: Context): Int = if (getContextMenuTheme(context) == "dark") {
        R.style.ThemeOverlay_KuranMealleri_MainPopupDark
    } else {
        R.style.ThemeOverlay_KuranMealleri_MainPopupLight
    }

    fun getUiTheme(context: Context): String {
        val mode = prefs(context).getString(KEY_UI_THEME, "light")
        return if (mode == "dark") "dark" else "light"
    }

    fun setUiTheme(context: Context, mode: String) {
        val normalizedMode = if (mode == "dark") "dark" else "light"
        prefs(context).edit().putString(KEY_UI_THEME, normalizedMode).apply()
    }

    fun applyUiTheme(mode: String) {
        val current = AppCompatDelegate.getDefaultNightMode()
        val target = if (mode == "dark") {
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            AppCompatDelegate.MODE_NIGHT_NO
        }
        if (current != target) {
            AppCompatDelegate.setDefaultNightMode(target)
        }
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

    fun isTranslationFontAdaptive(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ADAPTIVE_TR_FONT, false)

    fun setTranslationFontAdaptive(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ADAPTIVE_TR_FONT, enabled).apply()
    }

    fun isArabicFontAdaptive(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ADAPTIVE_AR_FONT, false)

    fun setArabicFontAdaptive(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ADAPTIVE_AR_FONT, enabled).apply()
    }

    fun computeAdaptiveFontSize(context: Context, isArabic: Boolean): Int {
        val sw = context.resources.configuration.smallestScreenWidthDp
        val base = if (isArabic) 22f else 18f
        val scale = (sw / 360f).coerceIn(0.85f, 1.5f)
        return (base * scale).toInt().coerceIn(Constants.MIN_TEXT_SIZE, Constants.MAX_TEXT_SIZE)
    }

    fun getRawTranslationTextSize(context: Context): Int {
        val key = context.getString(R.string.prefs_translation_text_size)
        return (prefs(context).getString(key, "18")?.toIntOrNull() ?: 18)
            .coerceIn(Constants.MIN_TEXT_SIZE, Constants.MAX_TEXT_SIZE)
    }

    fun getTranslationTextSize(context: Context): Int {
        if (isTranslationFontAdaptive(context)) {
            return computeAdaptiveFontSize(context, isArabic = false)
        }
        return getRawTranslationTextSize(context)
    }

    fun setTranslationTextSize(context: Context, value: Int) {
        val clamped = value.coerceIn(Constants.MIN_TEXT_SIZE, Constants.MAX_TEXT_SIZE)
        val key = context.getString(R.string.prefs_translation_text_size)
        prefs(context).edit().putString(key, clamped.toString()).apply()
    }

    fun getRawArabicTextSize(context: Context): Int {
        val key = context.getString(R.string.prefs_arabic_text_size)
        return (prefs(context).getString(key, "20")?.toIntOrNull() ?: 20)
            .coerceIn(Constants.MIN_TEXT_SIZE, Constants.MAX_TEXT_SIZE)
    }

    fun getArabicTextSize(context: Context): Int {
        if (isArabicFontAdaptive(context)) {
            return computeAdaptiveFontSize(context, isArabic = true)
        }
        return getRawArabicTextSize(context)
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

    fun setCmpTranslationOrder(context: Context, orderedIds: List<Int>, commit: Boolean = false) {
        val editor = prefs(context).edit()
            .putString(KEY_CMP_TRANSLATION_ORDER, orderedIds.joinToString(","))
        if (commit) editor.commit() else editor.apply()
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

    fun getSearchType(context: Context): Constants.SearchTypes {
        val savedName = prefs(context).getString(KEY_SEARCH_TYPE, null)
        return savedName?.let {
            runCatching { Constants.SearchTypes.valueOf(it) }.getOrNull()
        } ?: Constants.SearchTypes.ALL_WORDS
    }

    fun setSearchType(context: Context, searchType: Constants.SearchTypes) {
        prefs(context).edit().putString(KEY_SEARCH_TYPE, searchType.name).apply()
    }
}