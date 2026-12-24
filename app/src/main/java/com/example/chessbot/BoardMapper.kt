package com.example.chessbot

import android.graphics.PointF
import android.graphics.RectF

object BoardMapper {

    /**
     * Converts an algebraic square (e.g. "e2") into its center screen pixel coordinates.
     */
    fun squareCenter(square: String, boardRect: RectF, playingAsWhite: Boolean): PointF? {
        if (square.length < 2) return null
        val fileChar = square[0].lowercaseChar()
        val rankChar = square[1]
        if (fileChar !in 'a'..'h' || rankChar !in '1'..'8') return null

        val file = fileChar - 'a' // 0..7
        val rank = rankChar - '1' // 0..7

        val col = if (playingAsWhite) file else (7 - file)
        val row = if (playingAsWhite) (7 - rank) else rank

        val cellW = boardRect.width() / 8f
        val cellH = boardRect.height() / 8f

        val x = boardRect.left + (col + 0.5f) * cellW
        val y = boardRect.top + (row + 0.5f) * cellH
        return PointF(x, y)
    }

    /**
     * Parses a UCI move string (e.g. "e2e4" or "e7e8q") into (from, to) pixel points.
     */
    fun uciMoveToPoints(
        uciMove: String,
        boardRect: RectF,
        playingAsWhite: Boolean
    ): Pair<PointF, PointF>? {
        if (uciMove.length < 4) return null
        val from = squareCenter(uciMove.substring(0, 2), boardRect, playingAsWhite) ?: return null
        val to = squareCenter(uciMove.substring(2, 4), boardRect, playingAsWhite) ?: return null
        return Pair(from, to)
    }
}
