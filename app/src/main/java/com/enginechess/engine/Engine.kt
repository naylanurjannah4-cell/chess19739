package com.enginechess.engine

import android.util.Log
import com.enginechess.core.PvLine
import com.enginechess.core.Uci
import java.util.concurrent.Executors

/** Jembatan JNI ke Stockfish 11 yang dikompilasi di app/src/main/cpp. */
object NativeStockfish {
    val loaded: Boolean = try {
        System.loadLibrary("stockfish_jni"); true
    } catch (t: Throwable) {
        false
    }

    external fun nativeStart()
    external fun nativeSend(cmd: String)
    external fun nativeRead(timeoutMs: Int): String?
    external fun nativeStop()
}

class AnalysisResult(
    /** diurutkan: langkah yang direkomendasikan dulu; paling banyak 3 */
    val lines: List<PvLine>,
    val noLegalMoves: Boolean,
    val cancelled: Boolean,
    val depth: Int = 0,
    val elapsedMs: Long = 0,
    val stoppedEarly: Boolean = false,
    val error: String? = null
)

/** Kecepatan analisis: batas waktu + apakah boleh berhenti lebih awal saat hasil sudah stabil. */
enum class Speed(val maxMs: Int, val adaptive: Boolean) {
    INSTANT(300, false), FAST(1000, false), SMART(3000, true), DEEP(9000, true);

    companion object { fun of(i: Int) = values()[i.coerceIn(0, 3)] }
}

/**
 * Satu mesin untuk seluruh proses; Stockfish dijalankan sekali dan dibiarkan hidup
 * (tidur saat tidak mencari, jadi tidak memakai CPU/baterai ketika idle).
 */
object Engine {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "engine-worker").apply { isDaemon = true } }

    @Volatile var ready = false
        private set
    @Volatile var error: String? = null
        private set
    @Volatile private var searching = false
    @Volatile private var cancelRequested = false
    private var starting = false
    private var needNewGame = false

    fun start() {
        worker.execute {
            if (ready || starting) return@execute
            starting = true
            try {
                if (!NativeStockfish.loaded) { error = "Stockfish library failed to load"; return@execute }
                NativeStockfish.nativeStart()
                NativeStockfish.nativeSend("uci")
                if (!waitFor(8000) { it == "uciok" }) { error = "Engine did not answer (uci)"; return@execute }
                val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 3)
                NativeStockfish.nativeSend("setoption name Threads value $threads")
                NativeStockfish.nativeSend("setoption name Hash value 32")
                NativeStockfish.nativeSend("setoption name MultiPV value 3")
                NativeStockfish.nativeSend("isready")
                if (!waitFor(8000) { it == "readyok" }) { error = "Engine did not answer (isready)"; return@execute }
                error = null
                ready = true
                Log.i("EngineChess", "engine ready")
            } catch (t: Throwable) {
                error = "Engine error: ${t.message}"
                Log.e("EngineChess", "engine start failed", t)
            } finally {
                starting = false
            }
        }
    }

    /** Beri tahu mesin bahwa ini game baru (kosongkan tabel transposisi) pada analisa berikutnya. */
    fun newGame() { needNewGame = true }

    /** Hentikan pencarian yang sedang berjalan. */
    fun stop() {
        if (searching) {
            cancelRequested = true
            try { NativeStockfish.nativeSend("stop") } catch (_: Throwable) {}
        }
    }

    fun analyze(
        fen: String,
        speed: Speed,
        elo: Int,
        fastCheckmate: Boolean = false,
        onProgress: (depth: Int, cp: Int?, mate: Int?) -> Unit,
        onDone: (AnalysisResult) -> Unit
    ) {
        worker.execute {
            if (!ready) {
                onDone(AnalysisResult(emptyList(), false, false, error = error ?: "Engine is still starting, try again"))
                return@execute
            }
            cancelRequested = false
            searching = true
            try {
                val limited = !fastCheckmate && elo < 2850
                val multi = if (fastCheckmate) 6 else 3
                val moveTime = if (fastCheckmate) maxOf(speed.maxMs, 1500) else speed.maxMs
                if (needNewGame) { NativeStockfish.nativeSend("ucinewgame"); needNewGame = false }
                NativeStockfish.nativeSend("setoption name UCI_LimitStrength value $limited")
                if (limited) NativeStockfish.nativeSend("setoption name UCI_Elo value ${elo.coerceIn(1350, 2850)}")
                NativeStockfish.nativeSend("setoption name MultiPV value $multi")
                // sinkronkan: pastikan opsi diproses & tidak ada sisa keluaran lama
                NativeStockfish.nativeSend("isready")
                if (!waitFor(4000) { it == "readyok" }) {
                    onDone(AnalysisResult(emptyList(), false, false, error = "Engine not responding"))
                    return@execute
                }
                while (NativeStockfish.nativeRead(1) != null) { /* buang sisa */ }
                NativeStockfish.nativeSend("position fen $fen")
                NativeStockfish.nativeSend("go movetime $moveTime")

                val t0 = System.currentTimeMillis()
                val best = HashMap<Int, PvLine>()
                val topByDepth = ArrayList<String>()   // langkah teratas tiap kedalaman (multipv 1)
                var bestMove: String? = null
                var noMoves = false
                var stopSent = false
                var early = false
                var maxDepth = 0
                val deadline = t0 + moveTime + 6000L
                while (true) {
                    val line = NativeStockfish.nativeRead(200)
                    val now = System.currentTimeMillis()
                    if (line == null) {
                        if (!stopSent && now > deadline) { NativeStockfish.nativeSend("stop"); stopSent = true }
                        if (now > deadline + 4000L) break
                        continue
                    }
                    if (line.startsWith("bestmove")) {
                        val tk = line.split(' ')
                        if (line.contains("(none)")) noMoves = true else bestMove = tk.getOrNull(1)
                        break
                    }
                    val pl = Uci.parseInfo(line) ?: continue
                    val old = best[pl.multipv]
                    if (old == null || pl.depth >= old.depth) best[pl.multipv] = pl
                    if (pl.multipv == 1) {
                        if (pl.depth > maxDepth) {
                            maxDepth = pl.depth
                            topByDepth.add(pl.move)
                            onProgress(pl.depth, pl.cp, pl.mate)
                        }
                        // berhenti lebih awal bila hasil sudah mantap (hemat baterai)
                        if (fastCheckmate && !stopSent && !cancelRequested && pl.mate != null && pl.mate > 0 &&
                            topByDepth.size >= 3 && topByDepth.takeLast(3).all { it == pl.move }
                        ) {
                            NativeStockfish.nativeSend("stop"); stopSent = true; early = true
                        }
                        if (!fastCheckmate && speed.adaptive && !stopSent && !cancelRequested &&
                            shouldStopEarly(topByDepth, best, now - t0, speed)
                        ) {
                            NativeStockfish.nativeSend("stop"); stopSent = true; early = true
                        }
                    }
                }

                var lines = best.values.sortedBy { it.multipv }.take(if (fastCheckmate) 6 else 4)
                if (fastCheckmate) lines = com.enginechess.core.FastCheckmate.rank(fen, lines, 3)
                // Pada level < 2850 Stockfish sengaja memilih langkah "manusiawi": jadikan itu rekomendasi utama
                if (!fastCheckmate && limited && bestMove != null && lines.isNotEmpty() && lines[0].move != bestMove) {
                    val pick = lines.firstOrNull { it.move == bestMove }
                    if (pick != null) lines = listOf(pick) + lines.filter { it !== pick }
                }
                onDone(
                    AnalysisResult(
                        lines.take(3), noMoves, cancelRequested, maxDepth,
                        System.currentTimeMillis() - t0, early
                    )
                )
            } catch (t: Throwable) {
                onDone(AnalysisResult(emptyList(), false, false, error = "Engine error: ${t.message}"))
            } finally {
                searching = false
            }
        }
    }

    /** Langkah teratas sama selama 5 kedalaman terakhir dan selisih ke langkah kedua jelas. */
    private fun shouldStopEarly(top: List<String>, best: Map<Int, PvLine>, elapsedMs: Long, speed: Speed): Boolean {
        if (elapsedMs < 500 || top.size < 6) return false
        val depth = top.size
        if (depth < 14) return false
        val last = top.takeLast(5)
        if (last.any { it != last[0] }) return false
        val l1 = best[1] ?: return false
        val l2 = best[2]
        val gap = if (l2 == null) 1000f else l1.winPercent - l2.winPercent
        val enough = elapsedMs > speed.maxMs / 3
        return (gap >= 6f && depth >= 16) || (enough && depth >= 20)
    }

    private fun waitFor(timeoutMs: Long, pred: (String) -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            val l = NativeStockfish.nativeRead(100) ?: continue
            if (pred(l)) return true
        }
        return false
    }
}
