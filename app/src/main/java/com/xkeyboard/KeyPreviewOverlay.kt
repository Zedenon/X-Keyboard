package com.xkeyboard

import android.view.View
import android.view.animation.OvershootInterpolator

class KeyPreviewOverlay(private val previewView: View) {

    fun onTouchDown(originX: Float, originY: Float, label: String, rgbGlowColor: Int) {
        previewView.visibility = View.VISIBLE
        previewView.translationX = originX
        // Pop upward by 24dp and scale up
        previewView.translationY = -72f // 24dp in px
        previewView.scaleX = 1.25f
        previewView.scaleY = 1.25f
        previewView.alpha = 1.0f
    }

    fun onTouchUp() {
        // Animate back along spring physics and merge into origin key coordinates
        previewView.animate()
            .translationY(0f)
            .scaleX(1.0f)
            .scaleY(1.0f)
            .alpha(0.0f)
            .setDuration(160)
            .setInterpolator(OvershootInterpolator(1.8f))
            .withEndAction { previewView.visibility = View.GONE }
            .start()
    }
}
