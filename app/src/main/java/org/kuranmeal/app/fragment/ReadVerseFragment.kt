package org.kuranmeal.app.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.data.AyahRow
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.ReadTabFragmentBinding
import org.kuranmeal.app.ui.helper.AyahAdapter
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.ui.helper.VerseContextActions
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranInfo
import kotlinx.coroutines.launch

class ReadVerseFragment : Fragment() {

    private var _binding: ReadTabFragmentBinding? = null
    private val binding get() = _binding!!

    private var suraNumber: Int = 1
    private lateinit var adapter: AyahAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        suraNumber = arguments?.getInt(ARG_SURA, 1) ?: 1
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ReadTabFragmentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val widthPx = resources.displayMetrics.widthPixels
        adapter = AyahAdapter(widthPx) { anchor, item, rawX, rawY ->
            VerseContextActions.showPopupMenu(
                requireActivity(),
                anchor,
                item,
                rawX,
                rawY,
                viewLifecycleOwner.lifecycleScope
            )
        }
        binding.readVersesTabView.adapter = adapter
        (activity as? ReadVerseTabActivity)?.let {
            binding.readVersesTabView.setRecycledViewPool(it.sharedViewPool)
        }
        EdgeToEdgeHelper.applyBottomPaddingOnly(binding.readVersesTabView)
        ListStyleHelper.setupStyledRecyclerView(
            requireContext(),
            binding.readVersesTabView,
            binding.linearLayoutReadVersesTabScreen
        )
        loadSura()
    }

    private fun loadSura() {
        val cached = QuranDatabaseManager.getCachedWholeSura(
            suraNumber,
            QuranInfo.activeTranslationForRead
        )
        if (cached != null) {
            bindSuraRows(cached)
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val ctx = requireContext()
            val tr = QuranDatabaseManager.getTranslationById(ctx, QuranInfo.activeTranslationForRead)
                ?: QuranDatabaseManager.getAllTranslations(ctx).firstOrNull()
                ?: return@launch

            val rows = QuranDatabaseManager.loadWholeSura(ctx, tr, suraNumber)
            if (_binding == null) return@launch
            bindSuraRows(rows)
        }
    }

    private fun bindSuraRows(rows: List<AyahRow>) {
        adapter.submitList(rows)

        if (QuranInfo.lastReadPointSelected && suraNumber == QuranInfo.suraNumber) {
            var pos = QuranInfo.ayahNumber
            if (!QuranInfo.hasBasmalaAyah(suraNumber)) pos -= 1
            if (QuranInfo.gotoBasmalaAyah) {
                pos -= 1
                QuranInfo.gotoBasmalaAyah = false
            }
            binding.readVersesTabView.scrollToPosition(pos.coerceIn(0, (rows.size - 1).coerceAtLeast(0)))
            QuranInfo.lastReadPointSelected = false
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_SURA = "arg_sura"

        fun newInstance(suraNumber: Int): ReadVerseFragment {
            return ReadVerseFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_SURA, suraNumber)
                }
            }
        }
    }
}
