package com.xkeyboard

import android.graphics.RectF

data class KeyModel(
    val code: Int,
    val primaryLabel: String,
    val hintLabel: String? = null,
    var bounds: RectF = RectF(),
    val isFunctional: Boolean = false,
    val isAccent: Boolean = false,
    var rgbColor: Int = 0xFFFF6B8B.toInt(), // Bound to Keyboard's Per-Key RGB Engine
    var isPressed: Boolean = false
)
