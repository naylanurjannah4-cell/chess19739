package com.enginechess.core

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

    /** null bila posisi masuk akal, selain itu pesan kesalahan. */
    fun validate(s: Array<CharArray>): String? {
        var wk = 0; var bk = 0
        for (r in 0 until 8) for (c in 0 until 8) {
            val p = s[r][c]
            if (p == 'K') wk++
            if (p == 'k') bk++
            if ((p == 'P' || p == 'p') && (r == 0 || r == 7)) return "Pion di baris pertama/terakhir: bidak salah terbaca"
        }
        if (wk != 1 || bk != 1) return "Raja terbaca $wk putih / $bk hitam (harus 1 dan 1)"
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

    fun build(s: Array<CharArray>, whiteToMove: Boolean, castling: Int): String {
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
        sb.append(" - 0 1")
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
