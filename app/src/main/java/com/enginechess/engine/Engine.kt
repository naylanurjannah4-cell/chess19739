package com.enginechess.engine

import com.enginechess.core.PvLine
import com.enginechess.core.Uci
import java.util.concurrent.Executors

/** Jembatan JNI ke Stockfish 11 yang dikompilasi di app/src/main/cpp. */
object NativeStockfish {
    init { System.loadLibrary("stockfish_jni") }
    external fun nativeStart()
    external fun nativeSend(cmd: String)
    external fun nativeRead(timeoutMs: Int): String?
    external fun nativeStop()
}

class AnalysisResult(
    /** diurutkan dari terbaik; paling banyak 3 */
    val lines: List<PvLine>,
    val noLegalMoves: Boolean,
    val cancelled: Boolean
)

/** Satu mesin untuk seluruh proses; Stockfish dijalankan sekali dan dibiarkan hidup. */
object Engine {
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var started = false
    @Volatile private var searching = false
    @Volatile private var cancelRequested = false

    fun start() {
        worker.execute {
            if (started) return@execute
            NativeStockfish.nativeStart()
            NativeStockfish.nativeSend("uci")
            waitFor(5000) { it == "uciok" }
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
            NativeStockfish.nativeSend("setoption name Threads value $threads")
            NativeStockfish.nativeSend("setoption name Hash value 64")
            NativeStockfish.nativeSend("isready")
            waitFor(5000) { it == "readyok" }
            started = true
        }
    }

    /** Hentikan pencarian yang sedang berjalan (hasil terbaik sejauh ini tetap dikembalikan, ditandai cancelled). */
    fun stop() {
        if (searching) {
            cancelRequested = true
            NativeStockfish.nativeSend("stop")
        }
    }

    fun analyze(fen: String, moveTimeMs: Int, elo: Int, onDone: (AnalysisResult) -> Unit) {
        worker.execute {
            if (!started) { onDone(AnalysisResult(emptyList(), false, true)); return@execute }
            cancelRequested = false
            searching = true
            try {
                if (elo >= 2850) {
                    NativeStockfish.nativeSend("setoption name UCI_LimitStrength value false")
                } else {
                    NativeStockfish.nativeSend("setoption name UCI_LimitStrength value true")
                    NativeStockfish.nativeSend("setoption name UCI_Elo value ${elo.coerceIn(1350, 2850)}")
                }
                NativeStockfish.nativeSend("setoption name MultiPV value 3")
                NativeStockfish.nativeSend("position fen $fen")
                NativeStockfish.nativeSend("go movetime $moveTimeMs")

                val best = HashMap<Int, PvLine>()
                var noMoves = false
                val deadline = System.currentTimeMillis() + moveTimeMs + 6000L
                var stopSent = false
                while (true) {
                    val line = NativeStockfish.nativeRead(200)
                    if (line == null) {
                        if (!stopSent && System.currentTimeMillis() > deadline) {
                            NativeStockfish.nativeSend("stop"); stopSent = true
                        }
                        if (System.currentTimeMillis() > deadline + 4000L) break
                        continue
                    }
                    if (line.startsWith("bestmove")) {
                        if (line.contains("(none)")) noMoves = true
                        break
                    }
                    val pl = Uci.parseInfo(line) ?: continue
                    val old = best[pl.multipv]
                    if (old == null || pl.depth >= old.depth) best[pl.multipv] = pl
                }
                val lines = best.values.sortedBy { it.multipv }.take(3)
                onDone(AnalysisResult(lines, noMoves, cancelRequested))
            } finally {
                searching = false
            }
        }
    }

    private fun waitFor(timeoutMs: Long, pred: (String) -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            val l = NativeStockfish.nativeRead(100) ?: continue
            if (pred(l)) return
        }
    }
}
