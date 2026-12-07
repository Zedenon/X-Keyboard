package com.xkeyboard

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.ImageView
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

enum class SwipeDirection {
    TAP, UP, DOWN, LEFT, RIGHT
}


// 120Hz Gesture-Intercepting ScrollView for Category Swiping
private class EmojiScrollView(context: Context) : ScrollView(context) {
    var onSwipeLeft: (() -> Unit)? = null
    var onSwipeRight: (() -> Unit)? = null

    private var startX = 0f
    private var startY = 0f
    private var isHorizontalSwipe = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minSwipeDistance = 42f * context.resources.displayMetrics.density

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                isHorizontalSwipe = false
                super.onInterceptTouchEvent(ev)
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - startX
                val dy = ev.y - startY
                if (!isHorizontalSwipe && abs(dx) > touchSlop * 1.3f && abs(dx) > abs(dy) * 1.25f) {
                    isHorizontalSwipe = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isHorizontalSwipe = false
            }
        }
        return if (isHorizontalSwipe) true else super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (isHorizontalSwipe) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_UP -> {
                    val dx = ev.x - startX
                    if (dx > minSwipeDistance) {
                        onSwipeRight?.invoke()
                    } else if (dx < -minSwipeDistance) {
                        onSwipeLeft?.invoke()
                    }
                    isHorizontalSwipe = false
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    isHorizontalSwipe = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    return true
                }
            }
        }
        return super.onTouchEvent(ev)
    }
}

class XKeyboardView(
    context: Context,
    private val listener: KeyEventListener
) : FrameLayout(context) {

    interface KeyEventListener {
        fun onKeyAction(primaryCode: Int, direction: SwipeDirection)
        fun onSuggestionSelected(suggestion: String)
        fun onEmojiSelected(emoji: String)
        fun onCursorMove(direction: Int)
        fun onLinearDeleteStep(isWordMode: Boolean)
        fun onScrubDeleteStart(): Int
        fun onScrubDeleteProgress(fraction: Float, rawDeltaX: Float)
        fun onScrubDeleteFinish(wasCanceled: Boolean)
        fun onScrubDeleteStep()
        fun onScrubRestoreStep()
        fun onUndoClicked()
        fun onRecentClipClicked(clipText: String)
        fun onVoiceStartClicked()
        fun onVoiceStopClicked()
        fun onVoiceVerbatimToggled(enabled: Boolean)
        fun onVoiceAutoPunctuateToggled(enabled: Boolean)
        fun onClipboardItemClicked(text: String)
        fun onClipboardItemPinToggled(clipId: Long)
        fun onClipboardItemDeleted(clipId: Long)
        fun onClipboardClearUnpinned()
        fun onSettingsClicked()
        fun onLiveTranslateClicked()
    }

    companion object {
        const val KEYCODE_DELETE = -5
        const val KEYCODE_SHIFT = -1
        const val KEYCODE_ENTER = -4
        const val KEYCODE_SPACE = 32
        const val KEYCODE_MODE_CHANGE = -2
        const val KEYCODE_EMOJI = -10
        const val KEYCODE_ABC = -11
    }

    // Per-Key Info for Keys Cafe RGB dynamic wave illumination
    private data class KeyInfo(
        val keyContainer: LinearLayout,
        val mainTextView: TextView,
        val hintTextView: TextView?,
        val code: Int,
        val label: String,
        val defaultBgColor: Int,
        val defaultBorderColor: Int,
        val restingBorderColor: Int,
        val baseRgbColor: Int,
        val defaultTextColor: Int,
        val isAccent: Boolean,
        var activeRgbColor: Int = 0,
        var rgbIntensity: Float = 0f,
        var borderColor: Int = 0,
        var borderIntensity: Float = 0f,
        var borderFadeAnim: ValueAnimator? = null,
        var cachedCenterX: Float = 0f,
        var cachedCenterY: Float = 0f
    )
    private val registeredKeys = mutableListOf<KeyInfo>()

    // Visual Layers:
    // Layer 0: Translucent Blurry Liquid Glass Background
    private val liquidGlassBgView = LiquidGlassBackgroundView(context)
    // Layer 1: Keys Cafe expanding background effect canvas (behind keys)
    private val backgroundEffectView = KeysCafeBackgroundEffectView(context)
    // Layer 2: Keyboard container (single unified suggestion strip + key rows)
    private val rootLayout = LinearLayout(context)
    private val suggestionContainer = LinearLayout(context)
    private val keyboardContainer = LinearLayout(context)
    // Layer 3: Compact floating spring pop-up preview bubble
    private val springPopupView = TextView(context)
    // Layer 4: Multi-Symbol Callout View (Slide-to-select alternative symbols)
    private val multiSymbolCalloutView = MultiSymbolCalloutView(context)

    private var isEmojiMode = false
    private var isEmojiSearchMode = false
    private var emojiSearchQuery = ""
    private var emojiSearchInputTv: TextView? = null
    private var emojiSearchClearBtn: View? = null
    private var emojiSearchResultsRow: LinearLayout? = null
    private var isClipboardMode = false
    private var isVoiceListening = false
    private var isTranslating = false
    private var voiceStatusText = "Listening…"
    private var voicePartialText = ""
    private var currentUndoLabel: String? = null
    private var freshClipBanner: String? = null
    private var voiceInlineLabel: TextView? = null
    private var selectedEmojiCategory = 0
    private var currentSuggestionList: List<String> = emptyList()
    private var currentWaveAnim: ValueAnimator? = null
    private var settings = KeyboardSettings.load(context)
    private var currentTheme = KeyboardTheme.getTheme(settings.themeId, settings.isDarkMode)

    // Harmonious, subtle, elegant keystroke palette
    private val elegantKeystrokePalette = intArrayOf(
        Color.parseColor("#38BDF8"), // Tranquil Sky Cyan (Water Drop)
        Color.parseColor("#818CF8"), // Soft Periwinkle
        Color.parseColor("#A78BFA"), // Calm Lavender
        Color.parseColor("#F472B6"), // Subtle Rose Petal
        Color.parseColor("#2DD4BF"), // Soothing Aqua Teal
        Color.parseColor("#60A5FA"), // Gentle Azure
        Color.parseColor("#C084FC"), // Soft Muted Orchid
        Color.parseColor("#34D399")  // Gentle Mint
    )
    private var keystrokeColorIndex = 0

    // Key Hint Maps (Primary Symbol / Number displayed on top of each key)
    private val keyHintMap = mapOf(
        'q' to "1", 'w' to "2", 'e' to "3", 'r' to "4", 't' to "5",
        'y' to "6", 'u' to "7", 'i' to "8", 'o' to "9", 'p' to "0",
        'a' to "@", 's' to "$", 'd' to "_", 'f' to "(", 'g' to ")",
        'h' to ":", 'j' to "\"", 'k' to "<", 'l' to "!",
        'z' to "*", 'x' to "/", 'c' to "+", 'v' to "=", 'b' to "%",
        'n' to "#", 'm' to "."
    )

    // Complete Multi-Symbol Map (All symbols from primary & secondary pages distributed)
    private val multiSymbolMap = mapOf(
        // Row 1 (Numbers Only on QWERTYUIOP)
        'q' to listOf("1"),
        'w' to listOf("2"),
        'e' to listOf("3"),
        'r' to listOf("4"),
        't' to listOf("5"),
        'y' to listOf("6"),
        'u' to listOf("7"),
        'i' to listOf("8"),
        'o' to listOf("9"),
        'p' to listOf("0"),

        // Row 2 (Punctuation, Currencies including Rupee ₹, Brackets)
        'a' to listOf("@", "~", "&", "§"),
        's' to listOf("$", "₹", "€", "£", "¥"),
        'd' to listOf("_", "-", "—", "–"),
        'f' to listOf("(", "[", "{", "<"),
        'g' to listOf(")", "]", "}", ">"),
        'h' to listOf(":", ";"),
        'j' to listOf("\"", "'", "`", "^"),
        'k' to listOf("<", ">", "≤", "≥"),
        'l' to listOf("!", "?", "¡", "¿"),

        // Row 3 (Math including π/∞/√, Slashes, Hash, Period, Comma)
        'z' to listOf("*", "×", "•", "·", "°"),
        'x' to listOf("/", "\\", "÷"),
        'c' to listOf("+", "±", "="),
        'v' to listOf("=", "≠", "≈", "π", "∞", "√"),
        'b' to listOf("%", "‰", "^"),
        'n' to listOf("#", "|", "§", "Δ"),
        'm' to listOf(".", ",", "…", "_")
    )

    // Two-Stage Smooth Linear Delete Engine
    private val deleteHandler = Handler(Looper.getMainLooper())
    private var isDeletePressed = false
    private var deleteStartTime = 0L

    private val linearDeleteRunnable = object : Runnable {
        override fun run() {
            if (isDeletePressed) {
                if (isEmojiSearchMode) {
                    if (emojiSearchQuery.isNotEmpty()) {
                        emojiSearchQuery = emojiSearchQuery.dropLast(1)
                        refreshEmojiSearchUi()
                        triggerHaptic(settings.hapticType, HapticEngine.HapticRole.DELETE)
                    }
                    val delay = settings.letterDeleteSpeedMs.toLong().coerceIn(45L, 90L)
                    deleteHandler.postDelayed(this, delay)
                } else {
                    val holdDuration = SystemClock.uptimeMillis() - deleteStartTime
                    val isWordMode = settings.twoStageDelete && (holdDuration > 1200L)

                    listener.onLinearDeleteStep(isWordMode)
                    triggerHaptic(settings.hapticType, HapticEngine.HapticRole.DELETE)

                    val delay = if (isWordMode) {
                        settings.wordDeleteSpeedMs.toLong().coerceIn(120L, 250L)
                    } else {
                        settings.letterDeleteSpeedMs.toLong().coerceIn(35L, 80L)
                    }
                    deleteHandler.postDelayed(this, delay)
                }
            }
        }
    }

    // Long Press Handler for Key Hints
    private val longPressHandler = Handler(Looper.getMainLooper())
    private var isHintPrimed = false

    private var currentEmojiCategories: List<Pair<String, List<String>>> = RecentEmojiManager.buildCategoriesWithRecent(context)
    private val emojiCategories get() = currentEmojiCategories

    init {
        clipChildren = false
        clipToPadding = false

        SoundManager.init(context)
        HapticEngine.init(context)

        // Layer 0: Liquid Glass Background
        addView(liquidGlassBgView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Layer 1: Keys Cafe Expanding Effect Canvas (Behind keys)
        addView(backgroundEffectView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Layer 2: Keyboard Structure
        rootLayout.clipChildren = false
        rootLayout.clipToPadding = false
        rootLayout.orientation = LinearLayout.VERTICAL
        val padH = dpToPx(4)
        val padV = dpToPx(3)
        rootLayout.setPadding(padH, padV, padH, dpToPx(2)) // Merges seamlessly with bottom navigation bar

        setupSuggestionStrip()
        setupKeyboardContainer()
        addView(rootLayout, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Layer 3: Expressive Floating Spring Pop-up
        setupSpringPopupView()

        // Layer 4: Multi-Symbol Callout View (Slide-to-select alternative symbols)
        addView(multiSymbolCalloutView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        applyTheme()
        updateKeyboardLayout(isSymbols = false, isShifted = false)
    }

    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        post {
            reloadSettings()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        try {
            val prefs = context.getSharedPreferences(KeyboardSettings.PREFS_NAME, Context.MODE_PRIVATE)
            prefs.registerOnSharedPreferenceChangeListener(prefChangeListener)
        } catch (e: Throwable) {}

        // Request locked 120Hz LTPO refresh rate on modern OnePlus displays (Android 11+)
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val method = View::class.java.getMethod("setFrameRate", Float::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                method.invoke(this, 120f, 0)
            } catch (e: Throwable) {}
        }

        reloadSettings()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        currentWaveAnim?.cancel()
        currentWaveAnim = null
        try {
            val prefs = context.getSharedPreferences(KeyboardSettings.PREFS_NAME, Context.MODE_PRIVATE)
            prefs.unregisterOnSharedPreferenceChangeListener(prefChangeListener)
        } catch (e: Throwable) {}
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) {
            reloadSettings()
        }
    }

    // Precise Keyboard Dimension Control: NEVER captures full screen height
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val exactWidthSpec = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
        val unconstrainedHeightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)

        // 1. Measure rootLayout to determine exact natural height of keyboard (suggestions + rows)
        rootLayout.measure(exactWidthSpec, unconstrainedHeightSpec)
        val desiredHeight = rootLayout.measuredHeight

        // 2. Set measured dimension: natural keyboard height
        setMeasuredDimension(width, desiredHeight)

        // 3. Measure background layers (suggestion strip is positioned inside the keyboard)
        val exactPlateHeightSpec = MeasureSpec.makeMeasureSpec(desiredHeight, MeasureSpec.EXACTLY)
        liquidGlassBgView.measure(exactWidthSpec, exactPlateHeightSpec)
        backgroundEffectView.measure(exactWidthSpec, exactPlateHeightSpec)
        multiSymbolCalloutView.measure(exactWidthSpec, exactPlateHeightSpec)

        // 4. Measure expressive spring popup bubble (38dp x 44dp)
        springPopupView.measure(
            MeasureSpec.makeMeasureSpec(dpToPx(38), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(dpToPx(44), MeasureSpec.EXACTLY)
        )
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val width = right - left
        val height = bottom - top

        liquidGlassBgView.layout(0, 0, width, height)
        backgroundEffectView.layout(0, 0, width, height)
        rootLayout.layout(0, 0, width, height)
        multiSymbolCalloutView.layout(0, 0, width, height)

        if (springPopupView.visibility == View.VISIBLE) {
            springPopupView.layout(
                springPopupView.left,
                springPopupView.top,
                springPopupView.left + springPopupView.measuredWidth,
                springPopupView.top + springPopupView.measuredHeight
            )
        }
        cacheKeyCenters()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && width > 0 && height > 0) {
            val edgeBand = dpToPx(28)
            systemGestureExclusionRects = listOf(
                Rect(0, 0, edgeBand, height),
                Rect(width - edgeBand, 0, width, height)
            )
        }
    }

    private fun cacheKeyCenters() {
        val rootLoc = IntArray(2)
        getLocationInWindow(rootLoc)
        val loc = IntArray(2)
        for (key in registeredKeys) {
            key.keyContainer.getLocationInWindow(loc)
            key.cachedCenterX = (loc[0] - rootLoc[0] + key.keyContainer.width / 2f)
            key.cachedCenterY = (loc[1] - rootLoc[1] + key.keyContainer.height / 2f)
        }
    }

    // Expressive Keyboard spring pop-up preview bubble (38dp x 44dp, 14dp squircle pill)
    private fun setupSpringPopupView() {
        springPopupView.visibility = View.GONE
        springPopupView.textSize = 20f
        springPopupView.gravity = Gravity.CENTER
        springPopupView.typeface = android.graphics.Typeface.DEFAULT_BOLD
        springPopupView.elevation = dpToPx(6).toFloat()

        val lp = LayoutParams(dpToPx(38), dpToPx(44))
        addView(springPopupView, lp)
    }

    private fun showCompactSpringPopup(keyView: View, text: String) {
        if (!settings.springPopup || text.length > 2 || text == "😊") return

        springPopupView.text = text
        springPopupView.setTextColor(currentTheme.keyTextColor)
        springPopupView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(14).toFloat()
            setColor(currentTheme.keyBgColor)
            setStroke(dpToPx(1), currentTheme.accentColor)
        }

        val keyInfo = registeredKeys.find { it.keyContainer == keyView }
        val popupWidth = dpToPx(38)
        val popupHeight = dpToPx(44)

        val x = if (keyInfo != null && keyInfo.cachedCenterX > 0f) {
            keyInfo.cachedCenterX - popupWidth / 2f
        } else {
            val location = IntArray(2)
            keyView.getLocationInWindow(location)
            val rootLocation = IntArray(2)
            getLocationInWindow(rootLocation)
            (location[0] - rootLocation[0] + (keyView.width - popupWidth) / 2).toFloat()
        }
        val y = if (keyInfo != null && keyInfo.cachedCenterY > 0f) {
            keyInfo.cachedCenterY - keyView.height / 2f - popupHeight - dpToPx(6)
        } else {
            val location = IntArray(2)
            keyView.getLocationInWindow(location)
            val rootLocation = IntArray(2)
            getLocationInWindow(rootLocation)
            (location[1] - rootLocation[1] - popupHeight - dpToPx(6)).toFloat()
        }

        springPopupView.x = x
        springPopupView.y = y
        springPopupView.visibility = View.VISIBLE

        springPopupView.scaleX = 0.35f
        springPopupView.scaleY = 0.35f
        springPopupView.translationY = dpToPx(8).toFloat()
        springPopupView.alpha = 0.8f

        val scaleX = ObjectAnimator.ofFloat(springPopupView, "scaleX", 0.35f, 1.0f)
        val scaleY = ObjectAnimator.ofFloat(springPopupView, "scaleY", 0.35f, 1.0f)
        val transY = ObjectAnimator.ofFloat(springPopupView, "translationY", dpToPx(8).toFloat(), 0f)
        val alpha = ObjectAnimator.ofFloat(springPopupView, "alpha", 0.8f, 1.0f)

        // 1/3 Pop-up Animation Speed (255ms duration for graceful, clear visibility)
        AnimatorSet().apply {
            playTogether(scaleX, scaleY, transY, alpha)
            duration = 255L
            interpolator = OvershootInterpolator(2.4f)
            start()
        }
    }

    private fun updatePopupToHintSymbol(symbol: String) {
        if (springPopupView.visibility == View.VISIBLE) {
            springPopupView.text = symbol
            springPopupView.setTextColor(currentTheme.accentColor)
            springPopupView.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(14).toFloat()
                setColor(currentTheme.keyBgColor)
                setStroke(dpToPx(2), currentTheme.accentColor)
            }
            springPopupView.animate()
                .scaleX(1.22f).scaleY(1.22f)
                .setDuration(180L)
                .withEndAction {
                    springPopupView.animate()
                        .scaleX(1.0f).scaleY(1.0f)
                        .setDuration(210L)
                        .setInterpolator(OvershootInterpolator(2.4f))
                        .start()
                }.start()
        }
    }

    private fun hideSpringPopup() {
        if (springPopupView.visibility == View.VISIBLE) {
            springPopupView.animate()
                .scaleX(0.4f).scaleY(0.4f)
                .alpha(0f)
                .setDuration(165L)
                .withEndAction {
                    springPopupView.visibility = View.GONE
                }.start()
        }
    }

    fun reloadSettings() {
        try {
            settings = KeyboardSettings.load(context)
            currentTheme = KeyboardTheme.getTheme(settings.themeId, settings.isDarkMode)
            applyTheme()
            if (isClipboardMode) {
                showClipboardPanel()
            } else if (!isEmojiMode) {
                val keepSymbols = currentIsSymbols && settings.showSymbolKey
                updateKeyboardLayout(isSymbols = keepSymbols, isShifted = if (keepSymbols) currentIsShifted else false)
            } else {
                showEmojiKeyboard()
            }
            renderSuggestionStrip(currentSuggestionList)
        } catch (e: Throwable) {
            // Guard
        }
    }

    private fun applyTheme() {
        liquidGlassBgView.setThemeColor(currentTheme.keyboardBgColor, currentTheme.isDark)
        liquidGlassBgView.setEffectsEnabled(settings.visualEffectsEnabled)

        if (!settings.visualEffectsEnabled || !settings.enableKeyPressEffects || settings.effectType == "OFF") {
            backgroundEffectView.visibility = View.GONE
            backgroundEffectView.clearEffects()
        } else {
            backgroundEffectView.visibility = View.VISIBLE
        }

        if (!settings.visualEffectsEnabled || !settings.perKeyRgbEnabled) {
            currentWaveAnim?.cancel()
            for (key in registeredKeys) {
                key.borderFadeAnim?.cancel()
                key.borderFadeAnim = null
                if (key.rgbIntensity > 0f || key.borderIntensity > 0f) {
                    key.rgbIntensity = 0f
                    key.borderIntensity = 0f
                    restoreKeyResting(key)
                }
            }
        }

        // Solid pure white pill suggestion strip inside the keyboard
        val pillRadius = dpToPx(18).toFloat()
        val shadowColor = if (currentTheme.isDark) Color.argb(60, 0, 0, 0) else Color.argb(20, 0, 0, 0)
        val shadowDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = pillRadius
            setColor(shadowColor)
        }
        val pillBody = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = pillRadius
            setColor(currentTheme.suggestionBgColor)
            setStroke(dpToPx(1), currentTheme.keyBorderColor)
        }

        suggestionContainer.background = LayerDrawable(arrayOf(shadowDrawable, pillBody)).apply {
            setLayerInset(0, 0, dpToPx(1), 0, 0)
        }
        renderSuggestionStrip(currentSuggestionList)
    }

    fun updateVoiceUiState(listening: Boolean, status: String) {
        isVoiceListening = listening
        voiceStatusText = status
        if (!listening) {
            voicePartialText = ""
        }
        renderSuggestionStrip(currentSuggestionList)
    }

    fun updateVoiceAudioLevel(@Suppress("UNUSED_PARAMETER") rmsDb: Float) {
        // Minimal single-strip mode renders live listening status inline
    }

    fun updateVoicePartialText(text: String) {
        voicePartialText = text
        if (isVoiceListening) {
            voiceInlineLabel?.text = if (text.isNotEmpty()) text else voiceStatusText
        }
    }

    fun setUndoLabel(label: String?) {
        post {
            currentUndoLabel = label
            if (!isEmojiMode && !isClipboardMode && settings.showSuggestions) {
                renderSuggestionStrip(currentSuggestionList)
            }
        }
    }

    fun setFreshClipBanner(text: String?) {
        post {
            freshClipBanner = text
            if (!isEmojiMode && !isClipboardMode && settings.showSuggestions) {
                renderSuggestionStrip(currentSuggestionList)
            }
        }
    }

    fun refreshClipboardIfOpen() {
        post {
            if (isClipboardMode) {
                showClipboardPanel()
            }
        }
    }

    private fun setupSuggestionStrip() {
        suggestionContainer.orientation = LinearLayout.HORIZONTAL
        suggestionContainer.clipChildren = true
        suggestionContainer.clipToPadding = true
        suggestionContainer.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dpToPx(18).toFloat())
            }
        }
        suggestionContainer.clipToOutline = true
        suggestionContainer.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dpToPx(40)
        ).apply {
            setMargins(dpToPx(8), dpToPx(4), dpToPx(8), dpToPx(4))
        }
        suggestionContainer.gravity = Gravity.CENTER_VERTICAL
        suggestionContainer.elevation = dpToPx(3).toFloat()
        rootLayout.addView(suggestionContainer)
    }

    private fun setupKeyboardContainer() {
        keyboardContainer.clipChildren = false
        keyboardContainer.clipToPadding = false
        keyboardContainer.orientation = LinearLayout.VERTICAL
        keyboardContainer.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        rootLayout.addView(keyboardContainer)
    }

    private var isAiBarOpen = false
    private var currentIsSymbols = false
    private var currentIsShifted = false

    fun setTranslating(busy: Boolean) {
        if (isTranslating == busy) return
        isTranslating = busy
        post {
            try {
                if (!isEmojiMode && settings.showSuggestions) {
                    renderSuggestionStrip(currentSuggestionList)
                }
            } catch (_: Throwable) {}
        }
    }

    fun setSuggestions(suggestions: List<String>) {
        post {
            try {
                if (isEmojiMode || !settings.showSuggestions) {
                    suggestionContainer.visibility = View.GONE
                    return@post
                }
                currentSuggestionList = suggestions
                suggestionContainer.visibility = View.VISIBLE
                renderSuggestionStrip(suggestions)
            } catch (e: Throwable) {
                // Guard
            }
        }
    }

    private fun renderSuggestionStrip(suggestions: List<String>) {
        suggestionContainer.removeAllViews()

        // 1. Left Action: Unified Tools Hub Button (Noto 3D Sparkles)
        val aiBtn = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(40), LinearLayout.LayoutParams.MATCH_PARENT)
            gravity = Gravity.CENTER
            text = if (isAiBarOpen) "✕" else Noto3dIconHelper.formatMixedText(context, "✨", dpToPx(20))
            textSize = if (isAiBarOpen) 15f else 18f
            setTextColor(if (isAiBarOpen) currentTheme.accentColor else currentTheme.keyHintColor)
            isClickable = true
            isFocusable = true
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener {
                triggerHaptic(settings.hapticType)
                if (isClipboardMode || isEmojiMode) {
                    updateKeyboardLayout(isSymbols = false, isShifted = currentIsShifted)
                }
                isAiBarOpen = !isAiBarOpen
                renderSuggestionStrip(currentSuggestionList)
            }
        }
        suggestionContainer.addView(aiBtn)

        val divLeft = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(1), dpToPx(18)).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
            setBackgroundColor(currentTheme.keyBorderColor)
        }
        suggestionContainer.addView(divLeft)

        // 2. Middle Content: Live voice transcript when listening, AI Hub when open, else Proactive Undo / Fix / Clip / Word Suggestions
        voiceInlineLabel = null
        if (isVoiceListening) {
            val inlineTv = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f)
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setPadding(dpToPx(10), 0, dpToPx(8), 0)
                isSingleLine = true
                text = if (voicePartialText.isNotEmpty()) voicePartialText else voiceStatusText
                textSize = 13f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(currentTheme.accentColor)
            }
            voiceInlineLabel = inlineTv
            suggestionContainer.addView(inlineTv)
        } else if (isAiBarOpen) {
            val hubActions = mutableListOf<Triple<String, String, Boolean>>()
            if (settings.liveTranslationEnabled) {
                val tgtSpec = LanguageLayouts.getSpec(settings.liveTranslationTargetLang)
                hubActions.add(Triple("ACTION_TRANSLATE", "⇄ ${tgtSpec.nativeLabel}", false))
            }
            if (settings.smartVoiceEnabled) {
                hubActions.add(Triple("ACTION_VERBATIM", if (settings.voiceVerbatimMode) "📝 Verbatim ✓" else "📝 Verbatim", settings.voiceVerbatimMode))
                hubActions.add(Triple("ACTION_PUNCT", if (settings.voiceAutoPunctuate) "🔤 Punct ✓" else "🔤 Punct", settings.voiceAutoPunctuate))
            }
            if (settings.clipboardHistoryEnabled) {
                hubActions.add(Triple("ACTION_CLIPS", "📋 Clips", isClipboardMode))
            }
            hubActions.add(Triple("ACTION_SETTINGS", "⚙️ Settings", false))

            val scroll = HorizontalScrollView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f)
                isHorizontalScrollBarEnabled = false
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                clipChildren = true
                clipToPadding = true
                setPadding(dpToPx(2), 0, dpToPx(6), 0)
            }

            val actionsLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT)
                gravity = Gravity.CENTER_VERTICAL
                clipChildren = true
                clipToPadding = true

                translationX = dpToPx(24).toFloat()
                alpha = 0f
                animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(150)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }

            for ((actionKey, actionTitle, isActiveChip) in hubActions) {
                val actionTv = TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dpToPx(28)).apply {
                        setMargins(dpToPx(3), 0, dpToPx(3), 0)
                    }
                    gravity = Gravity.CENTER
                    text = Noto3dIconHelper.formatMixedText(context, actionTitle, dpToPx(15))
                    textSize = 12f
                    setTextColor(if (isActiveChip) Color.WHITE else currentTheme.accentColor)
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    isClickable = true
                    isFocusable = false
                    isSingleLine = true
                    setPadding(dpToPx(10), dpToPx(2), dpToPx(10), dpToPx(2))
                    background = GradientDrawable().apply {
                        cornerRadius = dpToPx(14).toFloat()
                        if (isActiveChip) {
                            setColor(currentTheme.accentColor)
                            setStroke(dpToPx(1), currentTheme.accentColor)
                        } else {
                            setColor(Color.argb(22, Color.red(currentTheme.accentColor), Color.green(currentTheme.accentColor), Color.blue(currentTheme.accentColor)))
                            setStroke(dpToPx(1), Color.argb(60, Color.red(currentTheme.accentColor), Color.green(currentTheme.accentColor), Color.blue(currentTheme.accentColor)))
                        }
                    }
                    setOnClickListener {
                        triggerHaptic(settings.hapticType)
                        when (actionKey) {
                            "ACTION_VERBATIM" -> {
                                val next = !settings.voiceVerbatimMode
                                settings = settings.copy(voiceVerbatimMode = next)
                                listener.onVoiceVerbatimToggled(next)
                            }
                            "ACTION_PUNCT" -> {
                                val next = !settings.voiceAutoPunctuate
                                settings = settings.copy(voiceAutoPunctuate = next)
                                listener.onVoiceAutoPunctuateToggled(next)
                            }
                            "ACTION_CLIPS" -> {
                                isAiBarOpen = false
                                showClipboardPanel()
                            }
                            "ACTION_TRANSLATE" -> {
                                isAiBarOpen = false
                                listener.onLiveTranslateClicked()
                            }
                            "ACTION_SETTINGS" -> {
                                isAiBarOpen = false
                                listener.onSettingsClicked()
                            }
                        }
                        renderSuggestionStrip(currentSuggestionList)
                    }
                }
                actionsLayout.addView(actionTv)
            }
            scroll.addView(actionsLayout)
            scroll.post { scroll.scrollTo(0, 0) }
            suggestionContainer.addView(scroll)
        } else {
            if (settings.liveTranslationEnabled) {
                val tgtSpec = LanguageLayouts.getSpec(settings.liveTranslationTargetLang)
                val accLum = 0.299 * Color.red(currentTheme.accentColor) +
                    0.587 * Color.green(currentTheme.accentColor) +
                    0.114 * Color.blue(currentTheme.accentColor)
                val translateChip = TextView(context).apply {
                    text = if (isTranslating) "⇄ …" else "⇄ ${tgtSpec.nativeLabel}"
                    textSize = 11.5f
                    isSingleLine = true
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setTextColor(if (accLum > 165.0) Color.parseColor("#0F172A") else Color.WHITE)
                    gravity = Gravity.CENTER
                    setPadding(dpToPx(9), dpToPx(4), dpToPx(9), dpToPx(4))
                    background = GradientDrawable().apply {
                        cornerRadius = dpToPx(14).toFloat()
                        setColor(currentTheme.accentColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dpToPx(28)).apply {
                        setMargins(dpToPx(6), 0, dpToPx(4), 0)
                    }
                    isClickable = true
                    isFocusable = true
                    contentDescription = "Live Translate to ${tgtSpec.displayName}"
                    setOnClickListener {
                        triggerHaptic(settings.hapticType)
                        listener.onLiveTranslateClicked()
                    }
                }
                suggestionContainer.addView(translateChip)
            }

            val undoLabel = currentUndoLabel
            if (settings.proactiveUndoEnabled && !undoLabel.isNullOrEmpty()) {
                val undoChip = TextView(context).apply {
                    text = "↩ $undoLabel"
                    textSize = 11.5f
                    isSingleLine = true
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setTextColor(currentTheme.accentColor)
                    gravity = Gravity.CENTER
                    setPadding(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(4))
                    background = GradientDrawable().apply {
                        cornerRadius = dpToPx(14).toFloat()
                        setColor(Color.argb(26, Color.red(currentTheme.accentColor), Color.green(currentTheme.accentColor), Color.blue(currentTheme.accentColor)))
                        setStroke(dpToPx(1), currentTheme.accentColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dpToPx(28)).apply {
                        setMargins(dpToPx(4), 0, dpToPx(4), 0)
                    }
                    setOnClickListener { listener.onUndoClicked() }
                }
                suggestionContainer.addView(undoChip)
            }

            val maxWords = if (undoLabel != null) 3 else 4
            val count = suggestions.size.coerceIn(0, maxWords)
            for (i in 0 until count) {
                val word = suggestions[i]

                val tv = TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f)
                    gravity = Gravity.CENTER
                    text = word
                    textSize = if (word.length > 18) 12f else if (word.length > 12) 13.5f else 15f
                    setTextColor(currentTheme.suggestionTextColor)
                    typeface = if (i == 0) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
                    isClickable = true
                    isFocusable = true
                    setBackgroundColor(Color.TRANSPARENT)
                    setOnClickListener {
                        listener.onSuggestionSelected(word)
                    }
                }
                suggestionContainer.addView(tv)

                if (i < count - 1) {
                    val divider = View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(dpToPx(1), dpToPx(18)).apply {
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        setBackgroundColor(currentTheme.keyBorderColor)
                    }
                    suggestionContainer.addView(divider)
                }
            }
            if (count == 0 && undoLabel.isNullOrEmpty()) {
                val spacer = View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f)
                }
                suggestionContainer.addView(spacer)
            }
        }

        // 3. Right Action: Custom 3D-Shaded Capsule Microphone Icon for Smart Voice Mode
        if (settings.smartVoiceEnabled) {
            val divRight = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dpToPx(1), dpToPx(18)).apply {
                    gravity = Gravity.CENTER_VERTICAL
                }
                setBackgroundColor(currentTheme.keyBorderColor)
            }
            suggestionContainer.addView(divRight)

            val accent = currentTheme.accentColor
            val listeningNow = isVoiceListening
            val micDrawable = MicIconDrawable(accent, currentTheme.isDark)
            val micBtn = object : View(context) {
                private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
                private val stopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.WHITE
                }

                override fun onDraw(canvas: Canvas) {
                    val cx = width / 2f
                    val cy = height / 2f
                    val d = resources.displayMetrics.density

                    if (listeningNow) {
                        val rRect = RectF(dpToPx(2).toFloat(), dpToPx(2).toFloat(), width - dpToPx(2).toFloat(), height - dpToPx(2).toFloat())
                        bgPaint.shader = LinearGradient(
                            0f, rRect.top, 0f, rRect.bottom,
                            Color.parseColor("#F87171"), Color.parseColor("#DC2626"), Shader.TileMode.CLAMP
                        )
                        canvas.drawRoundRect(rRect, 14f * d, 14f * d, bgPaint)
                        val sq = 4.5f * d
                        canvas.drawRoundRect(RectF(cx - sq, cy - sq, cx + sq, cy + sq), 2f * d, 2f * d, stopPaint)
                        return
                    }

                    val size = (27f * d).toInt()
                    val left = ((width - size) / 2f).toInt()
                    val top = ((height - size) / 2f).toInt()
                    micDrawable.setBounds(left, top, left + size, top + size)
                    micDrawable.draw(canvas)
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(dpToPx(42), dpToPx(32)).apply {
                    setMargins(dpToPx(4), 0, dpToPx(5), 0)
                    gravity = Gravity.CENTER_VERTICAL
                }
                isClickable = true
                isFocusable = true
                contentDescription = "Voice Microphone"
                setOnClickListener {
                    triggerHaptic(settings.hapticType)
                    isAiBarOpen = false
                    if (isVoiceListening) {
                        listener.onVoiceStopClicked()
                    } else {
                        listener.onVoiceStartClicked()
                    }
                    renderSuggestionStrip(currentSuggestionList)
                }
            }
            suggestionContainer.addView(micBtn)
        }
    }

    fun updateKeyboardLayout(isSymbols: Boolean, isShifted: Boolean, preserveEmojiSearch: Boolean = false) {
        try {
            val effectiveSymbols = isSymbols && settings.showSymbolKey
            currentIsSymbols = effectiveSymbols
            currentIsShifted = isShifted
            isEmojiMode = false
            isClipboardMode = false
            if (!preserveEmojiSearch) {
                isEmojiSearchMode = false
                emojiSearchQuery = ""
            }
            suggestionContainer.visibility = if (!isEmojiSearchMode && settings.showSuggestions) View.VISIBLE else View.GONE
            currentWaveAnim?.cancel()
            currentWaveAnim = null
            for (key in registeredKeys) {
                key.borderFadeAnim?.cancel()
                key.borderFadeAnim = null
            }
            keyboardContainer.removeAllViews()
            registeredKeys.clear()
            if (isEmojiSearchMode) {
                addEmojiSearchHeaderToKeyboard()
            } else {
                renderSuggestionStrip(currentSuggestionList)
            }

            val rows = mutableListOf<List<Pair<String, Int>>>()

            if (settings.showNumberRow && !effectiveSymbols) {
                val numRow = listOf("1","2","3","4","5","6","7","8","9","0").map { it to it[0].code }
                rows.add(numRow)
            }

            if (effectiveSymbols) {
                val symPages = LanguageLayouts.getSymbolRows(settings.defaultLanguage, isPage2 = isShifted)
                val symR1 = symPages[0].map { it to it.codePointAt(0) }
                val symR2 = symPages[1].map { it to it.codePointAt(0) }
                val toggleLabel = if (!isShifted) "=\\<" else "?123"
                val symR3 = listOf(toggleLabel to KEYCODE_SHIFT) + symPages[2].map { it to it.codePointAt(0) } + listOf("⌫" to KEYCODE_DELETE)
                val bottomLeftSym = symPages[3][0]
                val bottomRightSym = symPages[3][1]
                val symR4 = listOf(
                    "😊" to KEYCODE_EMOJI,
                    "ABC" to KEYCODE_MODE_CHANGE,
                    bottomLeftSym to bottomLeftSym.codePointAt(0),
                    "Space" to KEYCODE_SPACE,
                    bottomRightSym to bottomRightSym.codePointAt(0),
                    "↵" to KEYCODE_ENTER
                )
                rows.add(symR1)
                rows.add(symR2)
                rows.add(symR3)
                rows.add(symR4)
            } else {
                val (row1Str, row2Str, row3Str) = LanguageLayouts.getLetterRowStrings(
                    langCode = settings.defaultLanguage,
                    layoutType = settings.layoutType,
                    isShifted = isShifted
                )

                val r1 = row1Str.map { it.toString() to it.code }
                val r2 = row2Str.map { it.toString() to it.code }
                val r3Letters = row3Str.map { it.toString() to it.code }
                val r3 = listOf("⇧" to KEYCODE_SHIFT) + r3Letters + listOf("⌫" to KEYCODE_DELETE)
                val r4 = if (settings.showSymbolKey) {
                    listOf("😊" to KEYCODE_EMOJI, "?123" to KEYCODE_MODE_CHANGE, "Space" to KEYCODE_SPACE, "↵" to KEYCODE_ENTER)
                } else {
                    listOf("😊" to KEYCODE_EMOJI, "Space" to KEYCODE_SPACE, "↵" to KEYCODE_ENTER)
                }

                rows.add(r1)
                rows.add(r2)
                rows.add(r3)
                rows.add(r4)
            }

            renderKeyboardRows(rows, effectiveSymbols)
        } catch (e: Throwable) {
            // Guard
        }
    }

    private fun renderKeyboardRows(rows: List<List<Pair<String, Int>>>, isSymbols: Boolean) {
        val swipeThreshold = dpToPx(18).toFloat()
        val keyHeightPx = dpToPx(settings.keyHeightDp.coerceIn(44, 72))
        val useIntegratedHoldSymbols = !settings.showSymbolKey
        val spaceWeight = when {
            isSymbols -> 3.9f
            settings.showSymbolKey -> 5.55f
            else -> 6.8f
        }

        val hMargin = dpToPx(settings.keySpacingDp).coerceAtLeast(dpToPx(2)) / 2
        val vMargin = dpToPx(3)
        val availWidthPx = ((if (width > 0) width else resources.displayMetrics.widthPixels) - dpToPx(8)).coerceAtLeast(dpToPx(280))
        val firstLetterRowIdx = if (settings.showNumberRow && !isSymbols) 1 else 0

        for (rowIdx in rows.indices) {
            val row = rows[rowIdx]
            val sideInsetPx = if (!isSymbols && !settings.filledLayout && rowIdx == firstLetterRowIdx + 1 && row.size <= 9) {
                (availWidthPx * 0.05f).toInt() // Row 2 slightly indented (90% width) matching standard stepped QWERTY
            } else {
                0
            }

            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
                setPadding(sideInsetPx, 0, sideInsetPx, 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    keyHeightPx
                ).apply {
                    setMargins(0, vMargin, 0, vMargin)
                }
                gravity = Gravity.CENTER
            }

            for (colIdx in row.indices) {
                val (label, code) = row[colIdx]
                val langSpec = LanguageLayouts.getSpec(settings.defaultLanguage)
                val isBottomPunctuation = isSymbols && rowIdx == rows.lastIndex && (label == langSpec.commaSymbol || label == langSpec.periodSymbol || label == "," || label == "." || label == "<" || label == ">")
                val shiftDelWeight = if (!isSymbols && !settings.filledLayout) 1.6f else 1.45f
                val weight = when {
                    code == KEYCODE_SPACE -> spaceWeight
                    code == KEYCODE_SHIFT || code == KEYCODE_DELETE -> shiftDelWeight
                    code == KEYCODE_ENTER -> 1.4f
                    code == KEYCODE_EMOJI -> 1.15f
                    code == KEYCODE_MODE_CHANGE -> 1.25f
                    isBottomPunctuation -> 0.85f
                    else -> 1.0f
                }
                val isModKey = code in listOf(KEYCODE_SHIFT, KEYCODE_DELETE, KEYCODE_MODE_CHANGE, KEYCODE_EMOJI)
                val isPastel = currentTheme.id.startsWith("PASTEL_")
                val bgColor = when {
                    code == KEYCODE_ENTER -> currentTheme.accentColor
                    isModKey -> currentTheme.modKeyBgColor
                    else -> currentTheme.keyBgColor
                }
                val textColor = when {
                    code == KEYCODE_ENTER && isPastel -> currentTheme.modKeyTextColor
                    code == KEYCODE_ENTER -> Color.WHITE
                    isModKey -> currentTheme.modKeyTextColor
                    else -> currentTheme.keyTextColor
                }

                val displayLabel = when {
                    code == KEYCODE_ENTER && isPastel -> "Done"
                    code == KEYCODE_SPACE && currentTheme.id == "ONYX_HIGH_CONTRAST" -> "◂ ${langSpec.nativeLabel} ▸"
                    code == KEYCODE_SPACE && isPastel -> ""
                    code == KEYCODE_SPACE -> langSpec.nativeLabel
                    else -> label
                }

                val isLetterKey = code > 32 && label.length == 1
                val showHintsNow = useIntegratedHoldSymbols || settings.showKeyHints
                val (localizedHint, localizedMultiSymbols) = if (isLetterKey) {
                    LanguageLayouts.getExtraHoldSymbols(
                        langCode = settings.defaultLanguage,
                        keyLabel = label,
                        rowIdx = rowIdx,
                        colIdx = colIdx,
                        firstLetterRowIdx = firstLetterRowIdx,
                        baseHintMap = keyHintMap,
                        baseMultiMap = multiSymbolMap
                    )
                } else {
                    null to null
                }
                val hintSymbol = if (!isSymbols && isLetterKey && showHintsNow) localizedHint else null

                // Compute key's specific per-key RGB hue across keyboard spectrum
                val hue = (colIdx * 28f + rowIdx * 45f) % 360f
                val baseRgbColor = Color.HSVToColor(floatArrayOf(hue, 0.90f, 1.0f))
                val restingBorderColor = currentTheme.keyBorderColor

                val keyContainer = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
                        setMargins(hMargin, 0, hMargin, 0)
                    }
                    background = createLuminousGlassKeyDrawable(
                        bgColor,
                        restingBorderColor,
                        isSpecial = (code == KEYCODE_ENTER)
                    )
                }

                // Top Hint Label
                var hintTv: TextView? = null
                if (hintSymbol != null) {
                    hintTv = TextView(context).apply {
                        text = hintSymbol
                        textSize = 9.5f
                        gravity = Gravity.CENTER
                        setTextColor(currentTheme.keyHintColor)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            setMargins(0, dpToPx(2), 0, 0)
                        }
                    }
                    keyContainer.addView(hintTv)
                }

                // Main Character / Symbol Label
                val mainTv = TextView(context).apply {
                    text = if (code == KEYCODE_EMOJI) {
                        Noto3dIconHelper.formatMixedText(context, displayLabel, dpToPx(22))
                    } else {
                        displayLabel
                    }
                    textSize = when {
                        label == "😊" || label == "🎙️" || label == "🔴" -> 18f
                        displayLabel.length > 2 -> 11f
                        hintSymbol != null -> 16f
                        else -> 17f
                    }
                    gravity = Gravity.CENTER
                    setTextColor(textColor)
                    typeface = if (hintSymbol != null || (isPastel && code == KEYCODE_ENTER)) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1.0f
                    )
                }
                keyContainer.addView(mainTv)

                // Register key for per-key RGB dynamic wave illumination
                val keyInfo = KeyInfo(
                    keyContainer = keyContainer,
                    mainTextView = mainTv,
                    hintTextView = hintTv,
                    code = code,
                    label = label,
                    defaultBgColor = bgColor,
                    defaultBorderColor = currentTheme.keyBorderColor,
                    restingBorderColor = restingBorderColor,
                    baseRgbColor = baseRgbColor,
                    defaultTextColor = textColor,
                    isAccent = (code == KEYCODE_ENTER)
                )
                registeredKeys.add(keyInfo)

                var downX = 0f
                var downY = 0f
                var lastRawX = 0f
                var isSwiped = false
                var isCalloutActive = false
                var isScrubActive = false

                keyContainer.setOnTouchListener { v, event ->
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = event.rawX
                            downY = event.rawY
                            lastRawX = event.rawX
                            isSwiped = false
                            isCalloutActive = false
                            isScrubActive = false

                            // 1. Play Acoustic Synthesized Sound & Hardware Haptics (Role-Differentiated)
                            val soundRole = when (code) {
                                KEYCODE_SPACE -> SoundManager.KeyRole.SPACE
                                KEYCODE_DELETE -> SoundManager.KeyRole.DELETE
                                KEYCODE_ENTER -> SoundManager.KeyRole.ENTER
                                else -> SoundManager.KeyRole.LETTER
                            }
                            val hapticRole = when (code) {
                                KEYCODE_SPACE -> HapticEngine.HapticRole.SPACE
                                KEYCODE_DELETE -> HapticEngine.HapticRole.DELETE
                                KEYCODE_ENTER -> HapticEngine.HapticRole.ENTER
                                else -> HapticEngine.HapticRole.LETTER
                            }
                            SoundManager.play(settings.soundFeedback, settings.soundVolume, soundRole)
                            triggerHaptic(settings.hapticType, hapticRole)

                            // 2. Show Expressive Spring Pop-up bubble with primary letter
                            showCompactSpringPopup(v, label)

                            // 4. Keys Cafe Full-Keyboard Aurora Wave & Per-Key Subtle Wave
                            val centerX = if (keyInfo.cachedCenterX > 0f) keyInfo.cachedCenterX else {
                                val loc = IntArray(2)
                                v.getLocationInWindow(loc)
                                val rootLoc = IntArray(2)
                                getLocationInWindow(rootLoc)
                                (loc[0] - rootLoc[0] + v.width / 2f)
                            }
                            val centerY = if (keyInfo.cachedCenterY > 0f) keyInfo.cachedCenterY else {
                                val loc = IntArray(2)
                                v.getLocationInWindow(loc)
                                val rootLoc = IntArray(2)
                                getLocationInWindow(rootLoc)
                                (loc[1] - rootLoc[1] + v.height / 2f)
                            }

                            val keyHsv = FloatArray(3)
                            Color.colorToHSV(keyInfo.baseRgbColor, keyHsv)
                            val dynamicHue = (keyHsv[0] + (keystrokeColorIndex * 43f)) % 360f
                            keystrokeColorIndex++
                            val waveColor = when (settings.effectType) {
                                "WATER_DROP_RIPPLE" -> {
                                    // Cool aquatic spectrum shifting per key
                                    val aquaHue = (175f + ((dynamicHue % 90f) - 25f)) % 360f
                                    Color.HSVToColor(floatArrayOf(if (aquaHue < 0f) aquaHue + 360f else aquaHue, 0.80f, 0.98f))
                                }
                                else -> Color.HSVToColor(floatArrayOf(dynamicHue, 0.86f, 0.98f))
                            }
                            triggerKeyboardWideRgbWave(keyInfo, centerX, centerY, settings.effectType, waveColor)

                            // 5. Enhanced Bouncy Key Press - Calibrated to 6.5/10 Tactile Elasticity
                            if (settings.enhancedBounce) {
                                v.animate()
                                    .scaleX(0.91f)
                                    .scaleY(0.91f)
                                    .translationY(dpToPx(3).toFloat())
                                    .setDuration(60)
                                    .start()
                            }

                            // 6. Long Press Multi-Symbol Callout Strip (Slide-to-Select)
                            val symbolsForThisKey = when {
                                !isSymbols && isLetterKey && showHintsNow -> localizedMultiSymbols
                                isSymbols && label == langSpec.currency -> langSpec.currencyOptions
                                isSymbols && label == "$" -> listOf("$", "₹", "€", "£", "¥")
                                isSymbols && label == "-" -> listOf("-", "—", "–", "_")
                                isSymbols && label == "=" -> listOf("=", "≠", "≈", "±")
                                isSymbols && label == "*" -> listOf("*", "×", "•", "°")
                                isSymbols && label == "/" -> listOf("/", "\\", "÷")
                                isSymbols && label == "+" -> listOf("+", "±")
                                isSymbols && label == langSpec.questionSymbol -> listOf(langSpec.questionSymbol, "?", "¿")
                                isSymbols && label == "!" -> listOf("!", "¡")
                                isSymbols && label == langSpec.periodSymbol -> listOf(langSpec.periodSymbol, ".", "…")
                                else -> null
                            }
                            if (symbolsForThisKey != null && symbolsForThisKey.isNotEmpty()) {
                                val delayMs = settings.longPressDelayMs.toLong().coerceIn(100L, 350L)
                                longPressHandler.postDelayed({
                                    isCalloutActive = true
                                    springPopupView.animate().cancel()
                                    springPopupView.visibility = View.GONE
                                    multiSymbolCalloutView.show(v, this@XKeyboardView, symbolsForThisKey, currentTheme.isDark, lastRawX)
                                }, delayMs)
                            }

                            // 7. Delete Key Continuous Deletion & System Gesture Lock
                            if (code == KEYCODE_DELETE) {
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                                rootLayout.requestDisallowInterceptTouchEvent(true)
                                requestDisallowInterceptTouchEvent(true)
                                isDeletePressed = true
                                deleteStartTime = SystemClock.uptimeMillis()
                                val deleteHoldDelay = settings.longPressDelayMs.toLong().coerceIn(100L, 350L)
                                deleteHandler.postDelayed(linearDeleteRunnable, deleteHoldDelay)
                            }
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            lastRawX = event.rawX
                            val deltaX = event.rawX - downX
                            val deltaY = event.rawY - downY

                            if (isCalloutActive) {
                                multiSymbolCalloutView.handleTouchMove(event.rawX, event.rawY, this@XKeyboardView)
                                return@setOnTouchListener true
                            }

                            if (code == KEYCODE_DELETE) {
                                if (isEmojiSearchMode) {
                                    if (!isSwiped && deltaX < -dpToPx(24)) {
                                        isSwiped = true
                                        isDeletePressed = false
                                        deleteHandler.removeCallbacks(linearDeleteRunnable)
                                        emojiSearchQuery = ""
                                        refreshEmojiSearchUi()
                                    }
                                } else {
                                    if (!isScrubActive && deltaX < -dpToPx(8)) {
                                        isDeletePressed = false
                                        deleteHandler.removeCallbacks(linearDeleteRunnable)
                                        isScrubActive = true
                                        isSwiped = true
                                        listener.onScrubDeleteStart()
                                    }
                                    if (isScrubActive) {
                                        // Total distance from Delete key to the left edge of the keyboard
                                        val totalAvailableDistance = (downX - dpToPx(16)).coerceAtLeast(dpToPx(140).toFloat())
                                        val dragDist = (-deltaX).coerceAtLeast(0f)
                                        val fraction = (dragDist / totalAvailableDistance).coerceIn(0f, 1f)
                                        listener.onScrubDeleteProgress(fraction, dragDist)
                                    } else if (!isSwiped && deltaX > swipeThreshold && abs(deltaX) > abs(deltaY)) {
                                        // Swipe Right on Delete: Undo / Restore deleted word
                                        isSwiped = true
                                        isDeletePressed = false
                                        deleteHandler.removeCallbacks(linearDeleteRunnable)
                                        listener.onKeyAction(KEYCODE_DELETE, SwipeDirection.RIGHT)
                                    }
                                }
                            } else {
                                if (!isSwiped) {
                                    val triggerSwipe = if (code == KEYCODE_SPACE) {
                                        abs(deltaX) > swipeThreshold || abs(deltaY) > swipeThreshold
                                    } else {
                                        val isVerticalSwipe = abs(deltaY) > swipeThreshold && abs(deltaY) > abs(deltaX) * 1.15f
                                        val isLargeHorizontalDrag = abs(deltaX) > swipeThreshold * 2.2f
                                        isVerticalSwipe || isLargeHorizontalDrag
                                    }
                                    if (triggerSwipe) {
                                        isSwiped = true
                                        longPressHandler.removeCallbacksAndMessages(null)
                                        hideSpringPopup()
                                        if (isCalloutActive) {
                                            multiSymbolCalloutView.dismiss()
                                            isCalloutActive = false
                                        }

                                        v.animate().scaleX(1.0f).scaleY(1.0f).translationY(0f).setDuration(80).start()

                                        if (code == KEYCODE_SPACE) {
                                            if (!isEmojiSearchMode) {
                                                if (deltaX < 0) listener.onCursorMove(-1) else listener.onCursorMove(1)
                                            }
                                        } else {
                                            val dir = if (abs(deltaY) > abs(deltaX)) {
                                                if (deltaY < 0) SwipeDirection.UP else SwipeDirection.DOWN
                                            } else {
                                                if (deltaX < 0) SwipeDirection.LEFT else SwipeDirection.RIGHT
                                            }
                                            dispatchKeyAction(code, dir)
                                        }
                                    }
                                }
                            }
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            longPressHandler.removeCallbacksAndMessages(null)
                            hideSpringPopup()

                            val calloutSymbol = if (isCalloutActive) multiSymbolCalloutView.getSelectedSymbol() else null
                            if (isCalloutActive) {
                                multiSymbolCalloutView.dismiss()
                                isCalloutActive = false
                            }

                            if (code == KEYCODE_DELETE) {
                                isDeletePressed = false
                                deleteHandler.removeCallbacks(linearDeleteRunnable)
                                if (isScrubActive) {
                                    listener.onScrubDeleteFinish(wasCanceled = false)
                                    isScrubActive = false
                                } else if (!isSwiped) {
                                    dispatchKeyAction(KEYCODE_DELETE, SwipeDirection.TAP)
                                }
                                isScrubActive = false
                            }

                            // Enhanced Multi-Bounce Key Release: 3 to 4 smooth bounces (+1 extra cycle, 580ms)
                            if (settings.enhancedBounce) {
                                v.animate()
                                    .scaleX(1.0f)
                                    .scaleY(1.0f)
                                    .translationY(0f)
                                    .setDuration(580)
                                    .setInterpolator(MultiBounceInterpolator(bounces = 3.2, damping = 4.2))
                                    .start()
                            } else {
                                v.animate()
                                    .scaleX(1.0f)
                                    .scaleY(1.0f)
                                    .translationY(0f)
                                    .setDuration(120)
                                    .start()
                            }

                            if (calloutSymbol != null) {
                                // User held key and released on callout selection!
                                dispatchKeyAction(calloutSymbol.codePointAt(0), SwipeDirection.TAP)
                            } else if (!isSwiped) {
                                if (code == KEYCODE_EMOJI) {
                                    showEmojiKeyboard()
                                } else if (code != KEYCODE_DELETE) {
                                    dispatchKeyAction(code, SwipeDirection.TAP)
                                }
                            }
                            true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            longPressHandler.removeCallbacksAndMessages(null)
                            hideSpringPopup()
                            if (isCalloutActive) {
                                multiSymbolCalloutView.dismiss()
                                isCalloutActive = false
                            }

                            if (code == KEYCODE_DELETE) {
                                isDeletePressed = false
                                deleteHandler.removeCallbacks(linearDeleteRunnable)
                                if (isScrubActive) {
                                    // Keep deletion committed if Android/edge-gesture cancels touch mid-drag
                                    listener.onScrubDeleteFinish(wasCanceled = false)
                                    isScrubActive = false
                                }
                            }
                            v.animate()
                                .scaleX(1.0f)
                                .scaleY(1.0f)
                                .translationY(0f)
                                .setDuration(160)
                                .setInterpolator(OvershootInterpolator(2.0f))
                                .start()
                            isHintPrimed = false
                            isScrubActive = false
                            true
                        }
                        else -> false
                    }
                }
                rowLayout.addView(keyContainer)
            }
            keyboardContainer.addView(rowLayout)
        }
    }

    // Keys Cafe Aurora Smoke & Per-Key Wave Propagation (Snappy, Fluidic 120Hz locked performance)
    private fun triggerKeyboardWideRgbWave(originKey: KeyInfo?, originX: Float, originY: Float, effectType: String, waveColor: Int) {
        if (!settings.visualEffectsEnabled || effectType == "OFF") {
            return
        }

        val w = width.toFloat().coerceAtLeast(dpToPx(360).toFloat())
        val h = height.toFloat().coerceAtLeast(dpToPx(240).toFloat())
        val maxRadius = hypot(w.toDouble(), h.toDouble()).toFloat() + dpToPx(50).toFloat()
        val waveThickness = dpToPx(60).toFloat()

        // 1. Spreads blurry, foggy smoke / sunrays in background canvas BEHIND all keys
        if (settings.enableKeyPressEffects && effectType != "OFF") {
            backgroundEffectView.triggerEffect(originX, originY, effectType, waveColor, maxRadius)
        }

        // 2. Throttle: Cancel previous wave animator to maintain 120 FPS locked fluidity with zero micro-stutter
        currentWaveAnim?.cancel()

        // Illuminate ONLY the pressed key's border briefly with a crisp 400ms fade-out
        if (originKey != null && settings.rgbKeyBorder) {
            triggerKeyBorderPulse(originKey, waveColor)
        }

        if (!settings.perKeyRgbEnabled) {
            return
        }

        // 3. 1/5 Speed Effect Duration (~3250ms - 3600ms tranquil fluidic wave journey)
        val waveDuration = when (effectType) {
            "KEYS_CAFE_AURORA" -> 3500L
            "PER_KEY_RGB_WAVE" -> 3250L
            "WATER_DROP_RIPPLE" -> 3600L
            else -> 3250L
        }

        val keysSnapshot = registeredKeys.toList()
        val keyDistances = FloatArray(keysSnapshot.size)
        for (i in keysSnapshot.indices) {
            val key = keysSnapshot[i]
            val kx = if (key.cachedCenterX > 0f) key.cachedCenterX else (key.keyContainer.left + key.keyContainer.width / 2f)
            val ky = if (key.cachedCenterY > 0f) key.cachedCenterY else (key.keyContainer.top + key.keyContainer.height / 2f)
            keyDistances[i] = hypot((kx - originX).toDouble(), (ky - originY).toDouble()).toFloat()
        }
        val hsvBuffer = FloatArray(3)
        val originHsv = FloatArray(3)
        Color.colorToHSV(waveColor, originHsv)
        val originHue = originHsv[0]

        val waveAnim = ValueAnimator.ofFloat(0f, maxRadius).apply {
            duration = waveDuration
            interpolator = android.view.animation.DecelerateInterpolator(1.10f)
            addUpdateListener { anim ->
                val currentRadius = anim.animatedValue as Float
                val progress = currentRadius / maxRadius

                for (i in keysSnapshot.indices) {
                    if (i >= keyDistances.size) break
                    val key = keysSnapshot[i]
                    if (!key.keyContainer.isAttachedToWindow) continue
                    val isPressed = (key === originKey)
                    val dist = keyDistances[i]
                    val diff = abs(currentRadius - dist)

                    if (diff < waveThickness) {
                        val intensity = (1f - (diff / waveThickness)).coerceIn(0f, 1f) * (1f - progress * 0.40f)

                        val activeColor = if (isPressed) {
                            Color.argb((intensity * 235).toInt().coerceIn(80, 245), Color.red(waveColor), Color.green(waveColor), Color.blue(waveColor))
                        } else {
                            when (effectType) {
                                "PER_KEY_RGB_WAVE" -> {
                                    val sunrayHue = (originHue + dist * 0.45f + progress * 180f) % 360f
                                    hsvBuffer[0] = sunrayHue
                                    hsvBuffer[1] = 0.65f
                                    hsvBuffer[2] = 0.98f
                                    Color.HSVToColor((intensity * 190).toInt(), hsvBuffer)
                                }
                                "KEYS_CAFE_AURORA" -> {
                                    val auroraHue = (originHue + progress * 120f + dist * 0.25f) % 360f
                                    hsvBuffer[0] = auroraHue
                                    hsvBuffer[1] = 0.56f
                                    hsvBuffer[2] = 0.98f
                                    Color.HSVToColor((intensity * 170).toInt(), hsvBuffer)
                                }
                                "WATER_DROP_RIPPLE" -> {
                                    Color.argb((intensity * 185).toInt(), Color.red(waveColor), Color.green(waveColor), Color.blue(waveColor))
                                }
                                else -> waveColor
                            }
                        }

                        key.activeRgbColor = activeColor
                        key.rgbIntensity = intensity
                        applyKeySubtleGlow(key, activeColor, intensity)
                    } else if (key.rgbIntensity > 0.03f) {
                        key.rgbIntensity *= 0.96f
                        if (key.rgbIntensity < 0.03f) {
                            key.rgbIntensity = 0f
                            restoreKeyResting(key)
                        } else {
                            applyKeySubtleGlow(key, key.activeRgbColor, key.rgbIntensity)
                        }
                    }
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (currentWaveAnim == animation) {
                        currentWaveAnim = null
                    }
                    for (key in registeredKeys) {
                        key.rgbIntensity = 0f
                        restoreKeyResting(key)
                    }
                }
            })
        }
        currentWaveAnim = waveAnim
        waveAnim.start()
    }

    private fun triggerKeyBorderPulse(key: KeyInfo, borderGlowColor: Int) {
        key.borderFadeAnim?.cancel()
        key.borderColor = borderGlowColor
        key.borderIntensity = 1.0f
        applyKeySubtleGlow(key, key.activeRgbColor, key.rgbIntensity)

        val fadeAnim = ValueAnimator.ofFloat(1.0f, 0f).apply {
            duration = 560L
            interpolator = DecelerateInterpolator(1.3f)
            addUpdateListener { anim ->
                if (!key.keyContainer.isAttachedToWindow) {
                    anim.cancel()
                    return@addUpdateListener
                }
                key.borderIntensity = anim.animatedValue as Float
                applyKeySubtleGlow(key, key.activeRgbColor, key.rgbIntensity)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (key.borderFadeAnim == animation) {
                        key.borderFadeAnim = null
                    }
                    key.borderIntensity = 0f
                    if (key.keyContainer.isAttachedToWindow) {
                        if (key.rgbIntensity > 0.03f) {
                            applyKeySubtleGlow(key, key.activeRgbColor, key.rgbIntensity)
                        } else {
                            restoreKeyResting(key)
                        }
                    }
                }
            })
        }
        key.borderFadeAnim = fadeAnim
        fadeAnim.start()
    }

    private fun applyKeySubtleGlow(key: KeyInfo, waveColor: Int, intensity: Float) {
        val tintAlpha = if (currentTheme.isDark) 0.22f else 0.14f
        val blendedFace = if (intensity > 0.02f && waveColor != 0) {
            blendColors(key.defaultBgColor, waveColor, intensity * tintAlpha)
        } else {
            key.defaultBgColor
        }

        // Illuminate RGB border strictly for keys with active border pulse (fast 380ms decay)
        val activeBorder = settings.rgbKeyBorder && key.borderIntensity > 0.02f
        val strokeColor = if (activeBorder) {
            val strokeAlpha = (key.borderIntensity * 230).toInt().coerceIn(0, 245)
            Color.argb(
                strokeAlpha,
                Color.red(key.borderColor),
                Color.green(key.borderColor),
                Color.blue(key.borderColor)
            )
        } else {
            key.defaultBorderColor
        }
        val strokeWidthPx = if (activeBorder) {
            (dpToPx(1) + (dpToPx(2) * key.borderIntensity)).toInt().coerceIn(dpToPx(1), dpToPx(3))
        } else {
            dpToPx(1)
        }

        val bg = key.keyContainer.background
        if (bg is DewBubbleKeyDrawable) {
            bg.updateAppearance(blendedFace, strokeColor, strokeWidthPx.toFloat())
        } else if (bg is GradientDrawable) {
            bg.setColor(blendedFace)
            bg.setStroke(strokeWidthPx, strokeColor)
        } else {
            key.keyContainer.background = createLuminousGlassKeyDrawable(
                blendedFace,
                strokeColor,
                isSpecial = key.isAccent
            ).also { created ->
                if (created is GradientDrawable) {
                    created.setStroke(strokeWidthPx, strokeColor)
                }
            }
        }
    }

    private fun restoreKeyResting(key: KeyInfo) {
        val activeBorder = settings.rgbKeyBorder && key.borderIntensity > 0.02f
        if (activeBorder) {
            applyKeySubtleGlow(key, 0, 0f)
            return
        }
        val bg = key.keyContainer.background
        if (bg is DewBubbleKeyDrawable) {
            bg.updateAppearance(key.defaultBgColor, key.defaultBorderColor, dpToPx(1).toFloat())
        } else if (bg is GradientDrawable) {
            bg.setColor(key.defaultBgColor)
            bg.setStroke(dpToPx(1), key.defaultBorderColor)
        } else {
            key.keyContainer.background = createLuminousGlassKeyDrawable(
                key.defaultBgColor,
                key.defaultBorderColor,
                isSpecial = key.isAccent
            )
        }
        key.mainTextView.setTextColor(key.defaultTextColor)
    }

    private fun blendColors(from: Int, to: Int, ratio: Float): Int {
        val clampedRatio = ratio.coerceIn(0f, 1f)
        val inv = 1f - clampedRatio
        val a = (Color.alpha(from) * inv + Color.alpha(to) * clampedRatio).toInt()
        val r = (Color.red(from) * inv + Color.red(to) * clampedRatio).toInt()
        val g = (Color.green(from) * inv + Color.green(to) * clampedRatio).toInt()
        val b = (Color.blue(from) * inv + Color.blue(to) * clampedRatio).toInt()
        return Color.argb(a, r, g, b)
    }


    private var emojiGridWrapper: FrameLayout? = null
    private var emojiCurrentGrid: View? = null
    private var emojiCategoryRow: LinearLayout? = null
    private var emojiScrollContainer: EmojiScrollView? = null

    private fun emojiSectionTitle(catKey: String): String {
        return when (catKey) {
            "Recent" -> "Recently used"
            "Smileys" -> "Smileys & Emotion"
            "People" -> "People & Body"
            "Nature" -> "Animals & Nature"
            "Food" -> "Food & Drink"
            "Activity" -> "Activities"
            "Travel" -> "Travel & Places"
            "Objects" -> "Objects"
            "Symbols" -> "Symbols"
            "Flags" -> "Flags"
            else -> catKey
        }
    }

    /**
     * WhatsApp-style symbol-only category tab with a timer-clock glyph for Recents,
     * crisp vector outlines for every section, and an active bottom underline indicator.
     */
    private inner class EmojiCategoryTabView(
        context: Context,
        private val catKey: String,
        private val accentCol: Int,
        private val inactiveCol: Int,
        initialSelected: Boolean
    ) : View(context) {

        var isSelectedTab: Boolean = initialSelected
            set(value) {
                if (field != value) {
                    field = value
                    invalidate()
                }
            }

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val indicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentCol
        }

        init {
            isClickable = true
            isFocusable = true
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val cx = w / 2f
            val cy = (h - dpToPx(3)) / 2f
            val d = minOf(w * 0.72f, h - dpToPx(6)) / 22f
            val active = isSelectedTab
            val tint = if (active) accentCol else Color.argb(185, Color.red(inactiveCol), Color.green(inactiveCol), Color.blue(inactiveCol))

            strokePaint.color = tint
            strokePaint.strokeWidth = (if (active) 1.85f else 1.55f) * d
            fillPaint.color = tint

            when (catKey) {
                "Recent" -> {
                    // Timer clock icon (counter-clockwise arc + small arrow head + clock hands)
                    val r = 7.3f * d
                    val oval = RectF(cx - r, cy - r, cx + r, cy + r)
                    canvas.drawArc(oval, -135f, 295f, false, strokePaint)
                    // Small timer arrow head at top-left (~-140 deg)
                    val ax = cx - 5.1f * d
                    val ay = cy - 5.1f * d
                    canvas.drawLine(ax - 2.3f * d, ay + 0.3f * d, ax, ay, strokePaint)
                    canvas.drawLine(ax + 0.7f * d, ay - 2.2f * d, ax, ay, strokePaint)
                    // Clock hands
                    canvas.drawLine(cx, cy - 4.2f * d, cx, cy + 0.3f * d, strokePaint)
                    canvas.drawLine(cx, cy + 0.3f * d, cx + 3.4f * d, cy + 2.3f * d, strokePaint)
                }
                "Smileys" -> {
                    val r = 7.4f * d
                    canvas.drawCircle(cx, cy, r, strokePaint)
                    canvas.drawCircle(cx - 2.6f * d, cy - 1.7f * d, 1.05f * d, fillPaint)
                    canvas.drawCircle(cx + 2.6f * d, cy - 1.7f * d, 1.05f * d, fillPaint)
                    canvas.drawArc(
                        RectF(cx - 4.0f * d, cy - 1.5f * d, cx + 4.0f * d, cy + 4.2f * d),
                        20f, 140f, false, strokePaint
                    )
                }
                "People" -> {
                    // Minimal person head + shoulders
                    canvas.drawCircle(cx, cy - 3.3f * d, 3.0f * d, strokePaint)
                    val shoulders = Path().apply {
                        moveTo(cx - 6.4f * d, cy + 6.4f * d)
                        quadTo(cx - 6.0f * d, cy + 1.4f * d, cx, cy + 1.4f * d)
                        quadTo(cx + 6.0f * d, cy + 1.4f * d, cx + 6.4f * d, cy + 6.4f * d)
                    }
                    canvas.drawPath(shoulders, strokePaint)
                }
                "Nature" -> {
                    // Clean animal paw print (Animals & Nature)
                    canvas.drawOval(RectF(cx - 3.6f * d, cy - 0.6f * d, cx + 3.6f * d, cy + 6.2f * d), strokePaint)
                    canvas.drawCircle(cx - 5.4f * d, cy - 2.2f * d, 1.35f * d, fillPaint)
                    canvas.drawCircle(cx - 2.0f * d, cy - 5.2f * d, 1.35f * d, fillPaint)
                    canvas.drawCircle(cx + 2.0f * d, cy - 5.2f * d, 1.35f * d, fillPaint)
                    canvas.drawCircle(cx + 5.4f * d, cy - 2.2f * d, 1.35f * d, fillPaint)
                }
                "Food" -> {
                    // Coffee mug + handle + saucer + steam (WhatsApp Food & Drink icon)
                    val cup = Path().apply {
                        moveTo(cx - 5.6f * d, cy - 1.4f * d)
                        lineTo(cx + 3.6f * d, cy - 1.4f * d)
                        lineTo(cx + 3.6f * d, cy + 2.8f * d)
                        quadTo(cx + 3.6f * d, cy + 5.6f * d, cx - 1.0f * d, cy + 5.6f * d)
                        quadTo(cx - 5.6f * d, cy + 5.6f * d, cx - 5.6f * d, cy + 2.8f * d)
                        close()
                    }
                    canvas.drawPath(cup, strokePaint)
                    canvas.drawArc(
                        RectF(cx + 3.3f * d, cy - 0.6f * d, cx + 6.6f * d, cy + 3.4f * d),
                        -90f, 180f, false, strokePaint
                    )
                    canvas.drawLine(cx - 6.4f * d, cy + 7.2f * d, cx + 4.4f * d, cy + 7.2f * d, strokePaint)
                    canvas.drawLine(cx - 2.8f * d, cy - 6.0f * d, cx - 2.4f * d, cy - 3.6f * d, strokePaint)
                    canvas.drawLine(cx + 0.6f * d, cy - 6.0f * d, cx + 1.0f * d, cy - 3.6f * d, strokePaint)
                }
                "Activity" -> {
                    // Soccer / basketball sports icon
                    val r = 7.4f * d
                    canvas.drawCircle(cx, cy, r, strokePaint)
                    canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
                    canvas.drawLine(cx, cy - r, cx, cy + r, strokePaint)
                    canvas.drawArc(RectF(cx - 10f * d, cy - 4.8f * d, cx - 2.4f * d, cy + 4.8f * d), -68f, 136f, false, strokePaint)
                    canvas.drawArc(RectF(cx + 2.4f * d, cy - 4.8f * d, cx + 10f * d, cy + 4.8f * d), 112f, 136f, false, strokePaint)
                }
                "Travel" -> {
                    // Car silhouette (WhatsApp Travel & Places icon)
                    val carBody = Path().apply {
                        moveTo(cx - 6.8f * d, cy + 3.6f * d)
                        lineTo(cx - 6.8f * d, cy + 0.2f * d)
                        lineTo(cx - 5.0f * d, cy - 0.4f * d)
                        lineTo(cx - 3.4f * d, cy - 4.2f * d)
                        lineTo(cx + 3.4f * d, cy - 4.2f * d)
                        lineTo(cx + 5.0f * d, cy - 0.4f * d)
                        lineTo(cx + 6.8f * d, cy + 0.2f * d)
                        lineTo(cx + 6.8f * d, cy + 3.6f * d)
                        close()
                    }
                    canvas.drawPath(carBody, strokePaint)
                    canvas.drawCircle(cx - 4.0f * d, cy + 5.4f * d, 1.55f * d, fillPaint)
                    canvas.drawCircle(cx + 4.0f * d, cy + 5.4f * d, 1.55f * d, fillPaint)
                }
                "Objects" -> {
                    // Lightbulb outline (WhatsApp Objects icon)
                    val bulb = Path().apply {
                        addArc(RectF(cx - 5.2f * d, cy - 7.0f * d, cx + 5.2f * d, cy + 3.4f * d), 145f, 250f)
                        lineTo(cx + 2.8f * d, cy + 4.2f * d)
                        lineTo(cx - 2.8f * d, cy + 4.2f * d)
                        close()
                    }
                    canvas.drawPath(bulb, strokePaint)
                    canvas.drawLine(cx - 2.5f * d, cy + 6.2f * d, cx + 2.5f * d, cy + 6.2f * d, strokePaint)
                    canvas.drawLine(cx - 1.6f * d, cy + 8.0f * d, cx + 1.6f * d, cy + 8.0f * d, strokePaint)
                }
                "Symbols" -> {
                    // Crisp hash/number-symbol glyph (#)
                    canvas.drawLine(cx - 2.6f * d, cy - 6.2f * d, cx - 3.6f * d, cy + 6.2f * d, strokePaint)
                    canvas.drawLine(cx + 3.6f * d, cy - 6.2f * d, cx + 2.6f * d, cy + 6.2f * d, strokePaint)
                    canvas.drawLine(cx - 6.2f * d, cy - 2.3f * d, cx + 6.2f * d, cy - 2.3f * d, strokePaint)
                    canvas.drawLine(cx - 6.2f * d, cy + 2.5f * d, cx + 6.2f * d, cy + 2.5f * d, strokePaint)
                }
                "Flags" -> {
                    // Flagpole + waving flag
                    canvas.drawLine(cx - 4.6f * d, cy - 6.8f * d, cx - 4.6f * d, cy + 7.2f * d, strokePaint)
                    val flag = Path().apply {
                        moveTo(cx - 4.6f * d, cy - 6.2f * d)
                        quadTo(cx - 1.2f * d, cy - 7.8f * d, cx + 1.2f * d, cy - 6.0f * d)
                        quadTo(cx + 3.4f * d, cy - 4.6f * d, cx + 5.6f * d, cy - 6.0f * d)
                        lineTo(cx + 5.6f * d, cy + 1.2f * d)
                        quadTo(cx + 3.4f * d, cy + 2.4f * d, cx + 1.2f * d, cy + 1.0f * d)
                        quadTo(cx - 1.2f * d, cy - 0.6f * d, cx - 4.6f * d, cy + 1.0f * d)
                        close()
                    }
                    canvas.drawPath(flag, strokePaint)
                }
                else -> {
                    canvas.drawCircle(cx, cy, 6.0f * d, strokePaint)
                }
            }

            if (active) {
                val barW = w * 0.64f
                val barH = (2.5f * resources.displayMetrics.density).coerceAtLeast(3f)
                val barRect = RectF(cx - barW / 2f, h - barH, cx + barW / 2f, h)
                canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, indicatorPaint)
            }
        }
    }

    private fun switchEmojiCategory(newIdx: Int, direction: Int) {
        if (newIdx == 0) {
            currentEmojiCategories = RecentEmojiManager.buildCategoriesWithRecent(context)
        }
        if (newIdx !in emojiCategories.indices || newIdx == selectedEmojiCategory) return
        val oldIdx = selectedEmojiCategory
        selectedEmojiCategory = newIdx

        // 1. Update symbol-only category tab indicators (WhatsApp underline style)
        emojiCategoryRow?.let { row ->
            for (i in 0 until row.childCount) {
                val tab = row.getChildAt(i) as? EmojiCategoryTabView ?: continue
                tab.isSelectedTab = (i == newIdx)
            }
        }

        // 2. Smooth sliding transition of emoji grids
        val wrapper = emojiGridWrapper ?: return
        val oldGrid = emojiCurrentGrid
        val (catKey, catEmojis) = emojiCategories[newIdx]
        val newGrid = createEmojiGridLayout(catEmojis, catKey)
        emojiCurrentGrid = newGrid

        val animDir = if (direction != 0) direction else (if (newIdx > oldIdx) 1 else -1)
        val slideDistance = (width.toFloat().takeIf { it > 100f } ?: dpToPx(360).toFloat()) * 0.85f

        newGrid.translationX = if (animDir > 0) slideDistance else -slideDistance
        newGrid.alpha = 0f
        wrapper.addView(newGrid)

        emojiScrollContainer?.smoothScrollTo(0, 0)

        oldGrid?.animate()
            ?.translationX(if (animDir > 0) -slideDistance else slideDistance)
            ?.alpha(0f)
            ?.setDuration(240L)
            ?.setInterpolator(DecelerateInterpolator(1.3f))
            ?.withEndAction {
                wrapper.removeView(oldGrid)
            }
            ?.start()

        newGrid.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(240L)
            .setInterpolator(DecelerateInterpolator(1.3f))
            .start()
    }

    private fun createEmojiGridLayout(emojis: List<String>, categoryKey: String = ""): LinearLayout {
        val gridLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(4), dpToPx(2), dpToPx(4), dpToPx(8))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        if (categoryKey.isNotEmpty()) {
            gridLayout.addView(TextView(context).apply {
                text = emojiSectionTitle(categoryKey)
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(currentTheme.keyHintColor)
                setPadding(dpToPx(10), dpToPx(6), dpToPx(8), dpToPx(4))
            })
        }

        if (emojis.isEmpty()) {
            val emptyBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dpToPx(24), dpToPx(28), dpToPx(24), dpToPx(20))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            emptyBox.addView(TextView(context).apply {
                text = "No recent emojis yet"
                textSize = 15f
                setTextColor(currentTheme.keyTextColor)
                gravity = Gravity.CENTER
            })
            emptyBox.addView(TextView(context).apply {
                text = "Tap any emoji in Smileys or other tabs to save it here"
                textSize = 12.5f
                setTextColor(currentTheme.keyHintColor)
                gravity = Gravity.CENTER
                setPadding(0, dpToPx(6), 0, 0)
            })
            gridLayout.addView(emptyBox)
            return gridLayout
        }

        val itemsPerRow = 8
        var currentRow: LinearLayout? = null
        for (i in emojis.indices) {
            if (i % itemsPerRow == 0) {
                currentRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dpToPx(42)
                    )
                    weightSum = itemsPerRow.toFloat()
                }
                gridLayout.addView(currentRow)
            }

            val emojiChar = emojis[i]
            val singleCp = Noto3dIconHelper.resolveSingleCodePoint(context, emojiChar)
            val emojiCell: View = if (singleCp != 0) {
                ImageView(context).apply {
                    setImageBitmap(Noto3dIconHelper.getBitmap(context, singleCp))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dpToPx(7), dpToPx(7), dpToPx(7), dpToPx(7))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        RecentEmojiManager.record(context, emojiChar)
                        listener.onEmojiSelected(emojiChar)
                    }
                }
            } else {
                TextView(context).apply {
                    text = emojiChar
                    textSize = 22f
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        RecentEmojiManager.record(context, emojiChar)
                        listener.onEmojiSelected(emojiChar)
                    }
                }
            }
            currentRow?.addView(emojiCell)
        }
        return gridLayout
    }

    fun showEmojiKeyboard() {
        try {
            isEmojiMode = true
            isEmojiSearchMode = false
            emojiSearchQuery = ""
            emojiSearchInputTv = null
            emojiSearchClearBtn = null
            emojiSearchResultsRow = null
            isClipboardMode = false
            currentEmojiCategories = RecentEmojiManager.buildCategoriesWithRecent(context)
            selectedEmojiCategory = if (currentEmojiCategories.firstOrNull()?.second?.isNotEmpty() == true) 0 else 1
            suggestionContainer.visibility = View.GONE
            currentWaveAnim?.cancel()
            currentWaveAnim = null
            rootLayout.clipChildren = true
            rootLayout.clipToPadding = true
            keyboardContainer.clipChildren = true
            keyboardContainer.clipToPadding = true
            keyboardContainer.removeAllViews()
            registeredKeys.clear()

            // 1. Top WhatsApp-style Symbol-Only Category Tab Bar (Timer clock for Recents + all category icons)
            val catRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundColor(currentTheme.keyboardBgColor)
                weightSum = emojiCategories.size.toFloat()
                elevation = dpToPx(2).toFloat()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dpToPx(40)
                )
            }
            emojiCategoryRow = catRow

            for (idx in emojiCategories.indices) {
                val (catName, _) = emojiCategories[idx]
                val tab = EmojiCategoryTabView(
                    context = context,
                    catKey = catName,
                    accentCol = currentTheme.accentColor,
                    inactiveCol = currentTheme.keyHintColor,
                    initialSelected = idx == selectedEmojiCategory
                ).apply {
                    contentDescription = emojiSectionTitle(catName)
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        1.0f
                    )
                    setOnClickListener {
                        triggerHaptic(settings.hapticType, HapticEngine.HapticRole.SUBTLE_TICK)
                        switchEmojiCategory(idx, direction = 0)
                    }
                }
                catRow.addView(tab)
            }
            keyboardContainer.addView(catRow)

            // Crisp hairline divider directly beneath category underline bar
            val divider = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    maxOf(1, dpToPx(1))
                )
                setBackgroundColor(currentTheme.keyBorderColor)
            }
            keyboardContainer.addView(divider)

            // 2. Main Scrollable Emoji Viewport (Docked cleanly above bottom ABC/Delete strip)
            val scrollContainer = EmojiScrollView(context).apply {
                clipChildren = true
                clipToPadding = true
                overScrollMode = View.OVER_SCROLL_NEVER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dpToPx(180)
                )
                onSwipeLeft = {
                    if (selectedEmojiCategory < emojiCategories.size - 1) {
                        switchEmojiCategory(selectedEmojiCategory + 1, direction = 1)
                    }
                }
                onSwipeRight = {
                    if (selectedEmojiCategory > 0) {
                        switchEmojiCategory(selectedEmojiCategory - 1, direction = -1)
                    }
                }
            }
            emojiScrollContainer = scrollContainer

            val gridWrapper = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            }
            emojiGridWrapper = gridWrapper

            val (initKey, initEmojis) = emojiCategories[selectedEmojiCategory]
            val initialGrid = createEmojiGridLayout(initEmojis, initKey)
            emojiCurrentGrid = initialGrid
            gridWrapper.addView(initialGrid)
            scrollContainer.addView(gridWrapper)
            keyboardContainer.addView(scrollContainer)

            // 3. Docked WhatsApp-style Bottom Bar (ABC on left, Delete on right, zero overlap with emojis)
            val bottomDivider = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    maxOf(1, dpToPx(1))
                )
                setBackgroundColor(currentTheme.keyBorderColor)
            }
            keyboardContainer.addView(bottomDivider)

            val bottomBar = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(currentTheme.keyboardBgColor)
                setPadding(dpToPx(8), dpToPx(5), dpToPx(8), dpToPx(5))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dpToPx(46)
                )
            }

            // Left: Cleanly centered ABC switch button
            val btnAbc = TextView(context).apply {
                text = "ABC"
                textSize = 13f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(0, 0, 0, 0)
                setTextColor(currentTheme.keyTextColor)
                background = createLuminousGlassKeyDrawable(currentTheme.modKeyBgColor, currentTheme.keyBorderColor, isSpecial = false)
                elevation = dpToPx(2).toFloat()
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(dpToPx(54), dpToPx(36))
                setOnTouchListener { v, event ->
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            SoundManager.play(settings.soundFeedback, settings.soundVolume, SoundManager.KeyRole.LETTER)
                            triggerHaptic(settings.hapticType, HapticEngine.HapticRole.SUBTLE_TICK)
                            v.animate().scaleX(0.92f).scaleY(0.92f).translationY(dpToPx(1).toFloat()).setDuration(80).start()
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            v.animate().scaleX(1.0f).scaleY(1.0f).translationY(0f).setDuration(200).setInterpolator(OvershootInterpolator(2.5f)).start()
                            updateKeyboardLayout(isSymbols = false, isShifted = false)
                            true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            v.animate().scaleX(1.0f).scaleY(1.0f).translationY(0f).setDuration(160).start()
                            true
                        }
                        else -> false
                    }
                }
            }

            // Middle: WhatsApp-style centered Search bar (no stickers, no GIFs)
            val searchPill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpToPx(12), 0, dpToPx(12), 0)
                isClickable = true
                isFocusable = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpToPx(18).toFloat()
                    setColor(currentTheme.keyBgColor)
                    setStroke(maxOf(1, dpToPx(1)), currentTheme.keyBorderColor)
                }
                layoutParams = LinearLayout.LayoutParams(0, dpToPx(36), 1.0f).apply {
                    setMargins(dpToPx(8), 0, dpToPx(8), 0)
                }
                setOnClickListener {
                    SoundManager.play(settings.soundFeedback, settings.soundVolume, SoundManager.KeyRole.LETTER)
                    triggerHaptic(settings.hapticType, HapticEngine.HapticRole.SUBTLE_TICK)
                    enterEmojiSearchMode()
                }
            }
            searchPill.addView(SearchGlyphView(context, currentTheme.keyHintColor).apply {
                layoutParams = LinearLayout.LayoutParams(dpToPx(16), dpToPx(16)).apply {
                    marginEnd = dpToPx(8)
                }
            })
            searchPill.addView(TextView(context).apply {
                text = "Search emojis"
                textSize = 13f
                includeFontPadding = false
                setTextColor(currentTheme.keyHintColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
            })

            // Right: Exact QWERTY-style thin outlined "⌫" glyph cleanly centered inside the pill
            val btnDelete = TextView(context).apply {
                text = "⌫"
                textSize = 17f
                typeface = Typeface.DEFAULT
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(0, 0, 0, 0)
                setTextColor(currentTheme.modKeyTextColor)
                contentDescription = "Delete"
                background = createLuminousGlassKeyDrawable(currentTheme.modKeyBgColor, currentTheme.keyBorderColor, isSpecial = false)
                elevation = dpToPx(2).toFloat()
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(dpToPx(54), dpToPx(36))
            }

            var btnDeleteDownX = 0f
            var btnDeleteSwiped = false
            var btnDeleteScrubSteps = 0

            btnDelete.setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        btnDeleteDownX = event.rawX
                        btnDeleteSwiped = false
                        btnDeleteScrubSteps = 0
                        isDeletePressed = true
                        deleteStartTime = SystemClock.uptimeMillis()

                        SoundManager.play(settings.soundFeedback, settings.soundVolume, SoundManager.KeyRole.DELETE)
                        triggerHaptic(settings.hapticType, HapticEngine.HapticRole.DELETE)

                        v.animate()
                            .scaleX(0.92f)
                            .scaleY(0.92f)
                            .translationY(dpToPx(1).toFloat())
                            .setDuration(90)
                            .start()

                        val deleteHoldDelay = settings.longPressDelayMs.toLong().coerceIn(100L, 350L)
                        deleteHandler.postDelayed(linearDeleteRunnable, deleteHoldDelay)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val deltaX = event.rawX - btnDeleteDownX
                        if (abs(deltaX) > dpToPx(8)) {
                            isDeletePressed = false
                            deleteHandler.removeCallbacks(linearDeleteRunnable)
                            btnDeleteSwiped = true
                        }
                        if (btnDeleteSwiped) {
                            val scrubThreshold = dpToPx(13).toFloat()
                            val targetSteps = if (deltaX < 0) (-deltaX / scrubThreshold).toInt() else 0
                            while (btnDeleteScrubSteps < targetSteps) {
                                btnDeleteScrubSteps++
                                listener.onScrubDeleteStep()
                            }
                            while (btnDeleteScrubSteps > targetSteps && btnDeleteScrubSteps > 0) {
                                btnDeleteScrubSteps--
                                listener.onScrubRestoreStep()
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        isDeletePressed = false
                        deleteHandler.removeCallbacks(linearDeleteRunnable)

                        v.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .translationY(0f)
                            .setDuration(220)
                            .setInterpolator(OvershootInterpolator(3.0f))
                            .start()

                        if (!btnDeleteSwiped && btnDeleteScrubSteps == 0) {
                            listener.onKeyAction(KEYCODE_DELETE, SwipeDirection.TAP)
                        }
                        btnDeleteScrubSteps = 0
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        isDeletePressed = false
                        deleteHandler.removeCallbacks(linearDeleteRunnable)
                        v.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .translationY(0f)
                            .setDuration(160)
                            .setInterpolator(OvershootInterpolator(2.0f))
                            .start()
                        true
                    }
                    else -> false
                }
            }

            bottomBar.addView(btnAbc)
            bottomBar.addView(searchPill)
            bottomBar.addView(btnDelete)
            keyboardContainer.addView(bottomBar)

        } catch (e: Throwable) {
            // Guard
        }
    }

    private fun dispatchKeyAction(code: Int, dir: SwipeDirection) {
        if (!isEmojiSearchMode) {
            listener.onKeyAction(code, dir)
            return
        }
        when (code) {
            KEYCODE_DELETE -> {
                if (emojiSearchQuery.isNotEmpty()) {
                    emojiSearchQuery = emojiSearchQuery.dropLast(1)
                    refreshEmojiSearchUi()
                }
            }
            KEYCODE_SHIFT -> {
                updateKeyboardLayout(currentIsSymbols, !currentIsShifted, preserveEmojiSearch = true)
            }
            KEYCODE_MODE_CHANGE -> {
                updateKeyboardLayout(!currentIsSymbols, false, preserveEmojiSearch = true)
            }
            KEYCODE_EMOJI -> {
                showEmojiKeyboard()
            }
            KEYCODE_ENTER -> {
                updateKeyboardLayout(isSymbols = false, isShifted = false, preserveEmojiSearch = false)
            }
            KEYCODE_SPACE -> {
                if (emojiSearchQuery.length < 32) {
                    emojiSearchQuery += " "
                    refreshEmojiSearchUi()
                }
            }
            else -> {
                if (code > 0 && emojiSearchQuery.length < 32) {
                    val ch = code.toChar()
                    if (!ch.isISOControl()) {
                        emojiSearchQuery += ch.lowercaseChar()
                        refreshEmojiSearchUi()
                    }
                }
            }
        }
    }

    private fun enterEmojiSearchMode() {
        isEmojiSearchMode = true
        emojiSearchQuery = ""
        updateKeyboardLayout(isSymbols = false, isShifted = false, preserveEmojiSearch = true)
    }

    private fun addEmojiSearchHeaderToKeyboard() {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(currentTheme.keyboardBgColor)
            setPadding(dpToPx(8), dpToPx(5), dpToPx(8), dpToPx(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dpToPx(42)
            )
        }

        val backBtn = BackArrowGlyphView(context, currentTheme.keyTextColor).apply {
            contentDescription = "Back to emojis"
            background = createLuminousGlassKeyDrawable(currentTheme.modKeyBgColor, currentTheme.keyBorderColor, isSpecial = false)
            layoutParams = LinearLayout.LayoutParams(dpToPx(38), dpToPx(34)).apply {
                marginEnd = dpToPx(8)
            }
            setOnClickListener {
                triggerHaptic(settings.hapticType, HapticEngine.HapticRole.SUBTLE_TICK)
                showEmojiKeyboard()
            }
        }
        bar.addView(backBtn)

        val queryPill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(12), 0, dpToPx(8), 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(17).toFloat()
                setColor(currentTheme.keyBgColor)
                setStroke(maxOf(1, dpToPx(1)), currentTheme.accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(0, dpToPx(34), 1.0f)
        }

        queryPill.addView(SearchGlyphView(context, currentTheme.accentColor).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(15), dpToPx(15)).apply {
                marginEnd = dpToPx(8)
            }
        })

        val inputTv = TextView(context).apply {
            textSize = 13.5f
            includeFontPadding = false
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
        }
        emojiSearchInputTv = inputTv
        queryPill.addView(inputTv)

        val clearBtn = TextView(context).apply {
            text = "✕"
            textSize = 13f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(currentTheme.keyHintColor)
            layoutParams = LinearLayout.LayoutParams(dpToPx(28), dpToPx(28))
            setOnClickListener {
                triggerHaptic(settings.hapticType, HapticEngine.HapticRole.SUBTLE_TICK)
                emojiSearchQuery = ""
                refreshEmojiSearchUi()
            }
        }
        emojiSearchClearBtn = clearBtn
        queryPill.addView(clearBtn)

        bar.addView(queryPill)
        keyboardContainer.addView(bar)

        val resultsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(currentTheme.keyboardBgColor)
            setPadding(dpToPx(6), dpToPx(2), dpToPx(6), dpToPx(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dpToPx(48)
            )
        }
        val resultsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        emojiSearchResultsRow = resultsRow
        resultsScroll.addView(resultsRow)
        keyboardContainer.addView(resultsScroll)

        refreshEmojiSearchUi()
    }

    private fun refreshEmojiSearchUi() {
        val tv = emojiSearchInputTv
        if (tv != null) {
            if (emojiSearchQuery.isEmpty()) {
                tv.text = "Type to search emojis (e.g. fire)"
                tv.setTextColor(currentTheme.keyHintColor)
                emojiSearchClearBtn?.visibility = View.GONE
            } else {
                tv.text = emojiSearchQuery
                tv.setTextColor(currentTheme.keyTextColor)
                emojiSearchClearBtn?.visibility = View.VISIBLE
            }
        }

        val row = emojiSearchResultsRow ?: return
        row.removeAllViews()
        val matches = EmojiSearchIndex.search(emojiSearchQuery, RecentEmojiManager.getRecents(context))
        if (matches.isEmpty()) {
            row.addView(TextView(context).apply {
                text = "No matching emojis for \"$emojiSearchQuery\""
                textSize = 12.5f
                setTextColor(currentTheme.keyHintColor)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpToPx(10), 0, dpToPx(10), 0)
            })
            return
        }

        val cellSize = dpToPx(42)
        for (emojiChar in matches) {
            val singleCp = Noto3dIconHelper.resolveSingleCodePoint(context, emojiChar)
            val cell: View = if (singleCp != 0) {
                ImageView(context).apply {
                    setImageBitmap(Noto3dIconHelper.getBitmap(context, singleCp))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dpToPx(6), dpToPx(6), dpToPx(6), dpToPx(6))
                    layoutParams = LinearLayout.LayoutParams(cellSize, cellSize).apply {
                        setMargins(dpToPx(2), 0, dpToPx(2), 0)
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        RecentEmojiManager.record(context, emojiChar)
                        listener.onEmojiSelected(emojiChar)
                    }
                }
            } else {
                TextView(context).apply {
                    text = emojiChar
                    textSize = 22f
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(cellSize, cellSize).apply {
                        setMargins(dpToPx(2), 0, dpToPx(2), 0)
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        RecentEmojiManager.record(context, emojiChar)
                        listener.onEmojiSelected(emojiChar)
                    }
                }
            }
            row.addView(cell)
        }
    }

    private class SearchGlyphView(
        context: Context,
        private val iconColor: Int
    ) : View(context) {
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = iconColor
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val cx = w / 2f
            val cy = h / 2f
            val d = minOf(w, h) / 16f
            strokePaint.strokeWidth = 1.6f * d
            canvas.drawCircle(cx - 1.2f * d, cy - 1.2f * d, 4.4f * d, strokePaint)
            canvas.drawLine(cx + 2.0f * d, cy + 2.0f * d, cx + 5.6f * d, cy + 5.6f * d, strokePaint)
        }
    }

    private class BackArrowGlyphView(
        context: Context,
        private val iconColor: Int
    ) : View(context) {
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = iconColor
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val cx = w / 2f
            val cy = h / 2f
            val d = minOf(w, h) / 24f
            strokePaint.strokeWidth = 1.8f * d
            canvas.drawLine(cx + 4.8f * d, cy, cx - 4.8f * d, cy, strokePaint)
            canvas.drawLine(cx - 0.8f * d, cy - 4.2f * d, cx - 4.8f * d, cy, strokePaint)
            canvas.drawLine(cx - 0.8f * d, cy + 4.2f * d, cx - 4.8f * d, cy, strokePaint)
        }
    }

    fun showClipboardPanel() {
        try {
            isClipboardMode = true
            isEmojiMode = false
            isEmojiSearchMode = false
            suggestionContainer.visibility = View.GONE
            currentWaveAnim?.cancel()
            currentWaveAnim = null
            for (key in registeredKeys) {
                key.borderFadeAnim?.cancel()
                key.borderFadeAnim = null
            }
            keyboardContainer.removeAllViews()
            registeredKeys.clear()

            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpToPx(10), dpToPx(6), dpToPx(10), dpToPx(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val titleTv = TextView(context).apply {
                val retention = ClipboardHistoryManager.formatRetentionLabel(settings.clipboardRetentionHours)
                text = Noto3dIconHelper.formatMixedText(context, "📋 Clipboard • $retention", dpToPx(16))
                textSize = 13f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(currentTheme.keyTextColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            header.addView(titleTv)

            val clearBtn = TextView(context).apply {
                text = "Clear Recent"
                textSize = 11.5f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(currentTheme.accentColor)
                setPadding(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(4))
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(12).toFloat()
                    setColor(currentTheme.modKeyBgColor)
                }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, 0, dpToPx(6), 0)
                }
                setOnClickListener {
                    listener.onClipboardClearUnpinned()
                    showClipboardPanel()
                }
            }
            header.addView(clearBtn)

            val abcBtn = TextView(context).apply {
                text = "ABC"
                textSize = 12f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dpToPx(12), dpToPx(5), dpToPx(12), dpToPx(5))
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(12).toFloat()
                    setColor(currentTheme.accentColor)
                }
                setOnClickListener {
                    updateKeyboardLayout(isSymbols = false, isShifted = currentIsShifted)
                }
            }
            header.addView(abcBtn)
            keyboardContainer.addView(header)

            val scroll = ScrollView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dpToPx(225)
                )
                overScrollMode = View.OVER_SCROLL_NEVER
            }

            val listLayout = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpToPx(8), dpToPx(4), dpToPx(8), dpToPx(12))
            }

            val clips = ClipboardHistoryManager.getClips(context, settings.clipboardRetentionHours)
            if (clips.isEmpty()) {
                val emptyTv = TextView(context).apply {
                    text = "No clipboard history yet.\nCopy text anywhere and it will appear here (kept for ${ClipboardHistoryManager.formatRetentionLabel(settings.clipboardRetentionHours)})."
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTextColor(currentTheme.keyHintColor)
                    setPadding(dpToPx(16), dpToPx(48), dpToPx(16), dpToPx(48))
                }
                listLayout.addView(emptyTv)
            } else {
                for (clip in clips) {
                    val card = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dpToPx(12), dpToPx(10), dpToPx(8), dpToPx(10))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dpToPx(14).toFloat()
                            setColor(currentTheme.keyBgColor)
                            setStroke(dpToPx(1), if (clip.isPinned) currentTheme.accentColor else currentTheme.keyBorderColor)
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            setMargins(0, dpToPx(3), 0, dpToPx(3))
                        }
                        setOnClickListener {
                            triggerHaptic(settings.hapticType)
                            listener.onClipboardItemClicked(clip.text)
                        }
                    }

                    val textTv = TextView(context).apply {
                        text = clip.text.replace('\n', ' ')
                        maxLines = 2
                        textSize = 13f
                        setTextColor(currentTheme.keyTextColor)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    card.addView(textTv)

                    val pinBtn = TextView(context).apply {
                        text = Noto3dIconHelper.formatMixedText(context, if (clip.isPinned) "📌" else "📍", dpToPx(16))
                        textSize = 15f
                        gravity = Gravity.CENTER
                        setPadding(dpToPx(8), dpToPx(4), dpToPx(6), dpToPx(4))
                        alpha = if (clip.isPinned) 1f else 0.45f
                        setOnClickListener {
                            listener.onClipboardItemPinToggled(clip.id)
                            showClipboardPanel()
                        }
                    }
                    card.addView(pinBtn)

                    val delBtn = TextView(context).apply {
                        text = "✕"
                        textSize = 14f
                        gravity = Gravity.CENTER
                        setTextColor(currentTheme.keyHintColor)
                        setPadding(dpToPx(6), dpToPx(4), dpToPx(8), dpToPx(4))
                        setOnClickListener {
                            listener.onClipboardItemDeleted(clip.id)
                            showClipboardPanel()
                        }
                    }
                    card.addView(delBtn)

                    listLayout.addView(card)
                }
            }

            scroll.addView(listLayout)
            keyboardContainer.addView(scroll)
        } catch (_: Throwable) {
        }
    }

    private fun getCornerRadiusDp(): Float {
        return when (settings.keyShape) {
            "SHARP" -> 0f
            "CIRCULAR_STRETCH" -> dpToPx(18).toFloat() // Vertical Oval Capsule / Stretched Stadium
            "ROUNDED_PILL" -> dpToPx(24).toFloat()
            "BELKA_PILL", "BELKA_DEW" -> dpToPx(20).toFloat() // Material 3 Belka rounded keycaps
            else -> dpToPx(12).toFloat() // Classic Squircle
        }
    }

    private fun createLuminousGlassKeyDrawable(fillColor: Int, strokeColor: Int, isSpecial: Boolean): android.graphics.drawable.Drawable {
        val rad = getCornerRadiusDp()
        if (settings.keyShape == "BELKA_DEW") {
            return DewBubbleKeyDrawable(
                faceColor = fillColor,
                borderColor = strokeColor,
                borderWidthPx = dpToPx(1).toFloat(),
                cornerRadiusPx = rad,
                isDarkTheme = currentTheme.isDark,
                density = resources.displayMetrics.density
            )
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = rad
            setColor(fillColor)
            setStroke(dpToPx(1), strokeColor)
        }
    }

    private fun triggerHaptic(type: String, role: HapticEngine.HapticRole = HapticEngine.HapticRole.SUBTLE_TICK) {
        HapticEngine.trigger(context, type, settings.hapticIntensity, role)
    }

    private fun triggerHintHaptic() {
        HapticEngine.trigger(context, settings.hapticType, settings.hapticIntensity, HapticEngine.HapticRole.HINT_POPUP)
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}
