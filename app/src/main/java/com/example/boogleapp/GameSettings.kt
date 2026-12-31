package com.example.boogleapp

import android.content.Context
import androidx.preference.PreferenceManager

/** Game settings, persisted in the default SharedPreferences (edited by [SettingsActivity]). */
data class GameSettings(
    val boardSize: Int,
    val timerSeconds: Long,
    val minWordLength: Int,
    val returnLetters: Boolean,
    val goThroughEdges: Boolean,
) {
    companion object {
        const val KEY_BOARD_SIZE = "board_size"
        const val KEY_TIMER_SECONDS = "timer_seconds"
        const val KEY_MIN_WORD_LENGTH = "min_word_length"
        const val KEY_RETURN_LETTERS = "return_letters"
        const val KEY_GO_THROUGH_EDGES = "go_through_edges"

        val BOARD_SIZE_RANGE = 3..7
        val TIMER_SECONDS_RANGE = 10L..3600L
        val MIN_WORD_LENGTH_RANGE = 2..8

        fun load(context: Context): GameSettings {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            // List/EditText preferences store strings; fall back to defaults on anything invalid.
            fun intPref(key: String, default: Int, range: IntRange) =
                (prefs.getString(key, null)?.toIntOrNull() ?: default).coerceIn(range)
            return GameSettings(
                boardSize = intPref(KEY_BOARD_SIZE, 4, BOARD_SIZE_RANGE),
                timerSeconds = (prefs.getString(KEY_TIMER_SECONDS, null)?.toLongOrNull() ?: 180L)
                    .coerceIn(TIMER_SECONDS_RANGE),
                minWordLength = intPref(KEY_MIN_WORD_LENGTH, 3, MIN_WORD_LENGTH_RANGE),
                returnLetters = prefs.getBoolean(KEY_RETURN_LETTERS, false),
                goThroughEdges = prefs.getBoolean(KEY_GO_THROUGH_EDGES, false),
            )
        }
    }
}
