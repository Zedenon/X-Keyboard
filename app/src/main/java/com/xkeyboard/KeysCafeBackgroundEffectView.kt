package com.xkeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class KeysCafeBackgroundEffectView(context: Context) : View(context) {

    private data class ActiveRipple(
        val x: Float,
        val y: Float,
        val maxRadius: Float,
        val effectType: String,
        val staticColor: Int,
        val startTime: Long,
        val duration: Long
    )

    private val activeRipples = mutableListOf<ActiveRipple>()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isDither = true
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        isDither = true
    }

    private val interpolator = DecelerateInterpolator(1.10f)

    private val spectralRainbowColors = intArrayOf(
        Color.parseColor("#A855F7"), // Purple
        Color.parseColor("#3B82F6"), // Blue
        Color.parseColor("#06B6D4"), // Cyan
        Color.parseColor("#10B981"), // Emerald
        Color.parseColor("#F59E0B"), // Amber Gold
        Color.parseColor("#EC4899")  // Rose Pink
    )

    // Reusable pre-allocated arrays to eliminate GC pressure during 120Hz animations
    private val colors4 = IntArray(4)
    private val stops4Aurora = floatArrayOf(0.0f, 0.40f, 0.75f, 1.0f)
    private val stops4Sunray = floatArrayOf(0.0f, 0.45f, 0.80f, 1.0f)
    private val colors3 = IntArray(3)
    private val stops3Water = floatArrayOf(0.0f, 0.60f, 1.0f)
    private val stops3Neon = floatArrayOf(0.0f, 0.65f, 1.0f)
    private val colors2 = IntArray(2)
    private val stops2 = floatArrayOf(0.0f, 1.0f)
    private val density by lazy { resources.displayMetrics.density }

    fun clearEffects() {
        synchronized(activeRipples) {
            activeRipples.clear()
        }
        postInvalidateOnAnimation()
    }

    fun triggerEffect(
        centerX: Float,
        centerY: Float,
        effectType: String,
        waveColor: Int,
        customMaxRadius: Float = 0f
    ) {
        if (effectType == "OFF") return

        val density = resources.displayMetrics.density
        val w = width.toFloat().coerceAtLeast(360f * density)
        val h = height.toFloat().coerceAtLeast(260f * density)
        val keyboardDiagonal = hypot(w.toDouble(), h.toDouble()).toFloat()

        val maxRad = if (customMaxRadius > 100f) {
            customMaxRadius
        } else {
            keyboardDiagonal + 60f * density
        }

        // 1/5 Speed Effect Duration (~3250ms to 3600ms duration, tranquil fluidic Keys Cafe spread)
        val rippleDuration = when (effectType) {
            "KEYS_CAFE_AURORA" -> 3500L   // 1/5th speed tranquil misty smoke / sunrays
            "PER_KEY_RGB_WAVE" -> 3250L   // 1/5th speed circular spreading RGB wave
            "WATER_DROP_RIPPLE" -> 3600L  // 1/5th speed liquid glass mist
            else -> 3250L
        }

        val ripple = ActiveRipple(
            x = centerX,
            y = centerY,
            maxRadius = maxRad,
            effectType = effectType,
            staticColor = waveColor,
            startTime = SystemClock.uptimeMillis(),
            duration = rippleDuration
        )

        synchronized(activeRipples) {
            if (activeRipples.size >= 2) {
                activeRipples.removeAt(0)
            }
            activeRipples.add(ripple)
        }

        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        var hasActiveRipples = false

        synchronized(activeRipples) {
            val iterator = activeRipples.iterator()
            while (iterator.hasNext()) {
                val r = iterator.next()
                if (r.effectType == "OFF") {
                    iterator.remove()
                    continue
                }
                val elapsed = now - r.startTime
                if (elapsed >= r.duration) {
                    iterator.remove()
                    continue
                }

                hasActiveRipples = true
                val linearProgress = (elapsed.toFloat() / r.duration).coerceIn(0f, 1f)
                val easeProgress = interpolator.getInterpolation(linearProgress)

                val currentRadius = (r.maxRadius * easeProgress).coerceAtLeast(10f)
                // Soft fade out across the slow journey
                val alpha = (1f - easeProgress * 0.88f).coerceIn(0f, 1f)

                when (r.effectType) {
                    "KEYS_CAFE_AURORA" -> drawAuroraSmoke(canvas, r, currentRadius, alpha, easeProgress)
                    "PER_KEY_RGB_WAVE" -> drawRgbSunrayHaze(canvas, r, currentRadius, alpha, easeProgress)
                    "WATER_DROP_RIPPLE" -> drawWaterMist(canvas, r, currentRadius, alpha, easeProgress)
                    else -> drawNeonFog(canvas, r, currentRadius, alpha, easeProgress)
                }
            }
        }

        if (hasActiveRipples) {
            postInvalidateOnAnimation()
        }
    }

    // 1. Keys Cafe Aurora Smoke: Organic shifting aurora borealis clouds (emerald, cyan, deep amethyst)
    private fun drawAuroraSmoke(
        canvas: Canvas,
        r: ActiveRipple,
        currentRadius: Float,
        alpha: Float,
        progress: Float
    ) {
        val cr = Color.red(r.staticColor)
        val cg = Color.green(r.staticColor)
        val cb = Color.blue(r.staticColor)

        // Main diffuse misty cloud
        val coreAlpha = (alpha * 120 * (1f - progress * 0.4f)).toInt().coerceIn(0, 255)
        val midAlpha = (alpha * 70 * (1f - progress * 0.5f)).toInt().coerceIn(0, 255)
        val edgeAlpha = (alpha * 25 * (1f - progress)).toInt().coerceIn(0, 255)

        colors4[0] = Color.argb(coreAlpha, cr, cg, cb)
        colors4[1] = Color.argb(midAlpha, cr, cg, cb)
        colors4[2] = Color.argb(edgeAlpha, cr, cg, cb)
        colors4[3] = Color.argb(0, cr, cg, cb)

        fillPaint.shader = RadialGradient(
            r.x, r.y, currentRadius,
            colors4, stops4Aurora,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(r.x, r.y, currentRadius, fillPaint)
        fillPaint.shader = null

        // Secondary undulating aurora plume (celestial emerald & cyan billow)
        if (currentRadius > 30f) {
            val angle = progress * 1.5f
            val plumeOffset = currentRadius * 0.35f
            val px = r.x + cos(angle.toDouble()).toFloat() * plumeOffset
            val py = r.y + sin(angle.toDouble()).toFloat() * plumeOffset
            val plumeRadius = currentRadius * 0.75f

            val auroraEmerald = Color.parseColor("#10B981")
            val pAlpha = (alpha * 65 * (1f - progress * 0.5f)).toInt().coerceIn(0, 255)
            colors2[0] = Color.argb(pAlpha, Color.red(auroraEmerald), Color.green(auroraEmerald), Color.blue(auroraEmerald))
            colors2[1] = Color.argb(0, Color.red(auroraEmerald), Color.green(auroraEmerald), Color.blue(auroraEmerald))

            fillPaint.shader = RadialGradient(
                px, py, plumeRadius,
                colors2, stops2,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(px, py, plumeRadius, fillPaint)
            fillPaint.shader = null
        }
    }

    // 2. Per-Key RGB Sunray Haze: Radiant circular spreading rainbow spectrum wave
    private fun drawRgbSunrayHaze(
        canvas: Canvas,
        r: ActiveRipple,
        currentRadius: Float,
        alpha: Float,
        progress: Float
    ) {
        val colCount = spectralRainbowColors.size
        val dynamicHueIndex = ((r.startTime / 800L) % colCount).toInt()
        val c1 = spectralRainbowColors[dynamicHueIndex % colCount]
        val c2 = spectralRainbowColors[(dynamicHueIndex + 2) % colCount]
        val c3 = spectralRainbowColors[(dynamicHueIndex + 4) % colCount]

        val a1 = (alpha * 120 * (1f - progress * 0.35f)).toInt().coerceIn(0, 255)
        val a2 = (alpha * 70 * (1f - progress * 0.5f)).toInt().coerceIn(0, 255)
        val a3 = (alpha * 30 * (1f - progress)).toInt().coerceIn(0, 255)

        colors4[0] = Color.argb(a1, Color.red(c1), Color.green(c1), Color.blue(c1))
        colors4[1] = Color.argb(a2, Color.red(c2), Color.green(c2), Color.blue(c2))
        colors4[2] = Color.argb(a3, Color.red(c3), Color.green(c3), Color.blue(c3))
        colors4[3] = Color.argb(0, Color.red(c3), Color.green(c3), Color.blue(c3))

        fillPaint.shader = RadialGradient(
            r.x, r.y, currentRadius,
            colors4, stops4Sunray,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(r.x, r.y, currentRadius, fillPaint)
        fillPaint.shader = null
    }

    // 3. Water Mist: Authentic liquid glass water droplet with crisp refraction crest ring
    private fun drawWaterMist(
        canvas: Canvas,
        r: ActiveRipple,
        currentRadius: Float,
        alpha: Float,
        progress: Float
    ) {
        val waterCyan = Color.parseColor("#38BDF8")
        val cr = Color.red(waterCyan)
        val cg = Color.green(waterCyan)
        val cb = Color.blue(waterCyan)

        // Soft cyan aquatic liquid diffusion in center
        val aCore = (alpha * 95 * (1f - progress * 0.4f)).toInt().coerceIn(0, 255)
        val aMid = (alpha * 45 * (1f - progress * 0.5f)).toInt().coerceIn(0, 255)

        colors3[0] = Color.argb(aCore, cr, cg, cb)
        colors3[1] = Color.argb(aMid, cr, cg, cb)
        colors3[2] = Color.argb(0, cr, cg, cb)

        fillPaint.shader = RadialGradient(
            r.x, r.y, currentRadius,
            colors3, stops3Water,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(r.x, r.y, currentRadius, fillPaint)
        fillPaint.shader = null

        // Crisp specular water wavefront ring (thin expanding ripple crest)
        val ringAlpha = (alpha * 150 * (1f - progress * 0.75f)).toInt().coerceIn(0, 255)
        if (ringAlpha > 0) {
            strokePaint.strokeWidth = 2.8f * density
            strokePaint.color = Color.argb(ringAlpha, 186, 230, 253) // Ice sky water crest
            canvas.drawCircle(r.x, r.y, currentRadius, strokePaint)

            // Subtle secondary wake ring behind the primary crest
            if (currentRadius > 35f * density) {
                val wakeRadius = currentRadius * 0.68f
                val wakeAlpha = (ringAlpha * 0.45f).toInt().coerceIn(0, 255)
                strokePaint.strokeWidth = 1.6f * density
                strokePaint.color = Color.argb(wakeAlpha, 224, 242, 254)
                canvas.drawCircle(r.x, r.y, wakeRadius, strokePaint)
            }
        }
    }

    // 4. Neon Fog: Luminous diffuse neon cloud mist with electric energy
    private fun drawNeonFog(
        canvas: Canvas,
        r: ActiveRipple,
        currentRadius: Float,
        alpha: Float,
        progress: Float
    ) {
        val cr = Color.red(r.staticColor)
        val cg = Color.green(r.staticColor)
        val cb = Color.blue(r.staticColor)

        val aCore = (alpha * 135 * (1f - progress * 0.4f)).toInt().coerceIn(0, 255)
        val aMid = (alpha * 65 * (1f - progress * 0.55f)).toInt().coerceIn(0, 255)

        colors3[0] = Color.argb(aCore, cr, cg, cb)
        colors3[1] = Color.argb(aMid, cr, cg, cb)
        colors3[2] = Color.argb(0, cr, cg, cb)

        fillPaint.shader = RadialGradient(
            r.x, r.y, currentRadius,
            colors3, stops3Neon,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(r.x, r.y, currentRadius, fillPaint)
        fillPaint.shader = null
    }
}
