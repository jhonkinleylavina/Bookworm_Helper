package com.bookwormhelper.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.bookwormhelper.ocr.Tile
import com.bookwormhelper.solver.WILDCARD

/** Words to show: likely ones first, then rare ones the game may refuse. */
class Suggestions(val common: List<String>, val rare: List<String>)

/** Detected letters, suggested words, and the letter picker used for corrections. */
@SuppressLint("ViewConstructor")
class SuggestionPanel(context: Context, private val listener: Listener) : LinearLayout(context) {
    interface Listener {
        fun onCalibrate()
        fun onHide()
        fun onQuit()
        fun onCorrect(index: Int, label: String?)
        fun onReject(word: String)
        fun onUndoReject(word: String)
    }

    val header = label("Bookworm Helper", 13f)
    private val status = label("", 12f).apply { setTextColor(0xFFFFD166.toInt()) }
    private val letters = GridLayout(context).apply { columnCount = 4 }
    private val content = LinearLayout(context).apply { orientation = VERTICAL }
    private val scroll = ScrollView(context).apply { addView(content) }
    private var shownTiles = emptyList<Tile>()
    private var words = Suggestions(emptyList(), emptyList())

    init {
        orientation = VERTICAL
        setPadding(context.dp(8), context.dp(4), context.dp(8), context.dp(8))
        background = GradientDrawable().apply {
            setColor(0xEE1E1E1E.toInt())
            cornerRadius = context.dp(10).toFloat()
        }
        val width = context.dp(200)
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(header, LayoutParams(0, context.dp(34), 1f))
            addView(button("\u2013", "Hide panel") { listener.onHide() })
            addView(button("\u2715", "Quit") { listener.onQuit() })
        }, LayoutParams(width, WRAP_CONTENT))
        addView(status, LayoutParams(width, WRAP_CONTENT))
        addView(letters)
        addView(scroll, LayoutParams(width, context.dp(140)))
        addView(button("Calibrate board", "Calibrate board") { listener.onCalibrate() },
            LayoutParams(MATCH_PARENT, context.dp(34)))
        setStatus("")
    }

    fun setStatus(text: String) {
        status.text = text
        status.visibility = if (text.isEmpty()) GONE else VISIBLE
        status.setOnClickListener(null)
        status.isClickable = false
        status.minHeight = 0
    }

    /** Replaces the status line with an undo button for a word that was just hidden. */
    fun offerUndo(word: String) {
        setStatus("Hid ${word.uppercase()} \u00B7 Undo")
        status.minHeight = context.dp(32)
        status.setOnClickListener { listener.onUndoReject(word) }
    }

    fun show(tiles: List<Tile>, words: Suggestions) {
        this.words = words
        // Start a new board at its best words, but keep the place when a word is hidden.
        if (tiles !== shownTiles) scroll.scrollTo(0, 0)
        shownTiles = tiles
        letters.removeAllViews()
        tiles.forEachIndexed { i, tile ->
            val text = when (tile.label) { null -> "\u00B7"; "QU" -> "Qu"; else -> tile.label }
            letters.addView(button(text, "Tile ${i + 1}: $text") { pick(i) }.apply {
                if (!tile.certain) setTextColor(0xFFFF8A65.toInt())
            }, context.dp(50), context.dp(30))
        }
        showWords()
    }

    private fun showWords() {
        content.removeAllViews()
        if (words.common.isEmpty() && words.rare.isEmpty()) content.addView(label("No words found", 14f))
        for (word in words.common) content.addView(row(word, Color.WHITE))
        if (words.rare.isNotEmpty()) {
            content.addView(label("Less common", 11f).apply { setTextColor(0xFFFFD166.toInt()) })
            for (word in words.rare) content.addView(row(word, 0xFF9E9E9E.toInt()))
        }
    }

    private fun row(word: String, color: Int) = LinearLayout(context).apply {
        addView(label("${word.uppercase()}  ${word.length}", 15f).apply {
            setTextColor(color)
            maxLines = 1
        }, LayoutParams(0, context.dp(32), 1f))
        addView(button("\u2715", "Hide $word") { listener.onReject(word) }.apply {
            setTextColor(0xFF9E9E9E.toInt())
        }, LayoutParams(context.dp(44), context.dp(32)))
    }

    private fun pick(index: Int) {
        content.removeAllViews()
        content.addView(label("Correct letter for tile ${index + 1}:", 12f))
        val grid = GridLayout(context).apply { columnCount = 5 }
        val choices = ('A'..'Z').filter { it != 'Q' }.map { it.toString() } + listOf("QU", WILDCARD, null)
        for (choice in choices) {
            val text = when (choice) { null -> "empty"; "QU" -> "Qu"; else -> choice }
            grid.addView(button(text, "Set $text") { listener.onCorrect(index, choice) }, context.dp(40), context.dp(34))
        }
        content.addView(grid)
        content.addView(button("Cancel", "Cancel correction") { showWords() })
    }

    private fun label(value: String, size: Float) = TextView(context).apply {
        text = value
        textSize = size
        gravity = Gravity.CENTER_VERTICAL
        setTextColor(Color.WHITE)
    }

    private fun button(value: String, description: String, action: () -> Unit) = label(value, 15f).apply {
        gravity = Gravity.CENTER
        minWidth = context.dp(34)
        minHeight = context.dp(30)
        if (value.length > 2) textSize = 11f
        contentDescription = description
        setOnClickListener { action() }
    }
}
