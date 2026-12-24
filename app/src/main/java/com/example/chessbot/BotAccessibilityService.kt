package com.example.chessbot

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PointF
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class BotAccessibilityService : AccessibilityService() {

    private lateinit var prefs: Prefs
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = Prefs(this)
        instance = this
        Log.i(TAG, "BotAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        val target = prefs.targetPackage

        // Strictly ignore every app except the single configured target game.
        if (target.isEmpty() || pkg != target) {
            return
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            Log.d(TAG, "Target game is active: $pkg")
            pendingMove?.let { move ->
                pendingMove = null
                mainHandler.postDelayed({
                    executeUciMove(move)
                }, 600L)
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "BotAccessibilityService interrupted")
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    /**
     * Plays a UCI move such as "e2e4" on the calibrated board.
     */
    fun executeUciMove(uciMove: String): Boolean {
        val pts = BoardMapper.uciMoveToPoints(
            uciMove = uciMove,
            boardRect = prefs.getBoardRect(),
            playingAsWhite = prefs.playingAsWhite
        ) ?: return false

        val (from, to) = pts
        return if (prefs.useDragGesture) {
            dispatchDrag(from, to)
        } else {
            dispatchTap(from) {
                mainHandler.postDelayed({
                    dispatchTap(to)
                }, 160L)
            }
        }
    }

    private fun dispatchTap(point: PointF, onDone: (() -> Unit)? = null): Boolean {
        val path = Path().apply { moveTo(point.x, point.y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onDone?.invoke()
                }
            },
            mainHandler
        )
    }

    private fun dispatchDrag(from: PointF, to: PointF): Boolean {
        val path = Path().apply {
            moveTo(from.x, from.y)
            lineTo(to.x, to.y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, mainHandler)
    }

    companion object {
        private const val TAG = "ChessBotA11y"

        @Volatile
        var instance: BotAccessibilityService? = null
            private set

        @Volatile
        var pendingMove: String? = null
    }
}
