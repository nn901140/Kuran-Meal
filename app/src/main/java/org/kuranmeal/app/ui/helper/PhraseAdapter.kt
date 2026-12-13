package org.kuranmeal.app.ui.helper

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

    private val items = mutableListOf<PhraseDO>()

    fun submitList(newItems: List<PhraseDO>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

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

        fun bind(item: PhraseDO) {
            val ctx = binding.root.context
            val textColor = QuranSettings.getTextColor(ctx)
            val textSize = QuranSettings.getTranslationTextSize(ctx).toFloat()

            binding.tvPhrase.setTextColor(textColor)
            binding.tvArrow.setTextColor(textColor)
            binding.tvPhraseDesc.setTextColor(textColor)

            binding.tvPhrase.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
            binding.tvArrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize + 1f)
            binding.tvPhraseDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, (textSize - 3f).coerceAtLeast(11f))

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
