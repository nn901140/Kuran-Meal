package org.kuranmeal.app.ui.helper

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.widget.PopupMenu
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.utils.QuranPageNavigation
import org.kuranmeal.app.utils.QuranSettings

object VerseContextActions {

    private const val ID_READ = 1
    private const val ID_COMPARE = 2
    private const val ID_BOOKMARK = 3
    private const val ID_UNBOOKMARK = 4
    private const val ID_COPY = 5
    private const val ID_SHARE = 6
    private const val ID_SET_LAST_READ = 7

    fun showPopupMenu(
        activity: Activity,
        fallbackAnchor: View,
        row: AyahRow,
        rawX: Float,
        rawY: Float,
        scope: LifecycleCoroutineScope,
        onBookmarkChanged: (() -> Unit)? = null
    ) {
        val decor = activity.window.decorView as? ViewGroup
        val anchor = createAnchor(activity, decor, fallbackAnchor, rawX, rawY)
        val popupContext = ContextThemeWrapper(
            activity,
            QuranSettings.getContextMenuPopupTheme(activity)
        )
        val popup = PopupMenu(popupContext, anchor.view)
        populateMenu(popup, row)

        val lifecycle = (activity as? LifecycleOwner)?.lifecycle
        val lifecycleObserver = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                popup.dismiss()
                owner.lifecycle.removeObserver(this)
            }
        }
        lifecycle?.addObserver(lifecycleObserver)

        popup.setOnDismissListener {
            lifecycle?.removeObserver(lifecycleObserver)
            anchor.remove()
        }
        popup.setOnMenuItemClickListener { item ->
            handleMenuAction(activity, row, scope, onBookmarkChanged, item.itemId)
        }
        if (anchor.temporary) {
            anchor.view.post {
                if (!activity.isFinishing && !activity.isDestroyed && anchor.view.isAttachedToWindow) {
                    runCatching { popup.show() }.onFailure { anchor.remove() }
                } else {
                    anchor.remove()
                }
            }
        } else {
            if (!activity.isFinishing && !activity.isDestroyed && anchor.view.isAttachedToWindow) {
                runCatching { popup.show() }.onFailure { anchor.remove() }
            } else {
                anchor.remove()
            }
        }
    }

    private data class PopupAnchor(
        val view: View,
        val decor: ViewGroup?,
        val temporary: Boolean
    ) {
        fun remove() {
            if (temporary) decor?.removeView(view)
        }
    }

    private fun createAnchor(
        activity: Activity,
        decor: ViewGroup?,
        fallbackAnchor: View,
        rawX: Float,
        rawY: Float
    ): PopupAnchor {
        if (decor == null || rawX <= 0f || rawY <= 0f) {
            return PopupAnchor(fallbackAnchor, decor, false)
        }
        val loc = IntArray(2)
        decor.getLocationOnScreen(loc)
        val localX = (rawX - loc[0]).toInt().coerceIn(0, (decor.width - 2).coerceAtLeast(0))
        val localY = (rawY - loc[1]).toInt().coerceIn(0, (decor.height - 2).coerceAtLeast(0))
        val anchorView = View(activity)
        val lp = FrameLayout.LayoutParams(1, 1, Gravity.TOP or Gravity.START).apply {
            // Decor padding already shifts children. Margins are inside that
            // padding, so subtract it or the menu anchor lands too low/right.
            leftMargin = (localX - decor.paddingLeft).coerceAtLeast(0)
            topMargin = (localY - decor.paddingTop).coerceAtLeast(0)
        }
        decor.addView(anchorView, lp)
        return PopupAnchor(anchorView, decor, true)
    }

    private fun populateMenu(popup: PopupMenu, row: AyahRow) {
        val menu = popup.menu
        when (row.viewMode) {
            Constants.BASMALA_VIEW_MODE -> {
                menu.add(0, ID_COPY, 1, R.string.context_menu_copy)
                menu.add(0, ID_SHARE, 2, R.string.context_menu_share)
            }
            Constants.SEARCH_VIEW_MODE,
            Constants.INDEX_VIEW_MODE,
            Constants.ASMAULHUSNA_VIEW_MODE -> {
                menu.add(0, ID_READ, 1, R.string.context_menu_read)
                menu.add(0, ID_COMPARE, 2, R.string.context_menu_compare)
                menu.add(0, ID_BOOKMARK, 3, R.string.context_menu_bookmark)
                menu.add(0, ID_COPY, 4, R.string.context_menu_copy)
                menu.add(0, ID_SHARE, 5, R.string.context_menu_share)
            }
            Constants.BOOKMARK_VIEW_MODE -> {
                menu.add(0, ID_READ, 1, R.string.context_menu_read)
                menu.add(0, ID_COMPARE, 2, R.string.context_menu_compare)
                menu.add(0, ID_UNBOOKMARK, 3, R.string.context_menu_unbookmark)
                menu.add(0, ID_COPY, 4, R.string.context_menu_copy)
                menu.add(0, ID_SHARE, 5, R.string.context_menu_share)
            }
            else -> {
                menu.add(0, ID_BOOKMARK, 1, R.string.context_menu_bookmark)
                menu.add(0, ID_COPY, 2, R.string.context_menu_copy)
                menu.add(0, ID_SHARE, 3, R.string.context_menu_share)
                menu.add(0, ID_SET_LAST_READ, 4, R.string.context_menu_setlastreadpoint)
            }
        }

    }

    private fun handleMenuAction(
        activity: Activity,
        row: AyahRow,
        scope: LifecycleCoroutineScope,
        onBookmarkChanged: (() -> Unit)?,
        itemId: Int
    ): Boolean = when (itemId) {
                ID_READ -> {
                    QuranPageNavigation.openGotoReadPoint(
                        activity, row.suraNo, row.verseNo, Constants.READ_VIEW_MODE
                    )
                    true
                }
                ID_COMPARE -> {
                    QuranPageNavigation.openGotoReadPoint(
                        activity, row.suraNo, row.verseNo, Constants.COMPARE_VIEW_MODE
                    )
                    true
                }
                ID_COPY -> {
                    copyToClipboard(activity, formatVerseText(activity, row))
                    true
                }
                ID_SHARE -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "")
                        putExtra(Intent.EXTRA_TEXT, formatVerseText(activity, row))
                    }
                    runCatching {
                        activity.startActivity(
                            Intent.createChooser(shareIntent, activity.getString(R.string.context_menu_share))
                        )
                    }
                    true
                }
                ID_BOOKMARK -> {
                    val appCtx = activity.applicationContext
                    scope.launch {
                        withContext(NonCancellable) {
                            QuranDatabaseManager.insertBookmark(appCtx, row)
                        }
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            onBookmarkChanged?.invoke()
                        }
                    }
                    true
                }
                ID_UNBOOKMARK -> {
                    val appCtx = activity.applicationContext
                    scope.launch {
                        withContext(NonCancellable) {
                            QuranDatabaseManager.removeBookmark(appCtx, row)
                        }
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            onBookmarkChanged?.invoke()
                        }
                    }
                    true
                }
                ID_SET_LAST_READ -> {
                    val appCtx = activity.applicationContext
                    scope.launch {
                        withContext(NonCancellable) {
                            val info = QuranDatabaseManager.getInfoRow(appCtx)
                            val updated = info.copy(
                                lastReadPointSura = row.suraNo,
                                lastReadPointVerse = row.verseNo,
                                lastReadPointViewMode = row.viewMode
                            )
                            QuranDatabaseManager.updateInfoRow(appCtx, updated)
                        }
                    }
                    true
                }
        else -> false
    }

    private fun formatVerseText(context: Context, row: AyahRow): String {
        val suraNames = context.resources.getStringArray(R.array.sura_names)
        val suraName = suraNames.getOrElse(row.suraNo - 1) { "" }
        val reference = if (row.verseNo <= 0) suraName else "$suraName ${row.suraNo}:${row.verseNo}"
        val cleanText = when {
            row.isEnglishWordByWord -> formatWordByWordText(row.text, "\n")
            row.isTurkishWordByWord -> formatWordByWordText(row.text, "@")
            else -> row.text
        }
        return if (row.translator.isNotBlank()) {
            "$cleanText ($reference, ${row.translator})"
        } else {
            "$cleanText ($reference)"
        }
    }

    private fun formatWordByWordText(raw: String, delimiter: String): String {
        val tokens = raw.split(delimiter)
        val parts = ArrayList<String>(tokens.size / 2 + 1)
        var i = 0
        while (i + 1 < tokens.size) {
            val arabic = tokens[i].trim()
            val meaning = tokens[i + 1].trim()
            i += 2
            when {
                arabic.isNotEmpty() && meaning.isNotEmpty() -> parts.add("$arabic ($meaning)")
                arabic.isNotEmpty() -> parts.add(arabic)
                meaning.isNotEmpty() -> parts.add(meaning)
            }
        }
        return if (parts.isNotEmpty()) parts.joinToString(" ") else raw.replace(delimiter, " ").trim()
    }

    private fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Quran Ayah", text))
    }
}
