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
import org.kuranmeal.app.ui.SearchResultScreenActivity
import org.kuranmeal.app.ui.SearchScreenActivity
import org.kuranmeal.app.ui.SetActiveTrOnReadScreenActivity
import org.kuranmeal.app.ui.SetActiveTrsOnCmpScreenActivity
import org.kuranmeal.app.ui.SettingsActivity

object QuranPageNavigation {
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

    fun openSearchResultScreen(activity: Activity) {
        activity.startActivity(Intent(activity, SearchResultScreenActivity::class.java))
    }

    fun openIndexPhrasesScreen(activity: Activity) {
        activity.startActivity(Intent(activity, IndexPhrasesActivity::class.java))
    }

    fun openIndexVersesScreen(activity: Activity) {
        activity.startActivity(Intent(activity, IndexVersesActivity::class.java))
    }

    fun openAsmaulHusnaVersesScreen(activity: Activity) {
        activity.startActivity(Intent(activity, AsmaulHusnaVersesActivity::class.java))
    }

    fun openAsmaulHusnaNamesScreen(activity: Activity) {
        activity.startActivity(Intent(activity, AsmaulHusnaNamesActivity::class.java))
    }

    fun openCompareTranslationsScreen(activity: Activity) {
        activity.startActivity(Intent(activity, CompareVerseTabActivity::class.java))
    }

    fun openReadVersesScreen(activity: Activity) {
        activity.startActivity(Intent(activity, ReadVerseTabActivity::class.java))
    }

    fun openBookmarksScreen(activity: Activity) {
        activity.startActivity(Intent(activity, BookmarksActivity::class.java))
    }

    fun openGotoScreen(activity: Activity) {
        activity.startActivity(Intent(activity, GotoScreenActivity::class.java))
    }

    fun openGotoReadPoint(activity: Activity, sura: Int, verse: Int, readMode: Int) {
        QuranInfo.suraNumber = sura.coerceIn(1, Constants.SURAS_COUNT)
        QuranInfo.ayahNumber = verse.coerceAtLeast(1)
        when (readMode) {
            Constants.COMPARE_VIEW_MODE -> openCompareTranslationsScreen(activity)
            Constants.READ_VIEW_MODE -> {
                QuranInfo.lastReadPointSelected = true
                openReadVersesScreen(activity)
            }
        }
    }
}
