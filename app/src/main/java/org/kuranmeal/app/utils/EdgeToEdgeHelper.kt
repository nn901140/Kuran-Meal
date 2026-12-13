package org.kuranmeal.app.utils

import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

object EdgeToEdgeHelper {
    private const val TAG_TOP_SCRIM = "edge_top_scrim"
    private const val TAG_NAV_LEFT_SCRIM = "edge_nav_left_scrim"
    private const val TAG_NAV_RIGHT_SCRIM = "edge_nav_right_scrim"
    private const val TAG_NAV_BOTTOM_SCRIM = "edge_nav_bottom_scrim"

    fun applySystemBarInsets(
        activity: AppCompatActivity,
        rootView: View,
        applyTop: Boolean = true,
        applyBottom: Boolean = true,
        scrollTarget: View? = null
    ) {
        val statusStyle = SystemBarStyle.dark(Color.BLACK)
        val navStyle = SystemBarStyle.dark(Color.BLACK)
        activity.enableEdgeToEdge(statusBarStyle = statusStyle, navigationBarStyle = navStyle)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activity.window.isNavigationBarContrastEnforced = false
        }

        val initialLeft = rootView.paddingLeft
        val initialTop = rootView.paddingTop
        val initialRight = rootView.paddingRight
        val initialBottom = rootView.paddingBottom
        val targetInitialBottom = scrollTarget?.paddingBottom ?: 0

        val decor = activity.window.decorView as? ViewGroup

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, windowInsets ->
            val safeInsets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val navigationBars = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.updatePadding(
                left = initialLeft + safeInsets.left,
                top = if (applyTop) initialTop + safeInsets.top else initialTop,
                right = initialRight + safeInsets.right,
                bottom = if (applyBottom && scrollTarget == null) initialBottom + safeInsets.bottom else initialBottom
            )
            if (applyBottom && scrollTarget != null) {
                scrollTarget.updatePadding(bottom = targetInitialBottom + safeInsets.bottom)
            }
            val rootInsets = ViewCompat.getRootWindowInsets(view) ?: windowInsets
            val statusBarTop = rootInsets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            decor?.let { d ->
                updateScrim(d, TAG_TOP_SCRIM, statusBarTop, Gravity.TOP)
                updateSideScrim(d, TAG_NAV_LEFT_SCRIM, safeInsets.left, Gravity.LEFT)
                updateSideScrim(d, TAG_NAV_RIGHT_SCRIM, safeInsets.right, Gravity.RIGHT)
                updateScrim(d, TAG_NAV_BOTTOM_SCRIM, navigationBars.bottom, Gravity.BOTTOM)
            }
            windowInsets
        }
    }

    fun applyBottomPaddingOnly(targetView: View) {
        val initialBottom = targetView.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(targetView) { view, windowInsets ->
            val bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(bottom = initialBottom + bars.bottom)
            windowInsets
        }
    }

    private fun updateScrim(decor: ViewGroup, tag: String, heightPx: Int, gravity: Int) {
        var scrim = decor.findViewWithTag<View>(tag)
        if (heightPx <= 0) {
            scrim?.visibility = View.GONE
            return
        }
        if (scrim == null) {
            scrim = View(decor.context).apply {
                this.tag = tag
                setBackgroundColor(Color.BLACK)
            }
            decor.addView(
                scrim,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx, gravity)
            )
        } else {
            val lp = scrim.layoutParams as? FrameLayout.LayoutParams
            if (lp != null && lp.height != heightPx) {
                lp.height = heightPx
                scrim.layoutParams = lp
            }
            scrim.visibility = View.VISIBLE
        }
    }

    private fun updateSideScrim(decor: ViewGroup, tag: String, widthPx: Int, gravity: Int) {
        var scrim = decor.findViewWithTag<View>(tag)
        if (widthPx <= 0) {
            scrim?.visibility = View.GONE
            return
        }
        if (scrim == null) {
            scrim = View(decor.context).apply {
                this.tag = tag
                setBackgroundColor(Color.BLACK)
            }
            decor.addView(
                scrim,
                FrameLayout.LayoutParams(widthPx, ViewGroup.LayoutParams.MATCH_PARENT, gravity)
            )
        } else {
            val lp = scrim.layoutParams as? FrameLayout.LayoutParams
            if (lp != null && (lp.width != widthPx || lp.gravity != gravity)) {
                lp.width = widthPx
                lp.gravity = gravity
                scrim.layoutParams = lp
            }
            scrim.visibility = View.VISIBLE
        }
        scrim.bringToFront()
    }
}
