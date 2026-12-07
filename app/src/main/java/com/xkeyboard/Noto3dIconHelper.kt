package com.xkeyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ImageSpan
import android.util.LruCache
import java.util.Locale

/**
 * Loads crisp pre-extracted Noto-3D-128 PNG icons/emojis from assets/noto3d/
 * with an in-memory LRU Bitmap cache for locked 120Hz rendering.
 */
object Noto3dIconHelper {

    private val bitmapCache = LruCache<Int, Bitmap>(320)

    private class CenteredImageSpan(drawable: Drawable) : ImageSpan(drawable) {
        override fun getSize(
            paint: Paint,
            text: CharSequence,
            start: Int,
            end: Int,
            fm: Paint.FontMetricsInt?
        ): Int {
            val rect = drawable.bounds
            if (fm != null) {
                val pFm = paint.fontMetricsInt
                val fontHeight = pFm.descent - pFm.ascent
                val drHeight = rect.height()
                val centerY = pFm.ascent + fontHeight / 2
                fm.ascent = centerY - drHeight / 2
                fm.top = fm.ascent
                fm.descent = centerY + drHeight / 2
                fm.bottom = fm.descent
            }
            return rect.right
        }

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint
        ) {
            val b = drawable
            canvas.save()
            val pFm = paint.fontMetricsInt
            val fontCenterY = y + (pFm.ascent + pFm.descent) / 2f
            val transY = fontCenterY - b.bounds.height() / 2f
            canvas.translate(x, transY)
            b.draw(canvas)
            canvas.restore()
        }
    }

    fun getBitmap(context: Context, codePoint: Int): Bitmap? {
        bitmapCache.get(codePoint)?.let { return it }
        val fileName = "noto3d/u" + Integer.toHexString(codePoint).lowercase(Locale.ROOT) + ".png"
        return try {
            context.assets.open(fileName).use { stream ->
                val bmp = BitmapFactory.decodeStream(stream)
                if (bmp != null) {
                    bitmapCache.put(codePoint, bmp)
                }
                bmp
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun getDrawable(context: Context, codePoint: Int, sizePx: Int): Drawable? {
        val bmp = getBitmap(context, codePoint) ?: return null
        return BitmapDrawable(context.resources, bmp).apply {
            isFilterBitmap = true
            setBounds(0, 0, sizePx, sizePx)
        }
    }

    /**
     * Returns base codePoint if emojiStr is a single glyph backed by Noto 3D assets, else 0.
     */
    fun resolveSingleCodePoint(context: Context, emojiStr: String): Int {
        if (emojiStr.isEmpty() || emojiStr.contains('\u200D')) return 0
        var baseCp = 0
        var idx = 0
        var nonSelectorCount = 0
        while (idx < emojiStr.length) {
            val cp = emojiStr.codePointAt(idx)
            idx += Character.charCount(cp)
            if (cp == 0xFE0F || cp == 0xFE0E) continue
            nonSelectorCount++
            if (nonSelectorCount > 1) return 0
            baseCp = cp
        }
        return if (baseCp > 0x2000 && getBitmap(context, baseCp) != null) baseCp else 0
    }

    /**
     * Replaces supported emoji characters in mixed labels (e.g. "📝 Verbatim", "📋 Clips")
     * with vertically centered Noto 3D PNG spans.
     */
    fun formatMixedText(context: Context, text: String, iconSizePx: Int): CharSequence {
        val ss = SpannableString(text)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val cpLen = Character.charCount(cp)
            val isExcludedPunct = cp == 0x21A9 || cp == 0x2022 || cp == 0x2713 || cp == 0x2715 || cp == 0x25CF || cp == 0x23F9
            if (cp > 0x2000 && !isExcludedPunct) {
                val drawable = getDrawable(context, cp, iconSizePx)
                if (drawable != null) {
                    var end = i + cpLen
                    if (end < text.length && text[end] == '\uFE0F') {
                        end++
                    }
                    ss.setSpan(CenteredImageSpan(drawable), i, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end
                    continue
                }
            }
            i += cpLen
        }
        return ss
    }
}
