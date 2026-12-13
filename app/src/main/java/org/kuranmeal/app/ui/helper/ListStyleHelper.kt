package org.kuranmeal.app.ui.helper

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.kuranmeal.app.utils.QuranSettings

object ListStyleHelper {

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
}
