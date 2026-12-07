package com.xkeyboard

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.view.animation.OvershootInterpolator
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * MultiSymbolCalloutView
 * Renders a multi-symbol popup callout with slide-to-select interaction.
 *
 * Visual geometry:
 * - Shelf on top with multiple symbol slots.
 * - Solid blue squircle selection pill on active slot (#1D7BF6).
 * - Seamless stem connecting down to the pressed key.
 * - Live sliding selection tracking on touch move with subtle haptic feedback.
 */
class MultiSymbolCalloutView(context: Context) : View(context) {

    private var symbols: List<String> = emptyList()
    private var primaryIndex: Int = 0
    private var anchorTouchLocalX: Float = 0f
    var selectedIndex: Int = 0
        private set

    private var isDark: Boolean = false
    var isShowing: Boolean = false
        private set

    private val shelfRect = RectF()
    private val stemRect = RectF()
    private val slotRects = mutableListOf<RectF>()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(1f)
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#4A90E2") // Unified X Keyboard Brand Sky Azure
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    private var currentAnim: AnimatorSet? = null

    init {
        visibility = GONE
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun show(
        anchorKeyView: View,
        parentView: View,
        symbolList: List<String>,
        isDarkMode: Boolean,
        initialRawX: Float = Float.NaN
    ) {
        if (symbolList.isEmpty()) return

        animate().cancel()
        currentAnim?.cancel()

        isDark = isDarkMode
        isShowing = true

        val density = resources.displayMetrics.density
        textPaint.textSize = 21f * density

        // Palette setup
        if (isDark) {
            bgPaint.color = Color.parseColor("#1E293B")
            borderPaint.color = Color.parseColor("#334155")
            shadowPaint.color = Color.argb(90, 0, 0, 0)
        } else {
            bgPaint.color = Color.WHITE
            borderPaint.color = Color.parseColor("#E2E8F0")
            shadowPaint.color = Color.argb(40, 0, 0, 0)
        }

        // 1. Calculate anchor key coordinates relative to parentView
        val anchorLoc = IntArray(2)
        anchorKeyView.getLocationInWindow(anchorLoc)
        val parentLoc = IntArray(2)
        parentView.getLocationInWindow(parentLoc)

        val anchorLeft = (anchorLoc[0] - parentLoc[0]).toFloat()
        val anchorTop = (anchorLoc[1] - parentLoc[1]).toFloat()
        val anchorW = anchorKeyView.width.toFloat()
        val anchorH = anchorKeyView.height.toFloat()
        val anchorCenterX = anchorLeft + anchorW / 2f

        // 2. Shelf dimensions (shrink slot width slightly if many items would exceed screen width)
        var slotW = dpToPx(50f)
        val shelfH = dpToPx(56f)
        val sidePad = dpToPx(4f)
        val parentW = parentView.width.toFloat()
        val maxShelfW = (parentW - dpToPx(12f)).coerceAtLeast(dpToPx(60f))
        if ((symbolList.size * slotW) + (sidePad * 2f) > maxShelfW) {
            slotW = ((maxShelfW - (sidePad * 2f)) / symbolList.size).coerceAtLeast(dpToPx(34f))
        }
        val totalShelfW = (symbolList.size * slotW) + (sidePad * 2f)

        // 3. Align primary option (symbolList[0]) DIRECTLY above anchor key without disaligning.
        // On right-side keys, fan alternates leftward so primary stays right above the pressed key.
        val isRightAligned = anchorCenterX > parentW * 0.55f && symbolList.size > 1
        if (isRightAligned) {
            symbols = symbolList.reversed()
            primaryIndex = symbols.lastIndex
        } else {
            symbols = symbolList
            primaryIndex = 0
        }
        selectedIndex = primaryIndex
        anchorTouchLocalX = if (!initialRawX.isNaN()) (initialRawX - parentLoc[0]) else anchorCenterX

        val primarySlotOffsetCenter = sidePad + (primaryIndex * slotW) + (slotW / 2f)
        var shelfLeft = anchorCenterX - primarySlotOffsetCenter
        shelfLeft = shelfLeft.coerceIn(dpToPx(6f), (parentW - dpToPx(6f) - totalShelfW).coerceAtLeast(dpToPx(6f)))
        val idealShelfTop = anchorTop - shelfH - dpToPx(6f)
        val dropBelow = anchorTop < dpToPx(24f) && (anchorTop + anchorH + shelfH + dpToPx(6f) <= parentView.height)
        val shelfTop = if (dropBelow) {
            anchorTop + anchorH + dpToPx(4f)
        } else {
            idealShelfTop.coerceAtLeast(dpToPx(2f))
        }
        shelfRect.set(shelfLeft, shelfTop, shelfLeft + totalShelfW, shelfTop + shelfH)
        if (dropBelow) {
            stemRect.set(anchorLeft, anchorTop, anchorLeft + anchorW, shelfTop + dpToPx(6f))
        } else {
            stemRect.set(anchorLeft, (shelfTop + shelfH - dpToPx(6f)).coerceAtMost(anchorTop), anchorLeft + anchorW, anchorTop + anchorH)
        }

        // 4. Compute slot rects
        slotRects.clear()
        for (i in symbols.indices) {
            val sLeft = shelfLeft + sidePad + (i * slotW)
            val sTop = shelfTop + dpToPx(4f)
            val sRight = sLeft + slotW
            val sBottom = shelfTop + shelfH - dpToPx(4f)
            slotRects.add(RectF(sLeft, sTop, sRight, sBottom))
        }

        visibility = VISIBLE
        alpha = 0f
        scaleX = 0.75f
        scaleY = 0.75f
        pivotX = anchorLeft + anchorW / 2f
        pivotY = anchorTop + anchorH / 2f

        currentAnim?.cancel()
        animate().cancel()
        val aX = ObjectAnimator.ofFloat(this, "scaleX", 0.75f, 1.0f)
        val aY = ObjectAnimator.ofFloat(this, "scaleY", 0.75f, 1.0f)
        val aA = ObjectAnimator.ofFloat(this, "alpha", 0f, 1.0f)

        currentAnim = AnimatorSet().apply {
            playTogether(aX, aY, aA)
            duration = 140L
            interpolator = OvershootInterpolator(1.8f)
            start()
        }

        triggerSelectionHaptic()
        invalidate()
    }

    /**
     * Updates the highlighted symbol slot as the user slides their thumb horizontally.
     * Fires a crisp tactile haptic tick whenever the finger moves across slots.
     */
    fun handleTouchMove(rawX: Float, rawY: Float, parentView: View): Boolean {
        if (!isShowing || slotRects.isEmpty()) return false
        if (slotRects.size == 1) return false

        val parentLoc = IntArray(2)
        parentView.getLocationInWindow(parentLoc)
        val localX = rawX - parentLoc[0]

        // Hold primary selection steady until thumb deliberately moves horizontally (>= 14dp)
        val targetIndex: Int = if (abs(localX - anchorTouchLocalX) < dpToPx(14f)) {
            primaryIndex
        } else {
            var bestIdx = primaryIndex
            var minDistance = Float.MAX_VALUE
            for (i in slotRects.indices) {
                val dist = abs(localX - slotRects[i].centerX())
                if (dist < minDistance) {
                    minDistance = dist
                    bestIdx = i
                }
            }
            bestIdx
        }

        if (targetIndex != selectedIndex) {
            selectedIndex = targetIndex
            triggerSelectionHaptic()
            invalidate()
            return true
        }

        return false
    }

    fun getSelectedSymbol(): String? {
        if (!isShowing || symbols.isEmpty()) return null
        return symbols.getOrNull(selectedIndex) ?: symbols.firstOrNull()
    }

    fun dismiss() {
        if (!isShowing) return
        isShowing = false
        currentAnim?.cancel()
        animate().cancel()

        animate()
            .alpha(0f)
            .scaleX(0.7f)
            .scaleY(0.7f)
            .setDuration(90L)
            .withEndAction {
                visibility = GONE
            }.start()
    }

    override fun onDraw(canvas: Canvas) {
        if (!isShowing || slotRects.isEmpty()) return

        val cornerR = dpToPx(16f)
        val stemR = dpToPx(10f)

        // 1. Draw unified callout body (Stem over key + Shelf above)
        // Drawing stem:
        canvas.drawRoundRect(stemRect, stemR, stemR, bgPaint)
        // Drawing shelf:
        canvas.drawRoundRect(shelfRect, cornerR, cornerR, bgPaint)
        // Subtle crisp border outline:
        canvas.drawRoundRect(shelfRect, cornerR, cornerR, borderPaint)

        // 3. Draw Symbol Slots & Active Selection Pill
        val pillR = dpToPx(13f)
        for (i in slotRects.indices) {
            val slot = slotRects[i]
            val isSelected = (i == selectedIndex)

            if (isSelected) {
                // Vibrant solid blue squircle pill on active option
                canvas.drawRoundRect(slot, pillR, pillR, selectionPaint)
                textPaint.color = Color.WHITE
            } else {
                textPaint.color = if (isDark) Color.parseColor("#F1F5F9") else Color.parseColor("#1E293B")
            }

            val sym = symbols[i]
            val fontMetrics = textPaint.fontMetrics
            val baseline = slot.centerY() - (fontMetrics.top + fontMetrics.bottom) / 2f
            canvas.drawText(sym, slot.centerX(), baseline, textPaint)
        }
    }

    private fun triggerSelectionHaptic() {
        val cfg = KeyboardSettings.load(context)
        HapticEngine.trigger(context, cfg.hapticType, cfg.hapticIntensity, HapticEngine.HapticRole.SUBTLE_TICK)
    }

    private fun dpToPx(dp: Float): Float {
        return dp * resources.displayMetrics.density
    }
}
