package org.kuranmeal.app.ui.helper

import android.content.Context
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.kuranmeal.app.data.PhraseDO
import org.kuranmeal.app.databinding.PhraseRowBinding
import org.kuranmeal.app.utils.QuranSettings

class PhraseAdapter(
    private val onClick: (PhraseDO) -> Unit
) : RecyclerView.Adapter<PhraseAdapter.ViewHolder>() {

    private data class Style(val textColor: Int, val textSize: Float)

    private val items = mutableListOf<PhraseDO>()
    private var style: Style? = null
    private var recyclerContext: Context? = null

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        recyclerContext = recyclerView.context
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        recyclerContext = null
    }

    fun submitList(newItems: List<PhraseDO>) {
        val newStyle = recyclerContext?.let { readStyle(it) }
        style = newStyle
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    private fun readStyle(ctx: Context) = Style(
        textColor = QuranSettings.getTextColor(ctx),
        textSize = QuranSettings.getTranslationTextSize(ctx).toFloat()
    )

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = PhraseRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val binding: PhraseRowBinding) :
        RecyclerView.ViewHolder(binding.root) {

        private var appliedStyle: Style? = null

        fun bind(item: PhraseDO) {
            val st = style ?: readStyle(binding.root.context).also { style = it }
            if (appliedStyle !== st) {
                binding.tvPhrase.setTextColor(st.textColor)
                binding.tvArrow.setTextColor(st.textColor)
                binding.tvPhraseDesc.setTextColor(st.textColor)

                binding.tvPhrase.setTextSize(TypedValue.COMPLEX_UNIT_SP, st.textSize)
                binding.tvArrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, st.textSize + 1f)
                binding.tvPhraseDesc.setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    (st.textSize - 3f).coerceAtLeast(11f)
                )
                appliedStyle = st
            }

            binding.tvPhrase.text = item.phrase
            binding.tvPhraseDesc.text = item.description
            binding.tvPhraseDesc.visibility = if (item.description.isBlank()) View.GONE else View.VISIBLE
            binding.tvArrow.text = ">"

            binding.root.setOnClickListener {
                onClick(item)
            }
        }
    }
}
