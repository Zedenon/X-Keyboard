package com.xkeyboard

import android.content.Context

data class KeyboardSettings(
    // Typewise Gestures
    val swipeUpCapitalize: Boolean = true,
    val swipeDownLowercase: Boolean = true,
    val swipeLeftDelete: Boolean = true,
    val swipeRightRestore: Boolean = true,

    // Mod Skin & Design
    val modSkin: String = "LIQUID_GLASS",
    val isDarkMode: Boolean = false,
    val themeId: String = "COLOROS_LUMINOUS_LIGHT",

    // Key Hints (Alternative Numbers & Symbols on Long Press)
    val showKeyHints: Boolean = true,
    val longPressDelayMs: Int = 200,
    val keySpacingDp: Int = 4,
    val keySpacingPx: Int = 4,

    // Key Shapes: "SHARP", "SQUIRCLE", "CIRCULAR_STRETCH", "ROUNDED_PILL", "BELKA_PILL", "BELKA_DEW"
    val keyShape: String = "SQUIRCLE",

    // Normal Keys Only (Clean Solid Keys Master Toggle)
    val normalKeysOnly: Boolean = false,

    // Visual Effects & Per-Key RGB Shaders
    val visualEffectsEnabled: Boolean = true,
    val perKeyRgbEnabled: Boolean = true,
    val minimalLuminescence: Boolean = true,
    val waterDropRipple: Boolean = true,
    val enableKeyPressEffects: Boolean = true,
    val luminalGlowIntensity: Float = 0.22f,
    val effectType: String = "KEYS_CAFE_AURORA",
    val springPopup: Boolean = true,
    val squeezeAnimation: Boolean = true,
    val enhancedBounce: Boolean = true,
    val keyShadow: Boolean = false,
    val rgbKeyBorder: Boolean = true,
    val luminousGlow: Boolean = true,
    val effectColorHex: String = "#007AFF",

    // Layout & Language
    val layoutType: String = "QWERTY",
    val defaultLanguage: String = "en",
    val liveTranslationEnabled: Boolean = false,
    val liveTranslationTargetLang: String = "hi",
    val showNumberRow: Boolean = false,
    val showSymbolKey: Boolean = false,
    val filledLayout: Boolean = false,
    val keyHeightDp: Int = 54,

    // Volatile In-Memory Learning Engine
    val volatileLearningEnabled: Boolean = true,

    // Emoji Panel
    val emojiHeaderTranslucent: Boolean = true,

    // Two-Stage Smooth Deletion
    val twoStageDelete: Boolean = true,
    val letterDeleteSpeedMs: Int = 50,
    val linearDeleteSpeedMs: Int = 50,
    val wordDeleteSpeedMs: Int = 160,

    // Feedback (Adaptive Device Haptics)
    val hapticType: String = "DEVICE_NATIVE",
    val hapticIntensity: Int = 22,
    val soundFeedback: String = "CLICK",
    val soundVolume: Float = 0.85f,

    // Suggestions & Typing
    val showSuggestions: Boolean = true,
    val autoCorrectEnabled: Boolean = true,
    val doubleSpacePeriod: Boolean = true,

    // 100% Smart Typing Calibration
    val adaptiveTypingEnabled: Boolean = true,

    // Smart Productivity Suite (Natural Voice Cleanup, Proactive Undo, Clipboard History, Selection Case-Cycling)
    val smartVoiceEnabled: Boolean = true,
    val voiceVerbatimMode: Boolean = false,
    val voiceAutoPunctuate: Boolean = true,
    val voiceCustomInstruction: String = "",
    val proactiveUndoEnabled: Boolean = true,
    val clipboardHistoryEnabled: Boolean = true,
    val clipboardRetentionHours: Int = 24, // 1, 24, 168 (7d), 720 (30d), -1 (Unlimited)
    val selectionCaseCycleEnabled: Boolean = true
) {
    companion object {
        const val PREFS_NAME = "xkeyboard_settings"

        fun load(context: Context): KeyboardSettings {
            return try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                KeyboardSettings(
                    swipeUpCapitalize = prefs.getBoolean("swipe_up_capitalize", true),
                    swipeDownLowercase = prefs.getBoolean("swipe_down_lowercase", true),
                    swipeLeftDelete = prefs.getBoolean("swipe_left_delete", true),
                    swipeRightRestore = prefs.getBoolean("swipe_right_restore", true),
                    modSkin = prefs.getString("mod_skin", "LIQUID_GLASS") ?: "LIQUID_GLASS",
                    isDarkMode = prefs.getBoolean("is_dark_mode", false),
                    themeId = prefs.getString("theme_id", "COLOROS_LUMINOUS_LIGHT") ?: "COLOROS_LUMINOUS_LIGHT",
                    showKeyHints = prefs.getBoolean("show_key_hints", true),
                    longPressDelayMs = prefs.getInt("long_press_delay_ms", 200),
                    keySpacingDp = prefs.getInt("key_spacing_dp", 4),
                    keySpacingPx = prefs.getInt(KeyboardPreferenceKeys.KEY_KEY_SPACING_PX, prefs.getInt("key_spacing_dp", 4)),
                    keyShape = prefs.getString("key_shape", "SQUIRCLE") ?: "SQUIRCLE",
                    normalKeysOnly = prefs.getBoolean("normal_keys_only", false),
                    visualEffectsEnabled = prefs.getBoolean(KeyboardPreferenceKeys.KEY_VISUAL_EFFECTS_ENABLED, true),
                    perKeyRgbEnabled = prefs.getBoolean(KeyboardPreferenceKeys.KEY_PER_KEY_RGB_ENABLED, true),
                    minimalLuminescence = prefs.getBoolean("minimal_luminescence", true),
                    waterDropRipple = prefs.getBoolean("water_drop_ripple", true),
                    enableKeyPressEffects = prefs.getBoolean("enable_key_press_effects", true),
                    luminalGlowIntensity = prefs.getFloat(KeyboardPreferenceKeys.KEY_LUMINAL_GLOW_INTENSITY, 0.22f),
                    effectType = prefs.getString("effect_type", "KEYS_CAFE_AURORA") ?: "KEYS_CAFE_AURORA",
                    springPopup = prefs.getBoolean("spring_popup", true),
                    squeezeAnimation = prefs.getBoolean("squeeze_animation", true),
                    enhancedBounce = prefs.getBoolean("enhanced_bounce", true),
                    keyShadow = false,
                    rgbKeyBorder = prefs.getBoolean("rgb_key_border", true),
                    luminousGlow = prefs.getBoolean("luminous_glow", true),
                    effectColorHex = prefs.getString("effect_color_hex", "#007AFF") ?: "#007AFF",
                    layoutType = (prefs.getString("layout_type", "QWERTY") ?: "QWERTY").let { if (it == "HEXAGONAL") "QWERTY" else it },
                    defaultLanguage = prefs.getString(KeyboardPreferenceKeys.KEY_DEFAULT_LANGUAGE, "en") ?: "en",
                    liveTranslationEnabled = prefs.getBoolean(KeyboardPreferenceKeys.KEY_LIVE_TRANSLATION_ENABLED, false),
                    liveTranslationTargetLang = prefs.getString(KeyboardPreferenceKeys.KEY_LIVE_TRANSLATION_TARGET, "hi") ?: "hi",
                    showNumberRow = prefs.getBoolean("show_number_row", false),
                    showSymbolKey = prefs.getBoolean(KeyboardPreferenceKeys.KEY_SHOW_SYMBOL_KEY, false),
                    filledLayout = prefs.getBoolean(KeyboardPreferenceKeys.KEY_FILLED_LAYOUT, false),
                    keyHeightDp = prefs.getInt("key_height_dp", 54),
                    volatileLearningEnabled = prefs.getBoolean("volatile_learning_enabled", true),
                    emojiHeaderTranslucent = prefs.getBoolean(KeyboardPreferenceKeys.KEY_EMOJI_HEADER_TRANSLUCENT, true),
                    twoStageDelete = prefs.getBoolean("two_stage_delete", true),
                    letterDeleteSpeedMs = prefs.getInt("letter_delete_speed_ms", 50),
                    linearDeleteSpeedMs = prefs.getInt("linear_delete_speed_ms", 50),
                    wordDeleteSpeedMs = prefs.getInt("word_delete_speed_ms", 160),
                    hapticType = prefs.getString("haptic_type", "DEVICE_NATIVE") ?: "DEVICE_NATIVE",
                    hapticIntensity = prefs.getInt("haptic_intensity", 22),
                    soundFeedback = prefs.getString("sound_feedback", "CLICK") ?: "CLICK",
                    soundVolume = prefs.getFloat("sound_volume", 0.85f),
                    showSuggestions = prefs.getBoolean("show_suggestions", true),
                    autoCorrectEnabled = prefs.getBoolean("auto_correct_enabled", true),
                    doubleSpacePeriod = prefs.getBoolean("double_space_period", true),
                    adaptiveTypingEnabled = prefs.getBoolean("adaptive_typing_enabled", true),
                    smartVoiceEnabled = prefs.getBoolean(KeyboardPreferenceKeys.KEY_VOICE_TYPING_ENABLED, true),
                    voiceVerbatimMode = prefs.getBoolean(KeyboardPreferenceKeys.KEY_VOICE_VERBATIM_MODE, false),
                    voiceAutoPunctuate = prefs.getBoolean(KeyboardPreferenceKeys.KEY_VOICE_AUTO_PUNCTUATE, true),
                    voiceCustomInstruction = prefs.getString(KeyboardPreferenceKeys.KEY_VOICE_CUSTOM_INSTRUCTION, "") ?: "",
                    proactiveUndoEnabled = prefs.getBoolean(KeyboardPreferenceKeys.KEY_PROACTIVE_UNDO_ENABLED, true),
                    clipboardHistoryEnabled = prefs.getBoolean(KeyboardPreferenceKeys.KEY_CLIPBOARD_HISTORY_ENABLED, true),
                    clipboardRetentionHours = prefs.getInt(KeyboardPreferenceKeys.KEY_CLIPBOARD_RETENTION_HOURS, 24),
                    selectionCaseCycleEnabled = prefs.getBoolean(KeyboardPreferenceKeys.KEY_SELECTION_CASE_CYCLE, true)
                )
            } catch (e: Throwable) {
                KeyboardSettings()
            }
        }

        fun save(context: Context, settings: KeyboardSettings) {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit()
                    .putBoolean("swipe_up_capitalize", settings.swipeUpCapitalize)
                    .putBoolean("swipe_down_lowercase", settings.swipeDownLowercase)
                    .putBoolean("swipe_left_delete", settings.swipeLeftDelete)
                    .putBoolean("swipe_right_restore", settings.swipeRightRestore)
                    .putString("mod_skin", settings.modSkin)
                    .putBoolean("is_dark_mode", settings.isDarkMode)
                    .putString("theme_id", settings.themeId)
                    .putBoolean("show_key_hints", settings.showKeyHints)
                    .putInt("long_press_delay_ms", settings.longPressDelayMs)
                    .putInt("key_spacing_dp", settings.keySpacingDp)
                    .putInt(KeyboardPreferenceKeys.KEY_KEY_SPACING_PX, settings.keySpacingPx)
                    .putString("key_shape", settings.keyShape)
                    .putBoolean("normal_keys_only", settings.normalKeysOnly)
                    .putBoolean(KeyboardPreferenceKeys.KEY_VISUAL_EFFECTS_ENABLED, settings.visualEffectsEnabled)
                    .putBoolean(KeyboardPreferenceKeys.KEY_PER_KEY_RGB_ENABLED, settings.perKeyRgbEnabled)
                    .putBoolean("minimal_luminescence", settings.minimalLuminescence)
                    .putBoolean("water_drop_ripple", settings.waterDropRipple)
                    .putBoolean("enable_key_press_effects", settings.enableKeyPressEffects)
                    .putFloat(KeyboardPreferenceKeys.KEY_LUMINAL_GLOW_INTENSITY, settings.luminalGlowIntensity)
                    .putString("effect_type", settings.effectType)
                    .putBoolean("spring_popup", settings.springPopup)
                    .putBoolean("squeeze_animation", settings.squeezeAnimation)
                    .putBoolean("enhanced_bounce", settings.enhancedBounce)
                    .putBoolean("key_shadow", false)
                    .putBoolean("rgb_key_border", settings.rgbKeyBorder)
                    .putBoolean("luminous_glow", settings.luminousGlow)
                    .putString("effect_color_hex", settings.effectColorHex)
                    .putString("layout_type", settings.layoutType)
                    .putString(KeyboardPreferenceKeys.KEY_DEFAULT_LANGUAGE, settings.defaultLanguage)
                    .putBoolean(KeyboardPreferenceKeys.KEY_LIVE_TRANSLATION_ENABLED, settings.liveTranslationEnabled)
                    .putString(KeyboardPreferenceKeys.KEY_LIVE_TRANSLATION_TARGET, settings.liveTranslationTargetLang)
                    .putBoolean("show_number_row", settings.showNumberRow)
                    .putBoolean(KeyboardPreferenceKeys.KEY_SHOW_SYMBOL_KEY, settings.showSymbolKey)
                    .putBoolean(KeyboardPreferenceKeys.KEY_FILLED_LAYOUT, settings.filledLayout)
                    .putInt("key_height_dp", settings.keyHeightDp)
                    .putBoolean("volatile_learning_enabled", settings.volatileLearningEnabled)
                    .putBoolean(KeyboardPreferenceKeys.KEY_EMOJI_HEADER_TRANSLUCENT, settings.emojiHeaderTranslucent)
                    .putBoolean("two_stage_delete", settings.twoStageDelete)
                    .putInt("letter_delete_speed_ms", settings.letterDeleteSpeedMs)
                    .putInt("linear_delete_speed_ms", settings.linearDeleteSpeedMs)
                    .putInt("word_delete_speed_ms", settings.wordDeleteSpeedMs)
                    .putString("haptic_type", settings.hapticType)
                    .putInt("haptic_intensity", settings.hapticIntensity)
                    .putString("sound_feedback", settings.soundFeedback)
                    .putFloat("sound_volume", settings.soundVolume)
                    .putBoolean("show_suggestions", settings.showSuggestions)
                    .putBoolean("auto_correct_enabled", settings.autoCorrectEnabled)
                    .putBoolean("double_space_period", settings.doubleSpacePeriod)
                    .putBoolean("adaptive_typing_enabled", settings.adaptiveTypingEnabled)
                    .putBoolean(KeyboardPreferenceKeys.KEY_VOICE_TYPING_ENABLED, settings.smartVoiceEnabled)
                    .putBoolean(KeyboardPreferenceKeys.KEY_VOICE_VERBATIM_MODE, settings.voiceVerbatimMode)
                    .putBoolean(KeyboardPreferenceKeys.KEY_VOICE_AUTO_PUNCTUATE, settings.voiceAutoPunctuate)
                    .putString(KeyboardPreferenceKeys.KEY_VOICE_CUSTOM_INSTRUCTION, settings.voiceCustomInstruction)
                    .putBoolean(KeyboardPreferenceKeys.KEY_PROACTIVE_UNDO_ENABLED, settings.proactiveUndoEnabled)
                    .putBoolean(KeyboardPreferenceKeys.KEY_CLIPBOARD_HISTORY_ENABLED, settings.clipboardHistoryEnabled)
                    .putInt(KeyboardPreferenceKeys.KEY_CLIPBOARD_RETENTION_HOURS, settings.clipboardRetentionHours)
                    .putBoolean(KeyboardPreferenceKeys.KEY_SELECTION_CASE_CYCLE, settings.selectionCaseCycleEnabled)
                    .commit()

                try {
                    XKeyboardIME.instance?.reloadTheme()
                } catch (e: Throwable) {
                }
            } catch (e: Throwable) {
            }
        }
    }
}
