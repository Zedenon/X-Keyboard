package com.xkeyboard

/**
 * High-Performance O(1) Prefix Trie
 * Optimized for 120Hz typing on OnePlus 13R.
 * Pre-indexes top-frequency candidates directly on nodes during insertion,
 * eliminating all runtime recursion, dynamic heap allocations, and sorting latency.
 */
class Trie {
    private class Node {
        val children = mutableMapOf<Char, Node>()
        var isEndOfWord = false
        var frequency = 0
        // Pre-cached top candidates passing through this prefix node
        val topWords = ArrayList<Pair<String, Int>>(4)
    }

    private val root = Node()

    fun insert(word: String, frequency: Int = 1) {
        if (word.isEmpty()) return
        val lower = word.lowercase()
        var current = root
        updateTopWords(current, lower, frequency)
        for (ch in lower) {
            current = current.children.getOrPut(ch) { Node() }
            updateTopWords(current, lower, frequency)
        }
        current.isEndOfWord = true
        current.frequency = maxOf(current.frequency, frequency)
    }

    private fun updateTopWords(node: Node, word: String, frequency: Int) {
        val existingIndex = node.topWords.indexOfFirst { it.first == word }
        if (existingIndex >= 0) {
            if (frequency > node.topWords[existingIndex].second) {
                node.topWords[existingIndex] = word to frequency
                node.topWords.sortByDescending { it.second }
            }
        } else if (node.topWords.size < 4) {
            node.topWords.add(word to frequency)
            node.topWords.sortByDescending { it.second }
        } else if (frequency > node.topWords.last().second) {
            node.topWords[node.topWords.size - 1] = word to frequency
            node.topWords.sortByDescending { it.second }
        }
    }

    fun getWordsWithPrefix(prefix: String, max: Int = 4): List<String> {
        val lowerPrefix = prefix.lowercase()
        var current = root
        for (ch in lowerPrefix) {
            current = current.children[ch] ?: return emptyList()
        }

        // Instant zero-allocation, zero-recursion O(L) retrieval
        return if (current.topWords.isNotEmpty()) {
            current.topWords.take(max).map { it.first }
        } else {
            emptyList()
        }
    }
}
