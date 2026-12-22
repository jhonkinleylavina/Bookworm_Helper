package com.bookwormhelper.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Full-screen 4x4 grid. Drag inside to move it, drag a corner to resize it. */
@SuppressLint("ViewConstructor")
class CalibrationView(
    context: Context,
    private val initial: Rect?,
    onSave: (Rect) -> Unit,
    onCancel: () -> Unit,
) : FrameLayout(context) {
    private val grid = RectF()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.RED
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat()
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FF0000.toInt() }
    private val touch = context.dp(32).toFloat()
    private val minSize = context.dp(80).toFloat()
    private var corner = NONE
    private var lastX = 0f
    private var lastY = 0f

    init {
        setWillNotDraw(false)
        setBackgroundColor(0x33000000)
        val bar = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xDD222222.toInt())
            addView(TextView(context).apply {
                text = "Fit the grid to the 16 tiles"
                setTextColor(Color.WHITE)
                setPadding(context.dp(12), 0, context.dp(8), 0)
            })
            addView(Button(context).apply { text = "Cancel"; setOnClickListener { onCancel() } })
            addView(Button(context).apply { text = "Save"; setOnClickListener { onSave(onScreen()) } })
        }
        addView(bar, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            .apply { topMargin = context.dp(36) })
    }

    private fun origin() = IntArray(2).also(::getLocationOnScreen)

    private fun onScreen(): Rect {
        val (x, y) = origin()
        return Rect().also { RectF(grid).apply { offset(x.toFloat(), y.toFloat()) }.round(it) }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post {
            if (initial != null && grid.isEmpty) {
                val (x, y) = origin()
                grid.set(initial)
                grid.offset(-x.toFloat(), -y.toFloat())
            } else {
                val side = min(w, h) * 0.5f
                grid.set((w - side) / 2, h * 0.7f - side / 2, (w + side) / 2, h * 0.7f + side / 2)
            }
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        for (i in 0..4) {
            val x = grid.left + grid.width() * i / 4
            val y = grid.top + grid.height() * i / 4
            canvas.drawLine(x, grid.top, x, grid.bottom, line)
            canvas.drawLine(grid.left, y, grid.right, y, line)
        }
        for (c in 0..3) canvas.drawCircle(cornerX(c), cornerY(c), touch / 3, knob)
    }

    private fun cornerX(c: Int) = if (c % 2 == 0) grid.left else grid.right
    private fun cornerY(c: Int) = if (c < 2) grid.top else grid.bottom

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                corner = (0..3).filter { hypot(e.x - cornerX(it), e.y - cornerY(it)) < touch }
                    .minByOrNull { hypot(e.x - cornerX(it), e.y - cornerY(it)) }
                    ?: if (grid.contains(e.x, e.y)) INSIDE else NONE
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - lastX
                val dy = e.y - lastY
                if (corner == INSIDE) {
                    grid.offset(dx, dy)
                } else if (corner != NONE) {
                    if (corner % 2 == 0) grid.left = min(grid.left + dx, grid.right - minSize)
                    else grid.right = max(grid.right + dx, grid.left + minSize)
                    if (corner < 2) grid.top = min(grid.top + dy, grid.bottom - minSize)
                    else grid.bottom = max(grid.bottom + dy, grid.top + minSize)
                }
                invalidate()
            }
        }
        lastX = e.x
        lastY = e.y
        return true
    }

    private companion object {
        const val NONE = -1
        const val INSIDE = 4
    }
}
