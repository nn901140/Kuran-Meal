package org.kuranmeal.app.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import org.kuranmeal.app.common.Constants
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
    private var translatorId: Int = Constants.ACTIVE_TR_FOR_READ
    private var targetAyah: Int = 1
    private var gotoBasmala: Boolean = false
    private var scrollToTarget: Boolean = false
    private lateinit var adapter: AyahAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        suraNumber = arguments?.getInt(ARG_SURA, 1) ?: 1
        translatorId = arguments?.getInt(ARG_TRANSLATOR_ID, Constants.ACTIVE_TR_FOR_READ)
            ?: Constants.ACTIVE_TR_FOR_READ
        targetAyah = arguments?.getInt(ARG_TARGET_AYAH, 1) ?: 1
        gotoBasmala = arguments?.getBoolean(ARG_GOTO_BASMALA, false) ?: false
        scrollToTarget = savedInstanceState?.getBoolean(STATE_SCROLL_TO_TARGET)
            ?: arguments?.getBoolean(ARG_SCROLL_TO_TARGET, false)
            ?: false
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
        if (translatorId > 0) {
            val cached = QuranDatabaseManager.getCachedWholeSura(
                suraNumber,
                translatorId
            )
            if (cached != null) {
                bindSuraRows(cached)
                return
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val ctx = requireContext()
                val resolvedTranslatorId = if (translatorId > 0) {
                    translatorId
                } else {
                    QuranDatabaseManager.getInfoRow(ctx).activeTranslationForRead
                }
                val tr = QuranDatabaseManager.getTranslationById(ctx, resolvedTranslatorId)
                    ?: QuranDatabaseManager.getAllTranslations(ctx).firstOrNull()
                    ?: return@launch

                val rows = QuranDatabaseManager.loadWholeSura(ctx, tr, suraNumber)
                if (_binding == null) return@launch
                bindSuraRows(rows)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun bindSuraRows(rows: List<AyahRow>) {
        adapter.submitList(rows)

        if (scrollToTarget) {
            var position = targetAyah
            if (!QuranInfo.hasBasmalaAyah(suraNumber)) position--
            if (gotoBasmala) position--
            binding.readVersesTabView.scrollToPosition(
                position.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
            )
            scrollToTarget = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_SCROLL_TO_TARGET, scrollToTarget)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        binding.readVersesTabView.adapter = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_SURA = "arg_sura"
        private const val ARG_TRANSLATOR_ID = "arg_translator_id"
        private const val ARG_TARGET_AYAH = "arg_target_ayah"
        private const val ARG_GOTO_BASMALA = "arg_goto_basmala"
        private const val ARG_SCROLL_TO_TARGET = "arg_scroll_to_target"
        private const val STATE_SCROLL_TO_TARGET = "state_scroll_to_target"

        fun newInstance(
            suraNumber: Int,
            translatorId: Int,
            targetAyah: Int,
            gotoBasmala: Boolean,
            scrollToTarget: Boolean
        ): ReadVerseFragment = ReadVerseFragment().apply {
            arguments = Bundle().apply {
                putInt(ARG_SURA, suraNumber)
                putInt(ARG_TRANSLATOR_ID, translatorId)
                putInt(ARG_TARGET_AYAH, targetAyah)
                putBoolean(ARG_GOTO_BASMALA, gotoBasmala)
                putBoolean(ARG_SCROLL_TO_TARGET, scrollToTarget)
            }
        }
    }
}
