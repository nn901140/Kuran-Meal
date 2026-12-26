package org.kuranmeal.app.ui

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch
import org.kuranmeal.app.R
import org.kuranmeal.app.data.TranslationDO
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.CmpTranslationOrderScreenBinding
import org.kuranmeal.app.databinding.ItemCmpOrderActiveBinding
import org.kuranmeal.app.databinding.ItemCmpOrderInactiveBinding
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranSettings
import java.util.Collections

class CmpTranslationOrderActivity : AppCompatActivity() {

    private lateinit var binding: CmpTranslationOrderScreenBinding
    private val activeItems = mutableListOf<TranslationDO>()
    private val inactiveItems = mutableListOf<TranslationDO>()
    private var allTranslations: List<TranslationDO> = emptyList()
    private var hasDragged = false

    private lateinit var activeAdapter: ActiveOrderAdapter
    private lateinit var inactiveAdapter: InactiveOrderAdapter
    private lateinit var itemTouchHelper: ItemTouchHelper
    private var resetDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = CmpTranslationOrderScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(this, binding.root)

        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.cmp_translation_order_screen)
            show()
        }

        setupRecyclerViews()
    }

    override fun onResume() {
        super.onResume()
        loadTranslations()
    }

    override fun onPause() {
        super.onPause()
        if (hasDragged) {
            hasDragged = false
            saveMergedOrder()
        }
    }

    override fun onDestroy() {
        resetDialog?.dismiss()
        resetDialog = null
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.cmp_translation_order_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.reset_cmp_translation_order_menu_item -> {
                showResetConfirmationDialog()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showResetConfirmationDialog() {
        resetDialog?.dismiss()
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.cmp_order_reset_dialog_title)
            .setMessage(R.string.cmp_order_reset_dialog_message)
            .setPositiveButton(R.string.cmp_order_reset_dialog_confirm) { _, _ ->
                QuranSettings.clearCmpTranslationOrder(this)
                loadTranslations()
            }
            .setNegativeButton(R.string.cmp_order_reset_dialog_cancel, null)
            .create()
        dialog.setOnDismissListener { if (resetDialog === dialog) resetDialog = null }
        resetDialog = dialog
        EdgeToEdgeHelper.applyDialogInsets(dialog)
        dialog.show()
    }

    private fun setupRecyclerViews() {
        activeAdapter = ActiveOrderAdapter(activeItems) { holder ->
            itemTouchHelper.startDrag(holder)
        }
        binding.rvActiveTranslations.layoutManager = LinearLayoutManager(this)
        binding.rvActiveTranslations.adapter = activeAdapter

        val touchCallback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            0
        ) {
            override fun isLongPressDragEnabled(): Boolean = true

            override fun isItemViewSwipeEnabled(): Boolean = false

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val fromPos = viewHolder.bindingAdapterPosition
                val toPos = target.bindingAdapterPosition
                if (fromPos == RecyclerView.NO_POSITION || toPos == RecyclerView.NO_POSITION) {
                    return false
                }
                if (fromPos < toPos) {
                    for (i in fromPos until toPos) {
                        Collections.swap(activeItems, i, i + 1)
                    }
                } else {
                    for (i in fromPos downTo toPos + 1) {
                        Collections.swap(activeItems, i, i - 1)
                    }
                }
                activeAdapter.notifyItemMoved(fromPos, toPos)
                hasDragged = true
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    binding.orderScrollView.requestDisallowInterceptTouchEvent(true)
                    viewHolder.itemView.setBackgroundColor(Color.parseColor("#333333"))
                    viewHolder.itemView.alpha = 0.92f
                    viewHolder.itemView.translationZ = 12f
                    viewHolder.itemView.scaleX = 1.01f
                    viewHolder.itemView.scaleY = 1.01f
                    if (viewHolder is ActiveOrderAdapter.ViewHolder) {
                        val accentColor = ContextCompat.getColor(
                            this@CmpTranslationOrderActivity,
                            R.color.teal_accent
                        )
                        ImageViewCompat.setImageTintList(
                            viewHolder.binding.ivDragHandle,
                            ColorStateList.valueOf(accentColor)
                        )
                    }
                }
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                val outValue = TypedValue()
                if (viewHolder.itemView.context.theme.resolveAttribute(
                        android.R.attr.selectableItemBackground,
                        outValue,
                        true
                    )
                ) {
                    viewHolder.itemView.setBackgroundResource(outValue.resourceId)
                } else {
                    viewHolder.itemView.background = null
                }
                viewHolder.itemView.alpha = 1.0f
                viewHolder.itemView.translationZ = 0f
                viewHolder.itemView.scaleX = 1.0f
                viewHolder.itemView.scaleY = 1.0f
                if (viewHolder is ActiveOrderAdapter.ViewHolder) {
                    ImageViewCompat.setImageTintList(
                        viewHolder.binding.ivDragHandle,
                        ColorStateList.valueOf(Color.parseColor("#9E9E9E"))
                    )
                }
                if (hasDragged) {
                    hasDragged = false
                    saveMergedOrder()
                }
            }
        }
        itemTouchHelper = ItemTouchHelper(touchCallback)
        itemTouchHelper.attachToRecyclerView(binding.rvActiveTranslations)

        inactiveAdapter = InactiveOrderAdapter(inactiveItems) { position, translation ->
            QuranSettings.removeCmpTranslationOrderId(this, translation.id)
            inactiveItems.removeAt(position)
            inactiveAdapter.notifyItemRemoved(position)
            updateEmptyStates()
        }
        binding.rvInactiveTranslations.layoutManager = LinearLayoutManager(this)
        binding.rvInactiveTranslations.adapter = inactiveAdapter
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun loadTranslations() {
        lifecycleScope.launch {
            val loaded = QuranDatabaseManager.getAllTranslations(
                this@CmpTranslationOrderActivity,
                forceReload = true
            )
            allTranslations = loaded
            val savedOrder = QuranSettings.getCmpTranslationOrder(this@CmpTranslationOrderActivity)
            val savedIdSet = savedOrder.toSet()

            activeItems.clear()
            activeItems.addAll(
                QuranSettings.sortTranslations(
                    this@CmpTranslationOrderActivity,
                    loaded.filter { it.isActive }
                )
            )

            inactiveItems.clear()
            inactiveItems.addAll(
                QuranSettings.sortTranslations(
                    this@CmpTranslationOrderActivity,
                    loaded.filter { !it.isActive && it.id in savedIdSet }
                )
            )

            activeAdapter.notifyDataSetChanged()
            inactiveAdapter.notifyDataSetChanged()
            updateEmptyStates()
        }
    }

    private fun saveMergedOrder() {
        val activeIds = activeItems.map { it.id }
        val activeIdSet = activeIds.toSet()
        val inactiveIdSet = allTranslations.asSequence()
            .filter { !it.isActive }
            .map { it.id }
            .toSet()

        val previousOrder = QuranSettings.getCmpTranslationOrder(this)
        val preservedInactiveIds = previousOrder.filter { id ->
            id !in activeIdSet && id in inactiveIdSet
        }

        val mergedOrder = (activeIds + preservedInactiveIds).distinct()
        QuranSettings.setCmpTranslationOrder(this, mergedOrder)
    }

    private fun updateEmptyStates() {
        val hasActive = activeItems.isNotEmpty()
        binding.rvActiveTranslations.visibility = if (hasActive) View.VISIBLE else View.GONE
        binding.tvActiveEmpty.visibility = if (hasActive) View.GONE else View.VISIBLE

        val hasInactive = inactiveItems.isNotEmpty()
        binding.rvInactiveTranslations.visibility = if (hasInactive) View.VISIBLE else View.GONE
        binding.tvInactiveEmpty.visibility = if (hasInactive) View.GONE else View.VISIBLE
    }

    private class ActiveOrderAdapter(
        private val items: List<TranslationDO>,
        private val onStartDrag: (RecyclerView.ViewHolder) -> Unit
    ) : RecyclerView.Adapter<ActiveOrderAdapter.ViewHolder>() {

        class ViewHolder(val binding: ItemCmpOrderActiveBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = ItemCmpOrderActiveBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return ViewHolder(binding)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.binding.tvTranslationTitle.text = items[position].translationTitle
            holder.binding.ivDragHandle.setOnTouchListener { v, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    onStartDrag(holder)
                }
                false
            }
        }

        override fun getItemCount(): Int = items.size
    }

    private class InactiveOrderAdapter(
        private val items: List<TranslationDO>,
        private val onRemoveClick: (Int, TranslationDO) -> Unit
    ) : RecyclerView.Adapter<InactiveOrderAdapter.ViewHolder>() {

        class ViewHolder(val binding: ItemCmpOrderInactiveBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = ItemCmpOrderInactiveBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return ViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.binding.tvTranslationTitle.text = items[position].translationTitle
            holder.binding.btnRemoveOrder.setOnClickListener {
                val adapterPos = holder.bindingAdapterPosition
                if (adapterPos != RecyclerView.NO_POSITION) {
                    onRemoveClick(adapterPos, items[adapterPos])
                }
            }
        }

        override fun getItemCount(): Int = items.size
    }
}
