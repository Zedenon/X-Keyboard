package com.xkeyboard

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class LayoutEditorActivity : Activity() {

    private lateinit var settings: KeyboardSettings
    private val layoutRadios = mutableListOf<Pair<String, SettingsUi.RadioIndicatorView>>()
    private lateinit var previewLayoutText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = KeyboardSettings.load(this)
        val p = SettingsUi.palette(settings.isDarkMode)

        val rootScroll = ScrollView(this).apply {
            setBackgroundColor(p.bg)
            isFillViewport = true
        }

        val pad16 = SettingsUi.dp(this, 16f)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad16, SettingsUi.dp(this@LayoutEditorActivity, 16f), pad16, SettingsUi.dp(this@LayoutEditorActivity, 24f))
        }
        rootScroll.addView(body)

        body.addView(
            SettingsUi.createStudioTopBar(
                activity = this,
                title = "Layout, Keys & Timing",
                subtitle = "Arrangement, key spacing, key height & long-press delay",
                p = p
            )
        )

        // Section: Layout Arrangement Preview
        body.addView(SettingsUi.createSectionHeader(this, "Arrangement Preview", "Updates as you adjust arrangement, number row & hints", p))
        previewLayoutText = TextView(this).apply {
            textSize = 12.5f
            setTextColor(p.accentText)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            setPadding(pad16, pad16, pad16, pad16)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = SettingsUi.dp(this@LayoutEditorActivity, 18f).toFloat()
                setColor(p.cardBg)
                setStroke(SettingsUi.dp(this@LayoutEditorActivity, 1f), p.cardBorder)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, SettingsUi.dp(this@LayoutEditorActivity, 4f)) }
        }
        body.addView(previewLayoutText)
        updatePreview()

        // Section: Keyboard Arrangement
        body.addView(SettingsUi.createSectionHeader(this, "Keyboard Arrangement", "Choose your physical key layout", p))
        val layouts = listOf(
            "QWERTY" to ("Standard QWERTY" to "Balanced QWERTY grid with swipe & scrub gestures"),
            "AZERTY" to ("French AZERTY" to "Standard French A-Z-E-R-T-Y key arrangement")
        )
        val layoutRows = layouts.map { (id, pair) ->
            val (name, desc) = pair
            val (row, radio) = SettingsUi.createRadioRow(
                context = this,
                leadingBadge = SettingsUi.GlyphBadgeView(this, SettingsUi.Glyph.LAYOUT_GRID, p.badgeBg, p.badgeFg),
                title = name,
                subtitle = desc,
                selected = settings.layoutType == id,
                p = p
            ) {
                settings = settings.copy(layoutType = id)
                KeyboardSettings.save(this@LayoutEditorActivity, settings)
                updateLayoutRadios()
                updatePreview()
            }
            layoutRadios.add(id to radio)
            row
        }.toTypedArray()
        body.addView(SettingsUi.createGroupedCard(this, p, *layoutRows))

        // Section: Key Hints, Symbol & Number Row
        body.addView(SettingsUi.createSectionHeader(this, "Key Hints, Layout Mode & Numbers", "Row proportions, ?123 symbol key, numbers & hold hints", p))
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
            updatePreview()
        }
        val symbolKeyRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.PUNCTUATION,
            title = "Dedicated Symbol Key (?123)",
            subtitle = "On: show ?123 key left of Space • Off: hold any key for symbols",
            initialValue = settings.showSymbolKey,
            p = p
        ) {
            settings = settings.copy(showSymbolKey = it)
            KeyboardSettings.save(this, settings)
            updatePreview()
        }
        val hintsRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.KEY_HINTS,
            title = "Key Hints on Letters",
            subtitle = "Show 1–0 numbers & symbols at top of letter keys",
            initialValue = settings.showKeyHints,
            p = p
        ) {
            settings = settings.copy(showKeyHints = it)
            KeyboardSettings.save(this, settings)
            updatePreview()
        }
        val numRowToggle = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.SUGGESTIONS,
            title = "Dedicated Top Number Row",
            subtitle = "Add a permanent 1–0 row above QWERTY",
            initialValue = settings.showNumberRow,
            p = p
        ) {
            settings = settings.copy(showNumberRow = it)
            KeyboardSettings.save(this, settings)
            updatePreview()
        }
        body.addView(SettingsUi.createGroupedCard(this, p, filledLayoutRow, symbolKeyRow, hintsRow, numRowToggle))

        // Section: Long-Press Hold Time
        body.addView(SettingsUi.createSectionHeader(this, "Long-Press Hold Time", "Duration before secondary symbol callout opens", p))
        val (holdCard, _) = SettingsUi.createSegmentedCard(
            context = this,
            p = p,
            options = listOf("100ms" to 100, "150ms" to 150, "200ms" to 200, "250ms" to 250, "300ms" to 300),
            selectedValue = settings.longPressDelayMs
        ) { ms ->
            settings = settings.copy(longPressDelayMs = ms)
            KeyboardSettings.save(this@LayoutEditorActivity, settings)
        }
        body.addView(holdCard)

        // Section: Key Spacing
        body.addView(SettingsUi.createSectionHeader(this, "Space Between Keys", "Horizontal gap between neighboring keycaps", p))
        val (spacingCard, _) = SettingsUi.createSegmentedCard(
            context = this,
            p = p,
            options = listOf("2px" to 2, "4px" to 4, "6px" to 6, "8px" to 8),
            selectedValue = settings.keySpacingPx
        ) { sp ->
            settings = settings.copy(keySpacingDp = sp, keySpacingPx = sp)
            KeyboardSettings.save(this@LayoutEditorActivity, settings)
        }
        body.addView(spacingCard)

        // Section: Key Height
        body.addView(SettingsUi.createSectionHeader(this, "Key Row Height", "Vertical keycap height on screen", p))
        val (heightCard, _) = SettingsUi.createSegmentedCard(
            context = this,
            p = p,
            options = listOf("Compact 46dp" to 46, "Standard 54dp" to 54, "Tall 62dp" to 62),
            selectedValue = settings.keyHeightDp
        ) { hDp ->
            settings = settings.copy(keyHeightDp = hDp)
            KeyboardSettings.save(this@LayoutEditorActivity, settings)
        }
        body.addView(heightCard)

        body.addView(SettingsUi.createPrimarySaveButton(this, "Done", p))

        setContentView(rootScroll)
        SettingsUi.applySystemBarTheme(this, p)
    }

    private fun updateLayoutRadios() {
        for ((id, radio) in layoutRadios) {
            radio.isSelectedState = settings.layoutType == id
        }
    }

    private fun updatePreview() {
        val numLine = if (settings.showNumberRow) "1  2  3  4  5  6  7  8  9  0\n" else ""
        val showHints = !settings.showSymbolKey || settings.showKeyHints
        val qwertyRow1 = if (showHints) "Q¹ W² E³ R⁴ T⁵ Y⁶ U⁷ I⁸ O⁹ P⁰" else "Q  W  E  R  T  Y  U  I  O  P"
        val bottomRow = if (settings.showSymbolKey) "😊  ?123   [ SPACE ]   ↵" else "😊      [ SPACE ]      ↵"
        val preview = when (settings.layoutType) {
            "AZERTY" -> if (settings.filledLayout) {
                "${numLine}A  Z  E  R  T  Y  U  I  O  P\nQ  S  D  F  G  H  J  K  L  M\n⇧  W  X  C  V  B  N  ⌫\n$bottomRow"
            } else {
                "${numLine}A  Z  E  R  T  Y  U  I  O  P\n  Q  S  D  F  G  H  J  K  L  M  \n⇧   W  X  C  V  B  N   ⌫\n$bottomRow"
            }
            else -> if (settings.filledLayout) {
                "${numLine}$qwertyRow1\nA   S   D   F   G   H   J   K   L\n⇧   Z   X   C   V   B   N   M   ⌫\n$bottomRow"
            } else {
                "${numLine}$qwertyRow1\n  A  S  D  F  G  H  J  K  L  \n⇧   Z  X  C  V  B  N  M   ⌫\n$bottomRow"
            }
        }
        previewLayoutText.text = preview
    }
}
