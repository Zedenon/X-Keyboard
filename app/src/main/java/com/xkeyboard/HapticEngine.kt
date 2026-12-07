package com.xkeyboard

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Hardware-aware tactile engine tuned for X-axis linear motors (e.g. OnePlus O-Haptics,
 * Pixel, Samsung RichTap) using Android R/S VibrationEffect.Composition primitives with
 * clean key-role differentiation and user strength scaling.
 */
object HapticEngine {

    enum class HapticRole {
        LETTER,
        SPACE,
        DELETE,
        ENTER,
        SUBTLE_TICK,
        HINT_POPUP
    }

    @Volatile
    private var initialized = false
    private var vibrator: Vibrator? = null
    private var supportsClick = false
    private var supportsTick = false
    private var supportsLowTick = false
    private var supportsThud = false

    fun init(context: Context) {
        if (initialized && vibrator != null) return
        synchronized(this) {
            if (initialized && vibrator != null) return
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator = vib
            if (vib != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    val base = vib.arePrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        VibrationEffect.Composition.PRIMITIVE_TICK
                    )
                    if (base.size >= 2) {
                        supportsClick = base[0]
                        supportsTick = base[1]
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val ext = vib.arePrimitivesSupported(
                            VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                            VibrationEffect.Composition.PRIMITIVE_THUD
                        )
                        if (ext.size >= 2) {
                            supportsLowTick = ext[0]
                            supportsThud = ext[1]
                        }
                    }
                }
            }
            initialized = true
        }
    }

    fun trigger(
        context: Context,
        hapticType: String,
        intensity: Int,
        role: HapticRole = HapticRole.LETTER
    ) {
        if (hapticType == "OFF") return
        if (!initialized) init(context)
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        // Map stored intensity (10..38, default 22) into smooth scalar 0.38..1.0
        val strengthFactor = (0.35f + (intensity.coerceIn(5, 40) / 40f) * 0.65f).coerceIn(0.35f, 1.0f)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && (supportsTick || supportsClick)) {
                if (triggerComposition(vib, hapticType, strengthFactor, role)) {
                    return
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effectId = when {
                    role == HapticRole.SUBTLE_TICK || role == HapticRole.DELETE || hapticType == "LIGHT" ->
                        VibrationEffect.EFFECT_TICK
                    role == HapticRole.HINT_POPUP || (role == HapticRole.ENTER && hapticType == "STRONG") ->
                        VibrationEffect.EFFECT_HEAVY_CLICK
                    hapticType == "STRONG" && role == HapticRole.SPACE ->
                        VibrationEffect.EFFECT_HEAVY_CLICK
                    else -> VibrationEffect.EFFECT_CLICK
                }
                vib.vibrate(VibrationEffect.createPredefined(effectId))
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val baseMs = when {
                    hapticType == "LIGHT" || role == HapticRole.SUBTLE_TICK -> 6L
                    role == HapticRole.DELETE -> 8L
                    role == HapticRole.SPACE || role == HapticRole.ENTER -> if (hapticType == "STRONG") 16L else 12L
                    hapticType == "STRONG" -> 14L
                    else -> 9L
                }
                val baseAmp = when {
                    hapticType == "LIGHT" || role == HapticRole.SUBTLE_TICK -> 125
                    hapticType == "STRONG" -> 240
                    else -> 195
                }
                val amp = (baseAmp * strengthFactor).toInt().coerceIn(45, 255)
                vib.vibrate(VibrationEffect.createOneShot(baseMs, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(10L)
            }
        }
    }

    @android.annotation.SuppressLint("NewApi")
    private fun triggerComposition(
        vib: Vibrator,
        hapticType: String,
        strength: Float,
        role: HapticRole
    ): Boolean {
        val profileMul = when (hapticType) {
            "LIGHT" -> 0.56f
            "STRONG" -> 1.18f
            else -> 0.88f
        }
        val comp = VibrationEffect.startComposition()
        var hasPrimitive = false

        fun addPrim(id: Int, scale: Float, delayMs: Int = 0) {
            comp.addPrimitive(id, scale.coerceIn(0.18f, 1.0f), delayMs)
            hasPrimitive = true
        }

        when (role) {
            HapticRole.SUBTLE_TICK -> {
                val pId = if (supportsTick) VibrationEffect.Composition.PRIMITIVE_TICK else VibrationEffect.Composition.PRIMITIVE_CLICK
                addPrim(pId, 0.42f * strength * profileMul)
            }
            HapticRole.DELETE -> {
                val pId = when {
                    supportsLowTick -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                    supportsTick -> VibrationEffect.Composition.PRIMITIVE_TICK
                    else -> VibrationEffect.Composition.PRIMITIVE_CLICK
                }
                addPrim(pId, 0.52f * strength * profileMul)
            }
            HapticRole.LETTER -> {
                val isCrispDevice = DeviceHapticsDetector.isOnePlusOrOppo() ||
                    DeviceHapticsDetector.isGoogle() ||
                    DeviceHapticsDetector.isSamsung()
                val pId = if (hapticType == "LIGHT" || (!isCrispDevice && !supportsClick)) {
                    if (supportsTick) VibrationEffect.Composition.PRIMITIVE_TICK else VibrationEffect.Composition.PRIMITIVE_CLICK
                } else {
                    if (supportsClick) VibrationEffect.Composition.PRIMITIVE_CLICK else VibrationEffect.Composition.PRIMITIVE_TICK
                }
                val baseScale = if (hapticType == "LIGHT") 0.52f else if (hapticType == "STRONG") 0.82f else 0.62f
                addPrim(pId, baseScale * strength)
            }
            HapticRole.SPACE -> {
                if (supportsThud && supportsClick) {
                    addPrim(VibrationEffect.Composition.PRIMITIVE_THUD, 0.55f * strength * profileMul)
                    addPrim(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.68f * strength * profileMul, 6)
                } else if (supportsLowTick && supportsClick) {
                    addPrim(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.68f * strength * profileMul)
                    addPrim(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.64f * strength * profileMul, 5)
                } else if (supportsClick) {
                    addPrim(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.80f * strength * profileMul)
                }
            }
            HapticRole.ENTER -> {
                if (supportsClick && supportsTick) {
                    addPrim(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f * strength * profileMul)
                    addPrim(VibrationEffect.Composition.PRIMITIVE_TICK, 0.45f * strength * profileMul, 9)
                } else if (supportsClick) {
                    addPrim(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.92f * strength * profileMul)
                }
            }
            HapticRole.HINT_POPUP -> {
                val first = if (supportsTick) VibrationEffect.Composition.PRIMITIVE_TICK else VibrationEffect.Composition.PRIMITIVE_CLICK
                val second = if (supportsClick) VibrationEffect.Composition.PRIMITIVE_CLICK else VibrationEffect.Composition.PRIMITIVE_TICK
                addPrim(first, 0.48f * strength)
                addPrim(second, 0.82f * strength, 10)
            }
        }

        if (!hasPrimitive) return false
        vib.vibrate(comp.compose())
        return true
    }
}
