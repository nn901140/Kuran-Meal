package org.kuranmeal.app.utils

import android.app.Activity
import android.content.Intent
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.fragment.CompareVerseTabActivity
import org.kuranmeal.app.fragment.ReadVerseTabActivity
import org.kuranmeal.app.ui.AsmaulHusnaNamesActivity
import org.kuranmeal.app.ui.AsmaulHusnaVersesActivity
import org.kuranmeal.app.ui.BookmarksActivity
import org.kuranmeal.app.ui.GotoScreenActivity
import org.kuranmeal.app.ui.IndexPhrasesActivity
import org.kuranmeal.app.ui.IndexVersesActivity
import org.kuranmeal.app.ui.SearchScreenActivity
import org.kuranmeal.app.ui.SetActiveTrOnReadScreenActivity
import org.kuranmeal.app.ui.SetActiveTrsOnCmpScreenActivity
import org.kuranmeal.app.ui.SettingsActivity

object QuranPageNavigation {
    const val EXTRA_SURA = "extra_sura"
    const val EXTRA_AYAH = "extra_ayah"
    const val EXTRA_GOTO_BASMALA = "extra_goto_basmala"
    const val EXTRA_LAST_READ_SELECTED = "extra_last_read_selected"
    const val EXTRA_SEARCH_WORD = "extra_search_word"
    const val EXTRA_SEARCH_SURA = "extra_search_sura"
    const val EXTRA_SEARCH_TRANSLATOR_ID = "extra_search_translator_id"
    const val EXTRA_SEARCH_TYPE = "extra_search_type"
    const val EXTRA_CORRECTED_QUERY = "corrected_query"
    const val EXTRA_PHRASE_TITLE = "extra_phrase_title"
    const val EXTRA_PHRASE_VERSES = "extra_phrase_verses"

    fun openSettingsScreen(activity: Activity) {
        activity.startActivity(Intent(activity, SettingsActivity::class.java))
    }

    fun openSetActiveTranslationsForCompare(activity: Activity) {
        activity.startActivity(Intent(activity, SetActiveTrsOnCmpScreenActivity::class.java))
    }

    fun openSetActiveTranslationForRead(activity: Activity) {
        activity.startActivity(Intent(activity, SetActiveTrOnReadScreenActivity::class.java))
    }

    fun openSearchScreen(activity: Activity) {
        activity.startActivity(Intent(activity, SearchScreenActivity::class.java))
    }

    fun openIndexPhrasesScreen(activity: Activity) {
        activity.startActivity(Intent(activity, IndexPhrasesActivity::class.java))
    }

    fun openIndexVersesScreen(
        activity: Activity,
        title: String,
        verses: String
    ) {
        val intent = Intent(activity, IndexVersesActivity::class.java).apply {
            putExtra(EXTRA_PHRASE_TITLE, title)
            putExtra(EXTRA_PHRASE_VERSES, verses)
        }
        activity.startActivity(intent)
    }

    fun openAsmaulHusnaVersesScreen(
        activity: Activity,
        title: String,
        verses: String
    ) {
        val intent = Intent(activity, AsmaulHusnaVersesActivity::class.java).apply {
            putExtra(EXTRA_PHRASE_TITLE, title)
            putExtra(EXTRA_PHRASE_VERSES, verses)
        }
        activity.startActivity(intent)
    }

    fun openAsmaulHusnaNamesScreen(activity: Activity) {
        activity.startActivity(Intent(activity, AsmaulHusnaNamesActivity::class.java))
    }

    fun openCompareTranslationsScreen(
        activity: Activity,
        sura: Int,
        ayah: Int,
        gotoBasmala: Boolean = false
    ) {
        val intent = Intent(activity, CompareVerseTabActivity::class.java).apply {
            putExtra(EXTRA_SURA, sura)
            putExtra(EXTRA_AYAH, ayah)
            putExtra(EXTRA_GOTO_BASMALA, gotoBasmala)
        }
        activity.startActivity(intent)
    }

    fun openReadVersesScreen(
        activity: Activity,
        sura: Int,
        ayah: Int,
        gotoBasmala: Boolean = false,
        lastReadSelected: Boolean = true
    ) {
        val intent = Intent(activity, ReadVerseTabActivity::class.java).apply {
            putExtra(EXTRA_SURA, sura)
            putExtra(EXTRA_AYAH, ayah)
            putExtra(EXTRA_GOTO_BASMALA, gotoBasmala)
            putExtra(EXTRA_LAST_READ_SELECTED, lastReadSelected)
        }
        activity.startActivity(intent)
    }

    fun openBookmarksScreen(activity: Activity) {
        activity.startActivity(Intent(activity, BookmarksActivity::class.java))
    }

    fun openGotoScreen(activity: Activity) {
        activity.startActivity(Intent(activity, GotoScreenActivity::class.java))
    }

    fun openGotoReadPoint(
        activity: Activity,
        sura: Int,
        verse: Int,
        readMode: Int,
        gotoBasmala: Boolean = false,
        lastReadSelected: Boolean = true
    ) {
        val safeSura = sura.coerceIn(1, Constants.SURAS_COUNT)
        val safeAyah = verse.coerceIn(1, QuranInfo.getNumAyahs(safeSura))
        when (readMode) {
            Constants.COMPARE_VIEW_MODE -> openCompareTranslationsScreen(
                activity, safeSura, safeAyah, gotoBasmala
            )
            Constants.READ_VIEW_MODE -> openReadVersesScreen(
                activity, safeSura, safeAyah, gotoBasmala, lastReadSelected
            )
        }
    }
}
