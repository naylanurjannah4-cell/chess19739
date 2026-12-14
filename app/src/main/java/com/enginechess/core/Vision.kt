package com.enginechess.core

import kotlin.math.abs

/**
 * Pengolahan gambar murni (tanpa API Android) supaya bisa diuji di JVM biasa.
 * Piksel dalam format ARGB Int, urutan baris demi baris.
 */

class BoardBox(val x: Int, val y: Int, val size: Int) {
    override fun toString() = "BoardBox(x=$x, y=$y, size=$size)"
}

object Px {
    fun r(c: Int) = (c shr 16) and 0xFF
    fun g(c: Int) = (c shr 8) and 0xFF
    fun b(c: Int) = c and 0xFF
    fun dist(c1: Int, c2: Int) = abs(r(c1) - r(c2)) + abs(g(c1) - g(c2)) + abs(b(c1) - b(c2))
    fun lum(c: Int) = 0.299f * r(c) + 0.587f * g(c) + 0.114f * b(c)
    fun pack(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/** Mencari papan 8x8 (dua warna kotak yang berselang-seling) di dalam screenshot. */
object BoardDetector {
    private const val TOL = 40
    var debug = false

    /** region = [x0, y0, x1, y1] (x1,y1 eksklusif) bila pengguna menentukan Area manual. */
    fun detect(px: IntArray, w: Int, h: Int, region: IntArray? = null): BoardBox? {
        val rx0 = (region?.get(0) ?: 0).coerceIn(0, w - 1)
        val ry0 = (region?.get(1) ?: 0).coerceIn(0, h - 1)
        val rx1 = (region?.get(2) ?: w).coerceIn(rx0 + 1, w)
        val ry1 = (region?.get(3) ?: h).coerceIn(ry0 + 1, h)
        val rw = rx1 - rx0
        val rh = ry1 - ry0
        if (rw < 64 || rh < 64) return null
        val k = maxOf(1, rw / 360)

        val palette = dominantColors(px, w, rx0, ry0, rx1, ry1, k)
        if (debug) println("palette=" + palette.joinToString { Integer.toHexString(it and 0xFFFFFF) })
        var best: IntArray? = null
        var bestScore = -1
        var bestA = 0
        var bestB = 0
        for (i in palette.indices) {
            for (j in i + 1 until palette.size) {
                val a = palette[i]
                val b = palette[j]
                if (abs(Px.lum(a) - Px.lum(b)) < 18f || Px.dist(a, b) < 50) continue
                val box = locate(px, w, rx0, ry0, rx1, ry1, k, a, b)
                if (debug) println("pair ${Integer.toHexString(a and 0xFFFFFF)} ${Integer.toHexString(b and 0xFFFFFF)} -> ${box?.joinToString()}")
                if (box == null) continue
                val bw = box[2] - box[0]
                val bh = box[3] - box[1]
                if (bw < 96 || bh < 96) continue
                if (abs(bw - bh) > 0.08f * maxOf(bw, bh)) continue
                val size = (bw + bh) / 2
                val score = checkerScore(px, w, box[0], box[1], size, a, b)
                if (score > bestScore || (score == bestScore && best != null && size > (best[2] - best[0]))) {
                    bestScore = score; best = box; bestA = a; bestB = b
                }
            }
        }
        if (best == null || bestScore < 50) return null

        // Perhalus di resolusi penuh
        val m = 2 * k + 2
        val refined = locate(
            px, w,
            maxOf(rx0, best[0] - m), maxOf(ry0, best[1] - m),
            minOf(rx1, best[2] + m), minOf(ry1, best[3] + m),
            1, bestA, bestB
        )
        if (refined != null) {
            val bw = refined[2] - refined[0]
            val bh = refined[3] - refined[1]
            if (abs(bw - bh) <= 0.03f * maxOf(bw, bh) + 2) {
                return BoardBox(refined[0], refined[1], (bw + bh) / 2)
            }
        }
        val s = ((best[2] - best[0]) + (best[3] - best[1])) / 2
        return BoardBox(best[0], best[1], s)
    }

    private fun dominantColors(px: IntArray, w: Int, x0: Int, y0: Int, x1: Int, y1: Int, k: Int): IntArray {
        val cnt = IntArray(4096)
        val sr = LongArray(4096)
        val sg = LongArray(4096)
        val sb = LongArray(4096)
        var total = 0
        var y = y0
        while (y < y1) {
            var x = x0
            while (x < x1) {
                val c = px[y * w + x]
                val key = ((Px.r(c) shr 4) shl 8) or ((Px.g(c) shr 4) shl 4) or (Px.b(c) shr 4)
                cnt[key]++; sr[key] += Px.r(c).toLong(); sg[key] += Px.g(c).toLong(); sb[key] += Px.b(c).toLong()
                total++
                x += k
            }
            y += k
        }
        val order = (0 until 4096).filter { cnt[it] > 0 }.sortedByDescending { cnt[it] }
        val out = ArrayList<Int>()
        for (key in order) {
            if (cnt[key] < total / 100) break
            val c = Px.pack((sr[key] / cnt[key]).toInt(), (sg[key] / cnt[key]).toInt(), (sb[key] / cnt[key]).toInt())
            if (out.any { Px.dist(it, c) < 30 }) continue
            out.add(c)
            if (out.size >= 10) break
        }
        return out.toIntArray()
    }

    private fun near(c: Int, a: Int, b: Int) = Px.dist(c, a) <= TOL || Px.dist(c, b) <= TOL

    /** Kotak pembatas piksel yang berwarna A atau B. Mengembalikan [x0,y0,x1,y1] eksklusif. */
    private fun locate(
        px: IntArray, w: Int, x0: Int, y0: Int, x1: Int, y1: Int, step: Int, a: Int, b: Int
    ): IntArray? {
        val ny = (y1 - y0 + step - 1) / step
        val nx = (x1 - x0 + step - 1) / step
        if (ny < 4 || nx < 4) return null

        fun rows(xa: Int, xb: Int): IntArray {
            val r = IntArray(ny)
            for (yi in 0 until ny) {
                val y = y0 + yi * step
                var x = xa
                var n = 0
                while (x < xb) { if (near(px[y * w + x], a, b)) n++; x += step }
                r[yi] = n
            }
            return r
        }

        fun cols(ya: Int, yb: Int): IntArray {
            val c = IntArray(nx)
            for (xi in 0 until nx) {
                val x = x0 + xi * step
                var y = ya
                var n = 0
                while (y < yb) { if (near(px[y * w + x], a, b)) n++; y += step }
                c[xi] = n
            }
            return c
        }

        fun run(v: IntArray): IntArray? {
            val mx = v.maxOrNull() ?: return null
            if (mx < 12) return null
            val thr = (mx * 0.25f).toInt()
            // Celah sempit (garis antar-petak yang bercampur warna) ditoleransi
            var bs = -1; var bl = 0
            var s = -1; var lastOn = -1
            for (i in 0..v.size) {
                val on = i < v.size && v[i] >= thr
                if (on) {
                    if (s < 0) s = i
                    lastOn = i
                } else if (s >= 0 && (i == v.size || i - lastOn > 3)) {
                    val len = lastOn + 1 - s
                    if (len > bl) { bl = len; bs = s }
                    s = -1
                }
            }
            return if (bs < 0) null else intArrayOf(bs, bs + bl)
        }

        val r1 = run(rows(x0, x1)) ?: return null
        val ya = y0 + r1[0] * step
        val yb = minOf(y1, y0 + r1[1] * step)
        val c1 = run(cols(ya, yb)) ?: return null
        val xa = x0 + c1[0] * step
        val xb = minOf(x1, x0 + c1[1] * step)
        val r2 = run(rows(xa, xb)) ?: return null
        return intArrayOf(xa, y0 + r2[0] * step, xb, minOf(y1, y0 + r2[1] * step))
    }

    /** Berapa dari 64 petak yang cocok dengan pola warna selang-seling (0..64). */
    private fun checkerScore(px: IntArray, w: Int, bx: Int, by: Int, size: Int, a: Int, b: Int): Int {
        var best = 0
        for (parity in 0..1) {
            var ok = 0
            for (r in 0 until 8) for (c in 0 until 8) {
                val x0 = bx + c * size / 8
                val x1 = bx + (c + 1) * size / 8
                val y0 = by + r * size / 8
                val y1 = by + (r + 1) * size / 8
                val exp = if ((r + c) % 2 == parity) a else b
                val st = maxOf(1, (x1 - x0) / 14)
                var n = 0; var hit = 0
                var y = y0
                while (y < y1) {
                    var x = x0
                    while (x < x1) {
                        n++
                        if (Px.dist(px[y * w + x], exp) <= TOL) hit++
                        x += st
                    }
                    y += st
                }
                if (n > 0 && hit * 4 >= n) ok++
            }
            if (ok > best) best = ok
        }
        return best
    }
}

/** Fitur satu petak: siluet biner 32x32 + kecerahan isi bidak. */
class Cell(val sil: BooleanArray, val area: Int, val fill: Float)

object CellAnalyzer {
    const val N = 32
    const val EMPTY_AREA = 90
    private const val MASK_TOL = 50

    fun analyze(px: IntArray, w: Int, h: Int, box: BoardBox, row: Int, col: Int): Cell {
        val x0 = box.x + col * box.size / 8
        val x1 = box.x + (col + 1) * box.size / 8
        val y0 = box.y + row * box.size / 8
        val y1 = box.y + (row + 1) * box.size / 8
        val cw = x1 - x0
        val ch = y1 - y0

        // 1. kecilkan ke 32x32 (rata-rata area)
        val col32 = IntArray(N * N)
        val lum32 = FloatArray(N * N)
        for (j in 0 until N) {
            val sy0 = y0 + j * ch / N
            val sy1 = maxOf(sy0 + 1, y0 + (j + 1) * ch / N)
            for (i in 0 until N) {
                val sx0 = x0 + i * cw / N
                val sx1 = maxOf(sx0 + 1, x0 + (i + 1) * cw / N)
                var sr = 0L; var sg = 0L; var sb = 0L; var n = 0
                for (y in sy0 until sy1) {
                    if (y < 0 || y >= h) continue
                    for (x in sx0 until sx1) {
                        if (x < 0 || x >= w) continue
                        val c = px[y * w + x]
                        sr += Px.r(c); sg += Px.g(c); sb += Px.b(c); n++
                    }
                }
                val c = if (n == 0) 0 else Px.pack((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
                col32[j * N + i] = c
                lum32[j * N + i] = Px.lum(c)
            }
        }

        // 2. warna latar = warna paling dominan di petak
        val cnt = IntArray(4096)
        val sr = LongArray(4096); val sg = LongArray(4096); val sb = LongArray(4096)
        for (c in col32) {
            val key = ((Px.r(c) shr 4) shl 8) or ((Px.g(c) shr 4) shl 4) or (Px.b(c) shr 4)
            cnt[key]++; sr[key] += Px.r(c).toLong(); sg[key] += Px.g(c).toLong(); sb[key] += Px.b(c).toLong()
        }
        var top = 0
        for (k in 0 until 4096) if (cnt[k] > cnt[top]) top = k
        val m = Px.pack((sr[top] / cnt[top]).toInt(), (sg[top] / cnt[top]).toInt(), (sb[top] / cnt[top]).toInt())
        var br = 0L; var bg = 0L; var bb = 0L; var bn = 0
        for (c in col32) if (Px.dist(c, m) <= 30) { br += Px.r(c); bg += Px.g(c); bb += Px.b(c); bn++ }
        val bgc = Px.pack((br / bn).toInt(), (bg / bn).toInt(), (bb / bn).toInt())

        // 3. topeng = piksel yang berbeda dari latar
        val mask = BooleanArray(N * N) { Px.dist(col32[it], bgc) > MASK_TOL }

        // 4. komponen terhubung terbesar (8 arah)
        val comp = IntArray(N * N)
        var bestId = 0; var bestSize = 0; var id = 0
        val stack = IntArray(N * N)
        for (s in 0 until N * N) {
            if (!mask[s] || comp[s] != 0) continue
            id++
            var sp = 0; var size = 0
            stack[sp++] = s; comp[s] = id
            while (sp > 0) {
                val p = stack[--sp]; size++
                val py = p / N; val pxx = p % N
                for (dy in -1..1) for (dx in -1..1) {
                    val ny = py + dy; val nx = pxx + dx
                    if (ny < 0 || ny >= N || nx < 0 || nx >= N) continue
                    val q = ny * N + nx
                    if (mask[q] && comp[q] == 0) { comp[q] = id; stack[sp++] = q }
                }
            }
            if (size > bestSize) { bestSize = size; bestId = id }
        }
        if (bestSize < 12) return Cell(BooleanArray(N * N), 0, 0f)
        val body = BooleanArray(N * N) { comp[it] == bestId }

        // 5. isi lubang: apa pun yang tak terjangkau dari tepi tanpa melewati bidak
        val reach = BooleanArray(N * N)
        var sp = 0
        for (i in 0 until N) {
            for (p in intArrayOf(i, (N - 1) * N + i, i * N, i * N + N - 1)) {
                if (!body[p] && !reach[p]) { reach[p] = true; stack[sp++] = p }
            }
        }
        while (sp > 0) {
            val p = stack[--sp]
            val py = p / N; val pxx = p % N
            for (d in 0..3) {
                val ny = py + (if (d == 0) -1 else if (d == 1) 1 else 0)
                val nx = pxx + (if (d == 2) -1 else if (d == 3) 1 else 0)
                if (ny < 0 || ny >= N || nx < 0 || nx >= N) continue
                val q = ny * N + nx
                if (!body[q] && !reach[q]) { reach[q] = true; stack[sp++] = q }
            }
        }
        val sil = BooleanArray(N * N) { !reach[it] }
        val area = sil.count { it }

        // 6. kecerahan isi (median piksel bagian dalam)
        var inner = sil
        repeat(2) { inner = erode(inner) }
        val vals = ArrayList<Float>()
        for (i in 0 until N * N) if (inner[i]) vals.add(lum32[i])
        if (vals.isEmpty()) for (i in 0 until N * N) if (sil[i]) vals.add(lum32[i])
        vals.sort()
        val fill = if (vals.isEmpty()) 0f else vals[vals.size / 2]
        return Cell(sil, area, fill)
    }

    private fun erode(s: BooleanArray): BooleanArray {
        val o = BooleanArray(N * N)
        for (y in 1 until N - 1) for (x in 1 until N - 1) {
            val p = y * N + x
            o[p] = s[p] && s[p - 1] && s[p + 1] && s[p - N] && s[p + N]
        }
        return o
    }
}

class Sample(val type: Char, val sil: BooleanArray)

/** Kumpulan templat siluet bidak untuk satu tema bidak + ambang kecerahan putih/hitam. */
class TemplateSet(val samples: List<Sample>, val lumThreshold: Float) {

    /** @return pasangan (huruf bidak huruf-besar, IoU) */
    fun classify(c: Cell): Pair<Char, Float> {
        var bestT = 'P'
        var bestV = -1f
        for (s in samples) {
            val v = iou(c.sil, s.sil)
            if (v > bestV) { bestV = v; bestT = s.type }
        }
        return Pair(bestT, bestV)
    }

    fun isWhite(c: Cell) = c.fill > lumThreshold

    fun serialize(): String {
        val sb = StringBuilder()
        sb.append("T ").append(lumThreshold).append('\n')
        for (s in samples) {
            sb.append(s.type).append(' ')
            var i = 0
            while (i < s.sil.size) {
                var v = 0
                for (b in 0 until 4) if (s.sil[i + b]) v = v or (1 shl b)
                sb.append("0123456789abcdef"[v])
                i += 4
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    companion object {
        private fun iou(a: BooleanArray, b: BooleanArray): Float {
            val n = CellAnalyzer.N
            var best = 0f
            for (dy in -1..1) for (dx in -1..1) {
                var inter = 0; var uni = 0
                for (y in 0 until n) for (x in 0 until n) {
                    val av = a[y * n + x]
                    val bx = x + dx; val by = y + dy
                    val bv = bx in 0 until n && by in 0 until n && b[by * n + bx]
                    if (av && bv) inter++
                    if (av || bv) uni++
                }
                if (uni > 0) best = maxOf(best, inter.toFloat() / uni)
            }
            return best
        }

        fun parse(text: String): TemplateSet? {
            val lines = text.lines().filter { it.isNotBlank() }
            if (lines.size < 7 || !lines[0].startsWith("T ")) return null
            val thr = lines[0].substring(2).trim().toFloatOrNull() ?: return null
            val out = ArrayList<Sample>()
            for (l in lines.drop(1)) {
                val parts = l.trim().split(' ')
                if (parts.size != 2 || parts[1].length * 4 != CellAnalyzer.N * CellAnalyzer.N) return null
                val sil = BooleanArray(CellAnalyzer.N * CellAnalyzer.N)
                for ((ci, ch) in parts[1].withIndex()) {
                    val v = Character.digit(ch, 16)
                    if (v < 0) return null
                    for (b in 0 until 4) sil[ci * 4 + b] = (v shr b) and 1 == 1
                }
                out.add(Sample(parts[0][0], sil))
            }
            return TemplateSet(out, thr)
        }

        /** Letak (rank, file) 0-based dari petak visual (row, col) di layar. */
        fun squareOf(row: Int, col: Int, bottomWhite: Boolean): IntArray =
            if (bottomWhite) intArrayOf(7 - row, col) else intArrayOf(row, 7 - col)

        /** Belajar templat dari posisi AWAL (semua bidak di tempat semula). */
        fun calibrate(cells: Array<Array<Cell>>, bottomWhite: Boolean): TemplateSet? {
            val back = "RNBQKBNR"
            val samples = ArrayList<Sample>()
            val wf = ArrayList<Float>()
            val bf = ArrayList<Float>()
            for (r in 0 until 8) for (c in 0 until 8) {
                val sq = squareOf(r, c, bottomWhite)
                val rank = sq[0]; val file = sq[1]
                val cell = cells[r][c]
                val expected: Char? = when (rank) {
                    0 -> back[file]
                    1 -> 'P'
                    6 -> 'P'
                    7 -> back[file]
                    else -> null
                }
                if (expected == null) {
                    if (cell.area >= CellAnalyzer.EMPTY_AREA) return null
                    continue
                }
                if (cell.area < CellAnalyzer.EMPTY_AREA) return null
                samples.add(Sample(expected, cell.sil))
                if (rank <= 1) wf.add(cell.fill) else bf.add(cell.fill)
            }
            wf.sort(); bf.sort()
            val wm = wf[wf.size / 2]
            val bm = bf[bf.size / 2]
            if (wm < bm + 40f) return null
            return TemplateSet(samples, (wm + bm) / 2f)
        }
    }
}

class Reading(
    val box: BoardBox,
    /** [rank 0..7][file 0..7], rank 0 = baris pertama catur; ' ' = kosong; huruf besar = putih */
    val squares: Array<CharArray>,
    val lowConfidence: Int
)

object PositionReader {
    fun analyzeAll(px: IntArray, w: Int, h: Int, box: BoardBox): Array<Array<Cell>> =
        Array(8) { r -> Array(8) { c -> CellAnalyzer.analyze(px, w, h, box, r, c) } }

    fun read(cells: Array<Array<Cell>>, box: BoardBox, t: TemplateSet, bottomWhite: Boolean): Reading {
        val squares = Array(8) { CharArray(8) { ' ' } }
        var low = 0
        for (r in 0 until 8) for (c in 0 until 8) {
            val cell = cells[r][c]
            if (cell.area < CellAnalyzer.EMPTY_AREA) continue
            val (type, score) = t.classify(cell)
            if (score < 0.6f) low++
            val sq = TemplateSet.squareOf(r, c, bottomWhite)
            squares[sq[0]][sq[1]] = if (t.isWhite(cell)) type else type.lowercaseChar()
        }
        return Reading(box, squares, low)
    }
}
