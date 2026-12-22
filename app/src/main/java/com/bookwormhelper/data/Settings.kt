package com.bookwormhelper.data

import android.content.Context
import android.graphics.Rect

/** Board position in screen pixels, saved separately for each screen size / orientation. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun board(width: Int, height: Int): Rect? =
        prefs.getString("board_${width}x$height", null)?.let(Rect::unflattenFromString)

    fun saveBoard(width: Int, height: Int, board: Rect) =
        prefs.edit().putString("board_${width}x$height", board.flattenToString()).apply()
}
