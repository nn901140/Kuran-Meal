package org.kuranmeal.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import org.kuranmeal.app.R
import org.kuranmeal.app.databinding.ActivitySettingsBinding
import org.kuranmeal.app.utils.EdgeToEdgeHelper
import org.kuranmeal.app.utils.QuranPageNavigation
import org.kuranmeal.app.utils.QuranSettings

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarInsets(this, binding.root, applyBottom = false)

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settingsContainer, SettingsFragment())
                .commit()
        }
    }

    class SettingsFragment : PreferenceFragmentCompat() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.preference_screen, rootKey)

            findPreference<Preference>(getString(R.string.prefs_active_translations))
                ?.setOnPreferenceClickListener {
                    QuranPageNavigation.openSetActiveTranslationsForCompare(requireActivity())
                    true
                }

            findPreference<Preference>(getString(R.string.prefs_active_translation_for_read))
                ?.setOnPreferenceClickListener {
                    QuranPageNavigation.openSetActiveTranslationForRead(requireActivity())
                    true
                }

            findPreference<ListPreference>(getString(R.string.prefs_app_language))
                ?.setOnPreferenceChangeListener { _, newValue ->
                    val lang = newValue as? String ?: "tr"
                    QuranSettings.applyAppLanguage(lang)
                    true
                }

            findPreference<Preference>(getString(R.string.prefs_cmp_translation_order))
                ?.setOnPreferenceClickListener {
                    startActivity(Intent(requireContext(), CmpTranslationOrderActivity::class.java))
                    true
                }
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)
            listView.clipToPadding = false
            EdgeToEdgeHelper.applyBottomPaddingOnly(listView)
        }

        override fun onDisplayPreferenceDialog(preference: Preference) {
            super.onDisplayPreferenceDialog(preference)
            val anchor = view ?: return
            anchor.post {
                if (!isAdded) return@post
                val shown = parentFragmentManager.findFragmentByTag(
                    "androidx.preference.PreferenceFragment.DIALOG"
                ) as? DialogFragment ?: return@post
                val existing = shown.dialog
                if (existing != null) {
                    EdgeToEdgeHelper.applyDialogInsets(existing)
                    return@post
                }
                shown.lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onStart(owner: LifecycleOwner) {
                        shown.dialog?.let { EdgeToEdgeHelper.applyDialogInsets(it) }
                        owner.lifecycle.removeObserver(this)
                    }
                })
            }
        }
    }
}
