package org.kuranmeal.app.ui.helper

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.databinding.AyahRowBinding
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranSettings
import java.util.Locale

class AyahAdapter(
    private val screenWidthPx: Int,
    private val onLongClick: (anchor: View, item: AyahRow, rawX: Float, rawY: Float) -> Unit
) : RecyclerView.Adapter<AyahAdapter.ViewHolder>() {

    private val items = mutableListOf<AyahRow>()

    fun submitList(newItems: List<AyahRow>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = AyahRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val binding: AyahRowBinding) :
        RecyclerView.ViewHolder(binding.root) {

        private var lastRawX = 0f
        private var lastRawY = 0f

        init {
            @SuppressLint("ClickableViewAccessibility")
            binding.root.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                }
                false
            }
        }

        fun bind(row: AyahRow) {
            val ctx = binding.root.context
            val textColor = QuranSettings.getTextColor(ctx)
            val textSize = QuranSettings.getTranslationTextSize(ctx).toFloat()
            val arabicTextSize = QuranSettings.getArabicTextSize(ctx).toFloat()

            binding.tvTranslationTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, (textSize - 3f).coerceAtLeast(11f))
            binding.tvTranslationTitle.setTextColor(textColor)
            binding.tvTranslationTitle.text = row.title

            binding.wordByWordContainer.removeAllViews()

            if (row.isEnglishWordByWord || row.isTurkishWordByWord) {
                binding.tvTranslationText.visibility = View.GONE
                binding.wordByWordContainer.visibility = View.VISIBLE
                val delimiter = if (row.isEnglishWordByWord) "\n" else "@"
                renderWordByWord(
                    container = binding.wordByWordContainer,
                    rawText = row.text,
                    textColor = textColor,
                    textSize = textSize,
                    arabicTextSize = arabicTextSize,
                    delimiter = delimiter
                )
            } else {
                binding.wordByWordContainer.visibility = View.GONE
                binding.tvTranslationText.visibility = View.VISIBLE

                val displaySpan = if (row.isTransliteration) {
                    val tajweed = applyTacveed(row.text)
                    row.text = tajweed.toString()
                    tajweed
                } else {
                    SpannableStringBuilder(row.text)
                }

                if (row.isArabic) {
                    binding.tvTranslationText.setTextSize(TypedValue.COMPLEX_UNIT_SP, arabicTextSize)
                    binding.tvTranslationText.setLineSpacing(0f, 1.3f)
                } else {
                    binding.tvTranslationText.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
                    binding.tvTranslationText.setLineSpacing(0f, 1.0f)
                }
                binding.tvTranslationText.setTextColor(textColor)

                if (row.viewMode == Constants.SEARCH_VIEW_MODE) {
                    highlightSearchTerms(displaySpan, row.searchWord.ifEmpty { QuranInfo.searchedWord })
                }

                binding.tvTranslationText.setText(displaySpan, TextView.BufferType.SPANNABLE)
            }

            binding.root.setOnLongClickListener { view ->
                onLongClick(view, row, lastRawX, lastRawY)
                true
            }
        }

        private fun applyTacveed(text: CharSequence): SpannableStringBuilder {
            val sb = SpannableStringBuilder(text)
            for (i in 0 until text.length) {
                val (replacement, span) = when (text[i].code) {
                    349 -> "s" to UnderlineSpan()
                    380 -> "z" to StyleSpan(Typeface.BOLD)
                    7693 -> "d" to StyleSpan(Typeface.BOLD)
                    7717 -> "h" to UnderlineSpan()
                    7723 -> "h" to StyleSpan(Typeface.BOLD)
                    7731 -> "k" to StyleSpan(Typeface.BOLD)
                    7779 -> "s" to StyleSpan(Typeface.BOLD)
                    7789 -> "t" to StyleSpan(Typeface.BOLD)
                    7829 -> "z" to UnderlineSpan()
                    else -> continue
                }
                sb.replace(i, i + 1, replacement)
                sb.setSpan(span, i, i + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            return sb
        }

        private fun highlightSearchTerms(sb: SpannableStringBuilder, query: String) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return
            val terms = when (QuranInfo.searchType) {
                Constants.SearchTypes.ALL_WORDS, Constants.SearchTypes.ANY_WORDS ->
                    trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
                Constants.SearchTypes.EXACT_PHRASE -> listOf(trimmed)
            }
            val locale = Locale.getDefault()
            val hayLower = sb.toString().lowercase(locale)
            for (term in terms) {
                val needle = term.lowercase(locale)
                if (needle.isEmpty()) continue
                var idx = 0
                while (idx < hayLower.length) {
                    val found = hayLower.indexOf(needle, idx)
                    if (found < 0) break
                    val end = (found + needle.length).coerceAtMost(sb.length)
                    sb.setSpan(
                        ForegroundColorSpan(Color.RED),
                        found,
                        end,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    idx = end
                }
            }
        }

        private fun renderWordByWord(
            container: LinearLayout,
            rawText: String,
            textColor: Int,
            textSize: Float,
            arabicTextSize: Float,
            delimiter: String
        ) {
            val ctx = container.context
            val density = ctx.resources.displayMetrics.density
            val tokens = rawText.split(delimiter)
            val horizontalPad = (16 * density).toInt()
            val maxWidth = (screenWidthPx - horizontalPad).coerceAtLeast(300)
            val marginH = (2 * density).toInt()
            val marginV = (3 * density).toInt()

            var widthSoFar = 0
            val currentRowPairs = mutableListOf<LinearLayout>()

            fun flushRow(isLastRow: Boolean) {
                if (currentRowPairs.isEmpty()) return
                val shouldJustify = !isLastRow && currentRowPairs.size > 2
                val rowLayout = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    orientation = LinearLayout.HORIZONTAL
                    gravity = if (shouldJustify) Gravity.CENTER_VERTICAL else Gravity.END
                }
                val reversed = currentRowPairs.reversed()
                for (j in reversed.indices) {
                    rowLayout.addView(reversed[j])
                    if (shouldJustify && j < reversed.lastIndex) {
                        rowLayout.addView(View(ctx).apply {
                            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                        })
                    }
                }
                container.addView(rowLayout)
                currentRowPairs.clear()
            }

            var i = 0
            while (i + 1 < tokens.size) {
                val arabicWord = tokens[i]
                val meaningWord = tokens[i + 1]
                i += 2

                val pairLayout = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        setMargins(marginH, marginV, marginH, marginV)
                    }
                }

                val tvArabic = TextView(ctx).apply {
                    text = arabicWord
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, arabicTextSize)
                    setLineSpacing(0f, 1.2f)
                    gravity = Gravity.CENTER
                    isSingleLine = true
                    setTextColor(textColor)
                }

                val tvMeaning = TextView(ctx).apply {
                    text = meaningWord
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, (textSize - 2.5f).coerceAtLeast(10f))
                    gravity = Gravity.CENTER
                    isSingleLine = true
                    setTextColor(textColor)
                }

                pairLayout.addView(tvArabic)
                pairLayout.addView(tvMeaning)
                pairLayout.measure(
                    View.MeasureSpec.UNSPECIFIED,
                    View.MeasureSpec.UNSPECIFIED
                )

                val itemWidth = pairLayout.measuredWidth + marginH * 2
                if (widthSoFar + itemWidth > maxWidth && currentRowPairs.isNotEmpty()) {
                    flushRow(isLastRow = false)
                    widthSoFar = itemWidth
                } else {
                    widthSoFar += itemWidth
                }
                currentRowPairs.add(pairLayout)
            }
            flushRow(isLastRow = true)
        }
    }
}
