package com.bookwormhelper.capture

import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import com.bookwormhelper.ocr.PixelImage
import java.nio.ByteOrder

/** Mirrors the screen into memory. Every method must be called on [handler]'s thread. */
class ScreenCapturer(
    private val projection: MediaProjection,
    private val handler: Handler,
    private var width: Int,
    private var height: Int,
    private val density: Int,
    onStopped: () -> Unit,
) {
    private var reader = newReader()
    private val display: VirtualDisplay
    /** Newest frame. Kept open because no new frame arrives while the screen is static. */
    private var frame: Image? = null
    private var closed = false

    init {
        // Android 14+ requires the callback first, and allows one virtual display per consent.
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = onStopped()
        }, handler)
        display = checkNotNull(projection.createVirtualDisplay(
            "BookwormHelper", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, handler,
        ))
    }

    private fun newReader() = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)

    fun resize(newWidth: Int, newHeight: Int) {
        if (closed || newWidth == width && newHeight == height) return
        width = newWidth
        height = newHeight
        val old = reader
        reader = newReader()
        display.resize(width, height, density)
        display.surface = reader.surface
        frame?.close()
        frame = null
        old.close()
    }

    fun crop(area: Rect): PixelImage? {
        if (closed) return null
        reader.acquireLatestImage()?.let {
            frame?.close()
            frame = it
        }
        val image = frame ?: return null
        val r = Rect(area)
        if (!r.intersect(0, 0, image.width, image.height)) return null
        val plane = image.planes[0]
        val buffer = plane.buffer.order(ByteOrder.BIG_ENDIAN)
        val pixels = IntArray(r.width() * r.height())
        for (y in 0 until r.height()) {
            var at = (r.top + y) * plane.rowStride + r.left * plane.pixelStride
            for (x in 0 until r.width()) {
                val rgba = buffer.getInt(at)
                pixels[y * r.width() + x] = rgba ushr 8 or (0xFF shl 24)
                at += plane.pixelStride
            }
        }
        return PixelImage(r.width(), r.height(), pixels)
    }

    fun close() {
        if (closed) return
        closed = true
        display.release()
        frame?.close()
        reader.close()
        projection.stop()
    }
}
