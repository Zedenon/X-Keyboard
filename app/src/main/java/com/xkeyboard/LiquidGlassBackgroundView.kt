package com.xkeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View

class LiquidGlassBackgroundView(context: Context) : View(context) {

    private var baseColor: Int = Color.parseColor("#EBF1F6")
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val clipPath = Path()
    private val borderPath = Path()

    init {
        // Android 12+ (OnePlus 13R Android 14) Native GPU Blur RenderEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                setRenderEffect(RenderEffect.createBlurEffect(16f, 16f, Shader.TileMode.CLAMP))
            } catch (e: Throwable) {
                // Fallback to hardware accelerated glass canvas
            }
        }
    }

    fun setThemeColor(color: Int, isDark: Boolean) {
        // 100% solid base color matching theme.keyboardBgColor: guarantees seamless blending with bottom nav bar
        baseColor = color
        invalidate()
    }

    fun setEffectsEnabled(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                if (enabled) {
                    setRenderEffect(RenderEffect.createBlurEffect(16f, 16f, Shader.TileMode.CLAMP))
                } else {
                    setRenderEffect(null)
                }
            } catch (e: Throwable) {
                // Ignore fallback
            }
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updatePaths(w.toFloat(), h.toFloat())
    }

    private var cachedSheenShader: LinearGradient? = null
    private var cachedStrokeWidth: Float = 0f

    private fun updatePaths(w: Float, h: Float) {
        if (w <= 0f || h <= 0f) return
        clipPath.reset()
        clipPath.addRect(RectF(0f, 0f, w, h), Path.Direction.CW)

        borderPath.reset()
        borderPath.moveTo(0f, 0f)
        borderPath.lineTo(w, 0f)

        val topSheen = Color.argb(60, 255, 255, 255)
        val bottomSheen = Color.argb(6, 255, 255, 255)
        cachedSheenShader = LinearGradient(
            0f, 0f, w, h,
            topSheen, bottomSheen,
            Shader.TileMode.CLAMP
        )
        sheenPaint.shader = cachedSheenShader
        cachedStrokeWidth = 2.2f * resources.displayMetrics.density
        borderPaint.strokeWidth = cachedStrokeWidth
        borderPaint.color = Color.argb(90, 255, 255, 255)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Solid Base Acrylic Layer (blends seamlessly with system bottom navigation bar)
        basePaint.color = baseColor
        canvas.drawRect(0f, 0f, w, h, basePaint)

        // 2. Pre-cached Liquid Glass Specular Gradient Sheen (zero allocation in onDraw)
        canvas.drawRect(0f, 0f, w, h, sheenPaint)

        // 3. Crisp Frosted Curvy Top Perimeter Specular Border
        canvas.drawPath(borderPath, borderPaint)

        canvas.restore()
    }
}
