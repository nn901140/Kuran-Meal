package org.kuranmeal.app.ui.helper

import android.content.Context
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.appcompat.widget.ListPopupWindow
import androidx.core.content.ContextCompat
import org.kuranmeal.app.R

class DropdownController(
    private val context: Context,
    private val anchor: TextView,
    private val onItemSelected: (index: Int) -> Unit
) {
    private var items: List<String> = emptyList()
    private var selectedIndex: Int = 0
    private var activePopup: ListPopupWindow? = null

    init {
        anchor.setOnClickListener {
            if (items.isNotEmpty()) {
                showPopup()
            }
        }
    }

    fun setItems(newItems: List<String>, initialIndex: Int = 0) {
        items = newItems
        if (items.isEmpty()) {
            anchor.text = ""
            selectedIndex = 0
            return
        }
        selectedIndex = initialIndex.coerceIn(0, items.lastIndex)
        anchor.text = items[selectedIndex]
    }

    fun setSelectedIndex(index: Int, notify: Boolean = false) {
        if (items.isEmpty()) return
        val clamped = index.coerceIn(0, items.lastIndex)
        selectedIndex = clamped
        anchor.text = items[clamped]
        if (notify) {
            onItemSelected(clamped)
        }
    }

    fun getSelectedIndex(): Int = selectedIndex

    fun dismiss() {
        activePopup?.dismiss()
        activePopup = null
    }

    private fun showPopup() {
        dismiss()
        val density = context.resources.displayMetrics.density
        val maxPopupHeight = (350 * density).toInt()
        val approxItemHeight = (44 * density).toInt()
        val borderPadding = (4 * density).toInt()
        val desiredHeight = (items.size * approxItemHeight + borderPadding)
            .coerceAtMost(maxPopupHeight)

        val popup = ListPopupWindow(context).apply {
            anchorView = anchor
            isModal = true
            width = anchor.width.coerceAtLeast((120 * density).toInt())
            height = if (items.size * approxItemHeight <= maxPopupHeight) {
                ListPopupWindow.WRAP_CONTENT
            } else {
                desiredHeight
            }
            horizontalOffset = 0
            verticalOffset = (4 * density).toInt()
            setBackgroundDrawable(ContextCompat.getDrawable(context, R.drawable.bg_dropdown_popup))
            setAdapter(ArrayAdapter(context, R.layout.spinner_dropdown_item, items))
            setSelection(selectedIndex)
            setOnItemClickListener { _, _, position, _ ->
                if (position in items.indices) {
                    selectedIndex = position
                    anchor.text = items[position]
                    onItemSelected(position)
                }
                dismiss()
            }
            setOnDismissListener {
                if (activePopup === this) {
                    activePopup = null
                }
            }
        }
        activePopup = popup
        popup.show()
    }
}
