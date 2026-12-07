package com.xkeyboard

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import java.util.Locale

/**
 * Foreground Activity bridge for Android 14/15 devices where InputMethodService
 * microphone AppOps require a visible foreground window for SpeechRecognizer.
 */
class VoiceBridgeActivity : Activity() {

    companion object {
        private const val REQ_VOICE = 4208
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val settings = KeyboardSettings.load(this)
            val modeLabel = if (settings.voiceVerbatimMode) "Verbatim Mode" else "Smart Voice Cleanup"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PROMPT, "$modeLabel — Speak naturally…")
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_VOICE)
        } catch (t: Throwable) {
            Toast.makeText(this, "No voice recognizer found on device", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK && data != null) {
            val matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val raw = matches?.firstOrNull()?.trim().orEmpty()
            if (raw.isNotEmpty()) {
                val settings = KeyboardSettings.load(this)
                val cmd = if (!settings.voiceVerbatimMode) {
                    SmartVoiceEngine.detectVoiceCommand(raw)
                } else {
                    SmartVoiceEngine.VoiceCommand.NONE
                }
                if (cmd != SmartVoiceEngine.VoiceCommand.NONE) {
                    XKeyboardIME.pendingExternalCommand = cmd
                } else {
                    XKeyboardIME.pendingExternalRawVoice = raw
                }
            }
        }
        finish()
    }
}
