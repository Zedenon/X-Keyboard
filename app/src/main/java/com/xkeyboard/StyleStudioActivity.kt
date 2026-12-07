package com.xkeyboard

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class StyleStudioActivity : Activity() {

    private lateinit var settings: KeyboardSettings
    private val shapeRadios = mutableListOf<Pair<String, SettingsUi.RadioIndicatorView>>()
    private val themeRadios = mutableListOf<Pair<String, SettingsUi.RadioIndicatorView>>()
    private lateinit var previewContainer: LinearLayout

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
            setPadding(pad16, SettingsUi.dp(this@StyleStudioActivity, 16f), pad16, SettingsUi.dp(this@StyleStudioActivity, 24f))
        }
        rootScroll.addView(body)

        body.addView(
            SettingsUi.createStudioTopBar(
                activity = this,
                title = "Themes & Keycap Styles",
                subtitle = "Exact keycap contours, 3D dew shaders & color palettes",
                p = p
            )
        )

        // 1. Live Preview Mockup (exact matching dimensions & radii!)
        body.addView(SettingsUi.createSectionHeader(this, "Live Keycap Preview", "Mirrors selected key shape & theme in real time", p))
        previewContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(pad16, SettingsUi.dp(this@StyleStudioActivity, 16f), pad16, SettingsUi.dp(this@StyleStudioActivity, 16f))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, SettingsUi.dp(this@StyleStudioActivity, 4f)) }
        }
        body.addView(previewContainer)
        updatePreviewMockup()

        // 2. Differentiated Key Shapes (grouped card with real shape thumbnails!)
        body.addView(SettingsUi.createSectionHeader(this, "Keycap Shapes", "Uniform contours mapped cleanly across all keys", p))
        val shapes = listOf(
            "SHARP" to ("Sharp Edges" to "Crisp 90-degree square corners"),
            "SQUIRCLE" to ("Classic Squircle" to "Smooth 12dp curvature with clean balance"),
            "BELKA_PILL" to ("Material 3 Belka Pill" to "Expressive 20dp soft rounded keycaps"),
            "BELKA_DEW" to ("3D Dew & Fog Belka Pill" to "Frosted mist dome with dew specular sheen & Belka curve"),
            "CIRCULAR_STRETCH" to ("Vertical Oval Capsule" to "Tall stadium pill with continuous top & bottom arcs"),
            "ROUNDED_PILL" to ("Circular Pill" to "24dp full pill silhouette")
        )

        val shapeRows = shapes.map { (id, pair) ->
            val (name, desc) = pair
            val (row, radio) = SettingsUi.createRadioRow(
                context = this,
                leadingBadge = ShapeSampleBadge(this, id, p),
                title = name,
                subtitle = desc,
                selected = settings.keyShape == id,
                p = p
            ) {
                settings = settings.copy(keyShape = id)
                KeyboardSettings.save(this@StyleStudioActivity, settings)
                updateShapeRadios()
                updatePreviewMockup()
            }
            shapeRadios.add(id to radio)
            row
        }.toTypedArray()
        body.addView(SettingsUi.createGroupedCard(this, p, *shapeRows))

        // 3. Key Effects & Lighting Toggles
        body.addView(SettingsUi.createSectionHeader(this, "Key Feedback Toggles", "Pair keycap shape with spring bounce & RGB border", p))
        val bounceRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.KEY_BOUNCE,
            title = "Enhanced 3x Key Bounce",
            subtitle = "Multi-cycle spring squeeze & release overshoot",
            initialValue = settings.enhancedBounce,
            p = p
        ) {
            settings = settings.copy(enhancedBounce = it, squeezeAnimation = it)
            KeyboardSettings.save(this, settings)
        }
        val rgbRow = SettingsUi.createToggleRow(
            context = this,
            glyph = SettingsUi.Glyph.RGB_BORDER,
            title = "Active Key RGB Border",
            subtitle = "Illuminate only the pressed key border in dynamic RGB",
            initialValue = settings.rgbKeyBorder,
            p = p
        ) {
            settings = settings.copy(rgbKeyBorder = it)
            KeyboardSettings.save(this, settings)
            updatePreviewMockup()
        }
        body.addView(SettingsUi.createGroupedCard(this, p, bounceRow, rgbRow))

        // 4. Curated Theme Palettes
        body.addView(SettingsUi.createSectionHeader(this, "Curated Theme Palettes", "Subtle glass, Material You, pastel & high-contrast styles", p))
        val themeMeta = listOf(
            "MATERIAL_YOU_LIGHT" to ("Material You Light" to "Soft daylight sky chassis, white pills & royal blue"),
            "MATERIAL_YOU_DARK" to ("Material You Dark" to "Obsidian slate surface with pastel sky accent"),
            "COLOROS_LUMINOUS_LIGHT" to ("Liquid Glass Light" to "Subtle pale ice mist with translucent pearl keys"),
            "COLOROS_LUMINOUS_DARK" to ("Smoked Obsidian Glass" to "Calm slate glass with soft cyan accent"),
            "GLASSMORPHISM_AEROGLASS" to ("Translucent Frosted Glass" to "Airy frosted acrylic with milk-glass keys"),
            "PASTEL_LAVENDER" to ("Pastel Lavender" to "Soft lilac chassis with clean white keycaps"),
            "PASTEL_SAGE" to ("Pastel Sage Green" to "Soothing sage chassis with creamy ivory keycaps"),
            "PASTEL_SKY" to ("Pastel Sky Blue" to "Powder blue chassis with crisp white keycaps"),
            "SAMSUNG_LIGHT" to ("Clean Porcelain Light" to "Minimal porcelain surface with sapphire accent"),
            "KEYS_CAFE_PASTEL" to ("Pastel Blossom" to "Soft rose & lavender palette with magenta accent"),
            "ONYX_HIGH_CONTRAST" to ("Onyx High-Contrast" to "Crisp light frame with deep charcoal keys"),
            "DARK_OLED" to ("AMOLED Pitch Black" to "Pure black power-saving canvas with emerald accent")
        )

        val themeRows = themeMeta.map { (id, pair) ->
            val (name, desc) = pair
            val themeObj = KeyboardTheme.getTheme(id)
            val (row, radio) = SettingsUi.createRadioRow(
                context = this,
                leadingBadge = ThemeSwatchBadge(this, themeObj, p.cardBorder),
                title = name,
                subtitle = desc,
                selected = settings.themeId == id,
                p = p
            ) {
                settings = settings.copy(themeId = id, isDarkMode = themeObj.isDark)
                KeyboardSettings.save(this@StyleStudioActivity, settings)
                updateThemeRadios()
                updatePreviewMockup()
            }
            themeRadios.add(id to radio)
            row
        }.toTypedArray()
        body.addView(SettingsUi.createGroupedCard(this, p, *themeRows))

        body.addView(SettingsUi.createPrimarySaveButton(this, "Done", p))

        setContentView(rootScroll)
        SettingsUi.applySystemBarTheme(this, p)
    }

    private fun updateShapeRadios() {
        for ((id, radio) in shapeRadios) {
            radio.isSelectedState = settings.keyShape == id
        }
    }

    private fun updateThemeRadios() {
        for ((id, radio) in themeRadios) {
            radio.isSelectedState = settings.themeId == id
        }
    }

    private fun updatePreviewMockup() {
        previewContainer.removeAllViews()
        val p = SettingsUi.palette(settings.isDarkMode)
        val theme = KeyboardTheme.getTheme(settings.themeId, settings.isDarkMode)
        val density = resources.displayMetrics.density

        previewContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = SettingsUi.dp(this@StyleStudioActivity, 18f).toFloat()
            setColor(theme.keyboardBgColor)
            setStroke(SettingsUi.dp(this@StyleStudioActivity, 1f), p.cardBorder)
        }

        val cornerRad = when (settings.keyShape) {
            "SHARP" -> 0f
            "BELKA_PILL", "BELKA_DEW" -> SettingsUi.dp(this, 20f).toFloat()
            "CIRCULAR_STRETCH" -> SettingsUi.dp(this, 18f).toFloat()
            "ROUNDED_PILL" -> SettingsUi.dp(this, 24f).toFloat()
            else -> SettingsUi.dp(this, 12f).toFloat()
        }

        val keyWidth = if (settings.keyShape == "CIRCULAR_STRETCH") SettingsUi.dp(this, 42f) else SettingsUi.dp(this, 50f)
        val keyHeight = if (settings.keyShape == "CIRCULAR_STRETCH") SettingsUi.dp(this, 58f) else SettingsUi.dp(this, 54f)

        val sampleKeys = listOf(
            Triple("Q", "1", false),
            Triple("W", "2", false),
            Triple("E", "3", false),
            Triple("↵", "", true)
        )

        for ((letter, hint, isAccent) in sampleKeys) {
            val keyBg = if (isAccent) theme.accentColor else theme.keyBgColor
            val strokeCol = if (isAccent) theme.accentColor else theme.keyBorderColor
            val textCol = if (isAccent) Color.WHITE else theme.keyTextColor

            val keyBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = if (settings.keyShape == "BELKA_DEW") {
                    DewBubbleKeyDrawable(
                        faceColor = keyBg,
                        borderColor = strokeCol,
                        borderWidthPx = SettingsUi.dp(this@StyleStudioActivity, 1f).toFloat(),
                        cornerRadiusPx = cornerRad,
                        isDarkTheme = theme.isDark,
                        density = density
                    )
                } else {
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = cornerRad
                        setColor(keyBg)
                        setStroke(SettingsUi.dp(this@StyleStudioActivity, 1f), strokeCol)
                    }
                }
                layoutParams = LinearLayout.LayoutParams(keyWidth, keyHeight).apply {
                    setMargins(SettingsUi.dp(this@StyleStudioActivity, 5f), SettingsUi.dp(this@StyleStudioActivity, 4f), SettingsUi.dp(this@StyleStudioActivity, 5f), SettingsUi.dp(this@StyleStudioActivity, 4f))
                }
            }

            if (hint.isNotEmpty()) {
                keyBox.addView(TextView(this).apply {
                    text = hint
                    textSize = 9.5f
                    gravity = Gravity.CENTER
                    setTextColor(theme.keyHintColor)
                })
            }

            keyBox.addView(TextView(this).apply {
                text = letter
                textSize = 16.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(textCol)
            })
            previewContainer.addView(keyBox)
        }
    }

    /**
     * 36dp badge rendering the true miniature silhouette of each keycap shape.
     */
    private class ShapeSampleBadge(
        context: Context,
        private val shapeId: String,
        private val p: SettingsUi.Palette
    ) : View(context) {

        private val keyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = p.cardBg
        }
        private val keyStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = p.badgeFg
            strokeWidth = SettingsUi.dp(context, 1.5f).toFloat()
        }
        private val boxRect = RectF()
        private var dewDrawable: DewBubbleKeyDrawable? = null

        init {
            val size = SettingsUi.dp(context, 38f)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = SettingsUi.dp(context, 12f)
            }
            if (shapeId == "BELKA_DEW") {
                dewDrawable = DewBubbleKeyDrawable(
                    faceColor = p.cardBg,
                    borderColor = p.badgeFg,
                    borderWidthPx = SettingsUi.dp(context, 1.2f).toFloat(),
                    cornerRadiusPx = SettingsUi.dp(context, 7f).toFloat(),
                    isDarkTheme = p.isDark,
                    density = context.resources.displayMetrics.density * 0.45f
                )
            }
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f
            SettingsUi.drawPremium3dOrbBackdrop(canvas, cx, cy, r, p.badgeBg, p.badgeFg, p.isDark)

            val d = r / 18f
            val wHalf = if (shapeId == "CIRCULAR_STRETCH") 6.2f * d else 8.2f * d
            val hHalf = if (shapeId == "CIRCULAR_STRETCH") 9.2f * d else 8.2f * d
            boxRect.set(cx - wHalf, cy - hHalf, cx + wHalf, cy + hHalf)

            val corner = when (shapeId) {
                "SHARP" -> 0f
                "SQUIRCLE" -> 3.8f * d
                "BELKA_PILL", "BELKA_DEW" -> 6.5f * d
                "CIRCULAR_STRETCH" -> 6.2f * d
                else -> 8.2f * d
            }

            if (shapeId == "BELKA_DEW" && dewDrawable != null) {
                dewDrawable!!.setBounds(boxRect.left.toInt(), boxRect.top.toInt(), boxRect.right.toInt(), boxRect.bottom.toInt())
                dewDrawable!!.draw(canvas)
            } else {
                canvas.drawRoundRect(boxRect, corner, corner, keyFill)
                canvas.drawRoundRect(boxRect, corner, corner, keyStroke)
            }
        }
    }

    /**
     * 36dp circular swatch showing keyboard surface, keycap fill, and accent dot.
     */
    private class ThemeSwatchBadge(
        context: Context,
        theme: KeyboardTheme,
        borderColor: Int
    ) : View(context) {

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = theme.keyboardBgColor
        }
        private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = theme.keyBgColor
        }
        private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = theme.accentColor
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderColor
            strokeWidth = SettingsUi.dp(context, 1f).toFloat()
        }

        init {
            val size = SettingsUi.dp(context, 38f)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = SettingsUi.dp(context, 12f)
            }
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f - strokePaint.strokeWidth * 1.6f
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(32, 15, 23, 42)
            }
            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = android.graphics.RadialGradient(
                    cx, cy - r * 0.42f, r * 0.9f,
                    Color.argb(140, 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    android.graphics.Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy + 1.2f * resources.displayMetrics.density, r, shadowPaint)
            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r * 0.58f, keyPaint)
            canvas.drawCircle(cx + r * 0.42f, cy + r * 0.42f, r * 0.28f, accentPaint)
            canvas.drawCircle(cx, cy, r, sheenPaint)
            canvas.drawCircle(cx, cy, r, strokePaint)
        }
    }
}
