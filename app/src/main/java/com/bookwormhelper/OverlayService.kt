package com.bookwormhelper

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.WindowManager
import com.bookwormhelper.capture.BoardMonitor
import com.bookwormhelper.capture.ScreenCapturer
import com.bookwormhelper.data.RejectedWords
import com.bookwormhelper.data.Settings
import com.bookwormhelper.ocr.TemplateStore
import com.bookwormhelper.ocr.Tile
import com.bookwormhelper.ocr.TileRecognizer
import com.bookwormhelper.overlay.BubbleView
import com.bookwormhelper.overlay.CalibrationView
import com.bookwormhelper.overlay.OverlayWindow
import com.bookwormhelper.overlay.SuggestionPanel
import com.bookwormhelper.overlay.Suggestions
import com.bookwormhelper.overlay.dp
import com.bookwormhelper.solver.Dictionary
import com.bookwormhelper.solver.WordSolver
import java.io.File

/**
 * Owns the overlay (main thread) and the capture/recognition work (worker thread).
 * [tick] runs on the main thread, checks nothing covers the board, then hands a scan to the worker.
 */
class OverlayService : Service(), SuggestionPanel.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("scanner").apply { start() }
    private val worker = Handler(thread.looper)

    private lateinit var settings: Settings
    private lateinit var rejected: RejectedWords
    private lateinit var templates: TemplateStore
    private lateinit var panel: SuggestionPanel
    private lateinit var panelWindow: OverlayWindow
    private lateinit var bubble: BubbleView
    private lateinit var bubbleWindow: OverlayWindow
    private var calibration: OverlayWindow? = null
    private var screen = Point()
    private var tiles = emptyList<Tile>()
    private var destroyed = false
    private var capturing = false

    // Worker thread only.
    private var capturer: ScreenCapturer? = null
    private val monitor = BoardMonitor()
    private val commonWords by lazy { loadWords("words_common.txt") }
    private val rareWords by lazy { loadWords("words_rare.txt") }

    private fun loadWords(name: String): WordSolver {
        val start = SystemClock.elapsedRealtime()
        return WordSolver(assets.open(name).bufferedReader().useLines { Dictionary(it) }).also {
            Log.i("BookwormHelper", "$name loaded in ${SystemClock.elapsedRealtime() - start} ms")
        }
    }

    private fun solve(labels: List<String?>): Suggestions {
        val hidden = rejected.all()
        return Suggestions(commonWords.solve(labels, 30, hidden), rareWords.solve(labels, 15, hidden))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        rejected = RejectedWords.get(this)
        templates = assets.open("glyphs.txt").bufferedReader().useLines {
            TemplateStore(it, File(filesDir, "learned.txt"))
        }
        worker.post { commonWords; rareWords } // load the word lists now rather than during the first scan
        val windows = getSystemService(WindowManager::class.java)
        screen = screenSize()
        panel = SuggestionPanel(this, this)
        panelWindow = OverlayWindow(windows, panel).apply { dragBy(panel.header) }
        bubble = BubbleView(this).apply { setOnClickListener { onBubble() } }
        bubbleWindow = OverlayWindow(windows, bubble).apply { dragBy(bubble) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val consent = intent?.let { consentFrom(it) }
        if (intent?.action == ACTION_STOP || consent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Android requires the foreground service to be running before the projection is obtained.
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, notification())
        }
        screen = screenSize()
        val size = Point(screen)
        val projection = getSystemService(MediaProjectionManager::class.java)
            .getMediaProjection(intent.getIntExtra(EXTRA_CODE, 0), consent)
        if (projection == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        worker.post {
            capturer?.close()
            monitor.reset()
            var mine: ScreenCapturer? = null
            mine = ScreenCapturer(projection, worker, size.x, size.y, resources.displayMetrics.densityDpi) {
                // Ignore the end of a session that a newer one has already replaced.
                if (capturer === mine) {
                    capturer?.close()
                    capturer = null
                    main.post { onCaptureStopped() }
                }
            }
            capturer = mine
        }
        capturing = true
        if (!panelWindow.isShown) placeWindows()
        panelWindow.show()
        bubbleWindow.show()
        panel.setStatus(if (board() == null) "Open the game, then tap Calibrate board" else "Looking for the board\u2026")
        main.removeCallbacks(tick)
        main.postDelayed(tick, TICK_MS)
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun consentFrom(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        else intent.getParcelableExtra(EXTRA_DATA)

    private val tick: Runnable = Runnable { scan(manual = false) }

    /** Runs one scan; the next tick is scheduled when it finishes, so scans never pile up. */
    private fun scan(manual: Boolean) {
        main.removeCallbacks(tick)
        if (destroyed || !capturing) return
        val size = screenSize()
        if (size != screen) {
            screen = size
            calibration?.let { closeCalibration() }
            placeWindows()
            worker.post {
                capturer?.resize(size.x, size.y)
                monitor.reset()
            }
        }
        val area = board()
        val problem = when {
            calibration != null -> ""
            area == null -> "Open the game, then tap Calibrate board"
            panelWindow.covers(area) || bubbleWindow.covers(area) -> "Paused: move the panel and bubble off the board"
            else -> null
        }
        if (problem != null || area == null) {
            bubble.state = BubbleView.State.PAUSED
            panel.setStatus(problem.orEmpty())
            main.postDelayed(tick, TICK_MS)
            return
        }
        if (bubble.state != BubbleView.State.WATCHING) {
            bubble.state = BubbleView.State.WATCHING
            panel.setStatus(if (tiles.isEmpty()) "Looking for the board\u2026" else hint(tiles))
        }
        worker.post {
            val image = capturer?.crop(area)
            val read = image?.let { TileRecognizer(templates).read(it) }
            val labels = read?.map { it.label }
            val nothing = labels == null || labels.all { it == null }
            if (labels != null && !nothing && (manual || monitor.accept(labels))) {
                monitor.force(labels)
                val words = solve(labels)
                main.post { show(read, words) }
            } else {
                main.post {
                    if (capturing && calibration == null && (tiles.isEmpty() || manual)) {
                        panel.setStatus(if (nothing) "No tiles found. Is the grid on the board?" else "Reading\u2026")
                    }
                }
            }
            main.post {
                main.removeCallbacks(tick)
                main.postDelayed(tick, TICK_MS)
            }
        }
    }

    private fun show(read: List<Tile>, words: Suggestions) {
        if (destroyed || !capturing) return
        tiles = read
        panel.show(read, words)
        panel.setStatus(hint(read))
    }

    private fun hint(read: List<Tile>) =
        if (read.any { !it.certain }) "Orange letters are unsure. Tap to fix." else ""

    private fun onBubble() {
        if (!capturing) {
            startActivity(MainActivity.restartIntent(this))
            return
        }
        panelWindow.show()
        // Let a newly shown panel lay out first, so the covering check sees its real size.
        panel.post { scan(manual = true) }
    }

    override fun onHide() = panelWindow.hide()

    override fun onQuit() = stopSelf()

    override fun onCorrect(index: Int, label: String?) {
        val old = tiles.getOrNull(index) ?: return
        val fixed = tiles.toMutableList().also { it[index] = Tile(label, true, old.glyph) }
        val labels = fixed.map { it.label }
        tiles = fixed
        worker.post {
            if (label != null && old.glyph != null) templates.learn(label, old.glyph)
            val words = solve(labels)
            monitor.force(labels)
            main.post { show(fixed, words) }
        }
    }

    override fun onReject(word: String) {
        rejected.add(word)
        refreshWords { panel.offerUndo(word) }
    }

    override fun onUndoReject(word: String) {
        rejected.remove(word)
        refreshWords {}
    }

    /** Solves the current board again after the hidden words changed. */
    private fun refreshWords(afterwards: () -> Unit) {
        val board = tiles
        worker.post {
            val words = solve(board.map { it.label })
            main.post {
                if (tiles === board) { // otherwise a newer board is already showing
                    show(board, words)
                    afterwards()
                }
            }
        }
    }

    override fun onCalibrate() {
        if (calibration != null) return
        val view = CalibrationView(this, board(), onSave = { area ->
            settings.saveBoard(screen.x, screen.y, area)
            tiles = emptyList()
            worker.post { monitor.reset() }
            closeCalibration()
            placeWindows()
            panel.setStatus("Looking for the board\u2026")
        }, onCancel = ::closeCalibration)
        panelWindow.hide()
        bubbleWindow.hide()
        calibration = OverlayWindow(getSystemService(WindowManager::class.java), view, fullScreen = true).apply { show() }
    }

    private fun closeCalibration() {
        calibration?.hide()
        calibration = null
        panelWindow.show()
        bubbleWindow.show()
    }

    private fun onCaptureStopped() {
        if (destroyed) return
        capturing = false
        calibration?.let { closeCalibration() }
        bubble.state = BubbleView.State.STOPPED
        panel.setStatus("Screen capture stopped. Tap the red bubble to restart.")
    }

    private fun board() = settings.board(screen.x, screen.y)

    /** Puts the panel and bubble in the first corner that leaves the board visible. */
    private fun placeWindows() {
        val board = board() ?: Rect()
        panel.measure(0, 0)
        val gap = dp(8)
        val w = panel.measuredWidth
        // Allow for the status line and letter grid, which may not be populated yet.
        val h = maxOf(panel.measuredHeight, dp(340)).coerceAtMost(screen.y - 2 * gap)
        val b = dp(48)
        val top = dp(32)
        val right = screen.x - w - gap
        val bottom = maxOf(screen.y - h - dp(32), 0)
        val spots = listOf(right to top, gap to top, right to bottom, gap to bottom)
        fun free(x: Int, y: Int, width: Int, height: Int) = !Rect.intersects(board, Rect(x, y, x + width, y + height))
        val (px, py) = spots.firstOrNull { (x, y) -> free(x, y, w, h) } ?: spots[0]
        panelWindow.moveTo(px, py)
        val bubbles = listOf(px - b - gap, px + w + gap, gap, screen.x - b - gap)
            .flatMap { x -> listOf(top, screen.y / 2, screen.y - b - dp(32)).map { x to it } }
            .filter { (x, _) -> x >= 0 && x + b <= screen.x }
        val panelRect = Rect(px, py, px + w, py + h)
        val (bx, by) = bubbles.firstOrNull { (x, y) ->
            free(x, y, b, b) && !Rect.intersects(panelRect, Rect(x, y, x + b, y + b))
        } ?: bubbles.last()
        bubbleWindow.moveTo(bx, by)
    }

    @Suppress("DEPRECATION")
    private fun screenSize() = Point().also {
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(it)
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Overlay running", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_app)
            .setContentTitle("Watching the board")
            .setContentText("Screen images stay on this device and are never saved.")
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        destroyed = true
        main.removeCallbacksAndMessages(null)
        calibration?.hide()
        panelWindow.hide()
        bubbleWindow.hide()
        worker.post {
            val last = capturer
            capturer = null
            last?.close()
        }
        thread.quitSafely()
        super.onDestroy()
    }

    companion object {
        private const val TICK_MS = 500L
        private const val CHANNEL = "overlay"
        private const val ACTION_STOP = "stop"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"

        fun start(context: Context, code: Int, data: Intent) {
            context.startForegroundService(
                Intent(context, OverlayService::class.java).putExtra(EXTRA_CODE, code).putExtra(EXTRA_DATA, data)
            )
        }
    }
}
