package org.kuranmeal.app.ui.helper

import android.annotation.SuppressLint
import android.content.Context
import android.text.SpannableStringBuilder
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
import org.kuranmeal.app.utils.QuranSettings
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.ceil
import kotlin.math.max

class AyahAdapter(
    private val screenWidthPx: Int,
    private val searchTypeOverride: Constants.SearchTypes? = null,
    searchedWordOverride: String? = null,
    private val onLongClick: (anchor: View, item: AyahRow, rawX: Float, rawY: Float) -> Unit
) : RecyclerView.Adapter<AyahAdapter.ViewHolder>() {

    /** Снимок настроек: читается один раз, а не на каждую строку. */
    internal data class Style(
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
    private var searchedWordOverride: String? = searchedWordOverride

    // Результат applyTacveed для транслитерации (с подчёркиванием/жирным).
    // Нужен, потому что bind() ранее перезаписывал row.text и при повторном
    // биндинге форматирование терялось.
    private val translitCache = IdentityHashMap<AyahRow, SpannableStringBuilder>()
    private val textFormatter = AyahTextFormatter()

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

    fun updateSearchQuery(query: String) {
        if (searchedWordOverride == query) return
        searchedWordOverride = query
        recyclerContext?.let { style = readStyle(it) }
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = AyahRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val containerWidth = if (parent.measuredWidth > 0) parent.measuredWidth else screenWidthPx
        return ViewHolder(binding, containerWidth)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val row = items[position]
        val st = style ?: readStyle(holder.itemView.context).also { style = it }
        val base: CharSequence = if (row.isTransliteration) translitFor(row) else row.text
        holder.bind(row, st, base, textFormatter, onLongClick)
    }

    override fun onViewRecycled(holder: ViewHolder) {
        holder.clearCallbacks()
        super.onViewRecycled(holder)
    }

    override fun getItemCount(): Int = items.size

    private fun readStyle(ctx: Context) = Style(
        textColor = QuranSettings.getTextColor(ctx),
        textSize = QuranSettings.getTranslationTextSize(ctx).toFloat(),
        arabicTextSize = QuranSettings.getArabicTextSize(ctx).toFloat(),
        searchType = searchTypeOverride ?: Constants.SearchTypes.EXACT_PHRASE,
        searchedWord = searchedWordOverride.orEmpty()
    )

    private fun pruneTranslitCache(newList: List<AyahRow>) {
        if (translitCache.isEmpty()) return
        val keep = Collections.newSetFromMap(IdentityHashMap<AyahRow, Boolean>())
        keep.addAll(newList)
        translitCache.keys.retainAll(keep)
    }

    private fun translitFor(row: AyahRow): SpannableStringBuilder =
        translitCache.getOrPut(row) {
            textFormatter.applyTacveed(row.text)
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

    class ViewHolder(
        private val binding: AyahRowBinding,
        private val fallbackWidthPx: Int
    ) : RecyclerView.ViewHolder(binding.root) {

        private var lastRawX = 0f
        private var lastRawY = 0f
        private var appliedStyle: Style? = null
        private var boundItem: AyahRow? = null
        private var longClickHandler: ((anchor: View, item: AyahRow, rawX: Float, rawY: Float) -> Unit)? = null

        private val density = binding.root.resources.displayMetrics.density
        private val marginH = (2 * density).toInt()
        private val marginV = (3 * density).toInt()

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
                val item = boundItem ?: return@setOnLongClickListener false
                val handler = longClickHandler ?: return@setOnLongClickListener false
                handler(view, item, lastRawX, lastRawY)
                true
            }
        }

        fun clearCallbacks() {
            boundItem = null
            longClickHandler = null
        }

        internal fun bind(
            row: AyahRow,
            st: Style,
            base: CharSequence,
            textFormatter: AyahTextFormatter,
            onLongClick: (anchor: View, item: AyahRow, rawX: Float, rawY: Float) -> Unit
        ) {
            boundItem = row
            longClickHandler = onLongClick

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
                renderWordByWord(row, st, delimiter, textFormatter)
            } else {
                binding.wordByWordContainer.visibility = View.GONE
                binding.tvTranslationText.visibility = View.VISIBLE

                if (row.isArabic) {
                    binding.tvTranslationText.setTextSize(TypedValue.COMPLEX_UNIT_SP, st.arabicTextSize)
                    binding.tvTranslationText.setLineSpacing(0f, 1.3f)
                    binding.tvTranslationText.textDirection = View.TEXT_DIRECTION_RTL
                } else {
                    binding.tvTranslationText.typeface = android.graphics.Typeface.DEFAULT
                    binding.tvTranslationText.letterSpacing = 0f
                    binding.tvTranslationText.textDirection = if (row.language == "ئۇيغۇرچە") {
                        View.TEXT_DIRECTION_RTL
                    } else {
                        View.TEXT_DIRECTION_FIRST_STRONG
                    }
                    binding.tvTranslationText.setTextSize(TypedValue.COMPLEX_UNIT_SP, st.textSize)
                    binding.tvTranslationText.setLineSpacing(0f, 1.0f)
                }

                val display: CharSequence = if (row.viewMode == Constants.SEARCH_VIEW_MODE) {
                    SpannableStringBuilder(base).also {
                        textFormatter.highlightSearchTerms(
                            it,
                            row.searchWord.ifEmpty { st.searchedWord },
                            st.searchType,
                            row.language
                        )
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
                    if (tag is PairViews) {
                        if (freePairs.size < MAX_POOLED_PAIRS) freePairs.add(tag)
                    } else if (freeSpacers.size < MAX_POOLED_PAIRS) {
                        freeSpacers.add(v)
                    }
                }
                rowLayout.removeAllViews()
                if (freeRows.size < MAX_POOLED_ROWS) freeRows.add(rowLayout)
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

        private fun renderWordByWord(
            row: AyahRow,
            st: Style,
            delimiter: String,
            textFormatter: AyahTextFormatter
        ) {
            val ctx = binding.root.context
            val availableWidth = binding.wordByWordContainer.width.takeIf { it > 0 } ?: fallbackWidthPx
            val maxWidth = (availableWidth - (16 * density).toInt()).coerceAtLeast(300)
            val tokens = row.wordByWordTokens ?: row.text.split(delimiter)
            val meaningSize = (st.textSize - 2.5f).coerceAtLeast(10f)
            val isSearch = row.viewMode == Constants.SEARCH_VIEW_MODE
            val searchQuery = if (isSearch) row.searchWord.ifEmpty { st.searchedWord } else ""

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
                if (isSearch && searchQuery.isNotEmpty()) {
                    val meaningSpan = SpannableStringBuilder(meaningWord)
                    textFormatter.highlightSearchTerms(
                        meaningSpan,
                        searchQuery,
                        st.searchType,
                        row.language
                    )
                    pair.meaning.setText(meaningSpan, TextView.BufferType.SPANNABLE)
                } else {
                    pair.meaning.text = meaningWord
                }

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
        const val MAX_POOLED_PAIRS = 120
        const val MAX_POOLED_ROWS = 30
    }

}
