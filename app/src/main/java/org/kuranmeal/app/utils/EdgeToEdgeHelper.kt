package org.kuranmeal.app.utils

import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import org.kuranmeal.app.R

object EdgeToEdgeHelper {

    fun applySystemBarInsets(
        activity: AppCompatActivity,
        rootView: View,
        applyTop: Boolean = true,
        applyBottom: Boolean = true,
        scrollTarget: View? = null,
        applyIme: Boolean = false
    ) {
        val statusBarColor = ContextCompat.getColor(activity, R.color.status_bar_dark)
        val statusStyle = SystemBarStyle.dark(statusBarColor)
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
        if (scrollTarget is ViewGroup) {
            scrollTarget.clipToPadding = false
        }

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, windowInsets ->
            val safeInsets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val rootInsets = ViewCompat.getRootWindowInsets(view)
            val rootBottom = rootInsets?.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
            )?.bottom ?: 0
            val imeBottom = if (applyIme) {
                maxOf(
                    windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom,
                    rootInsets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
                )
            } else {
                0
            }
            val bottomInset = maxOf(safeInsets.bottom, rootBottom, imeBottom)

            val newLeft = initialLeft + safeInsets.left
            val newTop = if (applyTop) initialTop + safeInsets.top else initialTop
            val newRight = initialRight + safeInsets.right
            val newBottom = if (applyBottom && scrollTarget == null) {
                initialBottom + bottomInset
            } else {
                initialBottom
            }

            if (view.paddingLeft != newLeft ||
                view.paddingTop != newTop ||
                view.paddingRight != newRight ||
                view.paddingBottom != newBottom
            ) {
                view.updatePadding(
                    left = newLeft,
                    top = newTop,
                    right = newRight,
                    bottom = newBottom
                )
            }

            if (applyBottom && scrollTarget != null) {
                val newTargetBottom = targetInitialBottom + bottomInset
                if (scrollTarget.paddingBottom != newTargetBottom) {
                    scrollTarget.updatePadding(bottom = newTargetBottom)
                }
            }

            windowInsets
        }
        requestApplyInsetsWhenAttached(rootView)
    }

    fun applyBottomPaddingOnly(targetView: View) {
        val initialBottom = targetView.paddingBottom
        if (targetView is ViewGroup) {
            targetView.clipToPadding = false
        }
        ViewCompat.setOnApplyWindowInsetsListener(targetView) { view, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val rootBottom = ViewCompat.getRootWindowInsets(view)?.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
            )?.bottom ?: 0
            val bottomInset = maxOf(bars.bottom, rootBottom)
            val newBottom = initialBottom + bottomInset
            if (view.paddingBottom != newBottom) {
                view.updatePadding(bottom = newBottom)
            }
            windowInsets
        }
        requestApplyInsetsWhenAttached(targetView)
    }

    private fun requestApplyInsetsWhenAttached(view: View) {
        if (view.isAttachedToWindow) {
            ViewCompat.requestApplyInsets(view)
        } else {
            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    ViewCompat.requestApplyInsets(v)
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            })
        }
    }
}
