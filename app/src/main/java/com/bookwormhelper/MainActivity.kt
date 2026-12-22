package com.bookwormhelper

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.bookwormhelper.data.RejectedWords
import com.bookwormhelper.overlay.dp

class MainActivity : Activity() {
    private lateinit var start: Button
    private lateinit var restore: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        start = Button(this).apply { setOnClickListener { begin() } }
        restore = Button(this).apply { setOnClickListener { confirmRestore() } }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(48), dp(24), dp(48))
                addView(TextView(context).apply { text = getString(R.string.app_name); textSize = 28f })
                addView(TextView(context).apply { text = HELP; textSize = 16f; setPadding(0, dp(20), 0, dp(20)) })
                addView(start)
                addView(Button(context).apply {
                    text = "Stop overlay"
                    setOnClickListener { stopService(Intent(context, OverlayService::class.java)) }
                })
                addView(restore)
            })
        })
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        start.text = if (Settings.canDrawOverlays(this)) "Start overlay" else "Allow display over other apps"
        updateRestore()
    }

    private fun updateRestore() {
        val count = RejectedWords.get(this).all().size
        restore.text = "Restore hidden words ($count)"
        restore.isEnabled = count > 0
    }

    private fun confirmRestore() {
        AlertDialog.Builder(this)
            .setMessage("Suggest all hidden words again?")
            .setPositiveButton("Restore") { _, _ ->
                RejectedWords.get(this).clear()
                updateRestore()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun handle(intent: Intent) {
        if (intent.action == ACTION_RESTART) begin()
    }

    private fun begin() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else if (Build.VERSION.SDK_INT >= 33 && !askedNotifications &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            // Optional: only affects whether the "Stop" notification is visible.
            askedNotifications = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        } else {
            requestCapture()
        }
    }

    private var askedNotifications = false

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (code == REQUEST_NOTIFICATIONS) requestCapture()
    }

    @Suppress("DEPRECATION")
    private fun requestCapture() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        // Ask for the whole screen: sharing one app would not match the overlay's coordinates.
        val intent = if (Build.VERSION.SDK_INT >= 34) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        startActivityForResult(intent, REQUEST_CAPTURE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_CAPTURE) return
        if (resultCode == RESULT_OK && data != null) {
            OverlayService.start(this, resultCode, data)
            moveTaskToBack(true)
        } else {
            Toast.makeText(this, "Screen capture is needed to read the tiles", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val REQUEST_CAPTURE = 1
        private const val REQUEST_NOTIFICATIONS = 2
        private const val ACTION_RESTART = "com.bookwormhelper.RESTART"

        fun restartIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_RESTART).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private const val HELP = "1. Tap Start and allow screen capture.\n\n" +
            "2. Open the game, tap \u201CCalibrate board\u201D and fit the grid to the 16 tiles.\n\n" +
            "3. Words appear, longest first, and update when the board changes. Grey words are rare " +
            "and more likely to be refused.\n\n" +
            "If the game refuses a word, tap its \u2715 to hide it for good.\n\n" +
            "Tap the green bubble to rescan. Tap a wrong letter to fix it.\n\n" +
            "Screen images are read on this device and never saved or sent."
    }
}
