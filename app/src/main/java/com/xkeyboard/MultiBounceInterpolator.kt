package com.xkeyboard

import android.view.animation.Interpolator

/**
 * Enhanced Multi-Bounce Spring Interpolator
 * Produces an authentic mechanical damped harmonic oscillation that bounces
 * 3 to 4 times (+1 additional cycle) with calm elasticity before settling smoothly into resting position.
 */
class MultiBounceInterpolator(
    private val bounces: Double = 3.2,
    private val damping: Double = 4.2
) : Interpolator {
    override fun getInterpolation(time: Float): Float {
        val t = time.toDouble()
        // Damped harmonic oscillation: reaches 0 at t=0, oscillates across 3-4 cycles, settles at 1.0 at t=1.0
        return (1.0 - Math.exp(-damping * t) * Math.cos(bounces * 2.0 * Math.PI * t)).toFloat()
    }
}
