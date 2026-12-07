package com.xkeyboard

import android.graphics.Color

data class KeyboardTheme(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val keyboardBgColor: Int,
    val keyBgColor: Int,
    val keyBorderColor: Int,
    val keyTextColor: Int,
    val keyHintColor: Int,
    val modKeyBgColor: Int,
    val modKeyTextColor: Int,
    val accentColor: Int,
    val suggestionBgColor: Int,
    val suggestionTextColor: Int,
    val defaultEffectColor: Int
) {
    companion object {
        val THEMES = mapOf(
            "GLASSMORPHISM_AEROGLASS" to KeyboardTheme(
                id = "GLASSMORPHISM_AEROGLASS",
                name = "iOS Liquid Glassmorphism",
                isDark = false,
                keyboardBgColor = Color.argb(165, 226, 232, 240), // Ultra translucent frosted acrylic
                keyBgColor = Color.argb(190, 255, 255, 255),      // Translucent milk glass face
                keyBorderColor = Color.argb(180, 255, 255, 255),  // Specular light rim reflection
                keyTextColor = Color.parseColor("#0F172A"),
                keyHintColor = Color.parseColor("#475569"),
                modKeyBgColor = Color.argb(150, 226, 232, 240),
                modKeyTextColor = Color.parseColor("#1E293B"),
                accentColor = Color.parseColor("#007AFF"),
                suggestionBgColor = Color.parseColor("#FFFFFF"),
                suggestionTextColor = Color.parseColor("#0F172A"),
                defaultEffectColor = Color.parseColor("#38BDF8")
            ),
            "COLOROS_LUMINOUS_LIGHT" to KeyboardTheme(
                id = "COLOROS_LUMINOUS_LIGHT",
                name = "OnePlus Liquid Glass Light",
                isDark = false,
                keyboardBgColor = Color.parseColor("#EEF2F7"), // Calm soft ice mist
                keyBgColor = Color.argb(202, 255, 255, 255),  // Airy translucent pearl glass
                keyBorderColor = Color.argb(110, 203, 214, 228), // Delicate mist hairline border
                keyTextColor = Color.parseColor("#1E293B"),
                keyHintColor = Color.parseColor("#7C8EA3"),
                modKeyBgColor = Color.argb(148, 226, 234, 243), // Soft translucent mod mist
                modKeyTextColor = Color.parseColor("#334155"),
                accentColor = Color.parseColor("#4A90E2"), // Unified X Keyboard Brand Sky Azure
                suggestionBgColor = Color.parseColor("#FAFBFD"),
                suggestionTextColor = Color.parseColor("#1E293B"),
                defaultEffectColor = Color.parseColor("#7DD3FC")
            ),
            "SAMSUNG_LIGHT" to KeyboardTheme(
                id = "SAMSUNG_LIGHT",
                name = "Samsung Clean Light",
                isDark = false,
                keyboardBgColor = Color.parseColor("#F1F3F5"), // Clean porcelain cream
                keyBgColor = Color.parseColor("#FFFFFF"),
                keyBorderColor = Color.parseColor("#E2E5E9"),
                keyTextColor = Color.parseColor("#111827"),
                keyHintColor = Color.parseColor("#9CA3AF"),
                modKeyBgColor = Color.parseColor("#E5E7EB"),
                modKeyTextColor = Color.parseColor("#374151"),
                accentColor = Color.parseColor("#1E40AF"), // Samsung Galaxy Sapphire
                suggestionBgColor = Color.parseColor("#FFFFFF"),
                suggestionTextColor = Color.parseColor("#111827"),
                defaultEffectColor = Color.parseColor("#60A5FA")
            ),
            "KEYS_CAFE_PASTEL" to KeyboardTheme(
                id = "KEYS_CAFE_PASTEL",
                name = "Keys Cafe Pastel Dream",
                isDark = false,
                keyboardBgColor = Color.parseColor("#FCE7F3"), // Dreamy pastel rose/lavender
                keyBgColor = Color.parseColor("#FFFFFF"),
                keyBorderColor = Color.parseColor("#FBCFE8"),
                keyTextColor = Color.parseColor("#701A75"), // Rich berry/orchid
                keyHintColor = Color.parseColor("#C084FC"),
                modKeyBgColor = Color.parseColor("#F3E8FF"), // Pastel lavender
                modKeyTextColor = Color.parseColor("#6B21A8"),
                accentColor = Color.parseColor("#D946EF"), // Keys Cafe Neon Magenta
                suggestionBgColor = Color.parseColor("#FFF1F2"),
                suggestionTextColor = Color.parseColor("#86198F"),
                defaultEffectColor = Color.parseColor("#F472B6")
            ),
            "COLOROS_LUMINOUS_DARK" to KeyboardTheme(
                id = "COLOROS_LUMINOUS_DARK",
                name = "Smoked Obsidian Glass",
                isDark = true,
                keyboardBgColor = Color.parseColor("#111827"), // Calm slate smoked dark
                keyBgColor = Color.argb(210, 30, 41, 59),
                keyBorderColor = Color.argb(90, 71, 85, 105),
                keyTextColor = Color.parseColor("#E2E8F0"),
                keyHintColor = Color.parseColor("#94A3B8"),
                modKeyBgColor = Color.argb(185, 22, 31, 46),
                modKeyTextColor = Color.parseColor("#CBD5E1"),
                accentColor = Color.parseColor("#38BDF8"), // Soft sky cyan
                suggestionBgColor = Color.parseColor("#162032"),
                suggestionTextColor = Color.parseColor("#E2E8F0"),
                defaultEffectColor = Color.parseColor("#38BDF8")
            ),
            "DARK_OLED" to KeyboardTheme(
                id = "DARK_OLED",
                name = "AMOLED Pitch Black",
                isDark = true,
                keyboardBgColor = Color.parseColor("#000000"), // Pure 0-nit black
                keyBgColor = Color.parseColor("#0D0D10"),
                keyBorderColor = Color.parseColor("#27272A"),
                keyTextColor = Color.parseColor("#FFFFFF"),
                keyHintColor = Color.parseColor("#71717A"),
                modKeyBgColor = Color.parseColor("#18181B"),
                modKeyTextColor = Color.parseColor("#A1A1AA"),
                accentColor = Color.parseColor("#10B981"), // Vivid Emerald
                suggestionBgColor = Color.parseColor("#000000"),
                suggestionTextColor = Color.parseColor("#FFFFFF"),
                defaultEffectColor = Color.parseColor("#34D399")
            ),
            "ONYX_HIGH_CONTRAST" to KeyboardTheme(
                id = "ONYX_HIGH_CONTRAST",
                name = "Onyx High-Contrast",
                isDark = false,
                keyboardBgColor = Color.parseColor("#EEF2F6"),
                keyBgColor = Color.parseColor("#15181E"),
                keyBorderColor = Color.parseColor("#262C36"),
                keyTextColor = Color.parseColor("#FFFFFF"),
                keyHintColor = Color.parseColor("#64748B"),
                modKeyBgColor = Color.parseColor("#1E222A"),
                modKeyTextColor = Color.parseColor("#FFFFFF"),
                accentColor = Color.parseColor("#2563EB"),
                suggestionBgColor = Color.parseColor("#FFFFFF"),
                suggestionTextColor = Color.parseColor("#0F172A"),
                defaultEffectColor = Color.parseColor("#60A5FA")
            ),
            "PASTEL_LAVENDER" to KeyboardTheme(
                id = "PASTEL_LAVENDER",
                name = "Pastel Lavender",
                isDark = false,
                keyboardBgColor = Color.parseColor("#D9D2E9"),
                keyBgColor = Color.parseColor("#FFFFFF"),
                keyBorderColor = Color.parseColor("#C8C0DC"),
                keyTextColor = Color.parseColor("#1E1B2E"),
                keyHintColor = Color.parseColor("#7C7296"),
                modKeyBgColor = Color.parseColor("#BDB5D5"),
                modKeyTextColor = Color.parseColor("#1E1B2E"),
                accentColor = Color.parseColor("#BDB5D5"),
                suggestionBgColor = Color.parseColor("#D9D2E9"),
                suggestionTextColor = Color.parseColor("#1E1B2E"),
                defaultEffectColor = Color.parseColor("#A78BFA")
            ),
            "PASTEL_SAGE" to KeyboardTheme(
                id = "PASTEL_SAGE",
                name = "Pastel Sage Green",
                isDark = false,
                keyboardBgColor = Color.parseColor("#CCD5C0"),
                keyBgColor = Color.parseColor("#FAF8F0"),
                keyBorderColor = Color.parseColor("#B5C2B4"),
                keyTextColor = Color.parseColor("#1F2920"),
                keyHintColor = Color.parseColor("#697B6A"),
                modKeyBgColor = Color.parseColor("#9FAFA1"),
                modKeyTextColor = Color.parseColor("#1F2920"),
                accentColor = Color.parseColor("#9FAFA1"),
                suggestionBgColor = Color.parseColor("#CCD5C0"),
                suggestionTextColor = Color.parseColor("#1F2920"),
                defaultEffectColor = Color.parseColor("#84CC16")
            ),
            "PASTEL_SKY" to KeyboardTheme(
                id = "PASTEL_SKY",
                name = "Pastel Sky Blue",
                isDark = false,
                keyboardBgColor = Color.parseColor("#D7E3EC"),
                keyBgColor = Color.parseColor("#FFFFFF"),
                keyBorderColor = Color.parseColor("#C2D3E3"),
                keyTextColor = Color.parseColor("#142230"),
                keyHintColor = Color.parseColor("#647E96"),
                modKeyBgColor = Color.parseColor("#B2C5D6"),
                modKeyTextColor = Color.parseColor("#142230"),
                accentColor = Color.parseColor("#B2C5D6"),
                suggestionBgColor = Color.parseColor("#D7E3EC"),
                suggestionTextColor = Color.parseColor("#142230"),
                defaultEffectColor = Color.parseColor("#38BDF8")
            ),
            "MATERIAL_YOU_LIGHT" to KeyboardTheme(
                id = "MATERIAL_YOU_LIGHT",
                name = "Material You Light",
                isDark = false,
                keyboardBgColor = Color.parseColor("#EDF2FA"),
                keyBgColor = Color.parseColor("#FFFFFF"),
                keyBorderColor = Color.parseColor("#DCE4F2"),
                keyTextColor = Color.parseColor("#1F1F1F"),
                keyHintColor = Color.parseColor("#5F6368"),
                modKeyBgColor = Color.parseColor("#D3E3FD"),
                modKeyTextColor = Color.parseColor("#041E49"),
                accentColor = Color.parseColor("#0B57D0"),
                suggestionBgColor = Color.parseColor("#FFFFFF"),
                suggestionTextColor = Color.parseColor("#1F1F1F"),
                defaultEffectColor = Color.parseColor("#1A73E8")
            ),
            "MATERIAL_YOU_DARK" to KeyboardTheme(
                id = "MATERIAL_YOU_DARK",
                name = "Material You Dark",
                isDark = true,
                keyboardBgColor = Color.parseColor("#13151B"),
                keyBgColor = Color.parseColor("#252932"),
                keyBorderColor = Color.parseColor("#343946"),
                keyTextColor = Color.parseColor("#E3E3E3"),
                keyHintColor = Color.parseColor("#9AA0A6"),
                modKeyBgColor = Color.parseColor("#1F3760"),
                modKeyTextColor = Color.parseColor("#D3E3FD"),
                accentColor = Color.parseColor("#A8C7FA"),
                suggestionBgColor = Color.parseColor("#1E2028"),
                suggestionTextColor = Color.parseColor("#E3E3E3"),
                defaultEffectColor = Color.parseColor("#8AB4F8")
            )
        )

        fun getTheme(id: String, isDarkMode: Boolean? = null): KeyboardTheme {
            val theme = THEMES[id]
            if (theme != null) {
                return theme
            }
            return if (isDarkMode == true) THEMES["COLOROS_LUMINOUS_DARK"]!! else THEMES["COLOROS_LUMINOUS_LIGHT"]!!
        }
    }
}
