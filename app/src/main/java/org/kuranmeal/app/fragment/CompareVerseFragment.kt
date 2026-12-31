package org.kuranmeal.app.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.database.QuranDatabaseManager
import org.kuranmeal.app.databinding.CompareTabFragmentBinding
import org.kuranmeal.app.ui.helper.AyahAdapter
import org.kuranmeal.app.ui.helper.ListStyleHelper
import org.kuranmeal.app.ui.helper.VerseContextActions
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import kotlinx.coroutines.launch

class CompareVerseFragment : Fragment() {

    private var _binding: CompareTabFragmentBinding? = null
    private val binding get() = _binding!!

    private var suraNumber: Int = 1
    private var ayahNumber: Int = 1
    private lateinit var adapter: AyahAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        suraNumber = arguments?.getInt(ARG_SURA, 1) ?: 1
        ayahNumber = arguments?.getInt(ARG_AYAH, 1) ?: 1
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = CompareTabFragmentBinding.inflate(inflater, container, false)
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
        binding.compareVersesTabView.adapter = adapter
        (activity as? CompareVerseTabActivity)?.let {
            binding.compareVersesTabView.setRecycledViewPool(it.sharedViewPool)
        }
        EdgeToEdgeHelper.applyBottomPaddingOnly(binding.compareVersesTabView)
        ListStyleHelper.setupStyledRecyclerView(
            requireContext(),
            binding.compareVersesTabView,
            binding.linearLayoutCompareVersesTabScreen
        )
        loadComparison()
    }

    private fun loadComparison() {
        val cached = QuranDatabaseManager.getCachedComparison(
            requireContext(),
            suraNumber,
            ayahNumber
        )
        if (cached != null) {
            adapter.submitList(cached)
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val rows = QuranDatabaseManager.loadComparisonForVerse(
                    requireContext(),
                    suraNumber,
                    ayahNumber
                )
                if (_binding != null) {
                    adapter.submitList(rows)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    override fun onDestroyView() {
        binding.compareVersesTabView.adapter = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_SURA = "arg_sura"
        private const val ARG_AYAH = "arg_ayah"

        fun newInstance(suraNumber: Int, ayahNumber: Int): CompareVerseFragment {
            return CompareVerseFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_SURA, suraNumber)
                    putInt(ARG_AYAH, ayahNumber)
                }
            }
        }
    }
}
