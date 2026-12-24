package com.example.chessbot

import android.content.Context
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.random.Random

/**
 * Wraps the local Stockfish UCI binary (jniLibs/arm64-v8a/libstockfish.so).
 * Supports:
 * - Full peak strength (UCI_LimitStrength = false)
 * - Custom Elo strength limiting (1320 - 3190)
 * - Random legal move mode (using `go perft 1` to guarantee 100% legal moves)
 */
class UciEngineClient(context: Context, binaryName: String = "libstockfish.so") {

    private val engineFile = File(context.applicationInfo.nativeLibraryDir, binaryName)
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    private val perftMoveRegex = Regex("^([a-h][1-8][a-h][1-8][qrbn]?):\\s+\\d+")

    fun isAvailable(): Boolean = engineFile.exists() && engineFile.canExecute()

    fun start(maxStrength: Boolean = false, elo: Int = 1800): Boolean {
        if (!isAvailable()) return false
        process = ProcessBuilder(engineFile.absolutePath).redirectErrorStream(true).start()
        writer = BufferedWriter(OutputStreamWriter(process!!.outputStream))
        reader = BufferedReader(InputStreamReader(process!!.inputStream))
        send("uci")
        waitFor("uciok")
        send("setoption name Threads value 2")
        send("setoption name Hash value 64")
        configureStrength(maxStrength, elo)
        send("isready")
        waitFor("readyok")
        return true
    }

    fun configureStrength(maxStrength: Boolean, elo: Int) {
        if (maxStrength) {
            send("setoption name UCI_LimitStrength value false")
        } else {
            val clamped = elo.coerceIn(Prefs.MIN_ELO, Prefs.MAX_ELO)
            send("setoption name UCI_LimitStrength value true")
            send("setoption name UCI_Elo value $clamped")
        }
        send("isready")
        waitFor("readyok")
    }

    fun getMoveForMode(fen: String, prefs: Prefs): String? {
        return if (prefs.playMode == Prefs.MODE_RANDOM) {
            getRandomLegalMove(fen)
        } else {
            getBestMove(fen, prefs.getMoveTimeMs())
        }
    }

    fun getRandomLegalMove(fen: String): String? {
        val w = writer ?: return null
        val r = reader ?: return null
        w.write("position fen $fen\n")
        w.write("go perft 1\n")
        w.flush()

        val legalMoves = mutableListOf<String>()
        while (true) {
            val line = r.readLine() ?: break
            val match = perftMoveRegex.find(line.trim())
            if (match != null) {
                legalMoves.add(match.groupValues[1])
            }
            if (line.startsWith("Nodes searched:")) break
        }
        return if (legalMoves.isNotEmpty()) {
            legalMoves[Random.nextInt(legalMoves.size)]
        } else {
            null
        }
    }

    fun getBestMove(fen: String, moveTimeMs: Int = 250): String? {
        val w = writer ?: return null
        val r = reader ?: return null
        w.write("position fen $fen\n")
        w.write("go movetime $moveTimeMs\n")
        w.flush()

        while (true) {
            val line = r.readLine() ?: return null
            if (line.startsWith("bestmove ")) {
                val parts = line.split(" ")
                return parts.getOrNull(1)?.takeIf { it != "(none)" }
            }
        }
    }

    fun stop() {
        try {
            send("quit")
        } catch (_: Exception) {
        }
        process?.destroy()
        process = null
        writer = null
        reader = null
    }

    private fun send(cmd: String) {
        val w = writer ?: return
        w.write("$cmd\n")
        w.flush()
    }

    private fun waitFor(token: String) {
        val r = reader ?: return
        while (true) {
            val line = r.readLine() ?: break
            if (line.contains(token)) break
        }
    }
}
