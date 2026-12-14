package com.enginechess.core

import kotlin.math.abs
import kotlin.math.exp

object Fen {
    const val WK = 1
    const val WQ = 2
    const val BK = 4
    const val BQ = 8

    /** Hak rok yang masuk akal dari letak raja & benteng (rank 0 = baris 1). */
    fun inferCastling(s: Array<CharArray>): Int {
        var m = 0
        if (s[0][4] == 'K' && s[0][7] == 'R') m = m or WK
        if (s[0][4] == 'K' && s[0][0] == 'R') m = m or WQ
        if (s[7][4] == 'k' && s[7][7] == 'r') m = m or BK
        if (s[7][4] == 'k' && s[7][0] == 'r') m = m or BQ
        return m
    }

    private val START = arrayOf("RNBQKBNR", "PPPPPPPP", "        ", "        ", "        ", "        ", "pppppppp", "rnbqkbnr")

    fun isStartPosition(s: Array<CharArray>): Boolean {
        for (r in 0 until 8) if (String(s[r]) != START[r]) return false
        return true
    }

    /**
     * Pemeriksaan struktur posisi (tanpa memandang giliran jalan).
     * @return null bila masuk akal, selain itu pesan kesalahan.
     */
    fun validate(s: Array<CharArray>): String? {
        val cnt = HashMap<Char, Int>()
        var wkR = -1; var wkF = -1; var bkR = -1; var bkF = -1
        for (r in 0 until 8) for (c in 0 until 8) {
            val p = s[r][c]
            if (p == ' ') continue
            cnt[p] = (cnt[p] ?: 0) + 1
            if (p == 'K') { wkR = r; wkF = c }
            if (p == 'k') { bkR = r; bkF = c }
            if ((p == 'P' || p == 'p') && (r == 0 || r == 7)) return "Pion di baris pertama/terakhir"
        }
        val wk = cnt['K'] ?: 0
        val bk = cnt['k'] ?: 0
        if (wk != 1 || bk != 1) return "Raja terbaca $wk putih / $bk hitam (harus 1 dan 1)"
        if (abs(wkR - bkR) <= 1 && abs(wkF - bkF) <= 1) return "Kedua raja bersebelahan"
        for (white in listOf(true, false)) {
            fun n(ch: Char) = cnt[if (white) ch else ch.lowercaseChar()] ?: 0
            val pawns = n('P')
            val total = pawns + n('N') + n('B') + n('R') + n('Q') + 1
            val side = if (white) "putih" else "hitam"
            if (pawns > 8) return "Pion $side lebih dari 8"
            if (total > 16) return "Bidak $side lebih dari 16"
            val extra = maxOf(0, n('Q') - 1) + maxOf(0, n('R') - 2) + maxOf(0, n('B') - 2) + maxOf(0, n('N') - 2)
            if (extra > 8 - pawns) return "Terlalu banyak bidak $side hasil promosi"
        }
        return null
    }

    /** Apakah petak (rank, file) diserang oleh bidak warna tertentu. */
    fun attacked(s: Array<CharArray>, rank: Int, file: Int, byWhite: Boolean): Boolean {
        fun at(r: Int, f: Int): Char = if (r in 0..7 && f in 0..7) s[r][f] else '?'
        val pawn = if (byWhite) 'P' else 'p'
        val pr = if (byWhite) rank - 1 else rank + 1
        if (at(pr, file - 1) == pawn || at(pr, file + 1) == pawn) return true
        val knight = if (byWhite) 'N' else 'n'
        for ((dr, df) in listOf(1 to 2, 2 to 1, -1 to 2, -2 to 1, 1 to -2, 2 to -1, -1 to -2, -2 to -1))
            if (at(rank + dr, file + df) == knight) return true
        val king = if (byWhite) 'K' else 'k'
        for (dr in -1..1) for (df in -1..1) if ((dr != 0 || df != 0) && at(rank + dr, file + df) == king) return true
        val rook = if (byWhite) 'R' else 'r'
        val bishop = if (byWhite) 'B' else 'b'
        val queen = if (byWhite) 'Q' else 'q'
        for ((dr, df) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, 1 to -1, -1 to 1, -1 to -1)) {
            val diag = dr != 0 && df != 0
            var r = rank + dr; var f = file + df
            while (r in 0..7 && f in 0..7) {
                val p = s[r][f]
                if (p != ' ') {
                    if (p == queen || (diag && p == bishop) || (!diag && p == rook)) return true
                    break
                }
                r += dr; f += df
            }
        }
        return false
    }

    fun kingSquare(s: Array<CharArray>, white: Boolean): IntArray? {
        val k = if (white) 'K' else 'k'
        for (r in 0 until 8) for (c in 0 until 8) if (s[r][c] == k) return intArrayOf(r, c)
        return null
    }

    fun inCheck(s: Array<CharArray>, white: Boolean): Boolean {
        val k = kingSquare(s, white) ?: return false
        return attacked(s, k[0], k[1], !white)
    }

    /**
     * Pemeriksaan giliran: pihak yang TIDAK sedang jalan tidak boleh sedang skak.
     * @return null bila sah.
     */
    fun checkTurn(s: Array<CharArray>, whiteToMove: Boolean): String? {
        if (inCheck(s, !whiteToMove))
            return "Raja ${if (whiteToMove) "hitam" else "putih"} sedang skak padahal bukan gilirannya"
        return null
    }

    /**
     * Coba perbaiki bacaan yang tidak sah dengan menukar 1-2 petak meragukan ke alternatifnya.
     * @return posisi baru yang lolos validasi, atau null bila tidak ada.
     */
    fun repair(s: Array<CharArray>, alts: List<Alt>, ok: (Array<CharArray>) -> Boolean): Array<CharArray>? {
        fun copy() = Array(8) { s[it].clone() }
        for (a in alts) {
            val t = copy(); t[a.rank][a.file] = a.piece
            if (ok(t)) return t
        }
        for (i in alts.indices) for (j in i + 1 until alts.size) {
            val a = alts[i]; val b = alts[j]
            if (a.rank == b.rank && a.file == b.file) continue
            val t = copy(); t[a.rank][a.file] = a.piece; t[b.rank][b.file] = b.piece
            if (ok(t)) return t
        }
        return null
    }

    /**
     * Benar bila pion putih rata-rata berada JAUH lebih "atas" daripada pion hitam,
     * tanda papan terbaca terbalik (orientasi salah).
     */
    fun looksUpsideDown(s: Array<CharArray>): Boolean {
        var wn = 0; var ws = 0; var bn = 0; var bs = 0
        for (r in 0 until 8) for (c in 0 until 8) {
            if (s[r][c] == 'P') { wn++; ws += r }
            if (s[r][c] == 'p') { bn++; bs += r }
        }
        if (wn < 3 || bn < 3) return false
        return ws.toFloat() / wn - bs.toFloat() / bn >= 2f
    }

    /**
     * En passant dari perbandingan dengan posisi sebelumnya: tepat satu pion maju dua petak.
     * @return petak target ("e3") atau null
     */
    fun enPassant(prev: Array<CharArray>?, cur: Array<CharArray>, whiteToMove: Boolean): String? {
        if (prev == null) return null
        var diffs = 0
        for (r in 0 until 8) for (c in 0 until 8) if (prev[r][c] != cur[r][c]) diffs++
        if (diffs != 2) return null
        val moverWhite = !whiteToMove
        val pawn = if (moverWhite) 'P' else 'p'
        val enemy = if (moverWhite) 'p' else 'P'
        val fromR = if (moverWhite) 1 else 6
        val toR = if (moverWhite) 3 else 4
        val midR = if (moverWhite) 2 else 5
        for (f in 0 until 8) {
            if (prev[fromR][f] == pawn && prev[midR][f] == ' ' && prev[toR][f] == ' ' &&
                cur[fromR][f] == ' ' && cur[midR][f] == ' ' && cur[toR][f] == pawn
            ) {
                val adj = (f > 0 && cur[toR][f - 1] == enemy) || (f < 7 && cur[toR][f + 1] == enemy)
                if (adj) return "${'a' + f}${midR + 1}"
            }
        }
        return null
    }

    fun build(s: Array<CharArray>, whiteToMove: Boolean, castling: Int, enPassant: String? = null): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0 until 8) {
                val p = s[rank][file]
                if (p == ' ') empty++ else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(p)
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(if (whiteToMove) " w " else " b ")
        val cs = StringBuilder()
        if (castling and WK != 0) cs.append('K')
        if (castling and WQ != 0) cs.append('Q')
        if (castling and BK != 0) cs.append('k')
        if (castling and BQ != 0) cs.append('q')
        sb.append(if (cs.isEmpty()) "-" else cs.toString())
        sb.append(' ').append(enPassant ?: "-")
        sb.append(" 0 1")
        return sb.toString()
    }
}

class PvLine(val multipv: Int, val depth: Int, val cp: Int?, val mate: Int?, val pv: List<String>) {
    val move: String get() = pv.first()

    /** Peluang menang (0..100) untuk pihak yang sedang jalan, rumus yang sama dengan Lichess. */
    val winPercent: Float
        get() = when {
            mate != null -> if (mate > 0) 100f else 0f
            cp != null -> 50f + 50f * (2f / (1f + exp(-0.00368208 * cp).toFloat()) - 1f)
            else -> 50f
        }
}

object Uci {
    fun parseInfo(line: String): PvLine? {
        if (!line.startsWith("info ") || " pv " !in line || " score " !in line) return null
        val t = line.trim().split(' ')
        var depth = 0; var mpv = 1; var cp: Int? = null; var mate: Int? = null
        var i = 1
        while (i < t.size) {
            when (t[i]) {
                "depth" -> depth = t.getOrNull(i + 1)?.toIntOrNull() ?: depth
                "multipv" -> mpv = t.getOrNull(i + 1)?.toIntOrNull() ?: mpv
                "score" -> {
                    val kind = t.getOrNull(i + 1)
                    val v = t.getOrNull(i + 2)?.toIntOrNull()
                    if (kind == "cp") cp = v else if (kind == "mate") mate = v
                    i += 2
                }
                "pv" -> {
                    val moves = t.drop(i + 1)
                    if (moves.isEmpty()) return null
                    return PvLine(mpv, depth, cp, mate, moves)
                }
            }
            i++
        }
        return null
    }

    /** "e2e4" -> (file, rank) 0-based pasangan petak asal & tujuan: [fFile, fRank, tFile, tRank] */
    fun squares(move: String): IntArray =
        intArrayOf(move[0] - 'a', move[1] - '1', move[2] - 'a', move[3] - '1')
}
