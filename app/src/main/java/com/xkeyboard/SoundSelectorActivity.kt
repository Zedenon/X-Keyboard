package com.xkeyboard

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class SoundSelectorActivity : Activity() {

    private lateinit var settings: KeyboardSettings
    private val hapticRadios = mutableListOf<Pair<String, SettingsUi.RadioIndicatorView>>()
    private val soundRadios = mutableListOf<Pair<String, SettingsUi.RadioIndicatorView>>()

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
            setPadding(pad16, SettingsUi.dp(this@SoundSelectorActivity, 16f), pad16, SettingsUi.dp(this@SoundSelectorActivity, 24f))
        }
        rootScroll.addView(body)

        val deviceBrand = DeviceHapticsDetector.getDeviceBrandName()
        val engineTitle = DeviceHapticsDetector.getHapticEngineTitle()

        body.addView(
            SettingsUi.createStudioTopBar(
                activity = this,
                title = "Haptics & Acoustic Studio",
                subtitle = "$engineTitle • $deviceBrand",
                p = p
            )
        )

        // Live Role Preview Card
        body.addView(SettingsUi.createSectionHeader(this, "Live Key Role Test", "Notice distinct feel between Letter, Spacebar & Backspace", p))
        val testRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, SettingsUi.dp(this@SoundSelectorActivity, 4f)) }
        }
        testRow.addView(createPreviewPill("Letter Key", p, SoundManager.KeyRole.LETTER, HapticEngine.HapticRole.LETTER))
        testRow.addView(createPreviewPill("Spacebar", p, SoundManager.KeyRole.SPACE, HapticEngine.HapticRole.SPACE))
        testRow.addView(createPreviewPill("Delete", p, SoundManager.KeyRole.DELETE, HapticEngine.HapticRole.DELETE))
        body.addView(testRow)

        // Section 1: Hardware Haptic Profile
        body.addView(SettingsUi.createSectionHeader(this, engineTitle, "Hardware composition primitives tuned per key role", p))
        val hapticProfiles = listOf(
            "DEVICE_NATIVE" to ("Hardware Native ($deviceBrand)" to "Crisp X-axis linear motor primitives tailored per key"),
            "LIGHT" to ("Whisper Micro-Tick" to "Ultra-light feather-crisp primitive detent"),
            "STRONG" to ("Mechanical Tactile Anchor" to "Defined punch with deep Space/Enter bottom-out"),
            "OFF" to ("Disabled" to "Silent typing without vibration")
        )
        val hapticRows = hapticProfiles.map { (id, pair) ->
            val (name, desc) = pair
            val (row, radio) = SettingsUi.createRadioRow(
                context = this,
                leadingBadge = SettingsUi.GlyphBadgeView(this, SettingsUi.Glyph.CALIBRATE, p.badgeBg, p.badgeFg),
                title = name,
                subtitle = desc,
                selected = settings.hapticType == id,
                p = p
            ) {
                settings = settings.copy(hapticType = id)
                KeyboardSettings.save(this@SoundSelectorActivity, settings)
                updateHapticRadios()
                HapticEngine.trigger(this@SoundSelectorActivity, id, settings.hapticIntensity, HapticEngine.HapticRole.LETTER)
            }
            hapticRadios.add(id to radio)
            row
        }.toTypedArray()
        body.addView(SettingsUi.createGroupedCard(this, p, *hapticRows))

        // Section 2: Haptic Strength
        body.addView(SettingsUi.createSectionHeader(this, "Haptic Motor Strength", "Scales actuator composition intensity", p))
        val currentBucket = when {
            settings.hapticIntensity <= 17 -> 14
            settings.hapticIntensity <= 28 -> 22
            else -> 36
        }
        val (strengthCard, _) = SettingsUi.createSegmentedCard(
            context = this,
            p = p,
            options = listOf("Soft (55%)" to 14, "Balanced (75%)" to 22, "Crisp+ (100%)" to 36),
            selectedValue = currentBucket
        ) { valInt ->
            settings = settings.copy(hapticIntensity = valInt)
            KeyboardSettings.save(this@SoundSelectorActivity, settings)
            HapticEngine.trigger(this@SoundSelectorActivity, settings.hapticType, valInt, HapticEngine.HapticRole.LETTER)
        }
        body.addView(strengthCard)

        // Section 3: Acoustic Key Profile (48kHz)
        body.addView(SettingsUi.createSectionHeader(this, "Acoustic Key Profile (48kHz)", "Physical-modeled switch acoustics with natural key variance", p))
        val soundOptions = listOf(
            "MECHANICAL" to ("Creamy Gasket Thock (Kreo Swarm Style)" to "Poron foam + IXPE marbly pop & deep lubed PBT linear thock"),
            "HALL_EFFECT" to ("Hall Effect Magnetic (Hive HE Style)" to "Contactless surgical clack with crisp rapid-trigger spring return"),
            "TACTILE_CLICKY" to ("Tactile Click-Bar Switch" to "Crisp two-stage mechanical leaf snap followed by PBT bottom-out"),
            "CLICK" to ("Crisp Pebble Click" to "Dry micro-transient snap with warm wood-glass body"),
            "POP" to ("Dew & Mist Drop" to "Organic water-droplet shimmer tuned for Dew keycaps"),
            "SOFT_MATTE" to ("Quiet Felt Damp" to "Feather-soft muted studio tap for subtle typing"),
            "OFF" to ("Mute / Silent" to "Zero audio playback")
        )
        val soundRows = soundOptions.map { (id, pair) ->
            val (name, desc) = pair
            val (row, radio) = SettingsUi.createRadioRow(
                context = this,
                leadingBadge = SettingsUi.GlyphBadgeView(this, SettingsUi.Glyph.SOUND_WAVE, p.badgeBg, p.badgeFg),
                title = name,
                subtitle = desc,
                selected = settings.soundFeedback == id,
                p = p
            ) {
                settings = settings.copy(soundFeedback = id)
                KeyboardSettings.save(this@SoundSelectorActivity, settings)
                updateSoundRadios()
                SoundManager.play(id, settings.soundVolume, SoundManager.KeyRole.LETTER)
                HapticEngine.trigger(this@SoundSelectorActivity, settings.hapticType, settings.hapticIntensity, HapticEngine.HapticRole.LETTER)
            }
            soundRadios.add(id to radio)
            row
        }.toTypedArray()
        body.addView(SettingsUi.createGroupedCard(this, p, *soundRows))

        // Section 4: Audio Volume
        body.addView(SettingsUi.createSectionHeader(this, "Audio Volume", "Controls keystroke sound playback gain", p))
        val currentVolBucket = when {
            settings.soundVolume <= 0.55f -> 0.40f
            settings.soundVolume <= 0.82f -> 0.70f
            else -> 0.95f
        }
        val (volCard, _) = SettingsUi.createSegmentedCard(
            context = this,
            p = p,
            options = listOf("Subtle (40%)" to 0.40f, "Medium (70%)" to 0.70f, "Full (95%)" to 0.95f),
            selectedValue = currentVolBucket
        ) { vol ->
            settings = settings.copy(soundVolume = vol)
            KeyboardSettings.save(this@SoundSelectorActivity, settings)
            SoundManager.play(settings.soundFeedback, vol, SoundManager.KeyRole.LETTER)
        }
        body.addView(volCard)

        // Section 5: Linear Delete Speed
        body.addView(SettingsUi.createSectionHeader(this, "Linear Delete Hold Speed", "Repeat rate when holding Backspace", p))
        val (speedCard, _) = SettingsUi.createSegmentedCard(
            context = this,
            p = p,
            options = listOf("Fast (40ms)" to 40, "Smooth (55ms)" to 55, "Gentle (75ms)" to 75),
            selectedValue = settings.linearDeleteSpeedMs
        ) { ms ->
            settings = settings.copy(linearDeleteSpeedMs = ms)
            KeyboardSettings.save(this@SoundSelectorActivity, settings)
        }
        body.addView(speedCard)

        body.addView(SettingsUi.createPrimarySaveButton(this, "Done", p))

        setContentView(rootScroll)
        SettingsUi.applySystemBarTheme(this, p)
    }

    private fun createPreviewPill(
        label: String,
        p: SettingsUi.Palette,
        soundRole: SoundManager.KeyRole,
        hapticRole: HapticEngine.HapticRole
    ): TextView {
        val pillRadius = SettingsUi.dp(this@SoundSelectorActivity, 14f).toFloat()
        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = pillRadius
            setColor(p.cardBg)
            setStroke(SettingsUi.dp(this@SoundSelectorActivity, 1f), Color.argb(110, Color.red(p.accent), Color.green(p.accent), Color.blue(p.accent)))
        }
        return TextView(this).apply {
            text = label
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            minimumHeight = SettingsUi.dp(this@SoundSelectorActivity, 48f)
            setTextColor(p.accent)
            setPadding(SettingsUi.dp(this@SoundSelectorActivity, 8f), SettingsUi.dp(this@SoundSelectorActivity, 12f), SettingsUi.dp(this@SoundSelectorActivity, 8f), SettingsUi.dp(this@SoundSelectorActivity, 12f))
            background = SettingsUi.createRippleDrawable(pillBg, p.accent, pillRadius)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(SettingsUi.dp(this@SoundSelectorActivity, 4f), 0, SettingsUi.dp(this@SoundSelectorActivity, 4f), 0)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { v ->
                v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(60).withEndAction {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }.start()
                SoundManager.play(settings.soundFeedback, settings.soundVolume, soundRole)
                HapticEngine.trigger(this@SoundSelectorActivity, settings.hapticType, settings.hapticIntensity, hapticRole)
            }
        }
    }

    private fun updateHapticRadios() {
        for ((id, radio) in hapticRadios) {
            radio.isSelectedState = settings.hapticType == id
        }
    }

    private fun updateSoundRadios() {
        for ((id, radio) in soundRadios) {
            radio.isSelectedState = settings.soundFeedback == id
        }
    }
}
