package com.xkeyboard

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class EffectStudioActivity : Activity() {

    private lateinit var settings: KeyboardSettings
    private val effectRadios = mutableListOf<Pair<String, SettingsUi.RadioIndicatorView>>()
    private lateinit var livePreviewKey: TextView
    private lateinit var backgroundEffectView: KeysCafeBackgroundEffectView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SoundManager.init(this)
        HapticEngine.init(this)
        settings = KeyboardSettings.load(this)
        val p = SettingsUi.palette(settings.isDarkMode)

        val rootScroll = ScrollView(this).apply {
            setBackgroundColor(p.bg)
            isFillViewport = true
        }

        val pad16 = SettingsUi.dp(this, 16f)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad16, SettingsUi.dp(this@EffectStudioActivity, 16f), pad16, SettingsUi.dp(this@EffectStudioActivity, 24f))
        }
        rootScroll.addView(body)

        body.addView(
            SettingsUi.createStudioTopBar(
                activity = this,
                title = "Ripple & Animation Studio",
                subtitle = "Behind-key diffusion shaders, spring pop-ups & delete feel",
                p = p
            )
        )

        // Interactive Touch Preview
        body.addView(SettingsUi.createSectionHeader(this, "Interactive Touch Preview", "Tap key A to preview active behind-key ripple & bounce", p))
        val previewFrame = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = SettingsUi.dp(this@EffectStudioActivity, 18f).toFloat()
                setColor(if (p.isDark) Color.parseColor("#111827") else Color.parseColor("#EEF2F7"))
                setStroke(SettingsUi.dp(this@EffectStudioActivity, 1f), p.cardBorder)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                SettingsUi.dp(this@EffectStudioActivity, 118f)
            ).apply { setMargins(0, 0, 0, SettingsUi.dp(this@EffectStudioActivity, 4f)) }
        }

        backgroundEffectView = KeysCafeBackgroundEffectView(this)
        previewFrame.addView(
            backgroundEffectView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        livePreviewKey = TextView(this).apply {
            text = "A"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(p.textPrimary)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = SettingsUi.dp(this@EffectStudioActivity, 14f).toFloat()
                setColor(p.cardBg)
                setStroke(SettingsUi.dp(this@EffectStudioActivity, 1f), p.cardBorder)
            }
            layoutParams = FrameLayout.LayoutParams(SettingsUi.dp(this@EffectStudioActivity, 54f), SettingsUi.dp(this@EffectStudioActivity, 60f)).apply {
                gravity = Gravity.CENTER
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { animateKeyTap() }
        }
        previewFrame.addView(livePreviewKey)
        body.addView(previewFrame)

        // Section: Visual Touch Effects
        body.addView(SettingsUi.createSectionHeader(this, "Keypress Ripple Style (Behind Keys)", "Renders soft illumination behind neighboring keycaps", p))

        val enableToggleRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.RIPPLE,
            title = "Enable Keypress Ripple",
            subtitle = "Illuminate area behind pressed key while typing",
            initialValue = settings.enableKeyPressEffects,
            p = p
        ) {
            settings = settings.copy(enableKeyPressEffects = it, visualEffectsEnabled = it)
            KeyboardSettings.save(this, settings)
        }

        val effects = listOf(
            "KEYS_CAFE_AURORA" to ("Keys Cafe Aurora Smoke" to "Soft misty pastel cloud spreading calmly without harsh rings"),
            "PER_KEY_RGB_WAVE" to ("Per-Key RGB Sunrays Wave" to "Circular spectral rainbow illumination across surrounding keys"),
            "WATER_DROP_RIPPLE" to ("Liquid Glass Mist" to "Tranquil aquatic diffusion expanding gently from the tap"),
            "NEON_AURA" to ("Luminous Diffuse Fog" to "Soft glowing mist gliding smoothly across the surface"),
            "OFF" to ("Disabled" to "No background ripple or diffusion for clean instant typing")
        )

        val effectRows = effects.map { (id, pair) ->
            val (name, desc) = pair
            val (row, radio) = SettingsUi.createRadioRow(
                context = this,
                leadingBadge = SettingsUi.GlyphBadgeView(this, SettingsUi.Glyph.SPARKLE, p.badgeBg, p.badgeFg),
                title = name,
                subtitle = desc,
                selected = settings.effectType == id,
                p = p
            ) {
                settings = settings.copy(effectType = id)
                KeyboardSettings.save(this@EffectStudioActivity, settings)
                updateEffectRadios()
                animateKeyTap()
            }
            effectRadios.add(id to radio)
            row
        }
        body.addView(SettingsUi.createGroupedCard(this, p, enableToggleRow, *effectRows.toTypedArray()))

        // Section: Expressive Animations & Deletion
        body.addView(SettingsUi.createSectionHeader(this, "Motion & Deletion Behavior", "Spring animation physics and backspace hold stages", p))
        val popupRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.KEY_HINTS,
            title = "Compact Spring Pop-up Bubble",
            subtitle = "Show floating rounded letter preview above tapped keys",
            initialValue = settings.springPopup,
            p = p
        ) {
            settings = settings.copy(springPopup = it)
            KeyboardSettings.save(this, settings)
        }
        val bounceRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.KEY_BOUNCE,
            title = "Enhanced Key Bounce",
            subtitle = "Multi-cycle tactile spring bounce on key release",
            initialValue = settings.enhancedBounce,
            p = p
        ) {
            settings = settings.copy(enhancedBounce = it, squeezeAnimation = it)
            KeyboardSettings.save(this, settings)
        }
        val deleteRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.SWIPE_LEFT,
            title = "Two-Stage Smooth Deletion",
            subtitle = "Accelerates smoothly from letters to full words after 1.2s",
            initialValue = settings.twoStageDelete,
            p = p
        ) {
            settings = settings.copy(twoStageDelete = it)
            KeyboardSettings.save(this, settings)
        }
        body.addView(SettingsUi.createGroupedCard(this, p, popupRow, bounceRow, deleteRow))

        body.addView(SettingsUi.createPrimarySaveButton(this, "Done", p))

        setContentView(rootScroll)
        SettingsUi.applySystemBarTheme(this, p)
    }

    private fun updateEffectRadios() {
        for ((id, radio) in effectRadios) {
            radio.isSelectedState = settings.effectType == id
        }
    }

    private fun animateKeyTap() {
        SoundManager.play(settings.soundFeedback, settings.soundVolume, SoundManager.KeyRole.LETTER)
        HapticEngine.trigger(this, settings.hapticType, settings.hapticIntensity, HapticEngine.HapticRole.LETTER)

        val cx = livePreviewKey.x + livePreviewKey.width / 2f
        val cy = livePreviewKey.y + livePreviewKey.height / 2f
        val waveColor = if (settings.effectType == "WATER_DROP_RIPPLE") Color.parseColor("#38BDF8") else Color.parseColor("#A78BFA")
        backgroundEffectView.triggerEffect(cx, cy, settings.effectType, waveColor)

        if (settings.enhancedBounce) {
            livePreviewKey.animate().scaleX(0.91f).scaleY(0.91f).translationY(4f).setDuration(60).withEndAction {
                livePreviewKey.animate().scaleX(1.0f).scaleY(1.0f).translationY(0f).setDuration(580)
                    .setInterpolator(MultiBounceInterpolator(bounces = 3.2, damping = 4.2)).start()
            }.start()
        }
    }
}
