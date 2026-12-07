package com.xkeyboard

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowInsetsController
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView

/**
 * Unified Settings UI tokens & components ensuring consistent cards, circular
 * monochrome-tinted icon badges, dividers, status pills, and animated switches.
 */
object SettingsUi {

    enum class Glyph {
        ENABLE_CHECK,
        KEYBOARD_PICKER,
        DARK_THEME,
        SEARCH,
        PALETTE,
        SPARKLE,
        LAYOUT_GRID,
        SOUND_WAVE,
        RIPPLE,
        RGB_BORDER,
        KEY_BOUNCE,
        AUTO_CORRECT,
        SUGGESTIONS,
        KEY_HINTS,
        DOUBLE_SPACE,
        CALIBRATE,
        SWIPE_UP,
        SWIPE_DOWN,
        SWIPE_LEFT,
        SWIPE_RIGHT,
        VOICE_MIC,
        VERBATIM,
        PUNCTUATION,
        CLIPBOARD,
        TIMER,
        UNDO,
        CASE_CYCLE,
        PRIVACY_SHIELD,
        TRANSLATE,
        LANGUAGE
    }

    data class Palette(
        val isDark: Boolean,
        val bg: Int,
        val cardBg: Int,
        val cardBorder: Int,
        val inputBg: Int,
        val inputBorder: Int,
        val divider: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val accent: Int,
        val accentText: Int,
        val badgeBg: Int,
        val badgeFg: Int,
        val switchOffTrack: Int,
        val chipPositiveBg: Int,
        val chipPositiveFg: Int,
        val chipActionBg: Int,
        val chipActionFg: Int
    )

    fun palette(isDark: Boolean): Palette {
        return if (isDark) {
            Palette(
                isDark = true,
                bg = Color.parseColor("#0B1120"),
                cardBg = Color.parseColor("#162032"),
                cardBorder = Color.parseColor("#24324A"),
                inputBg = Color.parseColor("#1B283E"),
                inputBorder = Color.parseColor("#334155"),
                divider = Color.parseColor("#223047"),
                textPrimary = Color.parseColor("#F8FAFC"),
                textSecondary = Color.parseColor("#94A3B8"),
                accent = Color.parseColor("#38BDF8"),
                accentText = Color.parseColor("#7DD3FC"),
                badgeBg = Color.parseColor("#1D3557"),
                badgeFg = Color.parseColor("#60A5FA"),
                switchOffTrack = Color.parseColor("#475569"),
                chipPositiveBg = Color.parseColor("#1D3557"),
                chipPositiveFg = Color.parseColor("#7DD3FC"),
                chipActionBg = Color.parseColor("#1D3557"),
                chipActionFg = Color.parseColor("#93C5FD")
            )
        } else {
            Palette(
                isDark = false,
                bg = Color.parseColor("#F2F5F9"),
                cardBg = Color.WHITE,
                cardBorder = Color.parseColor("#E2E8F0"),
                inputBg = Color.parseColor("#E9EFF7"),
                inputBorder = Color.parseColor("#CBD5E1"),
                divider = Color.parseColor("#EDF2F7"),
                textPrimary = Color.parseColor("#0F172A"),
                textSecondary = Color.parseColor("#526074"),
                accent = Color.parseColor("#4A90E2"),
                accentText = Color.parseColor("#2C6EBE"),
                badgeBg = Color.parseColor("#EAF3FF"),
                badgeFg = Color.parseColor("#2C6EBE"),
                switchOffTrack = Color.parseColor("#CBD5E1"),
                chipPositiveBg = Color.parseColor("#EAF3FF"),
                chipPositiveFg = Color.parseColor("#2C6EBE"),
                chipActionBg = Color.parseColor("#EAF3FF"),
                chipActionFg = Color.parseColor("#2C6EBE")
            )
        }
    }

    fun brandTypeface(context: Context, weight: Int = 500): Typeface {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Typeface.Builder(context.assets, "fonts/RobotoBrand.ttf")
                    .setFontVariationSettings("'wght' $weight")
                    .build() ?: Typeface.create("sans-serif", if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
            } else {
                val base = Typeface.createFromAsset(context.assets, "fonts/RobotoBrand.ttf")
                Typeface.create(base, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
            }
        } catch (_: Throwable) {
            Typeface.create("sans-serif", if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    fun createRippleDrawable(
        content: Drawable?,
        accentColor: Int,
        cornerRadiusPx: Float = 0f
    ): Drawable {
        val rippleCol = Color.argb(32, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        val mask: Drawable = if (cornerRadiusPx > 0f) {
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerRadiusPx
                setColor(Color.WHITE)
            }
        } else {
            ColorDrawable(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(rippleCol), content, mask)
    }

    fun dp(context: Context, value: Float): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    fun createSectionHeader(context: Context, title: String, subtitle: String?, p: Palette): View {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 4f), dp(context, 18f), dp(context, 4f), dp(context, 8f))
        }
        container.addView(TextView(context).apply {
            text = title.uppercase()
            textSize = 11.5f
            letterSpacing = 0.08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.accentText)
        })
        if (!subtitle.isNullOrBlank()) {
            container.addView(TextView(context).apply {
                text = subtitle
                textSize = 12f
                setTextColor(p.textSecondary)
                setPadding(0, dp(context, 2f), 0, 0)
            })
        }
        return container
    }

    fun createGroupedCard(context: Context, p: Palette, vararg rows: View): LinearLayout {
        val cardRadius = dp(context, 18f).toFloat()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = true
            clipToPadding = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cardRadius)
                }
            }
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cardRadius
                setColor(p.cardBg)
                setStroke(dp(context, 1f), p.cardBorder)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dp(context, 4f))
            }
        }
        rows.forEachIndexed { idx, row ->
            card.addView(row)
            if (idx < rows.lastIndex) {
                card.addView(createDivider(context, p))
            }
        }
        return card
    }

    private fun createDivider(context: Context, p: Palette): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                maxOf(1, dp(context, 0.75f))
            ).apply {
                marginStart = dp(context, 66f)
                marginEnd = dp(context, 16f)
            }
            setBackgroundColor(p.divider)
        }
    }

    fun createToggleRow(
        context: Context,
        glyph: Glyph,
        title: String,
        subtitle: String,
        initialValue: Boolean,
        p: Palette,
        onToggle: (Boolean) -> Unit
    ): View {
        var current = initialValue
        val sw = PillSwitchView(context, p.accent, p.switchOffTrack).apply {
            checked = initialValue
        }

        val row = createBaseRowContainer(context, clickable = true, p = p)
        row.addView(GlyphBadgeView(context, glyph, p.badgeBg, p.badgeFg))
        row.addView(createTitleSubtitleColumn(context, title, subtitle, p))
        row.addView(sw)

        row.setOnClickListener {
            current = !current
            sw.setCheckedAnimated(current)
            onToggle(current)
        }
        return row
    }

    fun createDropdownRow(
        context: Context,
        glyph: Glyph,
        title: String,
        subtitle: String,
        options: List<Pair<String, String>>,
        selectedKey: String,
        p: Palette,
        onSelected: (String) -> Unit
    ): View {
        var currentKey = selectedKey
        val row = createBaseRowContainer(context, clickable = true, p = p)
        row.addView(GlyphBadgeView(context, glyph, p.badgeBg, p.badgeFg))
        row.addView(createTitleSubtitleColumn(context, title, subtitle, p))

        val pillRadius = dp(context, 12f).toFloat()
        val selectedLabel = options.firstOrNull { it.first == currentKey }?.second ?: options.firstOrNull()?.second.orEmpty()
        val selectorPill = TextView(context).apply {
            text = "$selectedLabel ▾"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(p.accentText)
            setPadding(dp(context, 10f), dp(context, 6f), dp(context, 10f), dp(context, 6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = pillRadius
                setColor(p.badgeBg)
                setStroke(dp(context, 1f), Color.argb(90, Color.red(p.accent), Color.green(p.accent), Color.blue(p.accent)))
            }
        }
        row.addView(selectorPill)

        row.setOnClickListener { anchor ->
            val popupWidth = dp(context, 260f)
            val popupCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(context, 16f).toFloat()
                    setColor(p.cardBg)
                    setStroke(dp(context, 1f), p.cardBorder)
                }
                setPadding(0, dp(context, 6f), 0, dp(context, 6f))
            }
            val listLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val scroll = ScrollView(context).apply {
                isVerticalScrollBarEnabled = true
                addView(listLayout)
            }
            popupCard.addView(scroll, LinearLayout.LayoutParams(popupWidth, dp(context, 320f)))

            val popup = PopupWindow(
                popupCard,
                popupWidth,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                true
            ).apply {
                elevation = dp(context, 10f).toFloat()
                isOutsideTouchable = true
            }

            options.forEachIndexed { idx, (key, label) ->
                val isSel = key == currentKey
                val itemTv = TextView(context).apply {
                    text = if (isSel) "✓  $label" else "    $label"
                    textSize = 14f
                    typeface = if (isSel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(if (isSel) p.accentText else p.textPrimary)
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    minimumHeight = dp(context, 46f)
                    setPadding(dp(context, 14f), dp(context, 10f), dp(context, 14f), dp(context, 10f))
                    background = createRippleDrawable(
                        if (isSel) ColorDrawable(Color.argb(26, Color.red(p.accent), Color.green(p.accent), Color.blue(p.accent))) else null,
                        p.accent,
                        0f
                    )
                    setOnClickListener {
                        currentKey = key
                        selectorPill.text = "$label ▾"
                        popup.dismiss()
                        onSelected(key)
                    }
                }
                listLayout.addView(itemTv)
                if (idx < options.lastIndex) {
                    listLayout.addView(View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxOf(1, dp(context, 0.5f))).apply {
                            marginStart = dp(context, 14f)
                            marginEnd = dp(context, 14f)
                        }
                        setBackgroundColor(p.divider)
                    })
                }
            }

            popup.showAsDropDown(anchor, anchor.width - popupWidth, -dp(context, 4f))
        }
        return row
    }

    fun createActionRow(
        context: Context,
        glyph: Glyph,
        title: String,
        subtitle: String,
        p: Palette,
        trailingText: String? = null,
        trailingPositive: Boolean = false,
        showChevron: Boolean = true,
        onClick: (() -> Unit)? = null
    ): Triple<LinearLayout, TextView, TextView?> {
        val row = createBaseRowContainer(context, clickable = onClick != null, p = p)
        row.addView(GlyphBadgeView(context, glyph, p.badgeBg, p.badgeFg))

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 10f)
            }
        }
        val titleTv = TextView(context).apply {
            text = title
            textSize = 14.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(p.textPrimary)
        }
        val subTv = TextView(context).apply {
            text = subtitle
            textSize = 12f
            setTextColor(p.textSecondary)
            setPadding(0, dp(context, 2f), 0, 0)
        }
        col.addView(titleTv)
        col.addView(subTv)
        row.addView(col)

        var pillTv: TextView? = null
        if (trailingText != null) {
            pillTv = TextView(context).apply {
                text = trailingText
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(context, 10f), dp(context, 5f), dp(context, 10f), dp(context, 5f))
                setTextColor(if (trailingPositive) p.chipPositiveFg else p.chipActionFg)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(context, 12f).toFloat()
                    setColor(if (trailingPositive) p.chipPositiveBg else p.chipActionBg)
                }
            }
            row.addView(pillTv)
        }

        if (showChevron && onClick != null) {
            row.addView(TextView(context).apply {
                text = "›"
                textSize = 20f
                setTextColor(p.textSecondary)
                setPadding(dp(context, 8f), 0, 0, 0)
            })
        }

        if (onClick != null) {
            row.setOnClickListener { onClick() }
        }
        return Triple(row, titleTv, pillTv)
    }

    fun applySystemBarTheme(activity: Activity, p: Palette) {
        activity.window?.let { w ->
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
    }

    fun createStudioTopBar(
        activity: Activity,
        title: String,
        subtitle: String,
        p: Palette
    ): LinearLayout {
        val bar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(activity, 4f), 0, dp(activity, 14f))
        }
        val backBtn = BackBadgeView(activity, p.cardBg, p.cardBorder, p.textPrimary).apply {
            setOnClickListener { activity.finish() }
        }
        bar.addView(backBtn)

        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(activity).apply {
                text = title
                textSize = 20f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(p.textPrimary)
            })
            addView(TextView(activity).apply {
                text = subtitle
                textSize = 12.5f
                setTextColor(p.textSecondary)
                setPadding(0, dp(activity, 2f), 0, 0)
            })
        }
        bar.addView(col)
        return bar
    }

    fun createRadioRow(
        context: Context,
        leadingBadge: View,
        title: String,
        subtitle: String,
        selected: Boolean,
        p: Palette,
        onClick: () -> Unit
    ): Pair<LinearLayout, RadioIndicatorView> {
        val row = createBaseRowContainer(context, clickable = true, p = p)
        row.addView(leadingBadge)
        row.addView(createTitleSubtitleColumn(context, title, subtitle, p))
        val radio = RadioIndicatorView(context, p.accent, p.switchOffTrack).apply {
            isSelectedState = selected
        }
        row.addView(radio)
        row.setOnClickListener { onClick() }
        return row to radio
    }

    fun <T> createSegmentedCard(
        context: Context,
        p: Palette,
        options: List<Pair<String, T>>,
        selectedValue: T,
        onSelect: (T) -> Unit
    ): Pair<LinearLayout, List<TextView>> {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 6f), dp(context, 6f), dp(context, 6f), dp(context, 6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(context, 16f).toFloat()
                setColor(p.cardBg)
                setStroke(dp(context, 1f), p.cardBorder)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dp(context, 4f))
            }
        }

        val itemViews = mutableListOf<TextView>()
        val chipRadius = dp(context, 11f).toFloat()
        fun styleChip(tv: TextView, isSel: Boolean) {
            tv.setTextColor(if (isSel) p.accentText else p.textSecondary)
            tv.typeface = if (isSel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            val baseBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = chipRadius
                if (isSel) {
                    setColor(p.badgeBg)
                    setStroke(dp(context, 1f), Color.argb(90, Color.red(p.accent), Color.green(p.accent), Color.blue(p.accent)))
                } else {
                    setColor(Color.TRANSPARENT)
                }
            }
            tv.background = createRippleDrawable(baseBg, p.accent, chipRadius)
        }

        for ((label, value) in options) {
            val tv = TextView(context).apply {
                text = label
                textSize = 12.5f
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 2
                minimumHeight = dp(context, 44f)
                setPadding(dp(context, 6f), dp(context, 8f), dp(context, 6f), dp(context, 8f))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(context, 2f), 0, dp(context, 2f), 0)
                }
                isClickable = true
                isFocusable = true
                styleChip(this, value == selectedValue)
            }
            itemViews.add(tv)
            card.addView(tv)
        }

        itemViews.forEachIndexed { idx, tv ->
            val value = options[idx].second
            tv.setOnClickListener {
                itemViews.forEachIndexed { j, other -> styleChip(other, j == idx) }
                onSelect(value)
            }
        }
        return card to itemViews
    }

    fun createPrimarySaveButton(activity: Activity, label: String, p: Palette): TextView {
        val btnRadius = dp(activity, 16f).toFloat()
        val btnBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = btnRadius
            setColor(p.accent)
        }
        return TextView(activity).apply {
            text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            minimumHeight = dp(activity, 52f)
            setTextColor(if (p.isDark) Color.parseColor("#0F172A") else Color.WHITE)
            setPadding(dp(activity, 16f), dp(activity, 14f), dp(activity, 16f), dp(activity, 14f))
            background = createRippleDrawable(btnBg, Color.WHITE, btnRadius)
            elevation = dp(activity, 2f).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, dp(activity, 18f), 0, dp(activity, 16f))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { activity.finish() }
        }
    }

    private fun createBaseRowContainer(context: Context, clickable: Boolean, p: Palette? = null): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(context, 56f)
            setPadding(dp(context, 16f), dp(context, 13f), dp(context, 16f), dp(context, 13f))
            isClickable = clickable
            isFocusable = clickable
            if (clickable && p != null) {
                background = createRippleDrawable(null, p.accent, 0f)
            }
        }
    }

    private fun createTitleSubtitleColumn(
        context: Context,
        title: String,
        subtitle: String,
        p: Palette
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 12f)
            }
            addView(TextView(context).apply {
                text = title
                textSize = 14.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(p.textPrimary)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(context).apply {
                text = subtitle
                textSize = 12f
                setTextColor(p.textSecondary)
                setPadding(0, dp(context, 2f), 0, 0)
            })
        }
    }

    /**
     * Shared 3D glassmorphic/ceramic orb backdrop renderer with cushion shadow,
     * convex dome gradient, specular catchlight arc, and frosted inner rim.
     */
    fun drawPremium3dOrbBackdrop(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        baseColor: Int,
        accentColor: Int,
        isDark: Boolean
    ) {
        val d = radius / 18f
        val orbR = radius - 1.5f * d
        if (orbR <= 2f) return

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(if (isDark) 82 else 28, 15, 23, 42)
        }
        canvas.drawCircle(cx, cy + 1.3f * d, orbR, shadowPaint)

        val topColor = if (isDark) {
            Color.rgb(
                minOf(255, Color.red(baseColor) + 22),
                minOf(255, Color.green(baseColor) + 28),
                minOf(255, Color.blue(baseColor) + 40)
            )
        } else {
            Color.WHITE
        }
        val botColor = if (isDark) {
            Color.rgb(
                (Color.red(baseColor) * 0.72f).toInt(),
                (Color.green(baseColor) * 0.76f).toInt(),
                (Color.blue(baseColor) * 0.84f).toInt()
            )
        } else {
            Color.rgb(
                (Color.red(baseColor) * 0.91f).toInt(),
                (Color.green(baseColor) * 0.94f).toInt(),
                minOf(255, (Color.blue(baseColor) * 0.98f).toInt())
            )
        }

        val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx, cy - orbR, cx, cy + orbR,
                intArrayOf(topColor, baseColor, botColor),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, orbR, domePaint)

        // Top glossy specular dome sheen
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy - orbR * 0.42f, orbR * 0.95f,
                Color.argb(if (isDark) 52 else 170, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, orbR, sheenPaint)

        // Subtle inner rim + crisp jewel outer edge
        val innerRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.0f * d
            color = Color.argb(if (isDark) 48 else 210, 255, 255, 255)
        }
        canvas.drawCircle(cx, cy, orbR - 0.8f * d, innerRim)

        val outerRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.75f * d
            color = Color.argb(if (isDark) 42 else 28, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        }
        canvas.drawCircle(cx, cy, orbR, outerRim)
    }

    /**
     * Uniform 38dp 3D sculpted multicolored jewel badge with dimensional gradients.
     */
    class GlyphBadgeView(
        context: Context,
        private val glyph: Glyph,
        private var bgColor: Int,
        private var fgColor: Int
    ) : View(context) {

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val accentDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val rainbowStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val shadowStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val shadowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val shadowLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        private var lastW = -1
        private var lastH = -1
        private var resolvedOrbBase = bgColor
        private var resolvedAccent = fgColor

        fun updateColors(bg: Int, fg: Int) {
            bgColor = bg
            fgColor = fg
            lastW = -1
            lastH = -1
            invalidate()
        }

        init {
            val size = dp(context, 38f)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = dp(context, 12f)
            }
        }

        private fun isDarkBg(): Boolean {
            val lum = (0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor) + 0.114 * Color.blue(bgColor))
            return lum < 128.0
        }

        private data class BlueSpec(
            val orbLight: Int,
            val orbDark: Int,
            val topLight: Int,
            val midLight: Int,
            val botLight: Int,
            val topDark: Int,
            val midDark: Int,
            val botDark: Int
        )

        private fun subtleBlueSpec(): BlueSpec {
            // Unified #A3D1FF subtle light bluish 3D ceramic palette with crisp contrast over #F2F7FF orb
            return BlueSpec(
                orbLight = Color.parseColor("#F2F7FF"),
                orbDark = Color.parseColor("#142238"),
                topLight = Color.parseColor("#A8D4FF"),
                midLight = Color.parseColor("#8AC3FA"),
                botLight = Color.parseColor("#5B9FED"),
                topDark = Color.parseColor("#C2E0FF"),
                midDark = Color.parseColor("#A3D1FF"),
                botDark = Color.parseColor("#7BB8F7")
            )
        }

        private fun refreshShaders(w: Float, h: Float) {
            val dark = isDarkBg()
            val spec = subtleBlueSpec()
            resolvedOrbBase = if (dark) spec.orbDark else spec.orbLight
            val startCol = if (dark) spec.topDark else spec.topLight
            val midCol = if (dark) spec.midDark else spec.midLight
            val endCol = if (dark) spec.botDark else spec.botLight
            resolvedAccent = Color.parseColor("#A3D1FF")

            // Subtle diagonal 3-stop #A3D1FF gradient for 3D sculptural depth
            val grad = LinearGradient(
                w * 0.18f, h * 0.18f, w * 0.82f, h * 0.82f,
                intArrayOf(startCol, midCol, endCol),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
            strokePaint.shader = grad
            fillPaint.shader = grad
            labelPaint.shader = grad

            rainbowStrokePaint.shader = SweepGradient(
                w / 2f,
                h / 2f,
                if (dark) {
                    intArrayOf(
                        Color.parseColor("#C2E0FF"),
                        Color.parseColor("#A3D1FF"),
                        Color.parseColor("#7BB8F7"),
                        Color.parseColor("#94C7FA"),
                        Color.parseColor("#C2E0FF")
                    )
                } else {
                    intArrayOf(
                        Color.parseColor("#B8DCFF"),
                        Color.parseColor("#A3D1FF"),
                        Color.parseColor("#7BB8F7"),
                        Color.parseColor("#8FC4FA"),
                        Color.parseColor("#B8DCFF")
                    )
                },
                null
            )

            val shColor = Color.argb(if (dark) 88 else 36, 40, 82, 138)
            shadowStrokePaint.color = shColor
            shadowFillPaint.color = shColor
            shadowLabelPaint.color = shColor
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f
            val d = r / 19f
            val dark = isDarkBg()

            if ((width != lastW || height != lastH) && width > 0 && height > 0) {
                refreshShaders(width.toFloat(), height.toFloat())
                lastW = width
                lastH = height
            }

            drawPremium3dOrbBackdrop(canvas, cx, cy, r, resolvedOrbBase, resolvedAccent, dark)

            strokePaint.strokeWidth = 1.95f * d
            rainbowStrokePaint.strokeWidth = 2.15f * d
            shadowStrokePaint.strokeWidth = 1.95f * d

            // Draw micro-embossed contact shadow first, then multicolored 3D foreground glyph
            canvas.save()
            canvas.translate(0f, 0.85f * d)
            drawGlyphGeometry(canvas, cx, cy, d, shadowStrokePaint, shadowFillPaint, shadowLabelPaint, isShadow = true)
            canvas.restore()

            drawGlyphGeometry(canvas, cx, cy, d, strokePaint, fillPaint, labelPaint, isShadow = false)
        }

        private fun drawGlyphGeometry(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            d: Float,
            sPaint: Paint,
            fPaint: Paint,
            tPaint: Paint,
            isShadow: Boolean
        ) {
            when (glyph) {
                Glyph.ENABLE_CHECK -> {
                    val path = Path().apply {
                        moveTo(cx - 5.5f * d, cy + 0.2f * d)
                        lineTo(cx - 1.5f * d, cy + 4.2f * d)
                        lineTo(cx + 6.0f * d, cy - 4.0f * d)
                    }
                    canvas.drawPath(path, sPaint)
                }
                Glyph.KEYBOARD_PICKER -> {
                    canvas.drawRoundRect(
                        RectF(cx - 8f * d, cy - 5.5f * d, cx + 8f * d, cy + 5.5f * d),
                        2.2f * d, 2.2f * d, sPaint
                    )
                    for (kx in listOf(-4.5f, -1.5f, 1.5f, 4.5f)) {
                        canvas.drawCircle(cx + kx * d, cy - 1.8f * d, 0.95f * d, fPaint)
                    }
                    canvas.drawLine(cx - 4f * d, cy + 2.3f * d, cx + 4f * d, cy + 2.3f * d, sPaint)
                }
                Glyph.DARK_THEME -> {
                    val moon = Path().apply {
                        addArc(RectF(cx - 6f * d, cy - 6f * d, cx + 6f * d, cy + 6f * d), -60f, 240f)
                        arcTo(RectF(cx - 1.5f * d, cy - 6.5f * d, cx + 7.5f * d, cy + 2.5f * d), 145f, -145f)
                        close()
                    }
                    canvas.drawPath(moon, fPaint)
                }
                Glyph.SEARCH -> {
                    canvas.drawCircle(cx - 1.5f * d, cy - 1.5f * d, 5.2f * d, sPaint)
                    canvas.drawLine(cx + 2.2f * d, cy + 2.2f * d, cx + 6.5f * d, cy + 6.5f * d, sPaint)
                }
                Glyph.PALETTE -> {
                    canvas.drawCircle(cx, cy, 7.2f * d, if (isShadow) sPaint else rainbowStrokePaint)
                    val dark = isDarkBg()
                    val dotColors = if (dark) {
                        intArrayOf(
                            Color.parseColor("#CCE6FF"),
                            Color.parseColor("#B5DAFF"),
                            Color.parseColor("#A3D1FF"),
                            Color.parseColor("#7BB8F7")
                        )
                    } else {
                        intArrayOf(
                            Color.parseColor("#B8DCFF"),
                            Color.parseColor("#A3D1FF"),
                            Color.parseColor("#8EC4FA"),
                            Color.parseColor("#7BB8F7")
                        )
                    }
                    val coords = arrayOf(-2.8f to -2.2f, 2.6f to -2.0f, -2.2f to 2.4f, 2.5f to 2.2f)
                    val radii = floatArrayOf(1.45f, 1.45f, 1.45f, 1.85f)
                    for (i in 0..3) {
                        val p = if (isShadow) {
                            fPaint
                        } else {
                            accentDotPaint.apply { color = dotColors[i] }
                        }
                        canvas.drawCircle(cx + coords[i].first * d, cy + coords[i].second * d, radii[i] * d, p)
                    }
                }
                Glyph.SPARKLE, Glyph.RIPPLE -> {
                    canvas.drawCircle(cx, cy, 2.4f * d, fPaint)
                    canvas.drawCircle(cx, cy, 5.6f * d, sPaint)
                    canvas.drawCircle(cx, cy, 8.6f * d, Paint(sPaint).apply { alpha = (sPaint.alpha * 0.45f).toInt() })
                }
                Glyph.LAYOUT_GRID -> {
                    canvas.drawRoundRect(RectF(cx - 7f * d, cy - 7f * d, cx - 1f * d, cy - 1f * d), 1.6f * d, 1.6f * d, sPaint)
                    val tileAccent = Color.parseColor("#A3D1FF")
                    val topRightPaint = if (isShadow) fPaint else accentDotPaint.apply { color = tileAccent }
                    canvas.drawRoundRect(RectF(cx + 1f * d, cy - 7f * d, cx + 7f * d, cy - 1f * d), 1.6f * d, 1.6f * d, topRightPaint)
                    canvas.drawRoundRect(RectF(cx - 7f * d, cy + 1f * d, cx - 1f * d, cy + 7f * d), 1.6f * d, 1.6f * d, sPaint)
                    canvas.drawRoundRect(RectF(cx + 1f * d, cy + 1f * d, cx + 7f * d, cy + 7f * d), 1.6f * d, 1.6f * d, sPaint)
                }
                Glyph.SOUND_WAVE -> {
                    val body = Path().apply {
                        moveTo(cx - 6.5f * d, cy - 2.2f * d)
                        lineTo(cx - 3.5f * d, cy - 2.2f * d)
                        lineTo(cx + 0.5f * d, cy - 5.8f * d)
                        lineTo(cx + 0.5f * d, cy + 5.8f * d)
                        lineTo(cx - 3.5f * d, cy + 2.2f * d)
                        lineTo(cx - 6.5f * d, cy + 2.2f * d)
                        close()
                    }
                    canvas.drawPath(body, fPaint)
                    canvas.drawArc(RectF(cx + 1f * d, cy - 4.2f * d, cx + 6f * d, cy + 4.2f * d), -55f, 110f, false, sPaint)
                }
                Glyph.RGB_BORDER -> {
                    canvas.drawRoundRect(RectF(cx - 6.8f * d, cy - 5.8f * d, cx + 6.8f * d, cy + 5.8f * d), 3f * d, 3f * d, if (isShadow) sPaint else rainbowStrokePaint)
                    canvas.drawLine(cx - 2.5f * d, cy, cx + 2.5f * d, cy, sPaint)
                }
                Glyph.KEY_BOUNCE -> {
                    canvas.drawRoundRect(RectF(cx - 5f * d, cy - 7f * d, cx + 5f * d, cy + 0.5f * d), 2.5f * d, 2.5f * d, fPaint)
                    canvas.drawRoundRect(RectF(cx - 6.5f * d, cy + 3f * d, cx + 6.5f * d, cy + 7.2f * d), 2f * d, 2f * d, sPaint)
                }
                Glyph.AUTO_CORRECT -> {
                    val p = Path().apply {
                        moveTo(cx - 6f * d, cy + 5f * d)
                        lineTo(cx + 3f * d, cy - 4f * d)
                    }
                    canvas.drawPath(p, sPaint)
                    val sparkAccent = Color.parseColor("#A3D1FF")
                    val spark = if (isShadow) sPaint else accentDotPaint.apply { color = sparkAccent; style = Paint.Style.STROKE; strokeWidth = sPaint.strokeWidth; strokeCap = Paint.Cap.ROUND }
                    canvas.drawLine(cx + 3.5f * d, cy - 7f * d, cx + 3.5f * d, cy - 3.5f * d, spark)
                    canvas.drawLine(cx + 1.8f * d, cy - 5.2f * d, cx + 5.2f * d, cy - 5.2f * d, spark)
                    accentDotPaint.style = Paint.Style.FILL
                }
                Glyph.SUGGESTIONS -> {
                    canvas.drawRoundRect(RectF(cx - 8f * d, cy - 3.2f * d, cx - 2.8f * d, cy + 3.2f * d), 2f * d, 2f * d, sPaint)
                    canvas.drawRoundRect(RectF(cx - 1.5f * d, cy - 3.2f * d, cx + 3.5f * d, cy + 3.2f * d), 2f * d, 2f * d, fPaint)
                    canvas.drawRoundRect(RectF(cx + 4.8f * d, cy - 3.2f * d, cx + 8f * d, cy + 3.2f * d), 1.5f * d, 1.5f * d, sPaint)
                }
                Glyph.KEY_HINTS -> {
                    tPaint.textSize = 10.5f * d
                    canvas.drawText("1A", cx, cy + 3.6f * d, tPaint)
                }
                Glyph.DOUBLE_SPACE -> {
                    canvas.drawLine(cx - 6f * d, cy + 3f * d, cx + 6f * d, cy + 3f * d, sPaint)
                    canvas.drawCircle(cx, cy - 2f * d, 2.0f * d, fPaint)
                }
                Glyph.CALIBRATE -> {
                    canvas.drawCircle(cx, cy, 6.8f * d, sPaint)
                    val bullAccent = Color.parseColor("#A3D1FF")
                    val bullsEye = if (isShadow) fPaint else accentDotPaint.apply { color = bullAccent }
                    canvas.drawCircle(cx, cy, 2.6f * d, bullsEye)
                }
                Glyph.SWIPE_UP -> drawArrow(canvas, cx, cy, d, 0f, sPaint)
                Glyph.SWIPE_DOWN -> drawArrow(canvas, cx, cy, d, 180f, sPaint)
                Glyph.SWIPE_LEFT -> drawArrow(canvas, cx, cy, d, -90f, sPaint)
                Glyph.SWIPE_RIGHT -> drawArrow(canvas, cx, cy, d, 90f, sPaint)
                Glyph.VOICE_MIC -> {
                    val micBody = RectF(cx - 2.9f * d, cy - 7.5f * d, cx + 2.9f * d, cy + 0.5f * d)
                    canvas.drawRoundRect(micBody, 2.9f * d, 2.9f * d, fPaint)
                    canvas.drawArc(RectF(cx - 5.2f * d, cy - 4.2f * d, cx + 5.2f * d, cy + 3.2f * d), 0f, 180f, false, sPaint)
                    canvas.drawLine(cx, cy + 3.2f * d, cx, cy + 6.8f * d, sPaint)
                    canvas.drawLine(cx - 3f * d, cy + 6.8f * d, cx + 3f * d, cy + 6.8f * d, sPaint)
                }
                Glyph.VERBATIM -> {
                    canvas.drawLine(cx - 6f * d, cy - 4f * d, cx + 6f * d, cy - 4f * d, sPaint)
                    canvas.drawLine(cx - 6f * d, cy, cx + 6f * d, cy, sPaint)
                    canvas.drawLine(cx - 6f * d, cy + 4f * d, cx + 2.5f * d, cy + 4f * d, sPaint)
                }
                Glyph.PUNCTUATION -> {
                    tPaint.textSize = 12f * d
                    canvas.drawText(".?!", cx, cy + 4.2f * d, tPaint)
                }
                Glyph.CLIPBOARD -> {
                    canvas.drawRoundRect(RectF(cx - 5.5f * d, cy - 5.5f * d, cx + 5.5f * d, cy + 7f * d), 2f * d, 2f * d, sPaint)
                    canvas.drawRoundRect(RectF(cx - 2.8f * d, cy - 7.5f * d, cx + 2.8f * d, cy - 4.2f * d), 1.4f * d, 1.4f * d, fPaint)
                }
                Glyph.TIMER -> {
                    canvas.drawCircle(cx, cy + 0.6f * d, 6.2f * d, sPaint)
                    canvas.drawLine(cx, cy + 0.6f * d, cx, cy - 3.2f * d, sPaint)
                    canvas.drawLine(cx, cy + 0.6f * d, cx + 3.2f * d, cy + 2.2f * d, sPaint)
                }
                Glyph.UNDO -> {
                    canvas.drawArc(RectF(cx - 5.5f * d, cy - 3.5f * d, cx + 5.5f * d, cy + 6.5f * d), -145f, 235f, false, sPaint)
                    val head = Path().apply {
                        moveTo(cx - 6.5f * d, cy - 4.8f * d)
                        lineTo(cx - 5.5f * d, cy - 0.8f * d)
                        lineTo(cx - 1.8f * d, cy - 2.2f * d)
                    }
                    canvas.drawPath(head, sPaint)
                }
                Glyph.CASE_CYCLE -> {
                    tPaint.textSize = 11.5f * d
                    canvas.drawText("Aa", cx, cy + 4f * d, tPaint)
                }
                Glyph.PRIVACY_SHIELD -> {
                    val shield = Path().apply {
                        moveTo(cx, cy - 7.5f * d)
                        lineTo(cx + 6.2f * d, cy - 4.8f * d)
                        lineTo(cx + 6.2f * d, cy + 0.8f * d)
                        quadTo(cx + 5.5f * d, cy + 5.5f * d, cx, cy + 7.8f * d)
                        quadTo(cx - 5.5f * d, cy + 5.5f * d, cx - 6.2f * d, cy + 0.8f * d)
                        lineTo(cx - 6.2f * d, cy - 4.8f * d)
                        close()
                    }
                    canvas.drawPath(shield, sPaint)
                    val chk = Path().apply {
                        moveTo(cx - 2.6f * d, cy + 0.2f * d)
                        lineTo(cx - 0.5f * d, cy + 2.4f * d)
                        lineTo(cx + 3.2f * d, cy - 2.0f * d)
                    }
                    canvas.drawPath(chk, sPaint)
                }
                Glyph.TRANSLATE -> {
                    canvas.drawRoundRect(RectF(cx - 7.2f * d, cy - 5.2f * d, cx + 1.2f * d, cy + 3.2f * d), 1.8f * d, 1.8f * d, sPaint)
                    tPaint.textSize = 7.4f * d
                    canvas.drawText("A", cx - 3.0f * d, cy + 1.4f * d, tPaint)
                    canvas.drawRoundRect(RectF(cx - 1.2f * d, cy - 3.2f * d, cx + 7.2f * d, cy + 5.2f * d), 1.8f * d, 1.8f * d, fPaint)
                }
                Glyph.LANGUAGE -> {
                    // Universal globe icon with meridian & latitude lines
                    val rGlobe = 7.0f * d
                    canvas.drawCircle(cx, cy, rGlobe, sPaint)
                    canvas.drawOval(RectF(cx - 3.4f * d, cy - rGlobe, cx + 3.4f * d, cy + rGlobe), sPaint)
                    canvas.drawLine(cx - rGlobe + 0.6f * d, cy - 2.3f * d, cx + rGlobe - 0.6f * d, cy - 2.3f * d, sPaint)
                    canvas.drawLine(cx - rGlobe + 0.6f * d, cy + 2.3f * d, cx + rGlobe - 0.6f * d, cy + 2.3f * d, sPaint)
                }
            }
        }

        private fun drawArrow(canvas: Canvas, cx: Float, cy: Float, d: Float, degrees: Float, paint: Paint) {
            canvas.save()
            canvas.rotate(degrees, cx, cy)
            canvas.drawLine(cx, cy + 5.8f * d, cx, cy - 5.8f * d, paint)
            canvas.drawLine(cx - 4.2f * d, cy - 1.6f * d, cx, cy - 5.8f * d, paint)
            canvas.drawLine(cx + 4.2f * d, cy - 1.6f * d, cx, cy - 5.8f * d, paint)
            canvas.restore()
        }
    }

    /**
     * Smooth pill toggle switch with consistent ON/OFF colors and crisp circular thumb.
     */
    class PillSwitchView(
        context: Context,
        private val activeColor: Int,
        private val inactiveColor: Int
    ) : View(context) {

        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        private val thumbShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(38, 0, 0, 0)
        }

        var checked: Boolean = false
            set(value) {
                field = value
                thumbProgress = if (value) 1f else 0f
                invalidate()
            }

        private var thumbProgress: Float = 0f
        private var animator: ValueAnimator? = null

        init {
            layoutParams = LinearLayout.LayoutParams(dp(context, 46f), dp(context, 26f))
        }

        fun setCheckedAnimated(next: Boolean) {
            val target = if (next) 1f else 0f
            animator?.cancel()
            animator = ValueAnimator.ofFloat(thumbProgress, target).apply {
                duration = 160L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    thumbProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val r = h / 2f
            trackPaint.color = blendColor(inactiveColor, activeColor, thumbProgress)
            canvas.drawRoundRect(RectF(0f, 0f, w, h), r, r, trackPaint)

            val pad = h * 0.13f
            val thumbR = (h - pad * 2f) / 2f
            val minX = pad + thumbR
            val maxX = w - pad - thumbR
            val tx = minX + (maxX - minX) * thumbProgress
            val ty = h / 2f

            canvas.drawCircle(tx, ty + (h * 0.04f), thumbR, thumbShadowPaint)
            canvas.drawCircle(tx, ty, thumbR, thumbPaint)
        }

        private fun blendColor(c0: Int, c1: Int, t: Float): Int {
            val r = (Color.red(c0) + (Color.red(c1) - Color.red(c0)) * t).toInt()
            val g = (Color.green(c0) + (Color.green(c1) - Color.green(c0)) * t).toInt()
            val b = (Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * t).toInt()
            return Color.rgb(r, g, b)
        }
    }

    class BackBadgeView(
        context: Context,
        private val bgColor: Int,
        private val borderColor: Int,
        private val fgColor: Int
    ) : View(context) {

        private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = fgColor
        }

        init {
            val size = dp(context, 42f)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = dp(context, 12f)
            }
            contentDescription = "Back"
            isClickable = true
            isFocusable = true
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f
            val d = r / 19f
            val dark = (0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor) + 0.114 * Color.blue(bgColor)) < 128.0
            drawPremium3dOrbBackdrop(canvas, cx, cy, r, bgColor, borderColor, dark)
            arrowPaint.strokeWidth = 2.0f * d
            canvas.drawLine(cx + 5f * d, cy, cx - 5f * d, cy, arrowPaint)
            canvas.drawLine(cx - 0.8f * d, cy - 4.4f * d, cx - 5f * d, cy, arrowPaint)
            canvas.drawLine(cx - 0.8f * d, cy + 4.4f * d, cx - 5f * d, cy, arrowPaint)
        }
    }

    class RadioIndicatorView(
        context: Context,
        private val activeColor: Int,
        private val inactiveStroke: Int
    ) : View(context) {

        private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }

        var isSelectedState: Boolean = false
            set(value) {
                field = value
                invalidate()
            }

        init {
            val size = dp(context, 22f)
            layoutParams = LinearLayout.LayoutParams(size, size)
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val d = minOf(width, height) / 22f
            if (isSelectedState) {
                outerPaint.style = Paint.Style.FILL
                outerPaint.color = activeColor
                canvas.drawCircle(cx, cy, 10f * d, outerPaint)
                canvas.drawCircle(cx, cy, 4f * d, dotPaint)
            } else {
                outerPaint.style = Paint.Style.STROKE
                outerPaint.strokeWidth = 1.7f * d
                outerPaint.color = inactiveStroke
                canvas.drawCircle(cx, cy, 9f * d, outerPaint)
            }
        }
    }
}
