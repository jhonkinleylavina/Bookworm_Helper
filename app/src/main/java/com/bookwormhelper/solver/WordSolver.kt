package com.bookwormhelper.solver

/** Tile labels: "A".."Z", "QU" (one tile, two letters) and "?" (wildcard). */
const val WILDCARD = "?"

/**
 * Words ordered longest first, then alphabetically, so a search can stop at the first hits.
 * The bundled lists are already in that order, because sorting it on a phone takes seconds.
 */
class Dictionary(source: Sequence<String>) {
    val words: Array<String>

    init {
        val list = ArrayList<String>(180_000)
        var sorted = true
        for (word in source) {
            if (word.length < MIN_LENGTH || hasBareQ(word)) continue
            if (sorted && list.isNotEmpty() && ORDER.compare(list.last(), word) > 0) sorted = false
            list += word
        }
        if (!sorted) list.sortWith(ORDER)
        words = list.toTypedArray()
    }

    /** Bit per distinct letter, used to reject most words without counting. */
    val masks = IntArray(words.size) { i ->
        var mask = 0
        for (c in words[i]) mask = mask or (1 shl (c - 'a'))
        mask
    }

    companion object {
        const val MIN_LENGTH = 3
        val ORDER: Comparator<String> = Comparator { a, b ->
            if (a.length != b.length) b.length - a.length else a.compareTo(b)
        }

        /** The game has no plain Q tile, so a Q without a U can never be spelled. */
        private fun hasBareQ(word: String): Boolean {
            var at = word.indexOf('q')
            while (at >= 0) {
                if (at + 1 >= word.length || word[at + 1] != 'u') return true
                at = word.indexOf('q', at + 1)
            }
            return false
        }
    }
}

class WordSolver(private val dictionary: Dictionary) {

    /**
     * Finds words that use each tile at most once, in any order. Null tiles are ignored.
     * Words in [excluded] are skipped and do not count toward [limit].
     */
    fun solve(tiles: List<String?>, limit: Int = 30, excluded: Set<String> = emptySet()): List<String> {
        val available = IntArray(26)
        var wildcards = 0
        for (tile in tiles) when (tile) {
            null -> Unit
            WILDCARD -> wildcards++
            else -> available[tile[0].lowercaseChar() - 'a']++ // "Q" and "QU" are the same tile
        }
        var boardMask = 0
        for (i in 0 until 26) if (available[i] > 0) boardMask = boardMask or (1 shl i)
        if (available[Q] > 0 || wildcards > 0) boardMask = boardMask or (1 shl U)

        val found = ArrayList<String>(limit)
        for (i in dictionary.words.indices) {
            if (found.size >= limit) break
            val missing = dictionary.masks[i] and boardMask.inv()
            if (Integer.bitCount(missing) > wildcards) continue
            val word = dictionary.words[i]
            if (fits(word, available, wildcards) && word !in excluded) found += word
        }
        return found
    }

    private fun fits(word: String, available: IntArray, wildcards: Int): Boolean {
        val left = available.copyOf()
        var spare = wildcards
        var i = 0
        while (i < word.length) {
            val c = word[i] - 'a'
            when {
                left[c] > 0 -> left[c]--
                c == Q -> return false // a wildcard stands for a single letter, not "QU"
                spare > 0 -> spare--
                else -> return false
            }
            i += if (c == Q) 2 else 1
        }
        return true
    }

    private companion object {
        const val Q = 'q' - 'a'
        const val U = 'u' - 'a'
    }
}
