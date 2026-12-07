package com.xkeyboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class ClipItem(
    val id: Long,
    val text: String,
    val timestampMs: Long,
    val isPinned: Boolean = false
)

/**
 * Clipboard History Manager with configurable retention (1h, 24h, 7d, 30d, Unlimited),
 * up to 100 unpinned recent clips, and pinned favorites.
 */
object ClipboardHistoryManager {
    private const val PREFS_NAME = "xkeyboard_clipboard_history"
    private const val KEY_CLIPS_JSON = "clips_json"
    private const val MAX_UNPINNED_CLIPS = 100

    private val lock = Any()
    private var clips = mutableListOf<ClipItem>()
    private var loaded = false
    private var systemClipboard: ClipboardManager? = null
    private var lastCapturedText: String = ""
    private var onClipAddedListener: ((ClipItem) -> Unit)? = null

    private fun extractNonSensitiveClipText(context: Context, primary: ClipData?): String? {
        if (primary == null || primary.itemCount <= 0) return null
        val extras = primary.description?.extras
        if (extras != null && extras.getBoolean("android.content.extra.IS_SENSITIVE", false)) {
            return null
        }
        val text = primary.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        return if (text.isEmpty() || text == lastCapturedText) null else text
    }

    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        val cm = systemClipboard ?: return@OnPrimaryClipChangedListener
        val ctx = appContext ?: return@OnPrimaryClipChangedListener
        try {
            val itemText = extractNonSensitiveClipText(ctx, cm.primaryClip) ?: return@OnPrimaryClipChangedListener
            lastCapturedText = itemText
            val settings = KeyboardSettings.load(ctx)
            if (settings.clipboardHistoryEnabled) {
                val added = addClip(ctx, itemText, settings.clipboardRetentionHours)
                if (added != null) {
                    onClipAddedListener?.invoke(added)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private var appContext: Context? = null

    fun startListening(context: Context, onAdded: ((ClipItem) -> Unit)? = null) {
        appContext = context.applicationContext
        onClipAddedListener = onAdded
        ensureLoaded(context)
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (cm != null && cm !== systemClipboard) {
                systemClipboard?.removePrimaryClipChangedListener(clipChangedListener)
                systemClipboard = cm
                cm.addPrimaryClipChangedListener(clipChangedListener)
            }
        } catch (_: Throwable) {
        }
    }

    fun stopListening() {
        try {
            systemClipboard?.removePrimaryClipChangedListener(clipChangedListener)
        } catch (_: Throwable) {
        } finally {
            systemClipboard = null
            onClipAddedListener = null
        }
    }

    fun captureCurrentClipboardIfNew(context: Context): ClipItem? {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
            val text = extractNonSensitiveClipText(context, cm.primaryClip) ?: return null
            lastCapturedText = text
            val settings = KeyboardSettings.load(context)
            return if (settings.clipboardHistoryEnabled) {
                addClip(context, text, settings.clipboardRetentionHours)
            } else {
                null
            }
        } catch (_: Throwable) {
            return null
        }
    }

    fun getClips(context: Context, retentionHours: Int): List<ClipItem> {
        synchronized(lock) {
            ensureLoaded(context)
            pruneExpiredLocked(retentionHours)
            persistLocked(context)
            val pinned = clips.filter { it.isPinned }.sortedByDescending { it.timestampMs }
            val unpinned = clips.filter { !it.isPinned }.sortedByDescending { it.timestampMs }
            return pinned + unpinned
        }
    }

    fun addClip(context: Context, text: String, retentionHours: Int): ClipItem? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        synchronized(lock) {
            ensureLoaded(context)
            val existingPinned = clips.firstOrNull { it.text == clean && it.isPinned }
            val now = System.currentTimeMillis()
            val newItem = if (existingPinned != null) {
                clips.removeAll { it.text == clean }
                existingPinned.copy(timestampMs = now)
            } else {
                clips.removeAll { it.text == clean }
                ClipItem(id = now, text = clean, timestampMs = now, isPinned = false)
            }
            clips.add(0, newItem)
            pruneExpiredLocked(retentionHours)
            persistLocked(context)
            return newItem
        }
    }

    fun togglePin(context: Context, clipId: Long, retentionHours: Int) {
        synchronized(lock) {
            ensureLoaded(context)
            val idx = clips.indexOfFirst { it.id == clipId }
            if (idx >= 0) {
                clips[idx] = clips[idx].copy(isPinned = !clips[idx].isPinned)
                pruneExpiredLocked(retentionHours)
                persistLocked(context)
            }
        }
    }

    fun deleteClip(context: Context, clipId: Long) {
        synchronized(lock) {
            ensureLoaded(context)
            clips.removeAll { it.id == clipId }
            persistLocked(context)
        }
    }

    fun clearUnpinned(context: Context) {
        synchronized(lock) {
            ensureLoaded(context)
            clips.removeAll { !it.isPinned }
            persistLocked(context)
        }
    }

    fun formatRetentionLabel(hours: Int): String = when (hours) {
        1 -> "1 Hour"
        24 -> "24 Hours"
        168 -> "7 Days"
        720 -> "30 Days"
        else -> "Never (Unlimited)"
    }

    private fun ensureLoaded(context: Context) {
        if (loaded) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CLIPS_JSON, "[]") ?: "[]"
        clips.clear()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val text = obj.optString("text", "")
                if (text.isNotEmpty()) {
                    clips.add(
                        ClipItem(
                            id = obj.optLong("id", System.currentTimeMillis() + i),
                            text = text,
                            timestampMs = obj.optLong("ts", System.currentTimeMillis()),
                            isPinned = obj.optBoolean("pinned", false)
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        loaded = true
    }

    private fun pruneExpiredLocked(retentionHours: Int) {
        val now = System.currentTimeMillis()
        if (retentionHours > 0) {
            val maxAgeMs = retentionHours.toLong() * 3600_000L
            clips.removeAll { !it.isPinned && (now - it.timestampMs > maxAgeMs) }
        }
        val unpinned = clips.filter { !it.isPinned }.sortedByDescending { it.timestampMs }
        if (unpinned.size > MAX_UNPINNED_CLIPS) {
            val dropIds = unpinned.drop(MAX_UNPINNED_CLIPS).map { it.id }.toSet()
            clips.removeAll { !it.isPinned && dropIds.contains(it.id) }
        }
    }

    private fun persistLocked(context: Context) {
        try {
            val arr = JSONArray()
            for (c in clips) {
                arr.put(JSONObject().apply {
                    put("id", c.id)
                    put("text", c.text)
                    put("ts", c.timestampMs)
                    put("pinned", c.isPinned)
                })
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CLIPS_JSON, arr.toString())
                .apply()
        } catch (_: Throwable) {
        }
    }
}
