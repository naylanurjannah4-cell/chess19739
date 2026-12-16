package com.enginechess.core

/**
 * Otak "Fast Checkmate": tujuannya menang secepat mungkin.
 * Stockfish memberi beberapa kandidat (MultiPV); di sini kandidat yang masih aman
 * (tidak merugikan posisi) diurutkan ulang menurut kecepatan menuju skakmat:
 *  1. mat paling pendek selalu di atas;
 *  2. selebihnya: evaluasi (dibatasi) + bonus skak beruntun, tangkapan, dan tekanan ke sekitar raja lawan,
 *     dihitung dengan memainkan variasi (PV) di papan.
 */
object FastCheckmate {

    class Parsed(val squares: Array<CharArray>, val whiteToMove: Boolean)

    fun parseFen(fen: String): Parsed? {
        val parts = fen.trim().split(' ')
        val rows = parts[0].split('/')
        if (rows.size != 8) return null
        val s = Array(8) { CharArray(8) { ' ' } }
        for ((i, r) in rows.withIndex()) {
            var f = 0
            for (ch in r) {
                if (ch.isDigit()) f += ch - '0' else { if (f > 7) return null; s[7 - i][f++] = ch }
            }
        }
        return Parsed(s, parts.getOrNull(1) != "b")
    }

    /** Mainkan langkah UCI di papan (salinan). Mengembalikan (papan baru, apakah menangkap). */
    fun apply(s: Array<CharArray>, move: String): Pair<Array<CharArray>, Boolean> {
        val n = Array(8) { s[it].clone() }
        val ff = move[0] - 'a'; val fr = move[1] - '1'
        val tf = move[2] - 'a'; val tr = move[3] - '1'
        val p = n[fr][ff]
        var capture = n[tr][tf] != ' '
        n[fr][ff] = ' '
        if ((p == 'P' || p == 'p') && ff != tf && n[tr][tf] == ' ') { // en passant
            n[fr][tf] = ' '; capture = true
        }
        n[tr][tf] = if (move.length > 4) { if (p.isUpperCase()) move[4].uppercaseChar() else move[4].lowercaseChar() } else p
        if ((p == 'K' || p == 'k') && Math.abs(tf - ff) == 2) { // rokade
            if (tf == 6) { n[tr][5] = n[tr][7]; n[tr][7] = ' ' } else { n[tr][3] = n[tr][0]; n[tr][0] = ' ' }
        }
        return n to capture
    }

    /** Skor "kecepatan menang" satu variasi dari sudut pihak yang jalan. */
    fun score(start: Array<CharArray>, white: Boolean, l: PvLine, window: Boolean = true): Int {
        l.mate?.let { m -> return if (m > 0) 100000 - m * 1000 else -100000 + (-m) * 10 }
        val cp = (l.cp ?: 0).coerceIn(-800, 800)
        var bonus = 0
        var board = start
        var side = white
        var ply = 0
        for (mv in l.pv.take(8)) {
            if (mv.length < 4) break
            val (nb, cap) = apply(board, mv)
            board = nb
            if (side == white) {
                if (Fen.inCheck(board, !white)) bonus += 70 / (1 + ply / 2)
                if (cap) bonus += 14
            }
            side = !side
            ply++
        }
        // tekanan ke petak di sekitar raja lawan pada akhir variasi
        val k = Fen.kingSquare(board, !white)
        if (k != null) {
            for (dr in -1..1) for (df in -1..1) {
                val r = k[0] + dr; val f = k[1] + df
                if (r in 0..7 && f in 0..7 && Fen.attacked(board, r, f, white)) bonus += 7
            }
        }
        return cp + bonus
    }

    /** Urutkan ulang kandidat; kandidat yang terlalu merugikan dibuang. Mengembalikan paling banyak [take]. */
    fun rank(fen: String, lines: List<PvLine>, take: Int = 3): List<PvLine> {
        if (lines.isEmpty()) return lines
        val pf = parseFen(fen) ?: return lines.take(take)
        val best = lines.first()
        if (best.mate != null && best.mate > 0) {
            // ada mat paksa: pilih yang tercepat, sisanya urut menurut skor
            return lines.sortedByDescending { score(pf.squares, pf.whiteToMove, it) }.take(take)
        }
        val bestCp = best.cp ?: 0
        val margin = if (bestCp < 150) 80 else 150
        val floor = if (bestCp >= 300) maxOf(bestCp - margin, 250) else bestCp - margin
        val ok = lines.filter {
            (it.mate != null && it.mate > 0) || (it.mate == null && (it.cp ?: -9999) >= floor)
        }.ifEmpty { listOf(best) }
        val ranked = ok.sortedByDescending { score(pf.squares, pf.whiteToMove, it) }
        // tampilkan juga sisa kandidat (urutan engine) agar jumlah penanda tetap tiga
        val rest = lines.filter { l -> ranked.none { it === l } }
        return (ranked + rest).take(take)
    }
}
