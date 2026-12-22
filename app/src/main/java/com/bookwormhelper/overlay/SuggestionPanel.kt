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

/** Detected letters, suggested words, and the letter picker used for corrections. */
@SuppressLint("ViewConstructor")
class SuggestionPanel(context: Context, private val listener: Listener) : LinearLayout(context) {
    interface Listener {
        fun onCalibrate()
        fun onHide()
        fun onQuit()
        fun onCorrect(index: Int, label: String?)
    }

    val header = label("Bookworm Helper", 13f)
    private val status = label("", 12f).apply { setTextColor(0xFFFFD166.toInt()) }
    private val letters = GridLayout(context).apply { columnCount = 4 }
    private val content = LinearLayout(context).apply { orientation = VERTICAL }
    private var words = emptyList<String>()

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
        addView(ScrollView(context).apply { addView(content) }, LayoutParams(width, context.dp(130)))
        addView(button("Calibrate board", "Calibrate board") { listener.onCalibrate() },
            LayoutParams(MATCH_PARENT, context.dp(34)))
        setStatus("")
    }

    fun setStatus(text: String) {
        status.text = text
        status.visibility = if (text.isEmpty()) GONE else VISIBLE
    }

    fun show(tiles: List<Tile>, words: List<String>) {
        this.words = words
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
        if (words.isEmpty()) content.addView(label("No words found", 14f))
        for (word in words) content.addView(label("${word.uppercase()}  ${word.length}", 16f))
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
