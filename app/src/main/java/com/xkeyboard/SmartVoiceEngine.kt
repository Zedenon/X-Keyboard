package com.xkeyboard

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.util.Locale

/**
 * Natural Voice Dictation Engine for XKeyboard.
 * Uses Android's SpeechRecognizer with a multi-stage natural cleanup pipeline:
 * - Filler & stutter removal ("um", "uh", "ah", repeated words)
 * - Spoken self-correction resolution ("no wait", "actually", "I mean")
 * - Voice editing command detection ("undo", "clear that", "make it all caps", etc.)
 * - Spoken punctuation & smart auto-punctuation
 * - Context-aware overlap deduplication against text already written in the editor
 * - Verbatim mode & custom instruction overrides
 */
class SmartVoiceEngine(
    private val context: Context,
    private val callback: Callback
) {

    enum class VoiceCommand {
        NONE,
        UNDO,
        CLEAR_LAST,
        DELETE_WORD,
        ALL_CAPS
    }

    interface Callback {
        fun onListeningStateChanged(isListening: Boolean, statusText: String)
        fun onAudioLevelChanged(rmsDb: Float)
        fun onPartialTranscript(text: String)
        fun onFinalTranscript(cleanedText: String, rawText: String)
        fun onVoiceCommand(command: VoiceCommand)
        fun onPermissionRequired()
        fun onForegroundVoiceFallback()
        fun onError(message: String)
    }

    companion object {
        private const val TAG = "SmartVoiceEngine"

        private val FILLER_REGEX = Regex(
            "(?i)\\b(u+h+m*|u+m+|e+r+m*|a+h+|h+m+m+)\\b[,.]?\\s*"
        )
        private val MULTI_REPEAT_REGEX = Regex(
            "(?i)\\b((?:[a-z0-9']+\\s+){1,5}[a-z0-9']+)(?:,|\\s)\\s*\\1\\b"
        )
        private val STUTTER_REGEX = Regex("(?i)\\b([a-z0-9']{1,16})\\s+\\1\\b")
        private val SELF_CORRECTION_REGEX = Regex(
            "(?i)(?:,|\\s)\\b(no wait|wait no|actually make that|i mean|sorry make it|rather)\\b[,\\s]+",
            RegexOption.IGNORE_CASE
        )
        private val LEADING_CORRECTION_REGEX = Regex(
            "(?i)^(?:actually make that|sorry make it|change that to|no wait|wait no|actually|i mean|make that)[,\\s]+(.+)$"
        )
        private val QUESTION_STARTERS = listOf(
            "what ", "where ", "when ", "who ", "whom ", "whose ", "why ", "how ",
            "is ", "are ", "am ", "was ", "were ", "do ", "does ", "did ",
            "can ", "could ", "would ", "will ", "should ", "have ", "has "
        )

        fun hasAudioPermission(context: Context): Boolean {
            return context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        }

        fun detectVoiceCommand(rawText: String): VoiceCommand {
            val norm = rawText.trim().lowercase(Locale.ROOT).trimEnd('.', '!', '?')
            return when (norm) {
                "undo", "undo that" -> VoiceCommand.UNDO
                "clear that", "delete that", "scratch that" -> VoiceCommand.CLEAR_LAST
                "delete last word", "remove last word" -> VoiceCommand.DELETE_WORD
                "make it all caps", "all caps" -> VoiceCommand.ALL_CAPS
                else -> VoiceCommand.NONE
            }
        }

        fun processTranscript(
            rawText: String,
            verbatimMode: Boolean,
            autoPunctuate: Boolean,
            customInstruction: String
        ): String {
            if (rawText.isBlank()) return ""
            if (verbatimMode) {
                return applyCustomInstruction(rawText.trim(), customInstruction)
            }

            var text = rawText.trim()

            // 1. Resolve spoken punctuation phrases before cleaning fillers
            text = text
                .replace(Regex("(?i)\\s*\\bnew paragraph\\b\\s*"), "\n\n")
                .replace(Regex("(?i)\\s*\\bnew line\\b\\s*"), "\n")
                .replace(Regex("(?i)\\s+\\bcomma\\b"), ",")
                .replace(Regex("(?i)\\s+\\b(period|full stop)\\b"), ".")
                .replace(Regex("(?i)\\s+\\bquestion mark\\b"), "?")
                .replace(Regex("(?i)\\s+\\bexclamation (mark|point)\\b"), "!")

            // 2. Resolve spoken self-corrections (drop immediate aborted phrase before marker)
            val correctionMatch = SELF_CORRECTION_REGEX.find(text)
            if (correctionMatch != null) {
                val before = text.substring(0, correctionMatch.range.first).trim()
                val after = text.substring(correctionMatch.range.last + 1).trim()
                if (after.isNotEmpty()) {
                    // Trim back to the last sentence boundary or keep preceding lead-in if short
                    val lastBreak = maxOf(
                        before.lastIndexOf('.'),
                        before.lastIndexOf('?'),
                        before.lastIndexOf('!'),
                        before.lastIndexOf(',')
                    )
                    text = if (lastBreak >= 0) {
                        before.substring(0, lastBreak + 1).trim() + " " + after
                    } else {
                        // Drop up to 3 trailing corrected words before the marker
                        val tokens = before.split(Regex("\\s+"))
                        if (tokens.size > 3) {
                            tokens.dropLast(3).joinToString(" ") + " " + after
                        } else {
                            after
                        }
                    }
                }
            }

            // 3. Filter filler words and hesitations
            text = FILLER_REGEX.replace(text, " ")

            // 4. Collapse repeated multi-word phrases & accidental word stutters
            var prev: String
            do {
                prev = text
                text = MULTI_REPEAT_REGEX.replace(text, "$1")
            } while (text != prev)
            do {
                prev = text
                text = STUTTER_REGEX.replace(text, "$1")
            } while (text != prev)

            // 5. Normalize whitespace, pronoun capitalization & sentence start
            text = text.replace(Regex("[ \\t]{2,}"), " ").trim()
            if (text.isEmpty()) return ""

            text = text
                .replace(Regex("\\bi\\b"), "I")
                .replace(Regex("(?<=\\n)\\s*([a-z])")) { it.value.uppercase() }
            text = text.replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
            }

            // 6. Auto-punctuate if enabled and lacking terminal punctuation
            if (autoPunctuate && text.isNotEmpty()) {
                val lastChar = text.last()
                if (lastChar != '.' && lastChar != '?' && lastChar != '!' && lastChar != '\n') {
                    val lower = text.lowercase(Locale.ROOT)
                    val isQuestion = QUESTION_STARTERS.any { lower.startsWith(it) }
                    text += if (isQuestion) "?" else "."
                }
            }

            return applyCustomInstruction(text, customInstruction)
        }

        private fun applyCustomInstruction(text: String, instruction: String): String {
            val rule = instruction.trim()
            if (rule.isEmpty() || text.isEmpty()) return text
            val lowerRule = rule.lowercase(Locale.ROOT)
            var result = text
            if (lowerRule.contains("all caps") || lowerRule.contains("uppercase")) {
                result = result.uppercase(Locale.getDefault())
            } else if (lowerRule.contains("lowercase")) {
                result = result.lowercase(Locale.getDefault())
            }
            if (lowerRule.contains("no period") || lowerRule.contains("no punctuation")) {
                result = result.trimEnd('.', '!')
            }
            return result
        }

        data class DictationEdit(
            val deleteBeforeCount: Int,
            val commitText: String,
            val alreadyTypedDuplicate: Boolean = false
        )

        private fun normalizeWordTokens(text: String): List<String> {
            return text.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9'\\s]"), " ")
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
        }

        private fun isSentenceEnding(ch: Char?): Boolean {
            return ch == null || ch == '.' || ch == '?' || ch == '!' || ch == '\n' || ch == '\r' || ch == ':'
        }

        private fun lowercaseMidSentenceStart(text: String): String {
            if (text.isEmpty()) return text
            val firstWord = text.trimStart().split(Regex("\\s+"), limit = 2).firstOrNull().orEmpty()
            val cleanFirst = firstWord.trimEnd('.', ',', '?', '!', ':')
            if (cleanFirst == "I" || cleanFirst.startsWith("I'") ||
                (cleanFirst.length >= 2 && cleanFirst.all { !it.isLetter() || it.isUpperCase() })
            ) {
                return text
            }
            return text.replaceFirstChar { ch ->
                if (ch.isUpperCase()) ch.lowercase(Locale.getDefault()) else ch.toString()
            }
        }

        /**
         * Context-aware dictation reconciliation against text already written in the field:
         * - Detects whether the spoken phrase has already been typed right before cursor.
         * - Deduplicates suffix/prefix word overlaps across utterances/typed words.
         * - Supports leading self-correction edits ("actually 5 PM", "no wait call Sarah").
         * - Adjusts mid-sentence capitalization and leading spacing cleanly.
         */
        fun reconcileWithContext(
            rawText: String,
            textBeforeCursor: String,
            textAfterCursor: String,
            hasSelection: Boolean,
            verbatimMode: Boolean,
            autoPunctuate: Boolean,
            customInstruction: String
        ): DictationEdit {
            if (rawText.isBlank()) return DictationEdit(0, "")

            if (hasSelection || verbatimMode) {
                val processed = processTranscript(rawText, verbatimMode, autoPunctuate, customInstruction)
                if (processed.isEmpty()) return DictationEdit(0, "")
                val needsSpace = !hasSelection && textBeforeCursor.isNotEmpty() &&
                    !textBeforeCursor.last().isWhitespace() &&
                    textBeforeCursor.last() !in charArrayOf('(', '[', '"', '/', '\n', '\r') &&
                    processed.first() !in charArrayOf('.', ',', '?', '!', ':', ';', '\n')
                return DictationEdit(0, if (needsSpace) " $processed" else processed)
            }

            val trimmedBefore = textBeforeCursor.trimEnd()

            // 1. Check leading spoken correction against existing editor text ("actually 5 PM", "no wait John")
            val leadCorr = LEADING_CORRECTION_REGEX.find(rawText.trim())
            if (leadCorr != null && trimmedBefore.isNotEmpty()) {
                val correctionRaw = leadCorr.groupValues[1].trim()
                if (correctionRaw.isNotEmpty()) {
                    var replacement = processTranscript(correctionRaw, false, autoPunctuate, customInstruction)
                    val repCount = normalizeWordTokens(replacement).size.coerceIn(1, 4)

                    val lastSentBreak = maxOf(
                        textBeforeCursor.lastIndexOf('.'),
                        textBeforeCursor.lastIndexOf('?'),
                        textBeforeCursor.lastIndexOf('!'),
                        textBeforeCursor.lastIndexOf('\n')
                    )
                    val clauseStart = if (lastSentBreak >= 0) lastSentBreak + 1 else 0
                    val wordMatches = Regex("\\S+").findAll(textBeforeCursor, clauseStart).toList()
                    if (wordMatches.isNotEmpty()) {
                        val dropCount = minOf(repCount, wordMatches.size)
                        val startIdx = wordMatches[wordMatches.size - dropCount].range.first
                        val deleteLen = textBeforeCursor.length - startIdx
                        val prefixBeforeEdit = textBeforeCursor.substring(0, startIdx).trimEnd()
                        val startsMidSentence = prefixBeforeEdit.isNotEmpty() && !isSentenceEnding(prefixBeforeEdit.last())
                        if (startsMidSentence) {
                            replacement = lowercaseMidSentenceStart(replacement)
                        }
                        if (textAfterCursor.trimStart().isNotEmpty() && replacement.endsWith(".")) {
                            replacement = replacement.dropLast(1)
                        }
                        return DictationEdit(deleteLen, replacement)
                    }
                }
            }

            var cleaned = processTranscript(rawText, false, autoPunctuate, customInstruction)
            if (cleaned.isEmpty()) return DictationEdit(0, "")

            val beforeTokens = normalizeWordTokens(trimmedBefore)
            val cleanedTokens = normalizeWordTokens(cleaned)

            // 2. Check if the exact spoken phrase is already typed right before cursor
            if (cleanedTokens.isNotEmpty() && beforeTokens.size >= cleanedTokens.size) {
                if (beforeTokens.takeLast(cleanedTokens.size) == cleanedTokens) {
                    return DictationEdit(0, "", alreadyTypedDuplicate = true)
                }
            }

            // 3. Deduplicate trailing overlap between textBeforeCursor and start of spoken text
            var overlap = 0
            val maxOverlap = minOf(12, cleanedTokens.size - 1, beforeTokens.size)
            for (k in maxOverlap downTo 1) {
                if (beforeTokens.takeLast(k) == cleanedTokens.take(k)) {
                    overlap = k
                    break
                }
            }
            if (overlap > 0) {
                val wordMatches = Regex("\\S+").findAll(cleaned).toList()
                if (overlap < wordMatches.size) {
                    cleaned = cleaned.substring(wordMatches[overlap].range.first).trimStart()
                }
            }

            if (cleaned.isEmpty()) {
                return DictationEdit(0, "", alreadyTypedDuplicate = true)
            }

            // 4. Lowercase continuation when cursor sits mid-sentence in already-written text
            if (trimmedBefore.isNotEmpty() && !isSentenceEnding(trimmedBefore.last())) {
                cleaned = lowercaseMidSentenceStart(cleaned)
            }

            // Avoid trailing period if there is immediately continuing text after the cursor
            if (textAfterCursor.trimStart().isNotEmpty() && !textAfterCursor.startsWith("\n") && cleaned.endsWith(".")) {
                cleaned = cleaned.dropLast(1)
            }

            val needsSpace = textBeforeCursor.isNotEmpty() &&
                !textBeforeCursor.last().isWhitespace() &&
                textBeforeCursor.last() !in charArrayOf('(', '[', '"', '/', '\n', '\r') &&
                cleaned.first() !in charArrayOf('.', ',', '?', '!', ':', ';', '\n')

            return DictationEdit(0, if (needsSpace) " $cleaned" else cleaned)
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var currentSettings = KeyboardSettings()

    fun updateSettings(settings: KeyboardSettings) {
        currentSettings = settings
    }

    fun isCurrentlyListening(): Boolean = isListening

    fun startListening(settings: KeyboardSettings) {
        currentSettings = settings
        if (!hasAudioPermission(context)) {
            callback.onPermissionRequired()
            return
        }

        mainHandler.post {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    callback.onError("Speech recognition unavailable on this device")
                    return@post
                }
                stopInternal()

                val sr = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = sr
                sr.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListening = true
                        val modeLabel = if (currentSettings.voiceVerbatimMode) "Verbatim" else "Smart Voice"
                        callback.onListeningStateChanged(true, "Listening ($modeLabel)…")
                    }

                    override fun onBeginningOfSpeech() {
                        callback.onListeningStateChanged(true, "Speaking…")
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        callback.onAudioLevelChanged(rmsdB)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        callback.onListeningStateChanged(true, "Polishing…")
                    }

                    override fun onError(error: Int) {
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && hasAudioPermission(context)) {
                            isListening = false
                            stopInternal()
                            callback.onListeningStateChanged(false, "Opening Voice Input…")
                            callback.onForegroundVoiceFallback()
                            return
                        }
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                callback.onPermissionRequired()
                                "Microphone permission required"
                            }
                            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — tap mic to retry"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard"
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Speech service offline or timed out"
                            11 -> "Speech service disconnected — tap mic to retry"
                            else -> "Voice input stopped ($error)"
                        }
                        isListening = false
                        callback.onListeningStateChanged(false, msg)
                        callback.onError(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val raw = matches?.firstOrNull()?.trim().orEmpty()
                        if (raw.isEmpty()) {
                            callback.onListeningStateChanged(false, "Tap mic to speak")
                            return
                        }

                        val cmd = if (!currentSettings.voiceVerbatimMode) detectVoiceCommand(raw) else VoiceCommand.NONE
                        if (cmd != VoiceCommand.NONE) {
                            callback.onListeningStateChanged(false, "Command: ${cmd.name}")
                            callback.onVoiceCommand(cmd)
                            return
                        }

                        val cleaned = processTranscript(
                            rawText = raw,
                            verbatimMode = currentSettings.voiceVerbatimMode,
                            autoPunctuate = currentSettings.voiceAutoPunctuate,
                            customInstruction = currentSettings.voiceCustomInstruction
                        )
                        callback.onListeningStateChanged(false, "Tap mic to speak")
                        callback.onFinalTranscript(cleaned, raw)
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull()?.trim().orEmpty()
                        if (partial.isNotEmpty()) {
                            callback.onPartialTranscript(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                }
                sr.startListening(intent)
                isListening = true
                callback.onListeningStateChanged(true, "Starting Voice Mic…")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to start SpeechRecognizer", t)
                isListening = false
                callback.onListeningStateChanged(false, "Voice error")
                callback.onError(t.message ?: "Unable to start microphone")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                isListening = false
                callback.onListeningStateChanged(false, "Processing…")
            } catch (_: Throwable) {
                stopInternal()
            }
        }
    }

    fun cancel() {
        mainHandler.post {
            stopInternal()
            callback.onListeningStateChanged(false, "Stopped")
        }
    }

    private fun stopInternal() {
        isListening = false
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Throwable) {
        } finally {
            speechRecognizer = null
        }
    }

    fun destroy() {
        mainHandler.post { stopInternal() }
    }
}
