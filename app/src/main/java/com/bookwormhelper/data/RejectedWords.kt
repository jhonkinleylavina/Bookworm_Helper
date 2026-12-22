package com.bookwormhelper.data

import android.content.Context
import java.io.File

/** Words the user has hidden because the game refused them. Thread-safe. */
class RejectedWords(private val file: File) {
    @Volatile
    private var words: Set<String> =
        if (file.exists()) file.readLines().filter { it.isNotBlank() }.toSet() else emptySet()

    /** An unchanging snapshot, safe to use on another thread. */
    fun all(): Set<String> = words

    fun add(word: String) = save { it + word }

    fun remove(word: String) = save { it - word }

    fun clear() = save { emptySet() }

    @Synchronized
    private fun save(change: (Set<String>) -> Set<String>) {
        words = change(words)
        file.writeText(words.joinToString("\n"))
    }

    companion object {
        @Volatile
        private var shared: RejectedWords? = null

        /** One instance for the app, so the main screen and the overlay always agree. */
        fun get(context: Context): RejectedWords = shared ?: synchronized(this) {
            shared ?: RejectedWords(File(context.applicationContext.filesDir, "rejected.txt")).also { shared = it }
        }
    }
}
