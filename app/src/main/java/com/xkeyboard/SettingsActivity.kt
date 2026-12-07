package com.xkeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    private data class SearchItem(
        val title: String,
        val subtitle: String,
        val category: String,
        val glyph: SettingsUi.Glyph,
        val keywords: String,
        val isToggle: Boolean = false,
        val getToggleValue: (() -> Boolean)? = null,
        val onToggleChange: ((Boolean) -> Unit)? = null,
        val onClickAction: (() -> Unit)? = null
    )

    private lateinit var settings: KeyboardSettings
    private lateinit var rootScroll: ScrollView
    private lateinit var neonHeader: NeonGlassTitleView
    private lateinit var subtitleTv: TextView
    private lateinit var testField: EditText

    // Setup status views
    private lateinit var enableTitleTv: TextView
    private lateinit var enableStatusPill: TextView
    private lateinit var selectTitleTv: TextView
    private lateinit var selectStatusPill: TextView

    // Search Engine Components
    private lateinit var searchCard: LinearLayout
    private lateinit var searchIconView: InlineSearchIconView
    private lateinit var searchEt: EditText
    private lateinit var clearSearchBtn: TextView
    private lateinit var searchResultsBadge: TextView
    private lateinit var searchResultsContainer: LinearLayout
    private lateinit var mainSectionsContainer: LinearLayout

    private val searchableItems = mutableListOf<SearchItem>()
    private var lastDeviceBrand: String = ""
    private var lastHapticTitle: String = ""
    private var wasSearchActive: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = KeyboardSettings.load(this)
        registerImeObserver()

        val dp16 = SettingsUi.dp(this, 16f)
        val dp24 = SettingsUi.dp(this, 24f)

        rootScroll = ScrollView(this).apply {
            isFillViewport = true
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp16, SettingsUi.dp(this@SettingsActivity, 18f), dp16, dp24)
        }
        rootScroll.addView(body)

        // 1. App Header
        neonHeader = NeonGlassTitleView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                SettingsUi.dp(this@SettingsActivity, 48f)
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setMargins(0, SettingsUi.dp(this@SettingsActivity, 4f), 0, 0)
            }
        }
        body.addView(neonHeader)

        subtitleTv = TextView(this).apply {
            text = "Offline-first customizable keyboard"
            textSize = 12.5f
            typeface = SettingsUi.brandTypeface(this@SettingsActivity, 500)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, SettingsUi.dp(this@SettingsActivity, 2f), 0, SettingsUi.dp(this@SettingsActivity, 14f))
        }
        body.addView(subtitleTv)

        lastDeviceBrand = DeviceHapticsDetector.getDeviceBrandName()
        lastHapticTitle = DeviceHapticsDetector.getHapticEngineTitle()

        // 2. Search Bar
        setupSearchBar(body)

        // 3. Search Results Container
        searchResultsBadge = TextView(this).apply {
            textSize = 11.5f
            letterSpacing = 0.08f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(SettingsUi.dp(this@SettingsActivity, 4f), SettingsUi.dp(this@SettingsActivity, 10f), 0, SettingsUi.dp(this@SettingsActivity, 8f))
            visibility = View.GONE
        }
        body.addView(searchResultsBadge)

        searchResultsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        body.addView(searchResultsContainer)

        // 4. Main Categorized Settings
        mainSectionsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        body.addView(mainSectionsContainer)

        setContentView(rootScroll)
        rebuildAllSections()
        buildSearchIndex(lastDeviceBrand, lastHapticTitle)
        applyThemeStyling()
        updateImeStatusButtons()
    }

    private class InlineSearchIconView(
        context: Context,
        private var tintColor: Int
    ) : View(context) {
        private val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
            color = tintColor
        }

        fun setTint(color: Int) {
            if (tintColor != color) {
                tintColor = color
                strokePaint.color = color
                invalidate()
            }
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val cx = w / 2f
            val cy = h / 2f
            val d = minOf(w, h) / 20f
            strokePaint.strokeWidth = 1.9f * d
            canvas.drawCircle(cx - 1.5f * d, cy - 1.5f * d, 5.4f * d, strokePaint)
            canvas.drawLine(cx + 2.5f * d, cy + 2.5f * d, cx + 6.8f * d, cy + 6.8f * d, strokePaint)
        }
    }

    private fun setupSearchBar(parent: LinearLayout) {
        val p = SettingsUi.palette(settings.isDarkMode)
        searchCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = SettingsUi.dp(this@SettingsActivity, 48f)
            setPadding(
                SettingsUi.dp(this@SettingsActivity, 16f),
                SettingsUi.dp(this@SettingsActivity, 4f),
                SettingsUi.dp(this@SettingsActivity, 8f),
                SettingsUi.dp(this@SettingsActivity, 4f)
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, SettingsUi.dp(this@SettingsActivity, 6f))
            }
            setOnClickListener {
                searchEt.requestFocus()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(searchEt, InputMethodManager.SHOW_IMPLICIT)
            }
        }

        searchIconView = InlineSearchIconView(this, p.textSecondary).apply {
            val iconSize = SettingsUi.dp(this@SettingsActivity, 20f)
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                marginEnd = SettingsUi.dp(this@SettingsActivity, 10f)
            }
        }
        searchCard.addView(searchIconView)

        searchEt = EditText(this).apply {
            hint = "Search settings, haptics, gestures..."
            textSize = 14.5f
            background = null
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(0, SettingsUi.dp(this@SettingsActivity, 10f), 0, SettingsUi.dp(this@SettingsActivity, 10f))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
            setOnFocusChangeListener { _, _ -> updateInputFieldsStyling() }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val query = s?.toString()?.trim() ?: ""
                    clearSearchBtn.visibility = if (query.isNotEmpty()) View.VISIBLE else View.GONE
                    filterSearch(query)
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        searchCard.addView(searchEt)

        clearSearchBtn = TextView(this).apply {
            text = "✕"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            contentDescription = "Clear search"
            val chipSize = SettingsUi.dp(this@SettingsActivity, 32f)
            layoutParams = LinearLayout.LayoutParams(chipSize, chipSize).apply {
                setMargins(SettingsUi.dp(this@SettingsActivity, 4f), 0, SettingsUi.dp(this@SettingsActivity, 4f), 0)
            }
            visibility = View.GONE
            setOnClickListener { searchEt.setText("") }
        }
        searchCard.addView(clearSearchBtn)

        parent.addView(searchCard)
    }

    private fun rebuildAllSections() {
        val existingTestText = if (::testField.isInitialized) testField.text?.toString().orEmpty() else ""
        mainSectionsContainer.removeAllViews()
        val p = SettingsUi.palette(settings.isDarkMode)

        // Category 1: Setup & Appearance
        mainSectionsContainer.addView(
            SettingsUi.createSectionHeader(this, "Keyboard Setup & Appearance", "Enable XKeyboard and switch theme", p)
        )
        val (enableRow, enTitle, enPill) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.ENABLE_CHECK,
            title = "Enable X Keyboard",
            subtitle = "Turn on X Keyboard in Android Input Method settings",
            p = p,
            trailingText = "Check",
            trailingPositive = false
        ) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            startImeCheckPolling()
        }
        enableTitleTv = enTitle
        enableStatusPill = enPill!!

        val (selectRow, selTitle, selPill) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.KEYBOARD_PICKER,
            title = "Active Input Method",
            subtitle = "Set X Keyboard as your default system keyboard",
            p = p,
            trailingText = "Select",
            trailingPositive = false
        ) {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
            startImeCheckPolling()
        }
        selectTitleTv = selTitle
        selectStatusPill = selPill!!

        val darkModeRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.DARK_THEME,
            title = "Dark Appearance",
            subtitle = if (settings.isDarkMode) "Using Smoked Obsidian dark surfaces" else "Using crisp Luminous daylight surfaces",
            initialValue = settings.isDarkMode,
            p = p
        ) { isChecked ->
            val newThemeId = if (isChecked) "COLOROS_LUMINOUS_DARK" else "COLOROS_LUMINOUS_LIGHT"
            settings = settings.copy(isDarkMode = isChecked, themeId = newThemeId)
            KeyboardSettings.save(this@SettingsActivity, settings)
            rebuildAllSections()
            applyThemeStyling()
            updateImeStatusButtons()
        }
        var liveTransPill: TextView? = null
        fun formatLiveTransLabel(): String {
            return if (!settings.liveTranslationEnabled) {
                "Off"
            } else {
                val src = settings.defaultLanguage.uppercase()
                val tgt = settings.liveTranslationTargetLang.uppercase()
                "$src → $tgt"
            }
        }
        val (liveTransRow, _, ltPill) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.TRANSLATE,
            title = "Live Translation",
            subtitle = "Natural chat translation (online neural + offline fallback)",
            p = p,
            trailingText = formatLiveTransLabel(),
            trailingPositive = settings.liveTranslationEnabled
        ) { startActivity(Intent(this, LiveTranslationActivity::class.java)) }
        liveTransPill = ltPill

        val languageOptions = LanguageLayouts.supportedLanguages.map { it.code to it.displayName }
        val languageDropdownRow = SettingsUi.createDropdownRow(
            context = this,
            glyph = SettingsUi.Glyph.LANGUAGE,
            title = "Default Language",
            subtitle = "Changes keys, script & localized currency/symbols",
            options = languageOptions,
            selectedKey = settings.defaultLanguage,
            p = p
        ) { selectedLang ->
            settings = settings.copy(defaultLanguage = selectedLang)
            KeyboardSettings.save(this@SettingsActivity, settings)
            liveTransPill?.text = formatLiveTransLabel()
        }
        mainSectionsContainer.addView(SettingsUi.createGroupedCard(this, p, enableRow, selectRow, languageDropdownRow, liveTransRow, darkModeRow))

        // Category 2: Live Test Box
        mainSectionsContainer.addView(
            SettingsUi.createSectionHeader(this, "Interactive Typing Test", "Try gestures, haptics, effects, and voice typing right here", p)
        )
        testField = EditText(this).apply {
            hint = "Tap here to test X Keyboard live..."
            textSize = 14.5f
            minimumHeight = SettingsUi.dp(this@SettingsActivity, 52f)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 3
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setText(existingTestText)
            setPadding(SettingsUi.dp(this@SettingsActivity, 16f), SettingsUi.dp(this@SettingsActivity, 14f), SettingsUi.dp(this@SettingsActivity, 16f), SettingsUi.dp(this@SettingsActivity, 14f))
            setOnFocusChangeListener { _, _ -> updateInputFieldsStyling() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, SettingsUi.dp(this@SettingsActivity, 4f))
            }
        }
        mainSectionsContainer.addView(testField)

        // Category 3: Customization Studios & Visuals
        mainSectionsContainer.addView(
            SettingsUi.createSectionHeader(this, "Customization Studios", "Configure themes, keycaps, animations, and feedback", p)
        )
        val (styleRow, _, _) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.PALETTE,
            title = "Themes & Keycap Styles",
            subtitle = "Curated palettes, Squircle, Material 3 Belka & Capsule shapes",
            p = p
        ) { startActivity(Intent(this, StyleStudioActivity::class.java)) }

        val (effectRow, _, _) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.SPARKLE,
            title = "Ripple & Animation Studio",
            subtitle = "Behind-key ripple styles, spring pop-up & delete speed",
            p = p
        ) { startActivity(Intent(this, EffectStudioActivity::class.java)) }

        val (layoutRow, _, _) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.LAYOUT_GRID,
            title = "Layout & Hold Timing",
            subtitle = "QWERTY, AZERTY, symbol key, spacing & long-press delay",
            p = p,
            trailingText = "${settings.longPressDelayMs}ms"
        ) { startActivity(Intent(this, LayoutEditorActivity::class.java)) }

        val (soundRow, _, _) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.SOUND_WAVE,
            title = lastHapticTitle,
            subtitle = "$lastDeviceBrand • X-Axis haptics & keystroke sound profiles",
            p = p
        ) { startActivity(Intent(this, SoundSelectorActivity::class.java)) }

        val rippleToggle = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.RIPPLE,
            title = "Behind-Key Ripple & Glow",
            subtitle = "Soft dynamic color ripples illuminating behind neighboring keys",
            initialValue = settings.visualEffectsEnabled,
            p = p
        ) {
            settings = settings.copy(visualEffectsEnabled = it, enableKeyPressEffects = it, perKeyRgbEnabled = it)
            KeyboardSettings.save(this, settings)
        }

        val borderToggle = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.RGB_BORDER,
            title = "Active Key RGB Border",
            subtitle = "Illuminate only the pressed key with a distinct per-key border",
            initialValue = settings.rgbKeyBorder,
            p = p
        ) {
            settings = settings.copy(rgbKeyBorder = it)
            KeyboardSettings.save(this, settings)
        }

        val bounceToggle = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.KEY_BOUNCE,
            title = "Key Bounce & Pop-up Preview",
            subtitle = "Tactile spring squeeze with compact letter pop-up bubble",
            initialValue = settings.enhancedBounce,
            p = p
        ) {
            settings = settings.copy(enhancedBounce = it, squeezeAnimation = it, springPopup = it)
            KeyboardSettings.save(this, settings)
        }

        mainSectionsContainer.addView(
            SettingsUi.createGroupedCard(this, p, styleRow, effectRow, layoutRow, soundRow, rippleToggle, borderToggle, bounceToggle)
        )

        // Category 4: Smart Typing & Corrections
        mainSectionsContainer.addView(
            SettingsUi.createSectionHeader(this, "Smart Typing & Suggestions", "Predictions, auto-correction, and adaptive calibration", p)
        )
        val autoCorrectRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.AUTO_CORRECT,
            title = "Auto-Correction",
            subtitle = "Automatically replace misspelled words on Space or punctuation",
            initialValue = settings.autoCorrectEnabled,
            p = p
        ) {
            settings = settings.copy(autoCorrectEnabled = it)
            KeyboardSettings.save(this, settings)
        }
        val suggestionsRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.SUGGESTIONS,
            title = "Suggestion Strip",
            subtitle = "Show frequency-ranked word predictions above keys",
            initialValue = settings.showSuggestions,
            p = p
        ) {
            settings = settings.copy(showSuggestions = it)
            KeyboardSettings.save(this, settings)
        }
        val filledLayoutRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.LAYOUT_GRID,
            title = "Full-Width Filled Layout",
            subtitle = "On: stretch all rows edge-to-edge • Off: standard stepped rows",
            initialValue = settings.filledLayout,
            p = p
        ) {
            settings = settings.copy(filledLayout = it)
            KeyboardSettings.save(this, settings)
        }
        val hintsRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.KEY_HINTS,
            title = "Key Long-Press Hints",
            subtitle = "Display top-row numbers (1–0) and alternate symbol pop-ups",
            initialValue = settings.showKeyHints,
            p = p
        ) {
            settings = settings.copy(showKeyHints = it)
            KeyboardSettings.save(this, settings)
        }
        val doubleSpaceRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.DOUBLE_SPACE,
            title = "Double-Space Period",
            subtitle = "Quickly double-tap Spacebar to insert a period and space",
            initialValue = settings.doubleSpacePeriod,
            p = p
        ) {
            settings = settings.copy(doubleSpacePeriod = it)
            KeyboardSettings.save(this, settings)
        }
        val adaptiveRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.CALIBRATE,
            title = "Adaptive Hitbox Calibration",
            subtitle = "Personalize key tap targets in volatile memory only",
            initialValue = settings.adaptiveTypingEnabled,
            p = p
        ) {
            settings = settings.copy(adaptiveTypingEnabled = it)
            KeyboardSettings.save(this, settings)
        }
        mainSectionsContainer.addView(
            SettingsUi.createGroupedCard(this, p, autoCorrectRow, suggestionsRow, filledLayoutRow, hintsRow, doubleSpaceRow, adaptiveRow)
        )

        // Category 5: Swipe Gestures
        mainSectionsContainer.addView(
            SettingsUi.createSectionHeader(this, "Swipe Gestures", "Fast case switching and scrub backspace editing", p)
        )
        val swipeUpRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.SWIPE_UP,
            title = "Swipe Up to Capitalize",
            subtitle = "Flick upward on any letter key to enter uppercase",
            initialValue = settings.swipeUpCapitalize,
            p = p
        ) {
            settings = settings.copy(swipeUpCapitalize = it)
            KeyboardSettings.save(this, settings)
        }
        val swipeDownRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.SWIPE_DOWN,
            title = "Swipe Down for Lowercase",
            subtitle = "Flick downward on any letter key to force lowercase",
            initialValue = settings.swipeDownLowercase,
            p = p
        ) {
            settings = settings.copy(swipeDownLowercase = it)
            KeyboardSettings.save(this, settings)
        }
        val swipeLeftRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.SWIPE_LEFT,
            title = "Swipe Left to Scrub Delete",
            subtitle = "Slide left from Backspace to delete words continuously",
            initialValue = settings.swipeLeftDelete,
            p = p
        ) {
            settings = settings.copy(swipeLeftDelete = it)
            KeyboardSettings.save(this, settings)
        }
        val swipeRightRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.SWIPE_RIGHT,
            title = "Swipe Right to Restore",
            subtitle = "Slide back right without lifting finger to recover deleted text",
            initialValue = settings.swipeRightRestore,
            p = p
        ) {
            settings = settings.copy(swipeRightRestore = it)
            KeyboardSettings.save(this, settings)
        }
        mainSectionsContainer.addView(
            SettingsUi.createGroupedCard(this, p, swipeUpRow, swipeDownRow, swipeLeftRow, swipeRightRow)
        )

        // Category 6: Smart Voice Dictation
        mainSectionsContainer.addView(
            SettingsUi.createSectionHeader(this, "Voice Dictation", "Offline-preferred speech input with natural transcript cleanup", p)
        )
        val voiceToggleRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.VOICE_MIC,
            title = "Smart Voice Microphone",
            subtitle = "Show voice button on the right end of the suggestion strip",
            initialValue = settings.smartVoiceEnabled,
            p = p
        ) {
            settings = settings.copy(smartVoiceEnabled = it)
            KeyboardSettings.save(this, settings)
            if (it && !SmartVoiceEngine.hasAudioPermission(this)) {
                startActivity(Intent(this, AudioPermissionActivity::class.java))
            }
        }
        val verbatimRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.VERBATIM,
            title = "Verbatim Transcript Mode",
            subtitle = "Type exact recognized words without filler or repeat cleanup",
            initialValue = settings.voiceVerbatimMode,
            p = p
        ) {
            settings = settings.copy(voiceVerbatimMode = it)
            KeyboardSettings.save(this, settings)
        }
        val punctRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.PUNCTUATION,
            title = "Auto-Punctuation & Questions",
            subtitle = "Append smart periods and question marks automatically",
            initialValue = settings.voiceAutoPunctuate,
            p = p
        ) {
            settings = settings.copy(voiceAutoPunctuate = it)
            KeyboardSettings.save(this, settings)
        }
        mainSectionsContainer.addView(
            SettingsUi.createGroupedCard(this, p, voiceToggleRow, verbatimRow, punctRow)
        )

        // Category 7: Productivity & Privacy
        mainSectionsContainer.addView(
            SettingsUi.createSectionHeader(this, "Productivity & Privacy", "Local clipboard storage, quick undo, and zero network access", p)
        )
        val clipHistoryRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.CLIPBOARD,
            title = "Clipboard History Manager",
            subtitle = "Save up to 100 recent non-sensitive clips privately on device",
            initialValue = settings.clipboardHistoryEnabled,
            p = p
        ) {
            settings = settings.copy(clipboardHistoryEnabled = it)
            KeyboardSettings.save(this, settings)
        }

        var retentionPill: TextView? = null
        val (retentionRow, _, retPill) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.TIMER,
            title = "Clipboard Retention",
            subtitle = "Tap to cycle: 1h → 24h → 7d → 30d → Never",
            p = p,
            trailingText = ClipboardHistoryManager.formatRetentionLabel(settings.clipboardRetentionHours)
        ) {
            val order = listOf(1, 24, 168, 720, -1)
            val next = order[(order.indexOf(settings.clipboardRetentionHours) + 1) % order.size]
            settings = settings.copy(clipboardRetentionHours = next)
            KeyboardSettings.save(this, settings)
            val label = ClipboardHistoryManager.formatRetentionLabel(next)
            retentionPill?.text = label
            Toast.makeText(this, "Clipboard Retention: $label", Toast.LENGTH_SHORT).show()
        }
        retentionPill = retPill

        val undoRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.UNDO,
            title = "Proactive 1-Tap Undo",
            subtitle = "Show an instant Undo chip after auto-corrections and pastes",
            initialValue = settings.proactiveUndoEnabled,
            p = p
        ) {
            settings = settings.copy(proactiveUndoEnabled = it)
            KeyboardSettings.save(this, settings)
        }

        val caseRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.CASE_CYCLE,
            title = "Selection Case-Cycling",
            subtitle = "Tap Shift while text is highlighted: lower → Title → UPPER",
            initialValue = settings.selectionCaseCycleEnabled,
            p = p
        ) {
            settings = settings.copy(selectionCaseCycleEnabled = it)
            KeyboardSettings.save(this, settings)
        }

        val (privacyRow, _, _) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.PRIVACY_SHIELD,
            title = "Local-Only Privacy Guard",
            subtitle = "Keystroke logs off • Incognito-safe • Local learning only",
            p = p,
            trailingText = "Private",
            trailingPositive = true,
            showChevron = false,
            onClick = null
        )

        mainSectionsContainer.addView(
            SettingsUi.createGroupedCard(this, p, clipHistoryRow, retentionRow, undoRow, caseRow, privacyRow)
        )
    }

    private fun buildSearchIndex(deviceBrand: String, hapticTitle: String) {
        searchableItems.clear()

        searchableItems.add(SearchItem(
            title = "Default Language",
            subtitle = "Choose English, Indian, European, Russian, or Arabic keyboard & symbols",
            category = "SETUP",
            glyph = SettingsUi.Glyph.LANGUAGE,
            keywords = "default language dropdown english hindi bengali tamil telugu marathi gujarati kannada malayalam punjabi spanish french german portuguese russian arabic currency symbols",
            onClickAction = {
                searchEt.setText("")
                rootScroll.smoothScrollTo(0, 0)
            }
        ))

        searchableItems.add(SearchItem(
            title = "Live Translation",
            subtitle = "Enable live suggestion-strip translation into a secondary language",
            category = "SETUP",
            glyph = SettingsUi.Glyph.TRANSLATE,
            keywords = "live translation translate convert english hindi bengali tamil chat language",
            onClickAction = { startActivity(Intent(this, LiveTranslationActivity::class.java)) }
        ))

        searchableItems.add(SearchItem(
            title = "Dark Appearance",
            subtitle = "Switch between Smoked Obsidian and Luminous daylight surfaces",
            category = "SETUP",
            glyph = SettingsUi.Glyph.DARK_THEME,
            keywords = "dark light theme mode smoked obsidian luminous glass night white black",
            isToggle = true,
            getToggleValue = { settings.isDarkMode },
            onToggleChange = { isChecked ->
                val newThemeId = if (isChecked) "COLOROS_LUMINOUS_DARK" else "COLOROS_LUMINOUS_LIGHT"
                settings = settings.copy(isDarkMode = isChecked, themeId = newThemeId)
                KeyboardSettings.save(this, settings)
                rebuildAllSections()
                applyThemeStyling()
                updateImeStatusButtons()
            }
        ))

        searchableItems.add(SearchItem(
            title = "Ripple & Animation Studio",
            subtitle = "Behind-key ripple styles, spring pop-ups & 2-stage delete",
            category = "STUDIOS",
            glyph = SettingsUi.Glyph.SPARKLE,
            keywords = "mod skins lighting effects aurora smoke per-key rgb wave sunray water drop ripple neon glow animation speed",
            onClickAction = { startActivity(Intent(this, EffectStudioActivity::class.java)) }
        ))

        searchableItems.add(SearchItem(
            title = "Themes & Keycap Styles",
            subtitle = "Curated palettes, Squircle, Material 3 Belka & Capsule shapes",
            category = "STUDIOS",
            glyph = SettingsUi.Glyph.PALETTE,
            keywords = "themes key styles shapes sharp squircle vertical oval capsule circular stretch rounded pill belka",
            onClickAction = { startActivity(Intent(this, StyleStudioActivity::class.java)) }
        ))

        searchableItems.add(SearchItem(
            title = "Layout & Hold Timing",
            subtitle = "QWERTY, AZERTY, symbol key, spacing & ${settings.longPressDelayMs}ms long-press",
            category = "STUDIOS",
            glyph = SettingsUi.Glyph.LAYOUT_GRID,
            keywords = "layout arrangements qwerty azerty symbol key spacing key height long press hold time 100ms 150ms 200ms 250ms 300ms",
            onClickAction = { startActivity(Intent(this, LayoutEditorActivity::class.java)) }
        ))

        searchableItems.add(SearchItem(
            title = "$hapticTitle ($deviceBrand)",
            subtitle = "Actuator haptics, keystroke audio feedback & delete speed",
            category = "STUDIOS",
            glyph = SettingsUi.Glyph.SOUND_WAVE,
            keywords = "haptics vibration sound audio feedback oneplus o-haptic mechanical cherry kreo swarm hive hall effect magnetic thock click tactile pebble dew matte pulse delete speed",
            onClickAction = { startActivity(Intent(this, SoundSelectorActivity::class.java)) }
        ))

        searchableItems.add(SearchItem(
            title = "Behind-Key Ripple & Glow",
            subtitle = "Soft dynamic ripples behind neighboring keys",
            category = "STUDIOS",
            glyph = SettingsUi.Glyph.RIPPLE,
            keywords = "visual effects ripple aurora wave glow behind keys lighting",
            isToggle = true,
            getToggleValue = { settings.visualEffectsEnabled },
            onToggleChange = {
                settings = settings.copy(visualEffectsEnabled = it, enableKeyPressEffects = it, perKeyRgbEnabled = it)
                KeyboardSettings.save(this, settings)
            }
        ))

        searchableItems.add(SearchItem(
            title = "Active Key RGB Border",
            subtitle = "Illuminate only the pressed key border in RGB",
            category = "STUDIOS",
            glyph = SettingsUi.Glyph.RGB_BORDER,
            keywords = "rgb key border pressed key highlight active outline stroke",
            isToggle = true,
            getToggleValue = { settings.rgbKeyBorder },
            onToggleChange = { settings = settings.copy(rgbKeyBorder = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Key Bounce & Pop-up Preview",
            subtitle = "Physical spring bounce and compact key pop-up bubble",
            category = "STUDIOS",
            glyph = SettingsUi.Glyph.KEY_BOUNCE,
            keywords = "enhanced bounce spring popup bubble squeeze tactile animation",
            isToggle = true,
            getToggleValue = { settings.enhancedBounce },
            onToggleChange = {
                settings = settings.copy(enhancedBounce = it, squeezeAnimation = it, springPopup = it)
                KeyboardSettings.save(this, settings)
            }
        ))

        searchableItems.add(SearchItem(
            title = "Swipe Up to Capitalize",
            subtitle = "Flick upward on any letter key for uppercase",
            category = "GESTURES",
            glyph = SettingsUi.Glyph.SWIPE_UP,
            keywords = "swipe up capitalize uppercase capital shift gesture flick letter",
            isToggle = true,
            getToggleValue = { settings.swipeUpCapitalize },
            onToggleChange = { settings = settings.copy(swipeUpCapitalize = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Swipe Down for Lowercase",
            subtitle = "Flick downward on any letter key for lowercase",
            category = "GESTURES",
            glyph = SettingsUi.Glyph.SWIPE_DOWN,
            keywords = "swipe down lowercase small unshift gesture flick letter",
            isToggle = true,
            getToggleValue = { settings.swipeDownLowercase },
            onToggleChange = { settings = settings.copy(swipeDownLowercase = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Swipe Left to Scrub Delete",
            subtitle = "Slide left from Backspace to delete continuously",
            category = "GESTURES",
            glyph = SettingsUi.Glyph.SWIPE_LEFT,
            keywords = "swipe left delete backspace scrub continuous erase remove",
            isToggle = true,
            getToggleValue = { settings.swipeLeftDelete },
            onToggleChange = { settings = settings.copy(swipeLeftDelete = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Swipe Right to Restore",
            subtitle = "Slide right without lifting finger to undo scrub delete",
            category = "GESTURES",
            glyph = SettingsUi.Glyph.SWIPE_RIGHT,
            keywords = "swipe right restore undo recover delete backspace",
            isToggle = true,
            getToggleValue = { settings.swipeRightRestore },
            onToggleChange = { settings = settings.copy(swipeRightRestore = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Auto-Correction",
            subtitle = "Automatically replace misspelled words on Space or punctuation",
            category = "SMART TYPING",
            glyph = SettingsUi.Glyph.AUTO_CORRECT,
            keywords = "auto-correction auto correct fix typos spell check replace spacebar",
            isToggle = true,
            getToggleValue = { settings.autoCorrectEnabled },
            onToggleChange = { settings = settings.copy(autoCorrectEnabled = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Suggestion Strip",
            subtitle = "Show frequency-ranked word predictions above keys",
            category = "SMART TYPING",
            glyph = SettingsUi.Glyph.SUGGESTIONS,
            keywords = "suggestions predictions autocorrect dictionary next word bar strip",
            isToggle = true,
            getToggleValue = { settings.showSuggestions },
            onToggleChange = { settings = settings.copy(showSuggestions = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Full-Width Filled Layout",
            subtitle = "On: stretch all rows edge-to-edge • Off: standard stepped rows",
            category = "SMART TYPING",
            glyph = SettingsUi.Glyph.LAYOUT_GRID,
            keywords = "filled standard layout qwerty azerty stepped staggered width rows",
            isToggle = true,
            getToggleValue = { settings.filledLayout },
            onToggleChange = { settings = settings.copy(filledLayout = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Dedicated Symbol Key (?123)",
            subtitle = "On: show ?123 button left of Space • Off: hold any key for symbols",
            category = "LAYOUT",
            glyph = SettingsUi.Glyph.PUNCTUATION,
            keywords = "symbol key ?123 dedicated button left spacebar hold symbols punctuation",
            isToggle = true,
            getToggleValue = { settings.showSymbolKey },
            onToggleChange = { settings = settings.copy(showSymbolKey = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Key Long-Press Hints",
            subtitle = "Display top-row numbers (1–0) and alternate symbols",
            category = "SMART TYPING",
            glyph = SettingsUi.Glyph.KEY_HINTS,
            keywords = "key hints numbers symbols punctuation long press preview",
            isToggle = true,
            getToggleValue = { settings.showKeyHints },
            onToggleChange = { settings = settings.copy(showKeyHints = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Double-Space Period",
            subtitle = "Double tap spacebar quickly to insert a period and space",
            category = "SMART TYPING",
            glyph = SettingsUi.Glyph.DOUBLE_SPACE,
            keywords = "double-tap double space spacebar period dot sentence shortcut",
            isToggle = true,
            getToggleValue = { settings.doubleSpacePeriod },
            onToggleChange = { settings = settings.copy(doubleSpacePeriod = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Adaptive Hitbox Calibration",
            subtitle = "Personalize key tap targets locally in RAM",
            category = "SMART TYPING",
            glyph = SettingsUi.Glyph.CALIBRATE,
            keywords = "adaptive typing calibration hitbox fat finger",
            isToggle = true,
            getToggleValue = { settings.adaptiveTypingEnabled },
            onToggleChange = { settings = settings.copy(adaptiveTypingEnabled = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Smart Voice Microphone",
            subtitle = "Voice button in strip with offline-preferred speech cleanup",
            category = "VOICE",
            glyph = SettingsUi.Glyph.VOICE_MIC,
            keywords = "voice typing dictation speech mic microphone stutters filler verbatim",
            isToggle = true,
            getToggleValue = { settings.smartVoiceEnabled },
            onToggleChange = { settings = settings.copy(smartVoiceEnabled = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Clipboard History Manager",
            subtitle = "Retain up to 100 non-sensitive clips locally",
            category = "PRODUCTIVITY",
            glyph = SettingsUi.Glyph.CLIPBOARD,
            keywords = "clipboard history copy paste pin retention 100 clips",
            isToggle = true,
            getToggleValue = { settings.clipboardHistoryEnabled },
            onToggleChange = { settings = settings.copy(clipboardHistoryEnabled = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Proactive 1-Tap Undo",
            subtitle = "Quick undo chip after auto-corrections and pastes",
            category = "PRODUCTIVITY",
            glyph = SettingsUi.Glyph.UNDO,
            keywords = "undo proactive autocorrect revert restore chip",
            isToggle = true,
            getToggleValue = { settings.proactiveUndoEnabled },
            onToggleChange = { settings = settings.copy(proactiveUndoEnabled = it); KeyboardSettings.save(this, settings) }
        ))

        searchableItems.add(SearchItem(
            title = "Enable X Keyboard",
            subtitle = "Open Android Input Method settings to turn on X Keyboard",
            category = "SETUP",
            glyph = SettingsUi.Glyph.ENABLE_CHECK,
            keywords = "enable activate android system settings input method ime setup",
            onClickAction = {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                startImeCheckPolling()
            }
        ))

        searchableItems.add(SearchItem(
            title = "Active Input Method",
            subtitle = "Select X Keyboard as default keyboard",
            category = "SETUP",
            glyph = SettingsUi.Glyph.KEYBOARD_PICKER,
            keywords = "select active default keyboard switch ime input method picker",
            onClickAction = {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
                startImeCheckPolling()
            }
        ))
    }

    private fun filterSearch(query: String) {
        if (query.isEmpty()) {
            searchResultsBadge.visibility = View.GONE
            searchResultsContainer.visibility = View.GONE
            if (wasSearchActive) {
                wasSearchActive = false
                rebuildAllSections()
                applyThemeStyling()
                updateImeStatusButtons()
            }
            mainSectionsContainer.visibility = View.VISIBLE
            return
        }
        wasSearchActive = true

        val p = SettingsUi.palette(settings.isDarkMode)
        searchResultsBadge.setTextColor(p.accentText)
        searchResultsBadge.visibility = View.VISIBLE
        searchResultsContainer.visibility = View.VISIBLE
        mainSectionsContainer.visibility = View.GONE
        searchResultsContainer.removeAllViews()

        val tokens = query.lowercase().split("\\s+".toRegex()).filter { it.isNotEmpty() }
        val matches = searchableItems.filter { item ->
            val corpus = "${item.title} ${item.subtitle} ${item.category} ${item.keywords}".lowercase()
            tokens.all { token -> corpus.contains(token) }
        }

        if (matches.isEmpty()) {
            searchResultsBadge.text = "NO SETTINGS MATCHED \"$query\""
            searchResultsContainer.addView(TextView(this).apply {
                text = "No settings matched \"$query\". Tap to clear search."
                textSize = 13.5f
                gravity = Gravity.CENTER
                setPadding(SettingsUi.dp(this@SettingsActivity, 16f), SettingsUi.dp(this@SettingsActivity, 20f), SettingsUi.dp(this@SettingsActivity, 16f), SettingsUi.dp(this@SettingsActivity, 20f))
                setTextColor(p.textSecondary)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = SettingsUi.dp(this@SettingsActivity, 18f).toFloat()
                    setColor(p.cardBg)
                    setStroke(SettingsUi.dp(this@SettingsActivity, 1f), p.cardBorder)
                }
                setOnClickListener { searchEt.setText("") }
            })
        } else {
            searchResultsBadge.text = if (matches.size == 1) "1 MATCHING SETTING" else "${matches.size} MATCHING SETTINGS"
            val rows = matches.map { item -> createSearchResultRow(item, p) }.toTypedArray()
            searchResultsContainer.addView(SettingsUi.createGroupedCard(this, p, *rows))
        }
    }

    private fun createSearchResultRow(item: SearchItem, p: SettingsUi.Palette): View {
        return if (item.isToggle && item.getToggleValue != null && item.onToggleChange != null) {
            SettingsUi.createToggleRow(
                context = this,
                glyph = item.glyph,
                title = item.title,
                subtitle = "${item.category} • ${item.subtitle}",
                initialValue = item.getToggleValue.invoke(),
                p = p,
                onToggle = { item.onToggleChange.invoke(it) }
            )
        } else {
            SettingsUi.createActionRow(
                context = this,
                glyph = item.glyph,
                title = item.title,
                subtitle = "${item.category} • ${item.subtitle}",
                p = p,
                onClick = item.onClickAction
            ).first
        }
    }

    override fun onResume() {
        super.onResume()
        settings = KeyboardSettings.load(this)
        lastDeviceBrand = DeviceHapticsDetector.getDeviceBrandName()
        lastHapticTitle = DeviceHapticsDetector.getHapticEngineTitle()
        rebuildAllSections()
        buildSearchIndex(lastDeviceBrand, lastHapticTitle)
        applyThemeStyling()
        updateImeStatusButtons()
        startImeCheckPolling()
        val query = searchEt.text.toString().trim()
        if (query.isNotEmpty()) {
            filterSearch(query)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            updateImeStatusButtons()
            startImeCheckPolling()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopImeCheckPolling()
        unregisterImeObserver()
    }

    private fun isKeyboardEnabled(): Boolean {
        return try {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager ?: return false
            imm.enabledInputMethodList.any { it.packageName == packageName }
        } catch (_: Throwable) {
            false
        }
    }

    private fun isKeyboardActive(): Boolean {
        return try {
            val currentIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: ""
            currentIme.contains(packageName) || currentIme.contains("com.xkeyboard")
        } catch (_: Throwable) {
            false
        }
    }

    private fun updateImeStatusButtons() {
        try {
            if (!::enableStatusPill.isInitialized || !::selectStatusPill.isInitialized) return
            val p = SettingsUi.palette(settings.isDarkMode)
            val isEnabled = isKeyboardEnabled()
            val isActive = isKeyboardActive()

            enableTitleTv.text = if (isEnabled) "X Keyboard Enabled" else "Enable X Keyboard"
            enableStatusPill.text = if (isEnabled) "Enabled ✓" else "Enable"
            enableStatusPill.setTextColor(if (isEnabled) p.chipPositiveFg else android.graphics.Color.WHITE)
            enableStatusPill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = SettingsUi.dp(this@SettingsActivity, 12f).toFloat()
                setColor(if (isEnabled) p.chipPositiveBg else p.accent)
            }

            selectTitleTv.text = if (isActive) "X Keyboard Active" else "Select Active Keyboard"
            selectStatusPill.text = if (isActive) "Active ✓" else "Switch"
            selectStatusPill.setTextColor(if (isActive) p.chipPositiveFg else android.graphics.Color.WHITE)
            selectStatusPill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = SettingsUi.dp(this@SettingsActivity, 12f).toFloat()
                setColor(if (isActive) p.chipPositiveBg else p.accent)
            }
        } catch (_: Throwable) {
        }
    }

    private val pollHandler = Handler(Looper.getMainLooper())
    private var pollRunnable: Runnable? = null
    private var imeContentObserver: ContentObserver? = null

    private fun startImeCheckPolling() {
        stopImeCheckPolling()
        var count = 0
        val maxCount = 50
        val r = object : Runnable {
            override fun run() {
                updateImeStatusButtons()
                count++
                if (count < maxCount) {
                    pollHandler.postDelayed(this, 200)
                }
            }
        }
        pollRunnable = r
        pollHandler.post(r)
    }

    private fun stopImeCheckPolling() {
        pollRunnable?.let { pollHandler.removeCallbacks(it) }
        pollRunnable = null
    }

    private fun registerImeObserver() {
        if (imeContentObserver != null) return
        imeContentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                runOnUiThread { updateImeStatusButtons() }
            }
        }
        try {
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),
                false,
                imeContentObserver!!
            )
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.ENABLED_INPUT_METHODS),
                false,
                imeContentObserver!!
            )
        } catch (_: Throwable) {}
    }

    private fun unregisterImeObserver() {
        try {
            imeContentObserver?.let { contentResolver.unregisterContentObserver(it) }
            imeContentObserver = null
        } catch (_: Throwable) {}
    }

    private fun applyThemeStyling() {
        val p = SettingsUi.palette(settings.isDarkMode)
        rootScroll.setBackgroundColor(p.bg)
        window?.let { w ->
            w.statusBarColor = p.bg
            w.navigationBarColor = p.bg
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && w.peekDecorView() != null) {
                runCatching {
                    val ctrl = w.insetsController
                    val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    ctrl?.setSystemBarsAppearance(if (p.isDark) 0 else mask, mask)
                }
            }
        }

        if (::neonHeader.isInitialized) {
            neonHeader.setBrandColor(p.accent)
        }
        subtitleTv.setTextColor(p.textSecondary)

        updateInputFieldsStyling()
    }

    private fun updateInputFieldsStyling() {
        val p = SettingsUi.palette(settings.isDarkMode)
        val searchFocused = ::searchEt.isInitialized && searchEt.hasFocus()
        searchCard.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = SettingsUi.dp(this@SettingsActivity, 24f).toFloat()
            setColor(if (searchFocused) p.cardBg else p.inputBg)
            setStroke(
                SettingsUi.dp(this@SettingsActivity, if (searchFocused) 1.5f else 1f),
                if (searchFocused) p.accent else p.inputBorder
            )
        }
        searchIconView.setTint(if (searchFocused) p.accent else p.textSecondary)
        searchEt.setTextColor(p.textPrimary)
        searchEt.setHintTextColor(p.textSecondary)
        clearSearchBtn.setTextColor(p.textSecondary)
        clearSearchBtn.background = SettingsUi.createRippleDrawable(
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (p.isDark) Color.parseColor("#2A3950") else Color.parseColor("#DDE6F3"))
            },
            p.accent,
            SettingsUi.dp(this@SettingsActivity, 16f).toFloat()
        )

        if (::testField.isInitialized) {
            val testFocused = testField.hasFocus()
            testField.setHintTextColor(p.textSecondary)
            testField.setTextColor(p.textPrimary)
            testField.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = SettingsUi.dp(this@SettingsActivity, 16f).toFloat()
                setColor(if (testFocused) p.cardBg else p.inputBg)
                setStroke(
                    SettingsUi.dp(this@SettingsActivity, if (testFocused) 1.5f else 1f),
                    if (testFocused) p.accent else p.inputBorder
                )
            }
        }
    }
}
