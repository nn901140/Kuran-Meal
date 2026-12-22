package org.kuranmeal.app.ui.helper

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.view.View
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

object VoiceInputHelper {

    fun bind(
        activity: AppCompatActivity,
        button: View,
        targetInput: EditText,
        languageTagProvider: () -> String,
        onTextRecognized: ((String) -> Unit)? = null
    ) {
        val checkIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        if (checkIntent.resolveActivity(activity.packageManager) == null) {
            button.visibility = View.GONE
            return
        }

        val launcher = activity.registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                targetInput.setText(spoken)
                targetInput.setSelection(spoken.length)
                onTextRecognized?.invoke(spoken)
            }
        }

        button.visibility = View.VISIBLE
        button.setOnClickListener {
            val langTag = languageTagProvider()
            val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                if (langTag.isNotBlank() && langTag != "und") {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                }
            }
            runCatching { launcher.launch(speechIntent) }
        }
    }
}
