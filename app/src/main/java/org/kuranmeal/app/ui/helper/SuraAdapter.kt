package org.kuranmeal.app.ui.helper

import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.kuranmeal.app.R
import org.kuranmeal.app.data.SuraRow
import org.kuranmeal.app.databinding.SuraRowBinding
import org.kuranmeal.app.utils.QuranSettings

class SuraAdapter(
    private val onClick: (position: Int, item: SuraRow) -> Unit
) : RecyclerView.Adapter<SuraAdapter.ViewHolder>() {

    private val items = mutableListOf<SuraRow>()

    fun submitList(newItems: List<SuraRow>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = SuraRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(position, items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val binding: SuraRowBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(position: Int, row: SuraRow) {
            val ctx = binding.root.context
            val textColor = QuranSettings.getTextColor(ctx)
            val textSize = QuranSettings.getTranslationTextSize(ctx).toFloat()

            binding.tvSuraTitle1.setTextColor(textColor)
            binding.tvSuraTitle2.setTextColor(textColor)
            binding.tvSuraText.setTextColor(textColor)

            binding.tvSuraTitle1.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
            binding.tvSuraTitle2.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
            binding.tvSuraText.setTextSize(TypedValue.COMPLEX_UNIT_SP, (textSize - 5f).coerceAtLeast(10f))

            val makkiStr = ctx.getString(if (row.isMakki) R.string.string_makki else R.string.string_madani)
            val ayahsStr = ctx.getString(R.string.string_ayahs)
            val pageStr = ctx.getString(R.string.string_page)

            binding.tvSuraTitle1.text = "${row.suraNo}. ${row.name}"
            binding.tvSuraTitle2.text = row.arabicName
            binding.tvSuraText.text =
                "${row.meaning} / ${row.numberOfVerse} $ayahsStr / $makkiStr / $pageStr ${row.pageNo}"

            binding.root.setOnClickListener {
                onClick(position, row)
            }
        }
    }
}
