package com.bookwormhelper.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import kotlin.math.abs

fun Context.dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

/** A view shown above other apps. */
class OverlayWindow(private val windows: WindowManager, val view: View, fullScreen: Boolean = false) {
    private val size = if (fullScreen) LayoutParams.MATCH_PARENT else LayoutParams.WRAP_CONTENT
    private val params = LayoutParams(
        size, size,
        LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            if (fullScreen) LayoutParams.FLAG_LAYOUT_NO_LIMITS else 0,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 30) layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    val isShown get() = view.parent != null

    fun show() { if (!isShown) windows.addView(view, params) }

    fun hide() { if (isShown) windows.removeViewImmediate(view) }

    fun moveTo(x: Int, y: Int) {
        params.x = x
        params.y = y
        if (isShown) windows.updateViewLayout(view, params)
    }

    fun covers(area: Rect): Boolean {
        if (!isShown || view.width == 0) return false
        val at = IntArray(2).also(view::getLocationOnScreen)
        return Rect.intersects(area, Rect(at[0], at[1], at[0] + view.width, at[1] + view.height))
    }

    /** Lets [handle] drag this window; a touch that does not move counts as a click. */
    @SuppressLint("ClickableViewAccessibility")
    fun dragBy(handle: View) {
        val slop = ViewConfiguration.get(handle.context).scaledTouchSlop
        var downX = 0f; var downY = 0f
        var startX = 0; var startY = 0
        var dragging = false
        handle.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = params.x; startY = params.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) dragging = true
                    if (dragging) moveTo(startX + dx.toInt(), startY + dy.toInt())
                }
                MotionEvent.ACTION_UP -> if (!dragging) v.performClick()
            }
            true
        }
    }
}
