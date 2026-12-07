package com.xkeyboard

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class LiveTranslationActivity : Activity() {

    private lateinit var settings: KeyboardSettings
    private val targetRadios = mutableListOf<Pair<String, SettingsUi.RadioIndicatorView>>()
    private lateinit var previewTitleTv: TextView
    private lateinit var previewTextTv: TextView
    private lateinit var statusPillTv: TextView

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
            setPadding(pad16, SettingsUi.dp(this@LiveTranslationActivity, 16f), pad16, SettingsUi.dp(this@LiveTranslationActivity, 28f))
        }
        rootScroll.addView(body)

        body.addView(
            SettingsUi.createStudioTopBar(
                activity = this,
                title = "Live Translation",
                subtitle = "Natural 1-tap chat translation (online NMT + offline fallback)",
                p = p
            )
        )

        val srcSpec = LanguageLayouts.getSpec(settings.defaultLanguage)

        // 1. Live Translation Toggle + Source Language Lockup
        body.addView(SettingsUi.createSectionHeader(this, "Translation Controls", "Turn on to add a live translate button while typing", p))
        val enableRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.TRANSLATE,
            title = "Enable Live Translation",
            subtitle = "Shows a 1-tap translate button in the keyboard strip",
            initialValue = settings.liveTranslationEnabled,
            p = p
        ) { enabled ->
            settings = settings.copy(liveTranslationEnabled = enabled)
            KeyboardSettings.save(this, settings)
            updatePreview()
        }

        val (sourceRow, _, pill) = SettingsUi.createActionRow(
            context = this,
            glyph = SettingsUi.Glyph.LANGUAGE,
            title = "Source Language (Default)",
            subtitle = "Controlled by Default Language in main Settings",
            p = p,
            trailingText = srcSpec.displayName,
            trailingPositive = true,
            showChevron = false,
            onClick = null
        )
        statusPillTv = pill!!
        body.addView(SettingsUi.createGroupedCard(this, p, enableRow, sourceRow))

        // 2. Live Translation Preview Card
        body.addView(SettingsUi.createSectionHeader(this, "Live Preview", "Natural conversational preview (online neural + offline fallback)", p))
        val previewCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad16, pad16, pad16, pad16)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = SettingsUi.dp(this@LiveTranslationActivity, 18f).toFloat()
                setColor(p.cardBg)
                setStroke(SettingsUi.dp(this@LiveTranslationActivity, 1f), p.cardBorder)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, SettingsUi.dp(this@LiveTranslationActivity, 4f)) }
        }
        previewTitleTv = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.accentText)
            gravity = Gravity.CENTER_VERTICAL
        }
        previewTextTv = TextView(this).apply {
            textSize = 14.5f
            setTextColor(p.textPrimary)
            setPadding(0, SettingsUi.dp(this@LiveTranslationActivity, 6f), 0, 0)
        }
        previewCard.addView(previewTitleTv)
        previewCard.addView(previewTextTv)
        body.addView(previewCard)
        updatePreview()

        // 3. Target / Secondary Language Picker
        body.addView(SettingsUi.createSectionHeader(this, "Translate Into (Secondary Language)", "Choose target language for live translation", p))
        val langRows = LanguageLayouts.supportedLanguages.map { spec ->
            val isSameAsDefault = spec.code == settings.defaultLanguage
            val (row, radio) = SettingsUi.createRadioRow(
                context = this,
                leadingBadge = SettingsUi.GlyphBadgeView(this, SettingsUi.Glyph.TRANSLATE, p.badgeBg, p.badgeFg),
                title = spec.displayName,
                subtitle = if (isSameAsDefault) "Currently selected as Default Language • Currency ${spec.currency}" else "Currency ${spec.currency} • ${if (spec.isLatin) "Latin script" else "${spec.nativeLabel} script"}",
                selected = settings.liveTranslationTargetLang == spec.code,
                p = p
            ) {
                settings = settings.copy(liveTranslationTargetLang = spec.code)
                KeyboardSettings.save(this@LiveTranslationActivity, settings)
                updateTargetRadios()
                updatePreview()
            }
            targetRadios.add(spec.code to radio)
            row
        }.toTypedArray()
        body.addView(SettingsUi.createGroupedCard(this, p, *langRows))

        body.addView(SettingsUi.createPrimarySaveButton(this, "Done", p))

        setContentView(rootScroll)
        SettingsUi.applySystemBarTheme(this, p)
    }

    private fun updateTargetRadios() {
        for ((code, radio) in targetRadios) {
            radio.isSelectedState = settings.liveTranslationTargetLang == code
        }
    }

    private var previewSeq = 0

    private fun updatePreview() {
        val srcSpec = LanguageLayouts.getSpec(settings.defaultLanguage)
        val tgtSpec = LanguageLayouts.getSpec(settings.liveTranslationTargetLang)
        val stateLabel = if (settings.liveTranslationEnabled) "Active" else "Paused (enable toggle above)"
        previewTitleTv.text = "${srcSpec.nativeLabel}  →  ${tgtSpec.nativeLabel}  •  $stateLabel"
        val sampleSource = if (srcSpec.code == "en") {
            "What do you want to eat?"
        } else {
            OfflineTranslationEngine.translate("What do you want to eat?", "en", srcSpec.code)
        }
        val instantOffline = OfflineTranslationEngine.translate(sampleSource, srcSpec.code, tgtSpec.code)
        previewTextTv.text = "\"$sampleSource\"\n→  \"$instantOffline\""
        val seq = ++previewSeq
        OfflineTranslationEngine.translateBestAsync(this, sampleSource, srcSpec.code, tgtSpec.code) { best, _ ->
            if (seq == previewSeq && !isFinishing) {
                previewTextTv.text = "\"$sampleSource\"\n→  \"$best\""
            }
        }
    }
}
