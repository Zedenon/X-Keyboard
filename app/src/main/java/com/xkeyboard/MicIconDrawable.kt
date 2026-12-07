package com.xkeyboard

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Shared custom 3D-shaded capsule microphone orb drawable used in both the
 * suggestion strip and Settings so voice controls stay visually consistent.
 */
class MicIconDrawable(
    private val accentColor: Int,
    private val isDark: Boolean
) : Drawable() {

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val capsulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val gleamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cradlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = b.left + w / 2f
        val cy = b.top + h / 2f
        val scale = minOf(w, h) / 27f

        val orbR = 13.5f * scale
        shadowPaint.color = Color.argb(if (isDark) 85 else 34, 0, 0, 0)
        canvas.drawCircle(cx, cy + 1.2f * scale, orbR, shadowPaint)

        val topOrbColor = if (isDark) Color.parseColor("#334155") else Color.WHITE
        val botOrbColor = if (isDark) Color.parseColor("#1E293B") else Color.parseColor("#E2E8F0")
        bgPaint.shader = LinearGradient(cx, cy - orbR, cx, cy + orbR, topOrbColor, botOrbColor, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, orbR, bgPaint)

        rimPaint.strokeWidth = maxOf(1f, 1f * scale)
        rimPaint.color = Color.argb(
            if (isDark) 65 else 90,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        canvas.drawCircle(cx, cy, orbR - 0.5f * scale, rimPaint)

        val capW = 3.2f * scale
        val capTop = cy - 7.8f * scale
        val capBot = cy + 0.8f * scale
        val lightCap = Color.argb(
            255,
            minOf(255, Color.red(accentColor) + 70),
            minOf(255, Color.green(accentColor) + 70),
            minOf(255, Color.blue(accentColor) + 55)
        )
        val darkCap = Color.argb(
            255,
            (Color.red(accentColor) * 0.65f).toInt(),
            (Color.green(accentColor) * 0.65f).toInt(),
            (Color.blue(accentColor) * 0.72f).toInt()
        )
        capsulePaint.shader = LinearGradient(cx - capW, capTop, cx + capW, capBot, lightCap, darkCap, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(RectF(cx - capW, capTop, cx + capW, capBot), capW, capW, capsulePaint)

        gleamPaint.color = Color.argb(125, 255, 255, 255)
        canvas.drawRoundRect(
            RectF(cx - 1.6f * scale, capTop + 1.6f * scale, cx - 0.5f * scale, capBot - 2.2f * scale),
            0.6f * scale,
            0.6f * scale,
            gleamPaint
        )

        cradlePaint.strokeWidth = maxOf(1.2f, 1.8f * scale)
        cradlePaint.color = accentColor
        val arcR = 5.4f * scale
        val arcRect = RectF(cx - arcR, cy - 4.4f * scale, cx + arcR, cy + 3.4f * scale)
        canvas.drawArc(arcRect, 0f, 180f, false, cradlePaint)

        val stemTop = cy + 3.4f * scale
        val baseY = cy + 6.8f * scale
        canvas.drawLine(cx, stemTop, cx, baseY, cradlePaint)
        canvas.drawLine(cx - 3.2f * scale, baseY, cx + 3.2f * scale, baseY, cradlePaint)
    }

    override fun setAlpha(alpha: Int) {
        shadowPaint.alpha = alpha
        bgPaint.alpha = alpha
        rimPaint.alpha = alpha
        capsulePaint.alpha = alpha
        gleamPaint.alpha = alpha
        cradlePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bgPaint.colorFilter = colorFilter
        capsulePaint.colorFilter = colorFilter
        cradlePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
