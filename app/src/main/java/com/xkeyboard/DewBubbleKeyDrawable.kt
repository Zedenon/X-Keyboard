package com.xkeyboard

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Shared 3D Dew & Fog Belka Pill keycap drawable used by both the live keyboard
 * and Style Studio preview. Renders a soft cushion shadow, translucent misty dome
 * body, top dew specular crescent, lower caustic bounce sheen, and dynamic stroke.
 */
class DewBubbleKeyDrawable(
    private var faceColor: Int,
    private var borderColor: Int,
    private var borderWidthPx: Float,
    private var cornerRadiusPx: Float,
    private val isDarkTheme: Boolean,
    private val density: Float
) : Drawable() {

    private val rect = RectF()
    private val shadowRect = RectF()
    private val innerRimRect = RectF()
    private val glintRect = RectF()
    private val causticRect = RectF()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fogPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val causticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var shadersDirty = true
    private var lastW = -1f
    private var lastH = -1f

    fun updateAppearance(newFaceColor: Int, newBorderColor: Int, newBorderWidthPx: Float) {
        if (faceColor != newFaceColor || borderColor != newBorderColor || borderWidthPx != newBorderWidthPx) {
            faceColor = newFaceColor
            borderColor = newBorderColor
            borderWidthPx = newBorderWidthPx
            shadersDirty = true
            invalidateSelf()
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        shadersDirty = true
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 2f || h <= 2f) return

        val padX = borderWidthPx * 0.5f + 0.5f * density
        val topPad = borderWidthPx * 0.5f + 0.5f * density
        val botShadowPad = 2.0f * density
        rect.set(b.left + padX, b.top + topPad, b.right - padX, b.bottom - botShadowPad)
        if (rect.width() <= 2f || rect.height() <= 2f) return

        val maxRadius = minOf(rect.width(), rect.height()) * 0.48f
        val rad = cornerRadiusPx.coerceAtMost(maxRadius)

        if (shadersDirty || w != lastW || h != lastH) {
            rebuildShaders()
            lastW = w
            lastH = h
            shadersDirty = false
        }

        // 1. Whisper-soft pillow shadow beneath the 3D dewdrop pill
        shadowRect.set(rect.left + 0.3f * density, rect.top + 1.2f * density, rect.right - 0.3f * density, rect.bottom + 1.3f * density)
        shadowPaint.color = Color.argb(if (isDarkTheme) 56 else 16, 15, 23, 42)
        canvas.drawRoundRect(shadowRect, rad, rad, shadowPaint)

        // 2. Convex frosted body fill
        canvas.drawRoundRect(rect, rad, rad, bodyPaint)

        // 3. Soft internal fog / mist diffusion
        canvas.drawRoundRect(rect, rad, rad, fogPaint)

        // 4. Inner translucent dew rim highlight
        val rimInset = 1.0f * density
        innerRimRect.set(rect.left + rimInset, rect.top + rimInset, rect.right - rimInset, rect.bottom - rimInset)
        innerRimPaint.strokeWidth = 0.9f * density
        innerRimPaint.color = Color.argb(if (isDarkTheme) 42 else 115, 255, 255, 255)
        canvas.drawRoundRect(innerRimRect, (rad - rimInset).coerceAtLeast(2f), (rad - rimInset).coerceAtLeast(2f), innerRimPaint)

        // 5. Soft top specular dew dome gleam
        val glintPadX = rect.width() * 0.16f
        val glintTop = rect.top + 1.5f * density
        val glintBot = rect.top + rect.height() * 0.42f
        glintRect.set(rect.left + glintPadX, glintTop, rect.right - glintPadX, glintBot)
        canvas.drawRoundRect(glintRect, glintRect.height() * 0.5f, glintRect.height() * 0.5f, glintPaint)

        // 6. Gentle bottom caustic dew bounce sheen
        val cPadX = rect.width() * 0.24f
        causticRect.set(rect.left + cPadX, rect.bottom - rect.height() * 0.18f, rect.right - cPadX, rect.bottom - 1.5f * density)
        canvas.drawRoundRect(causticRect, causticRect.height() * 0.5f, causticRect.height() * 0.5f, causticPaint)

        // 7. Soft resting outline or dynamic active border
        outerBorderPaint.strokeWidth = borderWidthPx
        outerBorderPaint.color = borderColor
        canvas.drawRoundRect(rect, rad, rad, outerBorderPaint)
    }

    private fun rebuildShaders() {
        val r = Color.red(faceColor)
        val g = Color.green(faceColor)
        val bl = Color.blue(faceColor)
        val baseAlpha = Color.alpha(faceColor)

        val topColor = if (isDarkTheme) {
            Color.argb(
                baseAlpha.coerceIn(185, 228),
                minOf(255, r + 18),
                minOf(255, g + 22),
                minOf(255, bl + 28)
            )
        } else {
            Color.argb(
                baseAlpha.coerceIn(192, 228),
                minOf(255, r + 8),
                minOf(255, g + 10),
                minOf(255, bl + 12)
            )
        }
        val midColor = Color.argb(baseAlpha.coerceIn(178, 222), r, g, bl)
        val botColor = if (isDarkTheme) {
            Color.argb(
                baseAlpha.coerceIn(198, 236),
                (r * 0.88f).toInt(),
                (g * 0.90f).toInt(),
                (bl * 0.94f).toInt()
            )
        } else {
            Color.argb(
                baseAlpha.coerceIn(200, 232),
                (r * 0.96f).toInt(),
                (g * 0.97f).toInt(),
                (bl * 0.99f).toInt()
            )
        }

        bodyPaint.shader = LinearGradient(
            0f, rect.top, 0f, rect.bottom,
            intArrayOf(topColor, midColor, botColor),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        val mistCenter = if (isDarkTheme) Color.argb(30, 226, 238, 255) else Color.argb(72, 255, 255, 255)
        val mistEdge = Color.argb(0, 255, 255, 255)
        fogPaint.shader = RadialGradient(
            rect.centerX(),
            rect.top + rect.height() * 0.36f,
            maxOf(rect.width(), rect.height()) * 0.72f,
            mistCenter,
            mistEdge,
            Shader.TileMode.CLAMP
        )

        val glintTopY = rect.top + 1.5f * density
        val glintBotY = rect.top + rect.height() * 0.42f
        glintPaint.shader = LinearGradient(
            0f, glintTopY, 0f, glintBotY,
            Color.argb(if (isDarkTheme) 38 else 96, 255, 255, 255),
            Color.argb(0, 255, 255, 255),
            Shader.TileMode.CLAMP
        )

        val cTopY = rect.bottom - rect.height() * 0.18f
        val cBotY = rect.bottom - 1.5f * density
        causticPaint.shader = LinearGradient(
            0f, cTopY, 0f, cBotY,
            Color.argb(0, 255, 255, 255),
            Color.argb(if (isDarkTheme) 26 else 48, 255, 255, 255),
            Shader.TileMode.CLAMP
        )
    }

    override fun setAlpha(alpha: Int) {
        shadowPaint.alpha = alpha
        bodyPaint.alpha = alpha
        fogPaint.alpha = alpha
        glintPaint.alpha = alpha
        causticPaint.alpha = alpha
        innerRimPaint.alpha = alpha
        outerBorderPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        outerBorderPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
