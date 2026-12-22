package com.bookwormhelper.ocr

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** ARGB pixels, independent of Android's Bitmap so recognition can be tested on a PC. */
class PixelImage(val width: Int, val height: Int, val argb: IntArray)

/** A letter shape scaled to an N x N coverage mask (0..15), plus its original width / height. */
class Glyph(val aspect: Float, val mask: ByteArray) {

    fun similarity(other: Glyph): Float {
        var diff = 0
        for (i in mask.indices) diff += abs(mask[i] - other.mask[i])
        return 1f - diff / (15f * mask.size) - 0.3f * abs(ln(aspect / other.aspect))
    }

    fun serialize(label: String) =
        "$label $aspect " + mask.joinToString("") { it.toString(16) }

    companion object {
        const val N = 24

        fun parse(line: String): Pair<String, Glyph>? {
            val parts = line.trim().split(' ')
            if (parts.size != 3 || parts[2].length != N * N) return null
            val aspect = parts[1].toFloatOrNull() ?: return null
            return parts[0] to Glyph(aspect, ByteArray(N * N) { Character.digit(parts[2][it], 16).toByte() })
        }

        /**
         * Finds the black letter within the given cell. Uses the brightest colour channel, because
         * gem tiles are saturated (one bright channel) while letters are black in all three.
         */
        fun extract(image: PixelImage, left: Int, top: Int, right: Int, bottom: Int): Glyph? {
            val w = right - left
            val h = bottom - top
            if (w < 12 || h < 12) return null
            val level = IntArray(w * h)
            val histogram = IntArray(256)
            for (y in 0 until h) for (x in 0 until w) {
                val p = image.argb[(top + y) * image.width + left + x]
                val v = max(p shr 16 and 255, max(p shr 8 and 255, p and 255))
                level[y * w + x] = v
                histogram[v]++
            }
            val dark = percentile(histogram, w * h / 100)
            val light = percentile(histogram, w * h * 9 / 10)
            if (light - dark < 60) return null
            val threshold = dark + (light - dark) * 0.4f

            // Label connected dark regions, ignoring any that run off the cell (frame, neighbours).
            val region = IntArray(w * h)
            val stack = IntArray(w * h)
            val areas = ArrayList<Int>().apply { add(0) }
            for (start in level.indices) {
                if (region[start] != 0 || level[start] >= threshold) continue
                val id = areas.size
                var top0 = 0
                var area = 0
                var touchesEdge = false
                stack[top0++] = start
                region[start] = id
                while (top0 > 0) {
                    val at = stack[--top0]
                    val x = at % w
                    val y = at / w
                    area++
                    if (x == 0 || y == 0 || x == w - 1 || y == h - 1) touchesEdge = true
                    fun visit(n: Int) {
                        if (region[n] == 0 && level[n] < threshold) {
                            region[n] = id
                            stack[top0++] = n
                        }
                    }
                    if (x > 0) visit(at - 1)
                    if (x < w - 1) visit(at + 1)
                    if (y > 0) visit(at - w)
                    if (y < h - 1) visit(at + w)
                }
                areas += if (touchesEdge) 0 else area
            }
            val largest = areas.max()
            if (largest < w * h * 0.03f) return null

            // Keep sizeable secondary parts: the "u" of "Qu" and the dot of "?".
            val keep = BooleanArray(areas.size) { it > 0 && areas[it] >= largest * 0.15f }
            var x0 = w; var y0 = h; var x1 = 0; var y1 = 0
            for (i in region.indices) if (keep[region[i]]) {
                x0 = min(x0, i % w); x1 = max(x1, i % w + 1)
                y0 = min(y0, i / w); y1 = max(y1, i / w + 1)
            }
            if (y1 - y0 < h * 0.25f) return null
            return Glyph((x1 - x0).toFloat() / (y1 - y0), shrink(x0, y0, x1, y1) { x, y -> keep[region[y * w + x]] })
        }

        /** Area-averaged resize of a binary shape to N x N. */
        private inline fun shrink(x0: Int, y0: Int, x1: Int, y1: Int, solid: (Int, Int) -> Boolean): ByteArray {
            val sx = (x1 - x0).toFloat() / N
            val sy = (y1 - y0).toFloat() / N
            val sum = FloatArray(N * N)
            for (y in y0 until y1) for (x in x0 until x1) if (solid(x, y)) {
                val fx = (x - x0) / sx; val tx = (x - x0 + 1) / sx
                val fy = (y - y0) / sy; val ty = (y - y0 + 1) / sy
                for (cy in fy.toInt()..min(N - 1, ty.toInt())) for (cx in fx.toInt()..min(N - 1, tx.toInt())) {
                    val ox = min(tx, cx + 1f) - max(fx, cx.toFloat())
                    val oy = min(ty, cy + 1f) - max(fy, cy.toFloat())
                    if (ox > 0 && oy > 0) sum[cy * N + cx] += ox * oy
                }
            }
            return ByteArray(N * N) { (sum[it] * 15 + 0.5f).toInt().coerceIn(0, 15).toByte() }
        }

        private fun percentile(histogram: IntArray, rank: Int): Int {
            var seen = 0
            for (v in histogram.indices) {
                seen += histogram[v]
                if (seen > rank) return v
            }
            return 255
        }
    }
}
