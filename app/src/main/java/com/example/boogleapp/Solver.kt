package com.example.boogleapp

/** Finds every dictionary word that can be traced on a square board of letters. */
class Solver(
    private val dictionary: Dictionary,
    /** size × size letters, row by row. */
    private val grid: Array<String>,
    private val size: Int,
    private val minWordLength: Int,
    /** A word may use the same cell more than once (never twice in a row). */
    private val returnLetters: Boolean,
    /** The board wraps around: opposite edges are neighbours. */
    private val goThroughEdges: Boolean,
) {
    private val letters = Array(grid.size) { grid[it].lowercase() }
    private val neighbors: Array<IntArray> = Array(size * size) { neighborsOf(it) }
    private val visited = BooleanArray(size * size)
    private val found = HashSet<String>()

    /** Words found, longest first, then alphabetically, in uppercase. */
    fun solve(): List<String> {
        for (cell in letters.indices) {
            extend(cell, letters[cell])
        }
        return found.map { it.uppercase() }
            .sortedWith(compareByDescending<String> { it.length }.thenBy { it })
    }

    private fun extend(cell: Int, word: String) {
        if (!dictionary.hasPrefix(word)) return
        if (word.length >= minWordLength && dictionary.contains(word)) found.add(word)
        visited[cell] = true
        for (next in neighbors[cell]) {
            if (returnLetters || !visited[next]) {
                extend(next, word + letters[next])
            }
        }
        visited[cell] = false
    }

    private fun neighborsOf(cell: Int): IntArray {
        val x = cell % size
        val y = cell / size
        val result = LinkedHashSet<Int>()
        for (dy in -1..1) for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            var nx = x + dx
            var ny = y + dy
            if (goThroughEdges) {
                nx = nx.mod(size)
                ny = ny.mod(size)
            } else if (nx !in 0 until size || ny !in 0 until size) {
                continue
            }
            val n = nx + ny * size
            if (n != cell) result.add(n) // on tiny wrapped boards a cell can neighbour itself
        }
        return result.toIntArray()
    }
}
