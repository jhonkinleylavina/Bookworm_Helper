package com.bookwormhelper.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.TextView

/** Floating button: green while watching, grey while paused, red once capture has stopped. */
@SuppressLint("ViewConstructor")
class BubbleView(context: Context) : TextView(context) {
    enum class State(val color: Int, val symbol: String) {
        WATCHING(0xE63E7D1E.toInt(), "W"),
        PAUSED(0xE6666666.toInt(), "II"),
        STOPPED(0xE6B3261E.toInt(), "\u21BB"),
    }

    private val circle = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setStroke(context.dp(2), Color.WHITE)
    }

    var state = State.PAUSED
        set(value) {
            field = value
            circle.setColor(value.color)
            text = value.symbol
        }

    init {
        width = context.dp(48)
        height = context.dp(48)
        gravity = Gravity.CENTER
        textSize = 18f
        setTextColor(Color.WHITE)
        background = circle
        contentDescription = "Bookworm Helper: rescan"
        state = State.PAUSED
    }
}
