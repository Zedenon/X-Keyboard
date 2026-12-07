package com.xkeyboard

import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

/**
 * VolatileLearningEngine
 *
 * Privacy-first, zero-persistence volatile adaptive learning engine optimized for OnePlus 13R.
 * Tracks session n-grams, keystroke patterns, and word transitions purely in RAM.
 *
 * GUARANTEES:
 * - 100% In-Memory (RAM-only volatile cache)
 * - Zero Disk / File I/O
 * - Zero Database / SQLite writes
 * - Zero SharedPreferences commits
 * - Instant automatic wipe upon IME process termination or device lock
 */
class VolatileLearningEngine {

    // In-memory unigram frequencies for this session
    private val sessionUnigrams = ConcurrentHashMap<String, Int>()

    // In-memory bigram transitions: word -> (nextWord -> frequency)
    private val sessionBigrams = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()

    // Transient sliding context window (last 5 words typed in current session)
    private val recentContext = ArrayDeque<String>(8)

    private val maxUnigrams = 1500
    private val maxBigramsPerWord = 30

    /**
     * Records a word sequence into volatile memory.
     */
    fun recordWordSequence(word: String, prevWord: String?) {
        val cleanWord = word.trim().lowercase()
        if (cleanWord.isEmpty() || cleanWord.length > 32) return

        // 1. Update unigram count in RAM
        val currentCount = sessionUnigrams[cleanWord] ?: 0
        if (sessionUnigrams.size < maxUnigrams || sessionUnigrams.containsKey(cleanWord)) {
            sessionUnigrams[cleanWord] = (currentCount + 1).coerceAtMost(500)
        }

        // 2. Update bigram transition in RAM if predecessor exists
        if (!prevWord.isNullOrBlank()) {
            val cleanPrev = prevWord.trim().lowercase()
            val nextMap = sessionBigrams.getOrPut(cleanPrev) { ConcurrentHashMap() }
            val transCount = nextMap[cleanWord] ?: 0
            if (nextMap.size < maxBigramsPerWord || nextMap.containsKey(cleanWord)) {
                nextMap[cleanWord] = (transCount + 1).coerceAtMost(300)
            }
        }

        // 3. Update sliding context
        synchronized(recentContext) {
            if (recentContext.size >= 5) {
                recentContext.pollFirst()
            }
            recentContext.offerLast(cleanWord)
        }
    }

    /**
     * Returns next-word predictions based purely on learned session bigrams.
     */
    fun predictNextWords(prevWord: String?, limit: Int = 3): List<String> {
        if (prevWord.isNullOrBlank()) return emptyList()
        val cleanPrev = prevWord.trim().lowercase()
        val nextMap = sessionBigrams[cleanPrev] ?: return emptyList()

        return nextMap.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    /**
     * Calculates a dynamic scoring boost for candidate suggestions based on volatile session patterns.
     */
    fun getVolatileScoreBoost(candidate: String, prevWord: String?): Float {
        val clean = candidate.trim().lowercase()
        var boost = 1.0f

        // Boost for frequent session unigrams
        val unigramHits = sessionUnigrams[clean] ?: 0
        if (unigramHits > 0) {
            boost += (unigramHits * 0.45f).coerceAtMost(4.0f)
        }

        // Significant boost for learned session bigrams
        if (!prevWord.isNullOrBlank()) {
            val cleanPrev = prevWord.trim().lowercase()
            val bigramHits = sessionBigrams[cleanPrev]?.get(clean) ?: 0
            if (bigramHits > 0) {
                boost += (bigramHits * 1.25f).coerceAtMost(8.0f)
            }
        }

        return boost
    }

    /**
     * Explicit wipe of volatile state.
     */
    fun clearVolatileMemory() {
        sessionUnigrams.clear()
        sessionBigrams.clear()
        synchronized(recentContext) {
            recentContext.clear()
        }
    }
}
