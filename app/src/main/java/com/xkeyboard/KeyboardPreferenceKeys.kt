package com.xkeyboard

object KeyboardPreferenceKeys {
    const val KEY_SHOW_VOICE_MIC_KEY = "pref_show_voice_mic_key" // Boolean (default: true)
    const val KEY_SHOW_SYMBOL_KEY = "pref_show_symbol_key" // Boolean (default: false)
    const val KEY_FILLED_LAYOUT = "pref_filled_layout" // Boolean (default: false -> standard stepped layout)
    const val KEY_DEFAULT_LANGUAGE = "pref_default_language" // String language code (default: "en")
    const val KEY_LIVE_TRANSLATION_ENABLED = "pref_live_translation_enabled" // Boolean (default: false)
    const val KEY_LIVE_TRANSLATION_TARGET = "pref_live_translation_target" // String language code (default: "hi")
    const val KEY_KEY_SPACING_PX = "pref_key_spacing_px" // Int: 2, 4, 6, 8 (default: 4)
    const val KEY_VISUAL_EFFECTS_ENABLED = "pref_visual_effects_enabled" // Boolean (default: true)
    const val KEY_PER_KEY_RGB_ENABLED = "pref_per_key_rgb_enabled" // Boolean (default: true)
    const val KEY_LUMINAL_GLOW_INTENSITY = "pref_luminal_glow_intensity" // Float: 0.1f to 1.0f
    const val KEY_EMOJI_HEADER_TRANSLUCENT = "pref_emoji_header_translucent" // Boolean (default: true)

    // Smart Voice & Productivity Preferences
    const val KEY_VOICE_TYPING_ENABLED = "pref_smart_voice_enabled"
    const val KEY_VOICE_VERBATIM_MODE = "pref_smart_voice_verbatim"
    const val KEY_VOICE_AUTO_PUNCTUATE = "pref_smart_voice_auto_punctuate"
    const val KEY_VOICE_CUSTOM_INSTRUCTION = "pref_smart_voice_custom_instruction"
    const val KEY_PROACTIVE_UNDO_ENABLED = "pref_proactive_undo_enabled"
    const val KEY_CLIPBOARD_HISTORY_ENABLED = "pref_clipboard_history_enabled"
    const val KEY_CLIPBOARD_RETENTION_HOURS = "pref_clipboard_retention_hours"
    const val KEY_SELECTION_CASE_CYCLE = "pref_selection_case_cycle"
    const val KEY_RECENT_EMOJIS = "pref_recent_emojis"
}
