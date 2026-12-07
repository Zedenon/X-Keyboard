package com.xkeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.util.AttributeSet
import android.view.View

/**
 * NeonGlassTitleView
 * Renders the "X Keyboard" wordmark at the top of Settings matching the app logo's
 * geometric split-slash "X" glyph and bold extended sans-serif logotype in the unified brand color.
 */
class NeonGlassTitleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val wordText = "Keyboard"
    private var brandTypeface: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private var brandColor: Int = Color.parseColor("#4A90E2")

    private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.LEFT
        letterSpacing = -0.01f
    }
    private val textBounds = Rect()
    private val xPathMain = Path()
    private val xPathTopLeft = Path()
    private val xPathBotRight = Path()

    init {
        brandTypeface = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Typeface.Builder(context.assets, "fonts/LogoTitleFont.ttf")
                    .setFontVariationSettings("'wght' 740, 'wdth' 112")
                    .build() ?: Typeface.create("sans-serif", Typeface.BOLD)
            } else {
                Typeface.create(
                    Typeface.createFromAsset(context.assets, "fonts/LogoTitleFont.ttf"),
                    Typeface.BOLD
                )
            }
        } catch (_: Throwable) {
            Typeface.create("sans-serif", Typeface.BOLD)
        }
        textPaint.typeface = brandTypeface
        textPaint.color = brandColor
        logoPaint.color = brandColor
    }

    fun setBrandColor(color: Int) {
        if (brandColor != color) {
            brandColor = color
            textPaint.color = color
            logoPaint.color = color
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density
        val desiredHeight = (48 * density).toInt()
        val defaultWidth = (320 * density).toInt()
        val w = resolveSize(defaultWidth, widthMeasureSpec)
        val h = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val density = resources.displayMetrics.density
        textPaint.textSize = 26.5f * density
        textPaint.color = brandColor
        logoPaint.color = brandColor
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        textPaint.getTextBounds("K", 0, 1, textBounds)
        val capH = textBounds.height().toFloat().coerceAtLeast(18f * density)
        val fm = textPaint.fontMetrics
        val baselineY = (height - fm.bottom - fm.top) / 2f
        val capTop = baselineY - capH

        val logoW = capH * 1.06f
        val gap = 7f * density
        val wordW = textPaint.measureText(wordText)
        val totalW = logoW + gap + wordW
        val startX = (width - totalW) / 2f

        drawLogoX(canvas, startX, capTop, logoW, capH)
        canvas.drawText(wordText, startX + logoW + gap, baselineY, textPaint)
    }

    /**
     * Draws the geometric split-diagonal "X" matching ic_launcher / x_logo.png in solid brandColor.
     */
    private fun drawLogoX(canvas: Canvas, left: Float, top: Float, w: Float, h: Float) {
        val r = w * 0.062f
        logoPaint.pathEffect = android.graphics.CornerPathEffect(r)

        // Main / diagonal (bottom-left to top-right)
        xPathMain.reset()
        xPathMain.moveTo(left + w * 0.68f, top + r * 0.3f)
        xPathMain.lineTo(left + w - r * 0.3f, top)
        xPathMain.lineTo(left + w * 0.32f, top + h - r * 0.3f)
        xPathMain.lineTo(left + r * 0.3f, top + h)
        xPathMain.close()

        // Top-left split arm with rounded inner tip
        xPathTopLeft.reset()
        xPathTopLeft.moveTo(left + r * 0.3f, top)
        xPathTopLeft.lineTo(left + w * 0.28f, top)
        xPathTopLeft.lineTo(left + w * 0.44f, top + h * 0.22f)
        xPathTopLeft.quadTo(left + w * 0.47f, top + h * 0.30f, left + w * 0.39f, top + h * 0.37f)
        xPathTopLeft.quadTo(left + w * 0.31f, top + h * 0.41f, left + w * 0.23f, top + h * 0.33f)
        xPathTopLeft.close()

        // Bottom-right split arm with rounded inner tip
        xPathBotRight.reset()
        xPathBotRight.moveTo(left + w - r * 0.3f, top + h)
        xPathBotRight.lineTo(left + w * 0.72f, top + h)
        xPathBotRight.lineTo(left + w * 0.56f, top + h * 0.78f)
        xPathBotRight.quadTo(left + w * 0.53f, top + h * 0.70f, left + w * 0.61f, top + h * 0.63f)
        xPathBotRight.quadTo(left + w * 0.69f, top + h * 0.59f, left + w * 0.77f, top + h * 0.67f)
        xPathBotRight.close()

        canvas.drawPath(xPathMain, logoPaint)
        canvas.drawPath(xPathTopLeft, logoPaint)
        canvas.drawPath(xPathBotRight, logoPaint)
    }
}
