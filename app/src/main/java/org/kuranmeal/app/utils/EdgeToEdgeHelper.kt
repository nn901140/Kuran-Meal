package org.kuranmeal.app.utils

import android.app.Dialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import org.kuranmeal.app.R
import java.util.Collections
import java.util.WeakHashMap

object EdgeToEdgeHelper {

    private val dialogInsetsApplied =
        Collections.newSetFromMap(WeakHashMap<View, Boolean>())

    @Suppress("UNUSED_PARAMETER", "DEPRECATION")
    fun applySystemBarInsets(
        activity: AppCompatActivity,
        rootView: View,
        applyTop: Boolean = true,
        applyBottom: Boolean = true,
        scrollTarget: View? = null,
        applyIme: Boolean = false
    ) {
        val statusColor = ContextCompat.getColor(activity, R.color.status_bar_dark)
        val navColor = Color.BLACK
        val window = activity.window

        if (Build.VERSION.SDK_INT < 35) {
            // On Android 8–14 (API 26–34), keep standard non-overlapping system bars so
            // ActionBar, PagerTabStrip, and IME adjustResize never collide with decor padding.
            WindowCompat.setDecorFitsSystemWindows(window, true)
            window.statusBarColor = statusColor
            window.navigationBarColor = navColor
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
            return
        }

        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(statusColor),
            navigationBarStyle = SystemBarStyle.dark(navColor)
        )
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val decor = window.decorView
        val bars = BarsDrawable(
            contentColor = windowContentColor(activity),
            statusColor = statusColor,
            navColor = navColor
        )
        decor.background = bars

        val insetTarget = decor.findViewById<View>(androidx.appcompat.R.id.action_bar_root)
            ?: decor.findViewById<View>(android.R.id.content)
            ?: rootView

        ViewCompat.setOnApplyWindowInsetsListener(insetTarget) { view, windowInsets ->
            val status = windowInsets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.captionBar()
            )
            val navigation = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val cutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val barsInsets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val imeBottom = if (applyIme) {
                windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            } else {
                0
            }
            bars.update(status, navigation, cutout)
            val left = barsInsets.left
            val top = if (applyTop) barsInsets.top else 0
            val right = barsInsets.right
            val bottom = if (applyBottom) maxOf(barsInsets.bottom, imeBottom) else imeBottom
            if (view.paddingLeft != left ||
                view.paddingTop != top ||
                view.paddingRight != right ||
                view.paddingBottom != bottom
            ) {
                view.setPadding(left, top, right, bottom)
            }
            if (!applyBottom) windowInsets else WindowInsetsCompat.CONSUMED
        }
        requestApplyInsetsWhenAttached(insetTarget)
    }

    fun applyBottomPaddingOnly(targetView: View) {
        if (Build.VERSION.SDK_INT < 35) return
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
            val insetRoot = view.rootView.findViewById<View>(androidx.appcompat.R.id.action_bar_root)
                ?: view.rootView
            val alreadyPadded = insetRoot.paddingBottom >= bottomInset && bottomInset > 0
            val newBottom = if (alreadyPadded || bottomInset == 0) {
                initialBottom
            } else {
                initialBottom + bottomInset
            }
            if (view.paddingBottom != newBottom) {
                view.updatePadding(bottom = newBottom)
            }
            windowInsets
        }
        requestApplyInsetsWhenAttached(targetView)
    }

    fun applyDialogInsets(dialog: Dialog) {
        if (Build.VERSION.SDK_INT < 35) return
        val decor = dialog.window?.decorView ?: return
        if (!dialogInsetsApplied.add(decor)) return
        val alreadyApplied = ViewCompat.getRootWindowInsets(decor)?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        ) ?: Insets.NONE
        val initialLeft = (decor.paddingLeft - alreadyApplied.left).coerceAtLeast(0)
        val initialTop = (decor.paddingTop - alreadyApplied.top).coerceAtLeast(0)
        val initialRight = (decor.paddingRight - alreadyApplied.right).coerceAtLeast(0)
        val initialBottom = (decor.paddingBottom - alreadyApplied.bottom).coerceAtLeast(0)
        ViewCompat.setOnApplyWindowInsetsListener(decor) { view, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val left = initialLeft + bars.left
            val top = initialTop + bars.top
            val right = initialRight + bars.right
            val bottom = initialBottom + bars.bottom
            if (view.paddingLeft != left ||
                view.paddingTop != top ||
                view.paddingRight != right ||
                view.paddingBottom != bottom
            ) {
                view.setPadding(left, top, right, bottom)
            }
            WindowInsetsCompat.CONSUMED
        }
        requestApplyInsetsWhenAttached(decor)
    }

    private fun windowContentColor(activity: AppCompatActivity): Int {
        val typed = TypedValue()
        if (!activity.theme.resolveAttribute(android.R.attr.windowBackground, typed, true)) {
            return Color.WHITE
        }
        if (typed.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) {
            return typed.data
        }
        val drawable = if (typed.resourceId != 0) {
            ContextCompat.getDrawable(activity, typed.resourceId)
        } else {
            null
        }
        return (drawable as? ColorDrawable)?.color ?: Color.WHITE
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

    private class BarsDrawable(
        contentColor: Int,
        private val statusColor: Int,
        private val navColor: Int
    ) : LayerDrawable(arrayOf(ColorDrawable(contentColor), BarStrips())) {

        private val strips = getDrawable(1) as BarStrips

        init {
            strips.statusColor = statusColor
            strips.navColor = navColor
        }

        fun update(status: Insets, navigation: Insets, cutout: Insets) {
            strips.status = status
            strips.navigation = navigation
            strips.cutout = cutout
            strips.statusColor = statusColor
            strips.navColor = navColor
            invalidateSelf()
        }

        private class BarStrips : Drawable() {
            var status: Insets = Insets.NONE
            var navigation: Insets = Insets.NONE
            var cutout: Insets = Insets.NONE
            var statusColor: Int = Color.BLACK
            var navColor: Int = Color.BLACK
            private val paint = Paint()

            override fun draw(canvas: Canvas) {
                val width = bounds.width().toFloat()
                val height = bounds.height().toFloat()
                if (width <= 0f || height <= 0f) return
                paint.color = statusColor
                drawEdges(canvas, width, height, status)
                paint.color = navColor
                drawEdges(canvas, width, height, navigation)
                drawCutout(canvas, width, height)
            }

            private fun drawEdges(canvas: Canvas, width: Float, height: Float, insets: Insets) {
                if (insets.top > 0) {
                    canvas.drawRect(0f, 0f, width, insets.top.toFloat(), paint)
                }
                if (insets.bottom > 0) {
                    canvas.drawRect(0f, height - insets.bottom, width, height, paint)
                }
                if (insets.left > 0) {
                    canvas.drawRect(0f, 0f, insets.left.toFloat(), height, paint)
                }
                if (insets.right > 0) {
                    canvas.drawRect(width - insets.right, 0f, width, height, paint)
                }
            }

            private fun drawCutout(canvas: Canvas, width: Float, height: Float) {
                val cutout = this.cutout
                if (cutout == Insets.NONE) return
                if (cutout.left > 0) {
                    canvas.drawRect(0f, 0f, cutout.left.toFloat(), height, paint)
                }
                if (cutout.right > 0) {
                    canvas.drawRect(width - cutout.right, 0f, width, height, paint)
                }
                val statusTop = status.top
                if (cutout.top > statusTop) {
                    canvas.drawRect(0f, statusTop.toFloat(), width, cutout.top.toFloat(), paint)
                }
                val navBottom = navigation.bottom
                if (cutout.bottom > navBottom) {
                    canvas.drawRect(
                        0f,
                        height - cutout.bottom,
                        width,
                        height - navBottom,
                        paint
                    )
                }
            }

            override fun setAlpha(alpha: Int) = Unit

            override fun setColorFilter(colorFilter: ColorFilter?) = Unit

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }
    }
}
