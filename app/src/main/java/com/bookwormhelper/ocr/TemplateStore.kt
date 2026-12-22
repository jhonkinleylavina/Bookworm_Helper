package com.bookwormhelper.ocr

import java.io.File

/** Built-in letter shapes plus those learned from the user's corrections. Thread-safe. */
class TemplateStore(builtIn: Sequence<String>, private val learnedFile: File?) {
    private val base = builtIn.mapNotNull(Glyph::parse).toList()
    private var learned = learnedFile?.takeIf { it.exists() }?.readLines()?.mapNotNull(Glyph::parse).orEmpty()

    @Synchronized
    fun all(): List<Pair<String, Glyph>> = learned + base

    @Synchronized
    fun learn(label: String, glyph: Glyph) {
        // Drop older lessons about the same shape, so a mistaken correction can be corrected.
        val others = learned.filter { it.second.similarity(glyph) < SAME_SHAPE }
        learned = (others + (label to glyph)).takeLast(MAX_LEARNED)
        learnedFile?.writeText(learned.joinToString("\n") { (l, g) -> g.serialize(l) })
    }

    private companion object {
        const val SAME_SHAPE = 0.93f
        const val MAX_LEARNED = 100
    }
}
