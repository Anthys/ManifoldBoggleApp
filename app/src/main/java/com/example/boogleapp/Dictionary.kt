package com.example.boogleapp

import android.content.Context

/**
 * The word list (assets/OUT_WORDS.txt: lowercase a–z, one word per line, sorted).
 * Loaded once per process; words and prefixes are looked up by binary search.
 */
class Dictionary private constructor(private val words: Array<String>) {

    fun contains(word: String): Boolean = words.binarySearch(word) >= 0

    /** True if at least one word starts with [prefix] (including [prefix] itself). */
    fun hasPrefix(prefix: String): Boolean {
        val i = words.binarySearch(prefix)
        if (i >= 0) return true
        val insertion = -i - 1
        return insertion < words.size && words[insertion].startsWith(prefix)
    }

    companion object {
        @Volatile private var instance: Dictionary? = null

        /** Returns the dictionary, loading it on first use. Blocking: call it off the main thread. */
        fun get(context: Context): Dictionary =
            instance ?: synchronized(this) {
                instance ?: load(context.applicationContext).also { instance = it }
            }

        private fun load(context: Context): Dictionary {
            val words = context.assets.open("OUT_WORDS.txt").bufferedReader().useLines { lines ->
                lines.map { it.trim() }.filter { it.isNotEmpty() }.toList().toTypedArray()
            }
            // Binary search needs a sorted array; the generated file is sorted, but don't rely on it.
            if ((1 until words.size).any { words[it - 1] > words[it] }) words.sort()
            return Dictionary(words)
        }
    }
}
