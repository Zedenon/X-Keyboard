package com.xkeyboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Toast
import java.util.ArrayDeque

open class XKeyboardIME : InputMethodService(), XKeyboardView.KeyEventListener {

    companion object {
        var instance: XKeyboardIME? = null
        @Volatile
        var pendingExternalText: String? = null
        @Volatile
        var pendingExternalRawVoice: String? = null
        @Volatile
        var pendingExternalCommand: SmartVoiceEngine.VoiceCommand? = null
    }

    private data class ProactiveUndoAction(
        val replacedLength: Int,
        val originalText: String,
        val label: String
    )

    private val TAG = "XKeyboardIME"
    private var keyboardView: XKeyboardView? = null
    private var predictionEngine: PredictionEngine? = null
    private var smartVoiceEngine: SmartVoiceEngine? = null
    private val volatileLearningEngine = VolatileLearningEngine()
    private var audioManager: AudioManager? = null

    private var settings = KeyboardSettings()
    private val currentWord = StringBuilder()
    private var previousWord: String? = null
    private var isShifted = false
    private var isSymbols = false
    private var lastSpaceTime = 0L

    // Dedicated stack for continuous backspace scrub delete & restore (undo)
    private val scrubDeleteStack = ArrayDeque<String>()
    // Secondary undo stack for gesture swipes
    private val undoDeleteStack = ArrayDeque<String>()
    // Proactive 1-tap Undo stack (autocorrect, AI rewrite, voice dictation, deletions)
    private val proactiveUndoStack = ArrayDeque<ProactiveUndoAction>()
    private var freshClipBannerText: String? = null

    // Dynamic proportional bidirectional scrub deletion engine
    private val scrubTracker = ScrubDeleteTracker()

    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        reloadTheme()
    }

    // Auto-Purge RAM on Screen Lock (ACTION_SCREEN_OFF) for complete privacy
    private val screenLockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                purgeVolatileRAM()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        try {
            SoundManager.init(this)
            HapticEngine.init(this)
            settings = KeyboardSettings.load(this)
            predictionEngine = PredictionEngine(this)
            smartVoiceEngine = SmartVoiceEngine(this, createVoiceCallback())
            audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager

            ClipboardHistoryManager.startListening(this) { _ ->
                mainHandler.post {
                    keyboardView?.refreshClipboardIfOpen()
                }
            }

            val prefs = getSharedPreferences(KeyboardSettings.PREFS_NAME, Context.MODE_PRIVATE)
            prefs.registerOnSharedPreferenceChangeListener(prefChangeListener)

            val screenFilter = IntentFilter(Intent.ACTION_SCREEN_OFF)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screenLockReceiver, screenFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenLockReceiver, screenFilter)
            }

            Thread {
                try {
                    predictionEngine?.load()
                } catch (e: Throwable) {
                    Log.e(TAG, "Prediction load error", e)
                }
            }.start()
        } catch (e: Throwable) {
            Log.e(TAG, "onCreate error", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            mainHandler.removeCallbacks(liveTranslatePrefetchRunnable)
            smartVoiceEngine?.destroy()
            ClipboardHistoryManager.stopListening()
        } catch (_: Throwable) {}
        try {
            val prefs = getSharedPreferences(KeyboardSettings.PREFS_NAME, Context.MODE_PRIVATE)
            prefs.unregisterOnSharedPreferenceChangeListener(prefChangeListener)
        } catch (e: Throwable) {}
        try {
            unregisterReceiver(screenLockReceiver)
        } catch (e: Throwable) {}
        if (instance == this) {
            instance = null
        }
    }

    /**
     * Instantly purges all volatile RAM learning caches, sliding context, and keystroke buffers
     * when the device screen locks.
     */
    fun purgeVolatileRAM() {
        try {
            volatileLearningEngine.clearVolatileMemory()
            currentWord.clear()
            previousWord = null
            scrubDeleteStack.clear()
            undoDeleteStack.clear()
            Log.d(TAG, "Screen locked: Volatile learning cache and keystroke buffers securely purged from RAM.")
        } catch (e: Throwable) {
            Log.e(TAG, "purgeVolatileRAM error", e)
        }
    }

    // Live theme & effects reload with instant reflection
    fun reloadTheme() {
        val runnable = Runnable {
            try {
                settings = KeyboardSettings.load(this)
                if (!settings.showSymbolKey) {
                    isSymbols = false
                }
                updateWindowDecor()
                keyboardView?.reloadSettings()
                updateSuggestions()
            } catch (e: Throwable) {
                Log.e(TAG, "reloadTheme error", e)
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runnable.run()
        } else {
            Handler(Looper.getMainLooper()).post(runnable)
        }
    }

    override fun onCreateInputView(): View {
        return try {
            settings = KeyboardSettings.load(this)
            updateWindowDecor()
            val view = XKeyboardView(this, this)
            keyboardView = view
            updateSuggestions()
            view
        } catch (e: Throwable) {
            Log.e(TAG, "onCreateInputView error", e)
            View(this)
        }
    }

    private fun updateWindowDecor() {
        try {
            window?.window?.let { win ->
                val theme = KeyboardTheme.getTheme(settings.themeId, settings.isDarkMode)
                win.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
                win.decorView.setBackgroundColor(Color.TRANSPARENT)
                win.navigationBarColor = theme.keyboardBgColor

                // 1. Force hardware acceleration on keyboard window for fluid 120 FPS rendering
                win.addFlags(android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)

                // 2. Dynamic 120Hz LTPO Optimization: Request display 120Hz mode for locked 120 FPS typing
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        win.context.display
                    } else {
                        @Suppress("DEPRECATION")
                        win.windowManager?.defaultDisplay
                    }
                    val modes = display?.supportedModes ?: emptyArray()
                    val highHzMode = modes.filter { it.refreshRate >= 119f }.maxByOrNull { it.refreshRate }
                    if (highHzMode != null) {
                        val lp = win.attributes
                        lp.preferredDisplayModeId = highHzMode.modeId
                        win.attributes = lp
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    var flags = win.decorView.systemUiVisibility
                    if (!theme.isDark) {
                        flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                    } else {
                        flags = flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
                    }
                    win.decorView.systemUiVisibility = flags
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    win.isNavigationBarContrastEnforced = false
                }
            }
        } catch (e: Throwable) {
            // Guard
        }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        try {
            updateWindowDecor()
            commitPendingExternalText()
        } catch (e: Throwable) {}
    }

    override fun onEvaluateFullscreenMode(): Boolean = false
    override fun onEvaluateInputViewShown(): Boolean = true

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val view = keyboardView ?: return
        if (view.visibility != View.VISIBLE) return

        val screenHeight = resources.displayMetrics.heightPixels
        val window = window?.window
        val windowHeight = window?.decorView?.height ?: 0
        val loc = IntArray(2)
        view.getLocationInWindow(loc)

        // When window is docked at bottom (height is keyboard height, not full screen),
        // insets top is 0 so the target application window is resized or panned above the ENTIRE keyboard.
        // When window is fullscreen (height >= screenHeight - 200), insets top is loc[1].
        val top = if (windowHeight in 1 until (screenHeight - 200)) {
            0
        } else if (loc[1] > 0) {
            loc[1]
        } else {
            0
        }

        outInsets.contentTopInsets = top
        outInsets.visibleTopInsets = top
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_VISIBLE
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        try {
            settings = KeyboardSettings.load(this)
            updateWindowDecor()
            isSymbols = false
            scrubDeleteStack.clear()
            undoDeleteStack.clear()
            lastSpaceTime = 0L

            currentInputConnection?.let { ic ->
                syncContextFromEditor(ic, info)
            } ?: run {
                currentWord.clear()
                previousWord = null
                isShifted = false
            }

            if (!(restarting && scrubTracker.isActive)) {
                keyboardView?.reloadSettings()
                keyboardView?.updateKeyboardLayout(isSymbols, isShifted)
            }
            if (!isPrivateField(info)) {
                ClipboardHistoryManager.captureCurrentClipboardIfNew(this)
            }
            commitPendingExternalText()
            updateSuggestions()
        } catch (e: Throwable) {
            Log.e(TAG, "onStartInputView error", e)
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        val ic = currentInputConnection ?: return
        if (scrubTracker.isActive) {
            // Defer keyboard layout/shift rebuilds while user's thumb is actively scrubbing
            // so deleting the last character doesn't call removeAllViews() or wipe scrub undo state!
            return
        }
        val wasWordEmpty = currentWord.isEmpty()
        val prevIsShifted = isShifted
        syncContextFromEditor(ic, currentInputEditorInfo)
        if (!isSymbols && (prevIsShifted != isShifted)) {
            keyboardView?.updateKeyboardLayout(isSymbols = false, isShifted = isShifted)
        }
        if (wasWordEmpty != currentWord.isEmpty() || oldSelStart != newSelStart) {
            updateSuggestions()
        }
    }

    private fun syncContextFromEditor(ic: InputConnection, info: EditorInfo?) {
        try {
            val selected = ic.getSelectedText(0)
            val before = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""

            if (before.isNotEmpty() && before.last().isLetter()) {
                val tailWord = before.takeLastWhile { it.isLetter() || it == '\'' }
                currentWord.clear()
                currentWord.append(tailWord.lowercase())
                val beforeTail = before.dropLast(tailWord.length).trimEnd()
                previousWord = Regex("[A-Za-z']+").findAll(beforeTail).lastOrNull()?.value
            } else {
                currentWord.clear()
                previousWord = Regex("[A-Za-z']+").findAll(before.trimEnd()).lastOrNull()?.value
            }

            val hasCase = LanguageLayouts.getSpec(settings.defaultLanguage).isLatin || settings.defaultLanguage == "ru"
            if (selected.isNullOrEmpty()) {
                val inputType = info?.inputType ?: EditorInfo.TYPE_CLASS_TEXT
                val isTextClass = (inputType and android.text.InputType.TYPE_MASK_CLASS) == android.text.InputType.TYPE_CLASS_TEXT
                val variation = inputType and android.text.InputType.TYPE_MASK_VARIATION
                val isSensitiveOrLiteral = variation == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                    variation == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    variation == android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                    variation == android.text.InputType.TYPE_TEXT_VARIATION_URI
                val capsMode = if (hasCase && isTextClass && !isSensitiveOrLiteral) {
                    ic.getCursorCapsMode(inputType)
                } else {
                    0
                }
                val trimmedBefore = before.trimEnd()
                val afterTerminalPunct = trimmedBefore.isEmpty() ||
                    trimmedBefore.last() in charArrayOf('.', '?', '!', '\n')
                val hasBreakSpace = before.isEmpty() || before.last().isWhitespace()
                isShifted = hasCase && isTextClass && !isSensitiveOrLiteral &&
                    ((capsMode != 0) || (hasBreakSpace && afterTerminalPunct && currentWord.isEmpty()))
            }
        } catch (_: Throwable) {}
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        mainHandler.removeCallbacks(liveTranslatePrefetchRunnable)
        translateRequestSeq++
        keyboardView?.setTranslating(false)
        try {
            if (!settings.volatileLearningEnabled && !isPrivateField(currentInputEditorInfo)) {
                predictionEngine?.save()
            }
        } catch (e: Throwable) {
            Log.e(TAG, "onFinishInputView error", e)
        }
    }

    // Input Handling
    override fun onKeyAction(primaryCode: Int, swipeDir: SwipeDirection) {
        val ic = currentInputConnection ?: return

        when (swipeDir) {
            SwipeDirection.TAP -> handleTap(primaryCode, ic)
            SwipeDirection.UP -> handleSwipeUp(primaryCode, ic)
            SwipeDirection.DOWN -> handleSwipeDown(primaryCode, ic)
            SwipeDirection.LEFT -> handleSwipeLeft(primaryCode, ic)
            SwipeDirection.RIGHT -> handleSwipeRight(primaryCode, ic)
        }
    }

    private fun handleTap(code: Int, ic: InputConnection) {
        when (code) {
            XKeyboardView.KEYCODE_DELETE -> {
                deleteSelectionOrCharacter(ic)
                updateSuggestions()
            }
            XKeyboardView.KEYCODE_SHIFT -> {
                val selected = ic.getSelectedText(0)
                if (settings.selectionCaseCycleEnabled && !selected.isNullOrEmpty()) {
                    val cycled = nextSelectionCase(selected)
                    if (cycled != null && cycled != selected.toString()) {
                        ic.commitText(cycled, 1)
                        pushProactiveUndo(cycled.length, selected.toString(), "Undo Case")
                        triggerHapticFeedback(subtle = true)
                        return
                    }
                }
                isShifted = !isShifted
                keyboardView?.updateKeyboardLayout(isSymbols, isShifted)
            }
            XKeyboardView.KEYCODE_MODE_CHANGE -> {
                isSymbols = !isSymbols
                isShifted = false
                keyboardView?.updateKeyboardLayout(isSymbols, isShifted)
            }
            XKeyboardView.KEYCODE_ENTER -> {
                commitCurrentWordLearned()
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                currentWord.clear()
                previousWord = null
                updateSuggestions()
            }
            XKeyboardView.KEYCODE_SPACE -> {
                val now = SystemClock.uptimeMillis()
                if (settings.doubleSpacePeriod && (now - lastSpaceTime < 500L) && currentWord.isEmpty()) {
                    val before = ic.getTextBeforeCursor(1, 0)
                    if (before == " ") {
                        ic.deleteSurroundingText(1, 0)
                        ic.commitText(". ", 1)
                        lastSpaceTime = 0L
                        updateSuggestions()
                        return
                    }
                }
                lastSpaceTime = now

                val typed = currentWord.toString().trim()
                if (typed.isNotEmpty()) {
                    val autoCorrection = if (settings.autoCorrectEnabled) {
                        predictionEngine?.getAutoCorrection(typed)
                    } else {
                        null
                    }

                    if (autoCorrection != null) {
                        // High-precision Auto-Correction on spacebar!
                        ic.deleteSurroundingText(currentWord.length, 0)
                        ic.commitText("$autoCorrection ", 1)
                        pushProactiveUndo(autoCorrection.length + 1, "$typed ", "Undo \"$autoCorrection\"")
                        recordLearnedWord(autoCorrection)
                    } else {
                        // Word is valid or user-intended: commit as typed
                        commitCurrentWordLearned()
                        ic.commitText(" ", 1)
                    }
                    currentWord.clear()
                } else {
                    ic.commitText(" ", 1)
                }

                if (isShifted) {
                    isShifted = false
                    keyboardView?.updateKeyboardLayout(isSymbols, isShifted)
                }
                updateSuggestions()
            }
            else -> {
                val selected = ic.getSelectedText(0)
                if (!selected.isNullOrEmpty()) {
                    currentWord.clear()
                    previousWord = null
                }

                val c = code.toChar()
                // Punctuation keys: finish word & trigger auto-correction before punctuation
                if (c == '.' || c == ',' || c == '!' || c == '?' || c == ':' || c == ';') {
                    val typed = currentWord.toString().trim()
                    if (typed.isNotEmpty()) {
                        val autoCorrection = if (settings.autoCorrectEnabled) {
                            predictionEngine?.getAutoCorrection(typed)
                        } else {
                            null
                        }

                        if (autoCorrection != null) {
                            ic.deleteSurroundingText(currentWord.length, 0)
                            ic.commitText(autoCorrection, 1)
                            pushProactiveUndo(autoCorrection.length, typed, "Undo \"$autoCorrection\"")
                            recordLearnedWord(autoCorrection)
                        } else {
                            commitCurrentWordLearned()
                        }
                        currentWord.clear()
                    }
                    ic.commitText(c.toString(), 1)
                    if (!isSymbols && isShifted) {
                        isShifted = false
                        keyboardView?.updateKeyboardLayout(isSymbols, isShifted)
                    }
                    updateSuggestions()
                    return
                }

                // Wait for non-letter symbols (e.g. Indic matras, punctuation); commit learned English words only in Latin
                if (!c.isLetter()) {
                    if (currentWord.isNotEmpty()) {
                        commitCurrentWordLearned()
                        currentWord.clear()
                    }
                    ic.commitText(c.toString(), 1)
                    if (!isSymbols && isShifted && LanguageLayouts.getSpec(settings.defaultLanguage).code in listOf("hi", "mr", "bn", "ta", "te", "gu", "kn", "ml", "pa", "ar")) {
                        isShifted = false
                        keyboardView?.updateKeyboardLayout(isSymbols, isShifted)
                    }
                    updateSuggestions()
                    return
                }

                var char = c.toString()
                if (isShifted) {
                    char = char.uppercase()
                }
                ic.commitText(char, 1)
                currentWord.append(char.lowercase())
                if (!isSymbols && isShifted) {
                    isShifted = false
                    keyboardView?.updateKeyboardLayout(isSymbols, isShifted)
                }
                updateSuggestions()
            }
        }
    }

    /**
     * Unified, robust deletion handler:
     * If user has highlighted/selected text in a sentence, deletes the entire selection.
     * If no selection, deletes the character before cursor (or sends KEYCODE_DEL keyevent as fallback).
     */
    private fun deleteSelectionOrCharacter(ic: InputConnection): Boolean {
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            scrubDeleteStack.push(selected.toString())
            // In Android InputConnection, commitText("", 1) replaces selection with empty string
            ic.commitText("", 1)
            currentWord.clear()
            previousWord = null
            return true
        }
        val before = ic.getTextBeforeCursor(1, 0)
        if (!before.isNullOrEmpty()) {
            scrubDeleteStack.push(before.toString())
            ic.deleteSurroundingText(1, 0)
        } else {
            // Universal fallback for custom views, WebViews, terminal editors or where selection isn't reported:
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        }
        if (currentWord.isNotEmpty()) {
            currentWord.deleteCharAt(currentWord.length - 1)
        }
        return false
    }

    private fun handleSwipeUp(code: Int, ic: InputConnection) {
        if (!settings.swipeUpCapitalize) {
            handleTap(code, ic)
            return
        }
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            currentWord.clear()
            previousWord = null
        }
        val char = code.toChar().uppercase()
        ic.commitText(char, 1)
        currentWord.append(char.lowercase())
        updateSuggestions()
    }

    private fun handleSwipeDown(code: Int, ic: InputConnection) {
        if (!settings.swipeDownLowercase) {
            handleTap(code, ic)
            return
        }
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            currentWord.clear()
            previousWord = null
        }
        val char = code.toChar().lowercase()
        ic.commitText(char, 1)
        currentWord.append(char)
        updateSuggestions()
    }

    private fun handleSwipeLeft(code: Int, ic: InputConnection) {
        if (!settings.swipeLeftDelete || code != XKeyboardView.KEYCODE_DELETE) {
            handleTap(code, ic)
            return
        }
        // If text is selected, swipe left deletes the selection
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            undoDeleteStack.push(selected.toString())
            ic.commitText("", 1)
            currentWord.clear()
            previousWord = null
            updateSuggestions()
            return
        }

        // Swipe left on backspace: delete word
        val before = ic.getTextBeforeCursor(50, 0)?.toString() ?: ""
        if (before.isNotEmpty()) {
            val trimmed = before.trimEnd()
            val lastSpace = trimmed.lastIndexOf(' ')
            val deleteLen = if (lastSpace == -1) before.length else before.length - lastSpace - 1
            val deletedText = before.takeLast(deleteLen)
            undoDeleteStack.push(deletedText)
            ic.deleteSurroundingText(deleteLen, 0)
            currentWord.clear()
            updateSuggestions()
        }
    }

    private fun handleSwipeRight(code: Int, ic: InputConnection) {
        if (!settings.swipeRightRestore || code != XKeyboardView.KEYCODE_DELETE) {
            handleTap(code, ic)
            return
        }
        // Swipe right on backspace: restore deleted word (Undo)
        if (undoDeleteStack.isNotEmpty()) {
            val restored = undoDeleteStack.pop()
            ic.commitText(restored, 1)
            updateSuggestions()
        }
    }

    override fun onScrubDeleteStart(): Int {
        val ic = currentInputConnection ?: return 0
        return try {
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
            }
            val before = ic.getTextBeforeCursor(5000, 0)?.toString() ?: ""
            scrubTracker.start(before)
            scrubTracker.initialLength
        } catch (e: Throwable) {
            Log.e(TAG, "onScrubDeleteStart error", e)
            0
        }
    }

    override fun onScrubDeleteProgress(fraction: Float, rawDeltaX: Float) {
        val ic = currentInputConnection ?: return
        if (!scrubTracker.isActive || scrubTracker.initialLength <= 0) return

        try {
            val pxPerChar = 14f * resources.displayMetrics.density
            val totalAvailPx = if (fraction > 0.001f) {
                (rawDeltaX / fraction).coerceAtLeast(pxPerChar * 4f)
            } else {
                220f * resources.displayMetrics.density
            }
            val (delCount, restoreText) = scrubTracker.updateProgress(rawDeltaX, totalAvailPx, pxPerChar)
            if (delCount > 0) {
                ic.deleteSurroundingText(delCount, 0)
                triggerHapticFeedback(subtle = true)
            } else if (restoreText.isNotEmpty()) {
                ic.commitText(restoreText, 1)
                triggerHapticFeedback(subtle = true)
            }
        } catch (e: Throwable) {
            Log.e(TAG, "onScrubDeleteProgress error", e)
        }
    }

    override fun onScrubDeleteFinish(wasCanceled: Boolean) {
        val ic = currentInputConnection
        try {
            val (restoreAll, deletedChunk) = scrubTracker.finish(wasCanceled)
            if (ic != null) {
                if (restoreAll != null) {
                    ic.commitText(restoreAll, 1)
                } else if (!deletedChunk.isNullOrEmpty()) {
                    undoDeleteStack.push(deletedChunk)
                }
                val prevShifted = isShifted
                syncContextFromEditor(ic, currentInputEditorInfo)
                if (!isSymbols && prevShifted != isShifted) {
                    keyboardView?.updateKeyboardLayout(isSymbols = false, isShifted = isShifted)
                }
                updateSuggestions()
            }
        } catch (e: Throwable) {
            Log.e(TAG, "onScrubDeleteFinish error", e)
            scrubTracker.reset()
        }
    }

    override fun onScrubDeleteStep() {
        val ic = currentInputConnection ?: return
        deleteSelectionOrCharacter(ic)
        updateSuggestions()
    }

    override fun onScrubRestoreStep() {
        val ic = currentInputConnection ?: return
        if (scrubDeleteStack.isNotEmpty()) {
            val restoredChar = scrubDeleteStack.pop()
            ic.commitText(restoredChar, 1)
            currentWord.append(restoredChar)
            updateSuggestions()
        }
    }

    override fun onLinearDeleteStep(isWordMode: Boolean) {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            scrubDeleteStack.push(selected.toString())
            ic.commitText("", 1)
            currentWord.clear()
            previousWord = null
            updateSuggestions()
            return
        }
        if (isWordMode) {
            val before = ic.getTextBeforeCursor(50, 0)?.toString() ?: ""
            if (before.isNotEmpty()) {
                val trimmed = before.trimEnd()
                val lastSpace = trimmed.lastIndexOf(' ')
                val deleteLen = if (lastSpace == -1) before.length else before.length - lastSpace - 1
                ic.deleteSurroundingText(deleteLen, 0)
                currentWord.clear()
                updateSuggestions()
            }
        } else {
            deleteSelectionOrCharacter(ic)
            updateSuggestions()
        }
    }

    override fun onSuggestionSelected(suggestion: String) {
        val ic = currentInputConnection ?: return
        try {
            val rawSuggestion = suggestion.trim()
            val prefixLen = currentWord.length
            if (prefixLen == 0) {
                val before = ic.getTextBeforeCursor(80, 0)?.toString() ?: ""
                val lastWord = before.trimEnd().split(Regex("\\s+")).lastOrNull()
                    ?.trimEnd('.', ',', '?', '!', ':')
                if (before.endsWith(" ") && lastWord != null && lastWord.equals(rawSuggestion, ignoreCase = true)) {
                    Toast.makeText(this, "✓ Already typed", Toast.LENGTH_SHORT).show()
                    return
                }
            } else {
                ic.deleteSurroundingText(prefixLen, 0)
            }
            ic.commitText("$rawSuggestion ", 1)

            recordLearnedWord(rawSuggestion)
            currentWord.clear()
            updateSuggestions()
        } catch (e: Throwable) {
            Log.e(TAG, "onSuggestionSelected error", e)
        }
    }

    override fun onUndoClicked() {
        val ic = currentInputConnection ?: return
        if (proactiveUndoStack.isEmpty()) return
        val action = proactiveUndoStack.pop()
        try {
            if (action.replacedLength > 0) {
                ic.deleteSurroundingText(action.replacedLength, 0)
            }
            if (action.originalText.isNotEmpty()) {
                ic.commitText(action.originalText, 1)
            }
            currentWord.clear()
            previousWord = null
            triggerHapticFeedback(subtle = true)
            refreshUndoChip()
            updateSuggestions()
        } catch (e: Throwable) {
            Log.e(TAG, "onUndoClicked error", e)
        }
    }

    override fun onRecentClipClicked(clipText: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(clipText, 1)
        pushProactiveUndo(clipText.length, "", "Undo Paste")
        freshClipBannerText = null
        keyboardView?.setFreshClipBanner(null)
        triggerHapticFeedback(subtle = true)
        updateSuggestions()
    }

    override fun onVoiceStartClicked() {
        settings = KeyboardSettings.load(this)
        smartVoiceEngine?.startListening(settings)
    }

    override fun onVoiceStopClicked() {
        smartVoiceEngine?.stopListening()
    }

    override fun onVoiceVerbatimToggled(enabled: Boolean) {
        settings = settings.copy(voiceVerbatimMode = enabled)
        KeyboardSettings.save(this, settings)
        smartVoiceEngine?.updateSettings(settings)
    }

    override fun onVoiceAutoPunctuateToggled(enabled: Boolean) {
        settings = settings.copy(voiceAutoPunctuate = enabled)
        KeyboardSettings.save(this, settings)
        smartVoiceEngine?.updateSettings(settings)
    }

    override fun onClipboardItemClicked(text: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        triggerHapticFeedback(subtle = false)
        updateSuggestions()
    }

    override fun onClipboardItemPinToggled(clipId: Long) {
        ClipboardHistoryManager.togglePin(this, clipId, settings.clipboardRetentionHours)
    }

    override fun onClipboardItemDeleted(clipId: Long) {
        ClipboardHistoryManager.deleteClip(this, clipId)
    }

    override fun onClipboardClearUnpinned() {
        ClipboardHistoryManager.clearUnpinned(this)
    }

    override fun onSettingsClicked() {
        runCatching {
            requestHideSelf(0)
            val intent = Intent(this@XKeyboardIME, SettingsActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
        }
    }

    private var translateRequestSeq = 0L

    override fun onLiveTranslateClicked() {
        val ic = currentInputConnection ?: return
        try {
            val selected = ic.getSelectedText(0)?.toString()
            if (!selected.isNullOrEmpty()) {
                val reqId = ++translateRequestSeq
                val alreadyCached = OfflineTranslationEngine.getCachedTranslation(
                    selected, settings.defaultLanguage, settings.liveTranslationTargetLang
                ) != null
                if (!alreadyCached) keyboardView?.setTranslating(true)
                OfflineTranslationEngine.translateBestAsync(
                    this,
                    selected,
                    settings.defaultLanguage,
                    settings.liveTranslationTargetLang
                ) { translated, _ ->
                    if (reqId != translateRequestSeq) return@translateBestAsync
                    keyboardView?.setTranslating(false)
                    val curIc = currentInputConnection ?: return@translateBestAsync
                    if (translated == selected) {
                        Toast.makeText(
                            this,
                            "No change for ${LanguageLayouts.getSpec(settings.liveTranslationTargetLang).nativeLabel}",
                            Toast.LENGTH_SHORT
                        ).show()
                        return@translateBestAsync
                    }
                    curIc.commitText(translated, 1)
                    pushProactiveUndo(translated.length, selected, "Undo Translate")
                    triggerHapticFeedback(subtle = false)
                    updateSuggestions()
                }
                return
            }

            val before = ic.getTextBeforeCursor(5000, 0)?.toString() ?: ""
            val after = ic.getTextAfterCursor(5000, 0)?.toString() ?: ""
            val fullText = before + after
            if (fullText.isBlank()) {
                Toast.makeText(this, "Type text to translate", Toast.LENGTH_SHORT).show()
                return
            }

            val reqId = ++translateRequestSeq
            val alreadyCached = OfflineTranslationEngine.getCachedTranslation(
                fullText, settings.defaultLanguage, settings.liveTranslationTargetLang
            ) != null
            if (!alreadyCached) keyboardView?.setTranslating(true)
            OfflineTranslationEngine.translateBestAsync(
                this,
                fullText,
                settings.defaultLanguage,
                settings.liveTranslationTargetLang
            ) { translated, _ ->
                if (reqId != translateRequestSeq) return@translateBestAsync
                keyboardView?.setTranslating(false)
                val curIc = currentInputConnection ?: return@translateBestAsync
                val curBefore = curIc.getTextBeforeCursor(5000, 0)?.toString() ?: ""
                val curAfter = curIc.getTextAfterCursor(5000, 0)?.toString() ?: ""
                if (curBefore + curAfter != fullText) {
                    Toast.makeText(this, "Typing updated — tap translate again", Toast.LENGTH_SHORT).show()
                    return@translateBestAsync
                }
                curIc.beginBatchEdit()
                if (curBefore.isNotEmpty()) curIc.deleteSurroundingText(curBefore.length, 0)
                if (curAfter.isNotEmpty()) curIc.deleteSurroundingText(0, curAfter.length)
                curIc.commitText(translated, 1)
                curIc.endBatchEdit()

                currentWord.clear()
                previousWord = null
                pushProactiveUndo(translated.length, fullText, "Undo Translate")
                triggerHapticFeedback(subtle = false)
                updateSuggestions()
            }
        } catch (e: Throwable) {
            keyboardView?.setTranslating(false)
            Log.e(TAG, "onLiveTranslateClicked error", e)
        }
    }

    private fun nextSelectionCase(selectedText: CharSequence?): String? {
        val raw = selectedText?.toString() ?: return null
        if (raw.isBlank()) return null
        val isAllUpper = raw.any { it.isLetter() } && raw == raw.uppercase()
        val isAllLower = raw.any { it.isLetter() } && raw == raw.lowercase()
        return when {
            isAllLower -> raw.split(Regex("(?<=\\s)|(?=\\s)")).joinToString("") { token ->
                token.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
            isAllUpper -> raw.lowercase()
            else -> raw.uppercase()
        }
    }

    fun commitPendingExternalText() {
        val ic = currentInputConnection ?: return
        val cmd = pendingExternalCommand
        if (cmd != null) {
            pendingExternalCommand = null
            dispatchVoiceCommand(ic, cmd)
        }
        val rawVoice = pendingExternalRawVoice
        if (rawVoice != null) {
            pendingExternalRawVoice = null
            applyVoiceDictationToEditor(ic, rawVoice)
            return
        }
        val txt = pendingExternalText ?: return
        pendingExternalText = null
        val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
        val prefix = if (before.isNotEmpty() && !before.endsWith(" ") && !before.endsWith("\n")) " " else ""
        val commit = prefix + txt
        ic.commitText(commit, 1)
        updateSuggestions()
    }

    private fun applyVoiceDictationToEditor(ic: InputConnection, rawText: String) {
        val selected = ic.getSelectedText(0)?.toString()
        val hasSelection = !selected.isNullOrEmpty()
        val before = ic.getTextBeforeCursor(500, 0)?.toString() ?: ""
        val after = ic.getTextAfterCursor(100, 0)?.toString() ?: ""

        val edit = SmartVoiceEngine.reconcileWithContext(
            rawText = rawText,
            textBeforeCursor = before,
            textAfterCursor = after,
            hasSelection = hasSelection,
            verbatimMode = settings.voiceVerbatimMode,
            autoPunctuate = settings.voiceAutoPunctuate,
            customInstruction = settings.voiceCustomInstruction
        )

        if (edit.alreadyTypedDuplicate) {
            Toast.makeText(this, "✓ Already typed", Toast.LENGTH_SHORT).show()
            keyboardView?.updateVoicePartialText("")
            return
        }

        if (edit.commitText.isNotEmpty() || edit.deleteBeforeCount > 0) {
            if (!hasSelection && edit.deleteBeforeCount > 0) {
                ic.deleteSurroundingText(edit.deleteBeforeCount, 0)
            }
            ic.commitText(edit.commitText, 1)
            triggerHapticFeedback(subtle = true)
            syncContextFromEditor(ic, currentInputEditorInfo)
            updateSuggestions()
        }
    }

    private fun dispatchVoiceCommand(
        ic: android.view.inputmethod.InputConnection,
        command: SmartVoiceEngine.VoiceCommand
    ) {
        when (command) {
            SmartVoiceEngine.VoiceCommand.UNDO -> onUndoClicked()
            SmartVoiceEngine.VoiceCommand.CLEAR_LAST -> {
                if (proactiveUndoStack.isNotEmpty()) {
                    onUndoClicked()
                } else {
                    onLinearDeleteStep(isWordMode = true)
                }
            }
            SmartVoiceEngine.VoiceCommand.DELETE_WORD -> onLinearDeleteStep(isWordMode = true)
            SmartVoiceEngine.VoiceCommand.ALL_CAPS -> {
                val before = ic.getTextBeforeCursor(200, 0)?.toString() ?: return
                if (before.isNotEmpty()) {
                    val upper = before.uppercase()
                    ic.deleteSurroundingText(before.length, 0)
                    ic.commitText(upper, 1)
                    pushProactiveUndo(upper.length, before, "Undo Caps")
                }
            }
            SmartVoiceEngine.VoiceCommand.NONE -> {}
        }
    }

    private fun pushProactiveUndo(replacedLength: Int, originalText: String, label: String) {
        if (!settings.proactiveUndoEnabled) return
        proactiveUndoStack.push(ProactiveUndoAction(replacedLength, originalText, label))
        while (proactiveUndoStack.size > 12) {
            proactiveUndoStack.removeLast()
        }
        refreshUndoChip()
    }

    private fun refreshUndoChip() {
        val topLabel = if (settings.proactiveUndoEnabled && proactiveUndoStack.isNotEmpty()) {
            proactiveUndoStack.peek()?.label
        } else {
            null
        }
        keyboardView?.setUndoLabel(topLabel)
    }

    private fun createVoiceCallback(): SmartVoiceEngine.Callback {
        return object : SmartVoiceEngine.Callback {
            override fun onListeningStateChanged(isListening: Boolean, statusText: String) {
                mainHandler.post {
                    keyboardView?.updateVoiceUiState(isListening, statusText)
                }
            }

            override fun onAudioLevelChanged(rmsDb: Float) {
                mainHandler.post {
                    keyboardView?.updateVoiceAudioLevel(rmsDb)
                }
            }

            override fun onPartialTranscript(text: String) {
                mainHandler.post {
                    keyboardView?.updateVoicePartialText(text)
                }
            }

            override fun onFinalTranscript(cleanedText: String, rawText: String) {
                mainHandler.post {
                    val ic = currentInputConnection ?: return@post
                    val inputRaw = if (rawText.isNotBlank()) rawText else cleanedText
                    if (inputRaw.isNotEmpty()) {
                        applyVoiceDictationToEditor(ic, inputRaw)
                    }
                    keyboardView?.updateVoicePartialText("")
                }
            }

            override fun onVoiceCommand(command: SmartVoiceEngine.VoiceCommand) {
                mainHandler.post {
                    val ic = currentInputConnection ?: return@post
                    dispatchVoiceCommand(ic, command)
                }
            }

            override fun onPermissionRequired() {
                mainHandler.post {
                    keyboardView?.updateVoiceUiState(false, "Grant microphone permission")
                    runCatching {
                        val intent = Intent(this@XKeyboardIME, AudioPermissionActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(intent)
                    }
                }
            }

            override fun onForegroundVoiceFallback() {
                mainHandler.post {
                    keyboardView?.updateVoiceUiState(false, "Tap mic to speak")
                    runCatching {
                        val intent = Intent(this@XKeyboardIME, VoiceBridgeActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(intent)
                    }
                }
            }

            override fun onError(message: String) {
                mainHandler.post {
                    keyboardView?.updateVoicePartialText("")
                    Toast.makeText(this@XKeyboardIME, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onEmojiSelected(emoji: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(emoji, 1)
    }

    override fun onCursorMove(direction: Int) {
        val ic = currentInputConnection ?: return
        if (direction < 0) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT))
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT))
        }
    }

    private fun isPasswordInput(info: EditorInfo?): Boolean {
        val inputType = info?.inputType ?: return false
        val cls = inputType and android.text.InputType.TYPE_MASK_CLASS
        val variation = inputType and android.text.InputType.TYPE_MASK_VARIATION
        if (cls == android.text.InputType.TYPE_CLASS_NUMBER) {
            return variation == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        if (cls != android.text.InputType.TYPE_CLASS_TEXT) return false
        return variation == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
    }

    private fun isPrivateField(info: EditorInfo?): Boolean {
        if (info == null) return false
        if (isPasswordInput(info)) return true
        return (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
    }

    private fun recordLearnedWord(word: String) {
        if (isPrivateField(currentInputEditorInfo)) {
            previousWord = null
            return
        }
        volatileLearningEngine.recordWordSequence(word.lowercase(), previousWord)
        predictionEngine?.recordTypedWord(word, previousWord)
        previousWord = word
    }

    private fun commitCurrentWordLearned() {
        val word = currentWord.toString().trim()
        if (word.isNotEmpty()) {
            recordLearnedWord(word)
        }
    }

    private val suggestionExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val liveTranslatePrefetchRunnable = Runnable {
        try {
            if (!settings.liveTranslationEnabled || isPasswordInput(currentInputEditorInfo)) return@Runnable
            val ic = currentInputConnection ?: return@Runnable
            val before = ic.getTextBeforeCursor(600, 0)?.toString() ?: ""
            val after = ic.getTextAfterCursor(200, 0)?.toString() ?: ""
            val text = (before + after).trim()
            if (text.length >= 2) {
                OfflineTranslationEngine.prefetchAsync(
                    this@XKeyboardIME,
                    text,
                    settings.defaultLanguage,
                    settings.liveTranslationTargetLang
                )
            }
        } catch (_: Throwable) {}
    }

    private fun scheduleBackgroundTranslatePrefetch() {
        mainHandler.removeCallbacks(liveTranslatePrefetchRunnable)
        if (settings.liveTranslationEnabled && !isPasswordInput(currentInputEditorInfo)) {
            mainHandler.postDelayed(liveTranslatePrefetchRunnable, 300L)
        }
    }

    private fun updateSuggestions() {
        scheduleBackgroundTranslatePrefetch()
        if (!settings.showSuggestions || isPasswordInput(currentInputEditorInfo)) {
            keyboardView?.setSuggestions(emptyList())
            return
        }
        val engine = predictionEngine ?: return
        val currentStr = currentWord.toString()
        val prevStr = previousWord

        suggestionExecutor.execute {
            try {
                val suggestions = engine.getSuggestions(currentStr, prevStr)
                mainHandler.post {
                    keyboardView?.setSuggestions(suggestions)
                }
            } catch (e: Throwable) {
                // Guard
            }
        }
    }

    // Unified Hardware Haptics Engine
    private fun triggerHapticFeedback(subtle: Boolean) {
        val role = if (subtle) HapticEngine.HapticRole.SUBTLE_TICK else HapticEngine.HapticRole.LETTER
        HapticEngine.trigger(this, settings.hapticType, settings.hapticIntensity, role)
    }
}
