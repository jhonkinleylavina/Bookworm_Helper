package com.bookwormhelper.ocr

/** [label] is null when the tile is empty or unreadable; [glyph] is what was seen, if anything. */
class Tile(val label: String?, val certain: Boolean, val glyph: Glyph?)

class TileRecognizer(private val templates: TemplateStore) {

    /** Reads an image cropped to the 4x4 board, row by row. */
    fun read(board: PixelImage): List<Tile> = List(16) { i ->
        val col = i % 4
        val row = i / 4
        classify(
            Glyph.extract(
                board,
                col * board.width / 4, row * board.height / 4,
                (col + 1) * board.width / 4, (row + 1) * board.height / 4,
            )
        )
    }

    private fun classify(glyph: Glyph?): Tile {
        if (glyph == null) return Tile(null, true, null)
        val best = HashMap<String, Float>()
        for ((label, template) in templates.all()) {
            val score = glyph.similarity(template)
            if (score > (best[label] ?: -9f)) best[label] = score
        }
        val ranked = best.entries.sortedByDescending { it.value }
        val top = ranked[0]
        if (top.value < UNREADABLE) return Tile(null, false, glyph)
        val margin = top.value - (ranked.getOrNull(1)?.value ?: 0f)
        return Tile(top.key, top.value >= CERTAIN && margin >= MARGIN, glyph)
    }

    private companion object {
        const val UNREADABLE = 0.62f
        const val CERTAIN = 0.75f
        const val MARGIN = 0.02f
    }
}
