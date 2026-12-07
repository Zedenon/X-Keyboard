package com.xkeyboard

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.min

/**
 * PredictionEngine
 *
 * Volatile Architecture (100% Offline, Zero Disk Persistence).
 * Words and bigram sequences learned in the session reside purely in RAM.
 * Zero data is committed to disk (SharedPreferences/SQLite/files).
 * Features high-precision auto-correction and adaptive next-word predictions.
 */
class PredictionEngine(private val context: Context) {

    private val trie = Trie()
    private val allWords = mutableSetOf<String>()

    // Volatile RAM-only learned data structures
    private val volatileUserWords = ConcurrentHashMap<String, Int>()
    private val volatileCasingMap = ConcurrentHashMap<String, String>()
    private val volatileBigrams = ConcurrentHashMap<Pair<String, String>, Int>()

    private val lock = Any()
    private var loaded = false

    // Natural English Contractions Map
    private val commonContractions = mapOf(
        "dont" to "don't",
        "cant" to "can't",
        "wont" to "won't",
        "im" to "I'm",
        "youre" to "you're",
        "theyre" to "they're",
        "weve" to "we've",
        "ive" to "I've",
        "ill" to "I'll",
        "youll" to "you'll",
        "theyll" to "they'll",
        "id" to "I'd",
        "youd" to "you'd",
        "theyve" to "they've",
        "youve" to "you've",
        "isnt" to "isn't",
        "arent" to "aren't",
        "wasnt" to "wasn't",
        "werent" to "weren't",
        "hasnt" to "hasn't",
        "havent" to "haven't",
        "hadnt" to "hadn't",
        "didnt" to "didn't",
        "doesnt" to "doesn't",
        "couldnt" to "couldn't",
        "shouldnt" to "shouldn't",
        "wouldnt" to "wouldn't",
        "thats" to "that's",
        "whats" to "what's",
        "wheres" to "where's",
        "whens" to "when's",
        "whos" to "who's",
        "hows" to "how's",
        "theres" to "there's",
        "heres" to "here's",
        "lets" to "let's"
    )

    // Common High-Frequency Typo Replacements
    private val commonTypos = mapOf(
        "teh" to "the",
        "adn" to "and",
        "recieve" to "receive",
        "seperate" to "separate",
        "definately" to "definitely",
        "untill" to "until",
        "tommorrow" to "tomorrow",
        "truely" to "truly",
        "woudl" to "would",
        "shoudl" to "should",
        "coudl" to "could",
        "thsi" to "this",
        "whast" to "what",
        "gppd" to "good",
        "knwo" to "know",
        "peopel" to "people",
        "beacuse" to "because",
        "becuase" to "because",
        "acheive" to "achieve",
        "beleive" to "believe",
        "occured" to "occurred",
        "occurr" to "occur",
        "wierd" to "weird",
        "alot" to "a lot",
        "neccessary" to "necessary",
        "freind" to "friend",
        "goverment" to "government",
        "enviroment" to "environment",
        "wich" to "which",
        "remeber" to "remember"
    )

    private val commonNextWords = mapOf(
        "how" to listOf("are", "is", "do", "can", "about"),
        "what" to listOf("is", "are", "do", "happened", "about"),
        "where" to listOf("are", "is", "can", "did", "to"),
        "when" to listOf("will", "is", "do", "can", "are"),
        "who" to listOf("is", "are", "was", "will"),
        "why" to listOf("do", "did", "are", "not", "is"),
        "thank" to listOf("you", "so", "very", "much"),
        "thanks" to listOf("for", "a", "lot", "bro", "so"),
        "i" to listOf("am", "have", "will", "can", "would", "think", "love", "want", "need"),
        "you" to listOf("are", "can", "have", "know", "will", "want", "like", "need"),
        "we" to listOf("are", "can", "will", "have", "need", "should"),
        "they" to listOf("are", "were", "have", "will"),
        "he" to listOf("is", "was", "will", "has"),
        "she" to listOf("is", "was", "will", "has"),
        "it" to listOf("is", "was", "will", "would", "looks", "has"),
        "good" to listOf("morning", "night", "job", "luck", "to", "day", "afternoon"),
        "nice" to listOf("to", "one", "day", "pic", "work"),
        "see" to listOf("you", "the", "this", "later", "what"),
        "let" to listOf("me", "us", "go", "know"),
        "can" to listOf("you", "i", "we", "be", "do"),
        "will" to listOf("be", "you", "have", "do", "see"),
        "have" to listOf("a", "been", "to", "done", "great"),
        "take" to listOf("care", "your", "it", "time"),
        "oneplus" to listOf("13r", "phone", "is", "device"),
        "are" to listOf("you", "we", "they", "there"),
        "is" to listOf("it", "that", "this", "there", "good")
    )

    private val starterWords = listOf("I", "The", "What", "How", "Thanks", "Can")

    private val prefs: SharedPreferences? by lazy {
        try {
            context.getSharedPreferences("xkeyboard_prediction", Context.MODE_PRIVATE)
        } catch (e: Throwable) {
            null
        }
    }

    fun load() {
        synchronized(lock) {
            if (loaded) return

            // 1. Wipe any historical residual disk persistence to guarantee 100% Volatile Zero Disk Storage
            try {
                prefs?.edit()?.clear()?.apply()
            } catch (e: Throwable) {
                // Ignore
            }

            // 2. Load baseline static dictionary from packaged assets (read-only)
            try {
                context.assets.open("words.txt").bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            val parts = trimmed.split(" ")
                            val word = parts[0].lowercase()
                            val freq = if (parts.size > 1) parts[1].toIntOrNull() ?: 1 else 1
                            if (word.isNotEmpty()) {
                                trie.insert(word, freq)
                                allWords.add(word)
                            }
                        }
                    }
                }
            } catch (e: Throwable) {
                listOf(
                    "the" to 100000, "be" to 99000, "to" to 98000, "of" to 97000, "and" to 96000,
                    "a" to 95000, "in" to 94000, "that" to 93000, "have" to 92000, "i" to 91000,
                    "it" to 90000, "for" to 89000, "not" to 88000, "on" to 87000, "with" to 86000,
                    "he" to 85000, "as" to 84000, "you" to 83000, "do" to 82000, "at" to 81000,
                    "this" to 80000, "but" to 79000, "his" to 78000, "by" to 77000, "from" to 76000
                ).forEach { (word, freq) ->
                    trie.insert(word, freq)
                    allWords.add(word)
                }
            }

            loaded = true
        }
    }

    /**
     * Determines high-confidence auto-correction for spacebar auto-replace.
     * Returns null if word is valid or no high-confidence correction exists.
     */
    fun getAutoCorrection(rawWord: String): String? {
        val trimmed = rawWord.trim()
        val lower = trimmed.lowercase()
        if (lower.length < 2) return null

        val isTitleCase = trimmed.isNotEmpty() && trimmed[0].isUpperCase() && (trimmed.length == 1 || trimmed.substring(1).all { it.isLowerCase() })
        val isAllUpper = trimmed.length >= 2 && trimmed.all { it.isUpperCase() }

        fun applyCase(w: String): String = when {
            isAllUpper -> w.uppercase()
            isTitleCase -> w.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            else -> w
        }

        // 1. Direct contraction match (e.g. dont -> don't, im -> I'm)
        commonContractions[lower]?.let { return applyCase(it) }

        // 2. Direct common typo match (e.g. teh -> the, recieve -> receive)
        commonTypos[lower]?.let { return applyCase(it) }

        // 3. If already in dictionary or volatile learned words, no auto-correction needed
        if (allWords.contains(lower) || volatileUserWords.containsKey(lower)) {
            return null
        }

        // 4. Fuzzy typo suggestion (Levenshtein distance <= 2)
        val typoFixes = findSpellingSuggestions(lower, 1)
        if (typoFixes.isNotEmpty()) {
            val candidate = typoFixes.first()
            val dist = computeLevenshtein(lower, candidate.lowercase())
            // Only auto-correct if very close: distance 1 (e.g. woudl->would), or distance 2 for words >= 5 chars
            if (dist == 1 || (dist == 2 && lower.length >= 5)) {
                return applyCase(candidate)
            }
        }

        return null
    }

    /**
     * Frequency-ranked suggestion retrieval with volatile memory ranking.
     */
    fun getSuggestions(currentWord: String, previousWord: String?): List<String> {
        try {
            if (!loaded) load()
            val rawCurr = currentWord.trim()
            val cleanCurr = rawCurr.lowercase()
            val cleanPrev = previousWord?.trim()?.lowercase()
            val results = mutableListOf<String>()

            synchronized<Unit>(lock) {
                if (cleanCurr.isNotEmpty()) {
                    // Casing style detector for natural user casing reproduction
                    val isAllUpper = rawCurr.length >= 2 && rawCurr.all { it.isUpperCase() }
                    val isTitleCase = rawCurr.isNotEmpty() && rawCurr[0].isUpperCase() && (rawCurr.length == 1 || rawCurr.substring(1).all { it.isLowerCase() })

                    fun formatCasing(w: String): String {
                        val knownCustomCasing = volatileCasingMap[w.lowercase()]
                        if (knownCustomCasing != null && !isAllUpper && !isTitleCase) {
                            return knownCustomCasing
                        }
                        return when {
                            isAllUpper -> w.uppercase()
                            isTitleCase -> w.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                            else -> w
                        }
                    }

                    // 1. Check for high-confidence auto-correction
                    val autoCorr = getAutoCorrection(rawCurr)
                    if (autoCorr != null) {
                        results.add(autoCorr)
                        if (rawCurr.length >= 2 && rawCurr != autoCorr) {
                            results.add(rawCurr)
                        }
                    } else if (rawCurr.length >= 2 && !allWords.contains(cleanCurr)) {
                        // User typed a custom novel word (e.g. name, term, handle): surface at pos 0 so tapping learns it
                        results.add(rawCurr)
                    }

                    // 2. Volatile Learned User Words matching prefix (Highest Priority in RAM)
                    val volatileMatches = volatileUserWords.filterKeys { it.startsWith(cleanCurr) }
                        .entries.sortedByDescending { it.value }
                        .take(3)
                        .map { formatCasing(it.key) }
                    for (vm in volatileMatches) {
                        if (!results.contains(vm) && results.size < 4) {
                            results.add(vm)
                        }
                    }

                    // 3. Bigram-boosted prefix matches (if previous word forms a learned bigram)
                    if (!cleanPrev.isNullOrEmpty()) {
                        val bigramBoosted = volatileBigrams.filter { it.key.first == cleanPrev && it.key.second.startsWith(cleanCurr) }
                            .entries.sortedByDescending { it.value }
                            .map { formatCasing(it.key.second) }
                        for (bb in bigramBoosted) {
                            if (!results.contains(bb) && results.size < 4) {
                                results.add(bb)
                            }
                        }

                        // Also check common conversational bigrams
                        commonNextWords[cleanPrev]?.filter { it.startsWith(cleanCurr) }?.forEach { nextW ->
                            val formatted = formatCasing(nextW)
                            if (!results.contains(formatted) && results.size < 4) {
                                results.add(formatted)
                            }
                        }
                    }

                    // 4. Standard Frequency-Ranked Dictionary Completions from Trie
                    val prefixMatches = trie.getWordsWithPrefix(cleanCurr, 5)
                    for (w in prefixMatches) {
                        val formatted = formatCasing(w)
                        if (!results.contains(formatted) && results.size < 4) {
                            results.add(formatted)
                        }
                    }

                    // 5. Intelligent Typo Correction (Levenshtein distance <= 2)
                    if (results.size < 4) {
                        val typoFixes = findSpellingSuggestions(cleanCurr, 4 - results.size)
                        for (fix in typoFixes) {
                            val formatted = formatCasing(fix)
                            if (!results.contains(formatted) && results.size < 4) {
                                results.add(formatted)
                            }
                        }
                    }
                } else if (!cleanPrev.isNullOrEmpty()) {
                    // Next-Word Prediction when user finished a word
                    // 1. Learned Volatile RAM Bigrams
                    volatileBigrams.filter { it.key.first == cleanPrev }
                        .entries.sortedByDescending { it.value }
                        .take(4)
                        .forEach { entry ->
                            val word = volatileCasingMap[entry.key.second] ?: entry.key.second
                            if (!results.contains(word)) results.add(word)
                        }

                    // 2. High-Frequency Common Next Words
                    commonNextWords[cleanPrev]?.forEach {
                        if (!results.contains(it) && results.size < 4) results.add(it)
                    }
                } else {
                    // Empty state sentence starters
                    starterWords.forEach {
                        if (results.size < 4) results.add(it)
                    }
                }
            }

            if (results.isEmpty()) {
                results.addAll(listOf("I", "the", "you", "and"))
            }

            return results.distinct().take(4)
        } catch (e: Throwable) {
            return listOf("I", "the", "you", "and")
        }
    }

    private fun findSpellingSuggestions(query: String, maxCount: Int): List<String> {
        if (query.length < 3) return emptyList()
        val candidates = mutableListOf<Pair<String, Int>>()

        // First prioritize user volatile words
        for ((word, count) in volatileUserWords) {
            if (abs(word.length - query.length) > 1) continue
            val dist = computeLevenshtein(query, word)
            if (dist in 1..2) {
                candidates.add(word to (dist - min(count, 3)))
            }
        }

        // Then general dictionary (bounded fast scan)
        var examined = 0
        for (word in allWords) {
            if (abs(word.length - query.length) > 1) continue
            if (word.first() != query.first()) continue

            val dist = computeLevenshtein(query, word)
            if (dist in 1..2) {
                candidates.add(word to dist)
                if (candidates.size > 8) break
            }
            examined++
            if (examined > 80) break
        }

        return candidates.sortedBy { it.second }.map { it.first }.distinct().take(maxCount)
    }

    private fun computeLevenshtein(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }
        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j

        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = min(
                    dp[i - 1][j] + 1,
                    min(dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
                )
            }
        }
        return dp[s1.length][s2.length]
    }

    /**
     * Learns a word into volatile RAM memory.
     * Preserves exact original casing and boosts prefix frequency.
     * ZERO writes to disk.
     */
    fun learnWord(rawWord: String): Boolean {
        try {
            val trimmed = rawWord.trim()
            val lower = trimmed.lowercase()
            if (lower.length < 2) return false
            var isNew = false

            synchronized<Unit>(lock) {
                isNew = !allWords.contains(lower)
                val count = (volatileUserWords[lower] ?: 0) + 1
                volatileUserWords[lower] = count
                volatileCasingMap[lower] = trimmed // Preserve original casing (e.g. OnePlus, Nitu)
                trie.insert(lower, 200000 + count * 5000)
                allWords.add(lower)

                // Maintain bounded volatile RAM memory
                if (volatileUserWords.size > 2500) {
                    val top = volatileUserWords.entries.sortedByDescending { it.value }.take(1800)
                    volatileUserWords.clear()
                    top.forEach { volatileUserWords[it.key] = it.value }
                }
            }
            return isNew
        } catch (e: Throwable) {
            return false
        }
    }

    /**
     * Learns a bigram transition into volatile RAM memory.
     * ZERO writes to disk.
     */
    fun learnBigram(prev: String?, curr: String) {
        try {
            if (curr.isBlank()) return
            val w2 = curr.trim().lowercase()
            if (w2.length < 2) return

            synchronized<Unit>(lock) {
                if (!prev.isNullOrBlank()) {
                    val w1 = prev.trim().lowercase()
                    if (w1.length >= 2) {
                        volatileBigrams.merge(w1 to w2, 1, Int::plus)
                    }
                }

                if (volatileBigrams.size > 1800) {
                    val top = volatileBigrams.entries.sortedByDescending { it.value }.take(1200)
                    volatileBigrams.clear()
                    top.forEach { volatileBigrams[it.key] = it.value }
                }
            }
        } catch (e: Throwable) {
            // Ignore
        }
    }

    fun recordTypedWord(rawWord: String, prevWord: String?) {
        learnWord(rawWord)
        learnBigram(prevWord, rawWord)
    }

    /**
     * Volatile Architecture Guarantee:
     * Completely empty no-op. Never saves user data to persistent storage.
     */
    fun save() {
        // Zero persistent disk writes. Volatile in-memory learning only.
    }
}
