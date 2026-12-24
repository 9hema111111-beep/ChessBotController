package com.example.chessbot

import android.content.Context
import android.graphics.RectF

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("chess_bot_prefs", Context.MODE_PRIVATE)

    var targetPackage: String
        get() = sp.getString("target_pkg", "")?.trim().orEmpty()
        set(value) = sp.edit().putString("target_pkg", value.trim()).apply()

    var boardLeft: Float
        get() = sp.getFloat("board_left", 0f)
        set(value) = sp.edit().putFloat("board_left", value).apply()

    var boardTop: Float
        get() = sp.getFloat("board_top", 400f)
        set(value) = sp.edit().putFloat("board_top", value).apply()

    var boardSize: Float
        get() = sp.getFloat("board_size", 1080f)
        set(value) = sp.edit().putFloat("board_size", value).apply()

    var playingAsWhite: Boolean
        get() = sp.getBoolean("playing_white", true)
        set(value) = sp.edit().putBoolean("playing_white", value).apply()

    var useDragGesture: Boolean
        get() = sp.getBoolean("use_drag", false)
        set(value) = sp.edit().putBoolean("use_drag", value).apply()

    var playMode: String
        get() = sp.getString("play_mode", MODE_STOCKFISH) ?: MODE_STOCKFISH
        set(value) = sp.edit().putString("play_mode", value).apply()

    var timeControl: String
        get() = sp.getString("time_control", TC_BLITZ) ?: TC_BLITZ
        set(value) = sp.edit().putString("time_control", value).apply()

    var botMaxStrength: Boolean
        get() = sp.getBoolean("bot_max_strength", false)
        set(value) = sp.edit().putBoolean("bot_max_strength", value).apply()

    var botElo: Int
        get() = sp.getInt("bot_elo", 1800).coerceIn(MIN_ELO, MAX_ELO)
        set(value) = sp.edit().putInt("bot_elo", value.coerceIn(MIN_ELO, MAX_ELO)).apply()

    fun getBoardRect(): RectF {
        val left = boardLeft
        val top = boardTop
        val size = if (boardSize > 64f) boardSize else 1080f
        return RectF(left, top, left + size, top + size)
    }

    fun getMoveTimeMs(): Int = when (timeControl) {
        TC_BULLET -> 80
        TC_RAPID -> 800
        else -> 250 // Blitz
    }

    fun getDelayRangeMs(): LongRange = when (timeControl) {
        TC_BULLET -> 100L..250L
        TC_RAPID -> 800L..1500L
        else -> 300L..700L // Blitz
    }

    companion object {
        const val MIN_ELO = 1320
        const val MAX_ELO = 3190

        const val MODE_STOCKFISH = "STOCKFISH"
        const val MODE_RANDOM = "RANDOM"

        const val TC_BULLET = "BULLET"
        const val TC_BLITZ = "BLITZ"
        const val TC_RAPID = "RAPID"
    }
}
