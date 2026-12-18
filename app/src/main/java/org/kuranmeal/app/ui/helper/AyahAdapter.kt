package org.kuranmeal.app.ui.helper

import android.annotation.SuppressLint
import android.content.Context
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
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import org.kuranmeal.app.common.Constants
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.databinding.AyahRowBinding
import org.kuranmeal.app.utils.QuranInfo
import org.kuranmeal.app.utils.QuranSettings
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

class AyahAdapter(
    private val screenWidthPx: Int,
    private val onLongClick: (anchor: View, item: AyahRow, rawX: Float, rawY: Float) -> Unit
) : RecyclerView.Adapter<AyahAdapter.ViewHolder>() {

    /** Снимок настроек: читается один раз, а не на каждую строку. */
    private data class Style(
        val textColor: Int,
        val textSize: Float,
        val arabicTextSize: Float,
        val searchType: Constants.SearchTypes,
        val searchedWord: String
    )

    private class PairViews(val root: LinearLayout, val arabic: TextView, val meaning: TextView)

    private var items: List<AyahRow> = emptyList()
    private var style: Style? = null
    private var recyclerContext: Context? = null

    // Результат applyTacveed для транслитерации (с подчёркиванием/жирным).
    // Нужен, потому что bind() ранее перезаписывал row.text и при повторном
    // биндинге форматирование терялось.
    private val translitCache = IdentityHashMap<AyahRow, SpannableStringBuilder>()

    // Кэш разбора поискового запроса на слова.
    private var termsQuery = ""
    private var termsType: Constants.SearchTypes? = null
    private var terms: List<String> = emptyList()

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        recyclerContext = recyclerView.context
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        recyclerContext = null
    }

    fun submitList(newItems: List<AyahRow>) {
        val old = items
        val newStyle = recyclerContext?.let { readStyle(it) }
        val styleChanged = newStyle == null || newStyle != style
        style = newStyle
        pruneTranslitCache(newItems)
        items = newItems

        when {
            old.isEmpty() && newItems.isEmpty() -> Unit
            old.isEmpty() -> notifyItemRangeInserted(0, newItems.size)
            newItems.isEmpty() -> notifyItemRangeRemoved(0, old.size)
            // Настройки поменялись — все строки надо перерисовать.
            styleChanged -> notifyDataSetChanged()
            else -> DiffUtil.calculateDiff(DiffCallback(old, newItems), false).dispatchUpdatesTo(this)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = AyahRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    private fun readStyle(ctx: Context) = Style(
        textColor = QuranSettings.getTextColor(ctx),
        textSize = QuranSettings.getTranslationTextSize(ctx).toFloat(),
        arabicTextSize = QuranSettings.getArabicTextSize(ctx).toFloat(),
        searchType = QuranInfo.searchType,
        searchedWord = QuranInfo.searchedWord
    )

    private fun pruneTranslitCache(newList: List<AyahRow>) {
        if (translitCache.isEmpty()) return
        val keep = Collections.newSetFromMap(IdentityHashMap<AyahRow, Boolean>())
        keep.addAll(newList)
        translitCache.keys.retainAll(keep)
    }

    private fun translitFor(row: AyahRow): SpannableStringBuilder =
        translitCache.getOrPut(row) {
            val sb = applyTacveed(row.text)
            // Сохраняем прежнее поведение: копирование/закладки получают уже
            // преобразованный текст.
            row.text = sb.toString()
            sb
        }

    private fun replacementFor(c: Char): Char = when (c.code) {
        349 -> 's'
        380 -> 'z'
        7693 -> 'd'
        7717 -> 'h'
        7723 -> 'h'
        7731 -> 'k'
        7779 -> 's'
        7789 -> 't'
        7829 -> 'z'
        else -> NO_CHAR
    }

    private fun isUnderlined(c: Char): Boolean {
        val code = c.code
        return code == 349 || code == 7717 || code == 7829
    }

    /** Один проход; замена 1 символа на 1, поэтому индексы не сдвигаются. */
    private fun applyTacveed(text: String): SpannableStringBuilder {
        val n = text.length
        val out = CharArray(n)
        var kinds: ByteArray? = null
        for (i in 0 until n) {
            val c = text[i]
            val r = replacementFor(c)
            if (r == NO_CHAR) {
                out[i] = c
            } else {
                out[i] = r
                if (kinds == null) kinds = ByteArray(n)
                kinds[i] = if (isUnderlined(c)) 1 else 2
            }
        }
        val sb = SpannableStringBuilder(String(out))
        if (kinds != null) {
            for (i in 0 until n) {
                when (kinds[i].toInt()) {
                    1 -> sb.setSpan(UnderlineSpan(), i, i + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    2 -> sb.setSpan(StyleSpan(Typeface.BOLD), i, i + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }
        return sb
    }

    private fun termsFor(query: String, type: Constants.SearchTypes): List<String> {
        if (query == termsQuery && type == termsType) return terms
        val result = when (type) {
            Constants.SearchTypes.ALL_WORDS, Constants.SearchTypes.ANY_WORDS ->
                query.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
            Constants.SearchTypes.EXACT_PHRASE -> listOf(query)
        }
        termsQuery = query
        termsType = type
        terms = result
        return result
    }

    private fun highlightSearchTerms(sb: SpannableStringBuilder, query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val searchTerms = termsFor(trimmed, QuranInfo.searchType)
        if (searchTerms.isEmpty()) return

        val locale = Locale.getDefault()
        val hay = sb.toString()
        val hayLower = hay.lowercase(locale)
        // lowercase(locale) может изменить длину (например, 'İ'); тогда индексы
        // сместились бы, поэтому в этом случае ищем без перевода в нижний регистр.
        val sameLength = hayLower.length == hay.length

        for (term in searchTerms) {
            val needle = if (sameLength) term.lowercase(locale) else term
            if (needle.isEmpty()) continue
            var idx = 0
            while (idx < hay.length) {
                val found = if (sameLength) {
                    hayLower.indexOf(needle, idx)
                } else {
                    hay.indexOf(needle, idx, ignoreCase = true)
                }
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

    private class DiffCallback(
        private val old: List<AyahRow>,
        private val new: List<AyahRow>
    ) : DiffUtil.Callback() {
        override fun getOldListSize() = old.size
        override fun getNewListSize() = new.size

        override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean {
            val a = old[oldPos]
            val b = new[newPos]
            return a.suraNo == b.suraNo &&
                a.verseNo == b.verseNo &&
                a.translatorId == b.translatorId &&
                a.viewMode == b.viewMode
        }

        override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
            old[oldPos] == new[newPos]
    }

    inner class ViewHolder(private val binding: AyahRowBinding) :
        RecyclerView.ViewHolder(binding.root) {

        private var lastRawX = 0f
        private var lastRawY = 0f
        private var appliedStyle: Style? = null

        private val density = binding.root.resources.displayMetrics.density
        private val marginH = (2 * density).toInt()
        private val marginV = (3 * density).toInt()
        private val maxWidth = (screenWidthPx - (16 * density).toInt()).coerceAtLeast(300)

        // Пулы view для пословного перевода: переиспользуем вместо создания заново.
        private val freePairs = ArrayList<PairViews>()
        private val freeRows = ArrayList<LinearLayout>()
        private val freeSpacers = ArrayList<View>()
        private val currentRowPairs = ArrayList<PairViews>()

        init {
            @SuppressLint("ClickableViewAccessibility")
            binding.root.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                }
                false
            }
            binding.root.setOnLongClickListener { view ->
                val item = items.getOrNull(bindingAdapterPosition)
                    ?: return@setOnLongClickListener false
                onLongClick(view, item, lastRawX, lastRawY)
                true
            }
        }

        fun bind(row: AyahRow) {
            val ctx = binding.root.context
            val st = style ?: readStyle(ctx).also { style = it }

            if (appliedStyle !== st) {
                binding.tvTranslationTitle.setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    (st.textSize - 3f).coerceAtLeast(11f)
                )
                binding.tvTranslationTitle.setTextColor(st.textColor)
                binding.tvTranslationText.setTextColor(st.textColor)
                appliedStyle = st
            }
            binding.tvTranslationTitle.text = row.title

            recycleWordViews()

            if (row.isEnglishWordByWord || row.isTurkishWordByWord) {
                binding.tvTranslationText.visibility = View.GONE
                binding.wordByWordContainer.visibility = View.VISIBLE
                val delimiter = if (row.isEnglishWordByWord) "\n" else "@"
                renderWordByWord(row, st, delimiter)
            } else {
                binding.wordByWordContainer.visibility = View.GONE
                binding.tvTranslationText.visibility = View.VISIBLE

                val base: CharSequence = if (row.isTransliteration) translitFor(row) else row.text

                if (row.isArabic) {
                    binding.tvTranslationText.setTextSize(TypedValue.COMPLEX_UNIT_SP, st.arabicTextSize)
                    binding.tvTranslationText.setLineSpacing(0f, 1.3f)
                } else {
                    binding.tvTranslationText.setTextSize(TypedValue.COMPLEX_UNIT_SP, st.textSize)
                    binding.tvTranslationText.setLineSpacing(0f, 1.0f)
                }

                val display: CharSequence = if (row.viewMode == Constants.SEARCH_VIEW_MODE) {
                    SpannableStringBuilder(base).also {
                        highlightSearchTerms(it, row.searchWord.ifEmpty { QuranInfo.searchedWord })
                    }
                } else {
                    base
                }
                binding.tvTranslationText.setText(display, TextView.BufferType.SPANNABLE)
            }
        }

        // ---- пословный перевод ----

        private fun recycleWordViews() {
            val container = binding.wordByWordContainer
            val rowCount = container.childCount
            if (rowCount == 0) return
            for (r in 0 until rowCount) {
                val rowLayout = container.getChildAt(r) as LinearLayout
                for (c in 0 until rowLayout.childCount) {
                    val v = rowLayout.getChildAt(c)
                    val tag = v.tag
                    if (tag is PairViews) freePairs.add(tag) else freeSpacers.add(v)
                }
                rowLayout.removeAllViews()
                freeRows.add(rowLayout)
            }
            container.removeAllViews()
        }

        private fun obtainPair(ctx: Context): PairViews {
            if (freePairs.isNotEmpty()) return freePairs.removeAt(freePairs.lastIndex)
            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(marginH, marginV, marginH, marginV) }
            }
            val arabic = TextView(ctx).apply {
                setLineSpacing(0f, 1.2f)
                gravity = Gravity.CENTER
                isSingleLine = true
            }
            val meaning = TextView(ctx).apply {
                gravity = Gravity.CENTER
                isSingleLine = true
            }
            root.addView(arabic)
            root.addView(meaning)
            return PairViews(root, arabic, meaning).also { root.tag = it }
        }

        private fun obtainRow(ctx: Context): LinearLayout {
            if (freeRows.isNotEmpty()) return freeRows.removeAt(freeRows.lastIndex)
            return LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                orientation = LinearLayout.HORIZONTAL
            }
        }

        private fun obtainSpacer(ctx: Context): View {
            if (freeSpacers.isNotEmpty()) return freeSpacers.removeAt(freeSpacers.lastIndex)
            return View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            }
        }

        private fun flushRow(ctx: Context, isLastRow: Boolean) {
            if (currentRowPairs.isEmpty()) return
            val shouldJustify = !isLastRow && currentRowPairs.size > 2
            val rowLayout = obtainRow(ctx)
            rowLayout.gravity = if (shouldJustify) Gravity.CENTER_VERTICAL else Gravity.END
            // Порядок справа налево, как и раньше (раньше через reversed()).
            var j = currentRowPairs.lastIndex
            while (j >= 0) {
                rowLayout.addView(currentRowPairs[j].root)
                if (shouldJustify && j > 0) rowLayout.addView(obtainSpacer(ctx))
                j--
            }
            binding.wordByWordContainer.addView(rowLayout)
            currentRowPairs.clear()
        }

        private fun renderWordByWord(row: AyahRow, st: Style, delimiter: String) {
            val ctx = binding.root.context
            val tokens = row.wordByWordTokens ?: row.text.split(delimiter)
            val meaningSize = (st.textSize - 2.5f).coerceAtLeast(10f)

            currentRowPairs.clear()
            var widthSoFar = 0

            var i = 0
            while (i + 1 < tokens.size) {
                val arabicWord = tokens[i]
                val meaningWord = tokens[i + 1]
                i += 2

                val pair = obtainPair(ctx)
                pair.arabic.setTextSize(TypedValue.COMPLEX_UNIT_SP, st.arabicTextSize)
                pair.arabic.setTextColor(st.textColor)
                pair.arabic.text = arabicWord
                pair.meaning.setTextSize(TypedValue.COMPLEX_UNIT_SP, meaningSize)
                pair.meaning.setTextColor(st.textColor)
                pair.meaning.text = meaningWord

                // Ширину считаем по Paint, без полного measure() вложенных view.
                val textWidth = max(
                    pair.arabic.paint.measureText(arabicWord),
                    pair.meaning.paint.measureText(meaningWord)
                )
                val itemWidth = ceil(textWidth).toInt() + marginH * 2

                if (widthSoFar + itemWidth > maxWidth && currentRowPairs.isNotEmpty()) {
                    flushRow(ctx, isLastRow = false)
                    widthSoFar = itemWidth
                } else {
                    widthSoFar += itemWidth
                }
                currentRowPairs.add(pair)
            }
            flushRow(ctx, isLastRow = true)
        }
    }

    private companion object {
        const val NO_CHAR = '\u0000'
        val WHITESPACE_REGEX = Regex("\\s+")
    }
}
