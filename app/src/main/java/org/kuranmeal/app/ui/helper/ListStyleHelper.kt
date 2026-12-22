package org.kuranmeal.app.ui.helper

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.kuranmeal.app.R
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.PhraseDO
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranSettings

object ListStyleHelper {

    fun refreshPhraseListScreen(
        activity: AppCompatActivity,
        recyclerView: RecyclerView,
        backgroundTarget: View
    ) {
        setupStyledRecyclerView(activity, recyclerView, backgroundTarget)
    }

    fun setupStyledRecyclerView(
        context: Context,
        recyclerView: RecyclerView,
        backgroundTarget: View
    ) {
        backgroundTarget.setBackgroundResource(QuranSettings.getBackgroundDrawable(context))

        if (recyclerView.layoutManager == null) {
            recyclerView.layoutManager = LinearLayoutManager(context)
        }

        // Replace any previous divider decoration so theme updates cleanly on resume
        while (recyclerView.itemDecorationCount > 0) {
            recyclerView.removeItemDecorationAt(0)
        }

        val textColor = QuranSettings.getTextColor(context)
        val dividerDrawable: Drawable = object : ColorDrawable(textColor) {
            override fun getIntrinsicHeight(): Int = 1
        }
        val decoration = DividerItemDecoration(context, DividerItemDecoration.VERTICAL).apply {
            setDrawable(dividerDrawable)
        }
        recyclerView.addItemDecoration(decoration)
    }

    fun initAyahListScreen(
        activity: AppCompatActivity,
        root: View,
        recyclerView: RecyclerView,
        backgroundTarget: View? = null,
        searchType: Constants.SearchTypes? = null,
        searchedWord: String? = null,
        onBookmarkChanged: (() -> Unit)? = null
    ): AyahAdapter {
        EdgeToEdgeHelper.applySystemBarInsets(activity, root, scrollTarget = recyclerView)
        activity.supportActionBar?.show()
        val widthPx = activity.resources.displayMetrics.widthPixels
        val adapter = AyahAdapter(widthPx, searchType, searchedWord) { anchor, item, rawX, rawY ->
            VerseContextActions.showPopupMenu(
                activity,
                anchor,
                item,
                rawX,
                rawY,
                activity.lifecycleScope,
                onBookmarkChanged
            )
        }
        recyclerView.adapter = adapter
        if (backgroundTarget != null) {
            setupStyledRecyclerView(activity, recyclerView, backgroundTarget)
        }
        return adapter
    }

    fun initPhraseListScreen(
        activity: AppCompatActivity,
        root: View,
        recyclerView: RecyclerView,
        onClick: (PhraseDO) -> Unit
    ): PhraseAdapter {
        EdgeToEdgeHelper.applySystemBarInsets(activity, root, scrollTarget = recyclerView)
        activity.supportActionBar?.show()
        return PhraseAdapter(onClick).also { recyclerView.adapter = it }
    }
}
