package com.example.chessbot

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.math.max

/**
 * Floating 8x8 calibration box you can drag and resize directly over any chess game.
 * Includes buttons to save the board area and capture the 13 piece templates from the start position.
 */
class CalibrationOverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private var gridView: GridView? = null
    private var barView: LinearLayout? = null
    private lateinit var gridParams: WindowManager.LayoutParams
    private lateinit var barParams: WindowManager.LayoutParams

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val initialSize = prefs.boardSize.toInt().coerceAtLeast(320)
        gridParams = WindowManager.LayoutParams(
            initialSize,
            initialSize,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.boardLeft.toInt()
            y = prefs.boardTop.toInt()
        }

        gridView = GridView(this) { dx, dy, resize ->
            if (resize) {
                val newSize = max(240, gridParams.width + ((dx + dy) / 2).toInt())
                gridParams.width = newSize
                gridParams.height = newSize
            } else {
                gridParams.x = (gridParams.x + dx).toInt()
                gridParams.y = (gridParams.y + dy).toInt()
            }
            wm.updateViewLayout(gridView, gridParams)
        }
        wm.addView(gridView, gridParams)

        barParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 80
        }

        barView = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.argb(200, 20, 20, 20))
            setPadding(16, 8, 16, 8)

            addView(Button(context).apply {
                text = "Auto (OpenCV)"
                setOnClickListener {
                    val full = ScreenCaptureService.captureFullScreen()
                    if (full == null) {
                        Toast.makeText(context, "Grant screen capture first!", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    // Hide overlay briefly so green lines don't interfere with corner detection
                    gridView?.visibility = View.INVISIBLE
                    barView?.visibility = View.INVISIBLE
                    gridView?.postDelayed({
                        val frame = ScreenCaptureService.captureFullScreen() ?: full
                        val detected = BoardDetector.detectBoardRect(frame)
                        if (frame !== full) frame.recycle()
                        full.recycle()

                        gridView?.visibility = View.VISIBLE
                        barView?.visibility = View.VISIBLE

                        if (detected != null) {
                            gridParams.x = detected.left.toInt()
                            gridParams.y = detected.top.toInt()
                            gridParams.width = detected.width().toInt()
                            gridParams.height = detected.width().toInt()
                            wm.updateViewLayout(gridView, gridParams)

                            prefs.boardLeft = detected.left
                            prefs.boardTop = detected.top
                            prefs.boardSize = detected.width()
                            Toast.makeText(context, "Board detected & saved!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Board not found. Try adjusting manually.", Toast.LENGTH_LONG).show()
                        }
                    }, 180L)
                }
            })

            addView(Button(context).apply {
                text = "Save Board"
                setOnClickListener {
                    saveCurrentBounds()
                    Toast.makeText(context, "Board bounds saved!", Toast.LENGTH_SHORT).show()
                }
            })

            addView(Button(context).apply {
                text = "Capture Start Pieces"
                setOnClickListener {
                    saveCurrentBounds()
                    val bmp = ScreenCaptureService.captureBoard(prefs.getBoardRect())
                    if (bmp == null) {
                        Toast.makeText(context, "Grant screen capture first!", Toast.LENGTH_SHORT).show()
                    } else {
                        val saved = BoardRecognizer.saveStartingTemplates(
                            context = context,
                            boardBitmap = bmp,
                            playingAsWhite = prefs.playingAsWhite
                        )
                        bmp.recycle()
                        Toast.makeText(
                            context,
                            "Captured $saved piece templates!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            })

            addView(Button(context).apply {
                text = "Close"
                setOnClickListener { stopSelf() }
            })
        }
        wm.addView(barView, barParams)
    }

    private fun saveCurrentBounds() {
        val loc = IntArray(2)
        gridView?.getLocationOnScreen(loc)
        prefs.boardLeft = loc[0].toFloat()
        prefs.boardTop = loc[1].toFloat()
        prefs.boardSize = gridParams.width.toFloat()
    }

    override fun onDestroy() {
        gridView?.let { wm.removeView(it) }
        barView?.let { wm.removeView(it) }
        gridView = null
        barView = null
        super.onDestroy()
    }

    private class GridView(
        context: Context,
        private val onDrag: (dx: Float, dy: Float, resize: Boolean) -> Unit
    ) : View(context) {

        private val borderPaint = Paint().apply {
            color = Color.argb(220, 0, 230, 118)
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        private val gridPaint = Paint().apply {
            color = Color.argb(140, 0, 230, 118)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val handlePaint = Paint().apply {
            color = Color.argb(230, 255, 82, 82)
            style = Paint.Style.FILL
        }

        private var lastX = 0f
        private var lastY = 0f
        private var isResizing = false

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            canvas.drawRect(3f, 3f, w - 3f, h - 3f, borderPaint)
            for (i in 1 until 8) {
                val x = w * i / 8f
                val y = h * i / 8f
                canvas.drawLine(x, 0f, x, h, gridPaint)
                canvas.drawLine(0f, y, w, y, gridPaint)
            }
            // Bottom-right corner resize handle
            canvas.drawCircle(w - 28f, h - 28f, 28f, handlePaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.rawX
                    lastY = event.rawY
                    isResizing = event.x > width - 90 && event.y > height - 90
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - lastX
                    val dy = event.rawY - lastY
                    lastX = event.rawX
                    lastY = event.rawY
                    onDrag(dx, dy, isResizing)
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
