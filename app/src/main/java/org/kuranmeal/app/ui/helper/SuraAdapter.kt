package org.kuranmeal.app.ui.helper

import android.content.Context
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import org.kuranmeal.app.R
import org.kuranmeal.app.data.SuraRow
import org.kuranmeal.app.databinding.SuraRowBinding
import org.kuranmeal.app.utils.QuranSettings

class SuraAdapter(
    private val onClick: (position: Int, item: SuraRow) -> Unit
) : RecyclerView.Adapter<SuraAdapter.ViewHolder>() {

    /** Настройки и строки ресурсов читаются один раз, а не на каждую строку. */
    private data class Style(
        val textColor: Int,
        val textSize: Float,
        val makki: String,
        val madani: String,
        val ayahs: String,
        val page: String
    )

    private var items: List<SuraRow> = emptyList()
    private var style: Style? = null
    private var recyclerContext: Context? = null

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        recyclerContext = recyclerView.context
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        recyclerContext = null
    }

    fun submitList(newItems: List<SuraRow>) {
        val old = items
        val list = ArrayList(newItems)
        val newStyle = recyclerContext?.let { readStyle(it) }
        val styleChanged = newStyle == null || newStyle != style
        style = newStyle
        items = list

        when {
            old.isEmpty() && list.isEmpty() -> Unit
            old.isEmpty() -> notifyItemRangeInserted(0, list.size)
            list.isEmpty() -> notifyItemRangeRemoved(0, old.size)
            styleChanged -> notifyDataSetChanged()
            else -> DiffUtil.calculateDiff(DiffCallback(old, list), false).dispatchUpdatesTo(this)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = SuraRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    private fun readStyle(ctx: Context) = Style(
        textColor = QuranSettings.getTextColor(ctx),
        textSize = QuranSettings.getTranslationTextSize(ctx).toFloat(),
        makki = ctx.getString(R.string.string_makki),
        madani = ctx.getString(R.string.string_madani),
        ayahs = ctx.getString(R.string.string_ayahs),
        page = ctx.getString(R.string.string_page)
    )

    private class DiffCallback(
        private val old: List<SuraRow>,
        private val new: List<SuraRow>
    ) : DiffUtil.Callback() {
        override fun getOldListSize() = old.size
        override fun getNewListSize() = new.size
        override fun areItemsTheSame(oldPos: Int, newPos: Int) =
            old[oldPos].suraNo == new[newPos].suraNo
        override fun areContentsTheSame(oldPos: Int, newPos: Int) =
            old[oldPos] == new[newPos]
    }

    inner class ViewHolder(private val binding: SuraRowBinding) :
        RecyclerView.ViewHolder(binding.root) {

        private var appliedStyle: Style? = null

        init {
            binding.root.setOnClickListener {
                val pos = bindingAdapterPosition
                val item = items.getOrNull(pos) ?: return@setOnClickListener
                onClick(pos, item)
            }
        }

        fun bind(row: SuraRow) {
            val st = style ?: readStyle(binding.root.context).also { style = it }

            if (appliedStyle !== st) {
                binding.tvSuraTitle1.setTextColor(st.textColor)
                binding.tvSuraTitle2.setTextColor(st.textColor)
                binding.tvSuraText.setTextColor(st.textColor)

                binding.tvSuraTitle1.setTextSize(TypedValue.COMPLEX_UNIT_SP, st.textSize)
                binding.tvSuraTitle2.setTextSize(TypedValue.COMPLEX_UNIT_SP, st.textSize)
                binding.tvSuraText.setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    (st.textSize - 5f).coerceAtLeast(10f)
                )
                appliedStyle = st
            }

            val makkiStr = if (row.isMakki) st.makki else st.madani

            binding.tvSuraTitle1.text = "${row.suraNo}. ${row.name}"
            binding.tvSuraTitle2.text = row.arabicName
            binding.tvSuraText.text =
                "${row.meaning} / ${row.numberOfVerse} ${st.ayahs} / $makkiStr / ${st.page} ${row.pageNo}"
        }
    }
}
