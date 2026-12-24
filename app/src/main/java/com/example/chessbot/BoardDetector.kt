package com.example.chessbot

import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Log
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.calib3d.Calib3d
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Automatic 8x8 chessboard detector powered by OpenCV.
 * Uses findChessboardCornersSB (robust sector-based detector) with fallback to findChessboardCorners.
 */
object BoardDetector {

    private const val TAG = "BoardDetector"

    @Volatile
    private var initialized = false

    fun ensureInit(): Boolean {
        if (initialized) return true
        initialized = OpenCVLoader.initLocal()
        if (!initialized) {
            Log.e(TAG, "OpenCVLoader.initLocal() failed")
        }
        return initialized
    }

    /**
     * Detects the chessboard in a full-screen bitmap and returns its outer 8x8 bounding RectF.
     * Note: Best accuracy on an empty or mid-game board where inner grid intersections are visible.
     */
    fun detectBoardRect(screenBitmap: Bitmap): RectF? {
        if (!ensureInit()) return null

        val src = Mat(screenBitmap.height, screenBitmap.width, CvType.CV_8UC4)
        val gray = Mat()
        val small = Mat()
        val corners = MatOfPoint2f()

        return try {
            Utils.bitmapToMat(screenBitmap, src)
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)

            // Downscale for faster detection while keeping aspect ratio
            val scale = if (gray.width() > 720) 720.0 / gray.width() else 1.0
            if (scale < 1.0) {
                Imgproc.resize(gray, small, Size(gray.width() * scale, gray.height() * scale))
            } else {
                gray.copyTo(small)
            }

            val patternSize = Size(7.0, 7.0)

            // Try the newer, stronger Sector-Based detector first
            var found = Calib3d.findChessboardCornersSB(
                small,
                patternSize,
                corners,
                Calib3d.CALIB_CB_EXHAUSTIVE or Calib3d.CALIB_CB_ACCURACY
            )

            // Fallback to classic adaptive-threshold detector
            if (!found) {
                found = Calib3d.findChessboardCorners(
                    small,
                    patternSize,
                    corners,
                    Calib3d.CALIB_CB_ADAPTIVE_THRESH or
                        Calib3d.CALIB_CB_NORMALIZE_IMAGE or
                        Calib3d.CALIB_CB_FAST_CHECK
                )
            }

            if (!found) {
                Log.w(TAG, "Chessboard 7x7 inner corners not found on screen")
                return null
            }

            val pts = corners.toArray()
            if (pts.size < 49) return null

            var minX = Double.MAX_VALUE
            var maxX = Double.MIN_VALUE
            var minY = Double.MAX_VALUE
            var maxY = Double.MIN_VALUE

            for (p in pts) {
                minX = min(minX, p.x)
                maxX = max(maxX, p.x)
                minY = min(minY, p.y)
                maxY = max(maxY, p.y)
            }

            // Inner 7x7 grid spans 6 cell widths/heights; extend 1 cell outward on each side for full 8x8 board
            val cellW = (maxX - minX) / 6.0
            val cellH = (maxY - minY) / 6.0
            val cell = (cellW + cellH) / 2.0

            val left = ((minX - cell) / scale).toFloat().coerceAtLeast(0f)
            val top = ((minY - cell) / scale).toFloat().coerceAtLeast(0f)
            val right = ((maxX + cell) / scale).toFloat().coerceAtMost(screenBitmap.width.toFloat())
            val bottom = ((maxY + cell) / scale).toFloat().coerceAtMost(screenBitmap.height.toFloat())

            val size = max(abs(right - left), abs(bottom - top))
            RectF(left, top, left + size, top + size)
        } catch (e: Exception) {
            Log.e(TAG, "Detection error", e)
            null
        } finally {
            src.release()
            gray.release()
            small.release()
            corners.release()
        }
    }
}
