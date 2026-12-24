package com.example.chessbot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Template-matching recognizer for converting a cropped chessboard bitmap into FEN.
 * Supports one-tap template capture straight from the game's starting position.
 */
class BoardRecognizer {

    private val templates = mutableMapOf<Char, FloatArray>()

    fun registerTemplate(fenChar: Char, squareBitmap: Bitmap) {
        templates[fenChar] = toNormalizedGrayscale(squareBitmap, PATCH_SIZE)
    }

    fun loadTemplates(context: Context): Int {
        val dir = File(context.filesDir, TEMPLATE_DIR)
        if (!dir.exists()) return 0
        templates.clear()
        for ((ch, name) in FILE_MAP) {
            val file = File(dir, "$name.png")
            if (file.exists()) {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                if (bmp != null) {
                    registerTemplate(ch, bmp)
                    bmp.recycle()
                }
            }
        }
        return templates.size
    }

    fun hasTemplates(): Boolean = templates.size >= 13

    fun recognizeFen(
        boardBitmap: Bitmap,
        playingAsWhite: Boolean,
        sideToMove: Char = if (playingAsWhite) 'w' else 'b'
    ): String? {
        if (!hasTemplates()) return null
        val cell = boardBitmap.width / 8
        val sb = StringBuilder()

        for (rankIdx in 0 until 8) {
            var emptyCount = 0
            for (fileIdx in 0 until 8) {
                val col = if (playingAsWhite) fileIdx else (7 - fileIdx)
                val row = if (playingAsWhite) rankIdx else (7 - rankIdx)
                val patch = Bitmap.createBitmap(boardBitmap, col * cell, row * cell, cell, cell)
                val best = matchSquare(patch)
                patch.recycle()

                if (best == '.') {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        sb.append(emptyCount)
                        emptyCount = 0
                    }
                    sb.append(best)
                }
            }
            if (emptyCount > 0) sb.append(emptyCount)
            if (rankIdx < 7) sb.append('/')
        }

        sb.append(' ').append(sideToMove).append(" - - 0 1")
        return sb.toString()
    }

    private fun matchSquare(squareBitmap: Bitmap): Char {
        val vec = toNormalizedGrayscale(squareBitmap, PATCH_SIZE)
        var bestChar = '.'
        var bestErr = Float.MAX_VALUE
        for ((ch, tpl) in templates) {
            var err = 0f
            for (i in vec.indices) {
                val d = vec[i] - tpl[i]
                err += d * d
            }
            if (err < bestErr) {
                bestErr = err
                bestChar = ch
            }
        }
        return bestChar
    }

    private fun toNormalizedGrayscale(src: Bitmap, size: Int): FloatArray {
        val scaled = Bitmap.createScaledBitmap(src, size, size, true)
        val out = FloatArray(size * size)
        var sum = 0f
        for (y in 0 until size) {
            for (x in 0 until size) {
                val c = scaled.getPixel(x, y)
                val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c))
                out[y * size + x] = lum
                sum += lum
            }
        }
        val mean = sum / out.size
        var varSum = 0f
        for (v in out) {
            val d = v - mean
            varSum += d * d
        }
        val std = kotlin.math.sqrt((varSum / out.size).coerceAtLeast(1f))
        for (i in out.indices) {
            out[i] = ((out[i] - mean) / std * 100f).roundToInt() / 100f
        }
        if (scaled !== src) scaled.recycle()
        return out
    }

    companion object {
        private const val PATCH_SIZE = 24
        private const val TEMPLATE_DIR = "piece_templates"

        private val FILE_MAP = mapOf(
            '.' to "empty",
            'P' to "wP", 'N' to "wN", 'B' to "wB", 'R' to "wR", 'Q' to "wQ", 'K' to "wK",
            'p' to "bP", 'n' to "bN", 'b' to "bB", 'r' to "bR", 'q' to "bQ", 'k' to "bK"
        )

        /**
         * Slices a starting-position board bitmap and saves all 13 templates to internal storage.
         */
        fun saveStartingTemplates(
            context: Context,
            boardBitmap: Bitmap,
            playingAsWhite: Boolean
        ): Int {
            val dir = File(context.filesDir, TEMPLATE_DIR).apply { mkdirs() }
            val cell = boardBitmap.width / 8
            val startRows = arrayOf(
                "rnbqkbnr",
                "pppppppp",
                "........",
                "........",
                "........",
                "........",
                "PPPPPPPP",
                "RNBQKBNR"
            )

            val saved = mutableSetOf<Char>()
            for (r in 0 until 8) {
                for (c in 0 until 8) {
                    val boardRow = if (playingAsWhite) r else (7 - r)
                    val boardCol = if (playingAsWhite) c else (7 - c)
                    val ch = startRows[boardRow][boardCol]
                    if (ch in saved) continue
                    val fileName = FILE_MAP[ch] ?: continue
                    val patch = Bitmap.createBitmap(boardBitmap, c * cell, r * cell, cell, cell)
                    FileOutputStream(File(dir, "$fileName.png")).use { out ->
                        patch.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    patch.recycle()
                    saved.add(ch)
                }
            }
            return saved.size
        }
    }
}
