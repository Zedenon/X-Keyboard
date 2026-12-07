package com.xkeyboard

import kotlin.math.roundToInt

/**
 * Bidirectional scrub-delete tracker with overscroll anchor shifting so sliding back
 * right immediately begins restoring text even after reaching 100% deletion at the
 * left edge of the keyboard, and keeping full restore capability until finger release.
 */
class ScrubDeleteTracker {

    var isActive: Boolean = false
        private set
    var initialText: String = ""
        private set
    var initialLength: Int = 0
        private set
    var currentDeleted: Int = 0
        private set

    private var excessShiftPx: Float = 0f

    fun start(textBeforeCursor: String) {
        isActive = true
        initialText = textBeforeCursor
        initialLength = textBeforeCursor.length
        currentDeleted = 0
        excessShiftPx = 0f
    }

    /**
     * Computes character delta for the current drag distance left from the Delete key.
     * Returns Pair(deleteCountToApply, restoreTextToCommit).
     */
    fun updateProgress(
        dragDistPx: Float,
        totalAvailableDistancePx: Float,
        pxPerChar: Float
    ): Pair<Int, String> {
        if (!isActive || initialLength <= 0) return 0 to ""

        val safeAvail = totalAvailableDistancePx.coerceAtLeast(1f)
        val effectiveSpan = minOf(safeAvail, maxOf(pxPerChar * 4f, initialLength * pxPerChar))
        val clampedDrag = dragDistPx.coerceAtLeast(0f)

        if (clampedDrag - effectiveSpan > excessShiftPx) {
            excessShiftPx = clampedDrag - effectiveSpan
        } else if (clampedDrag < excessShiftPx) {
            // Finger slid right past original zero point; slide anchor back down cleanly
            excessShiftPx = clampedDrag
        }

        val effectiveDrag = (clampedDrag - excessShiftPx).coerceIn(0f, effectiveSpan)
        val fraction = (effectiveDrag / effectiveSpan).coerceIn(0f, 1f)
        val targetDeleted = (fraction * initialLength).roundToInt().coerceIn(0, initialLength)
        val diff = targetDeleted - currentDeleted
        if (diff == 0) return 0 to ""

        return if (diff > 0) {
            currentDeleted = targetDeleted
            diff to ""
        } else {
            val restoreCount = -diff
            val restoreStart = initialLength - currentDeleted
            val restoreEnd = restoreStart + restoreCount
            if (restoreStart in 0..initialLength && restoreEnd in 0..initialLength && restoreStart <= restoreEnd) {
                val restored = initialText.substring(restoreStart, restoreEnd)
                currentDeleted = targetDeleted
                0 to restored
            } else {
                0 to ""
            }
        }
    }

    fun finish(wasCanceled: Boolean): Pair<String?, String?> {
        if (!isActive) return null to null
        val restoreAll = if (wasCanceled && currentDeleted > 0 && initialLength > 0) {
            val start = (initialLength - currentDeleted).coerceIn(0, initialLength)
            initialText.substring(start)
        } else {
            null
        }
        val deletedChunk = if (!wasCanceled && currentDeleted > 0 && initialLength > 0) {
            initialText.takeLast(currentDeleted)
        } else {
            null
        }
        reset()
        return restoreAll to deletedChunk
    }

    fun reset() {
        isActive = false
        initialText = ""
        initialLength = 0
        currentDeleted = 0
        excessShiftPx = 0f
    }
}
