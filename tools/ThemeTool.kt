import com.enginechess.core.*
import java.io.File
import javax.imageio.ImageIO

/**
 * Alat pembuat & penguji templat banyak tema bidak.
 *   gen  <dirGambar> <set1,set2,...> <keluaran.txt>   : kalibrasi tiap set dari <set>__brown__start.png lalu gabungkan
 *   eval <dirGambar> <templat.txt> <set1,set2,...>    : baca semua gambar <set>__*__(mid1|mid2|end).png, bandingkan dengan FEN asli
 */
val POS = mapOf(
    "start" to "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR",
    "mid1" to "r1bq1rk1/pp2bppp/2n1pn2/2pp4/3P1B2/2PBPN2/PP1N1PPP/R2QK2R",
    "mid2" to "r2qr1k1/1b1nbppp/p2pp3/1p4B1/3NP3/1BN2Q2/PPP2PPP/2KR3R",
    "end" to "8/5pk1/6p1/3q4/8/1Q4P1/5PK1/3R4"
)

fun loadPng(path: String): Triple<IntArray, Int, Int> {
    val im = ImageIO.read(File(path))
    val px = IntArray(im.width * im.height)
    im.getRGB(0, 0, im.width, im.height, px, 0, im.width)
    return Triple(px, im.width, im.height)
}

fun compact(fenBoard: String): String {
    val sb = StringBuilder()
    for ((i, row) in fenBoard.split('/').withIndex()) {
        if (i > 0) sb.append('/')
        var n = 0
        for (ch in row) { if (ch == ' ') n++ else { if (n > 0) { sb.append(n); n = 0 }; sb.append(ch) } }
        if (n > 0) sb.append(n)
    }
    return sb.toString()
}

fun main(a: Array<String>) {
    val dir = a[1]
    if (a[0] == "gen") {
        val all = ArrayList<Sample>()
        var thr = 0f; var n = 0
        for (s in a[2].split(',')) {
            val (px, w, h) = loadPng("$dir/${s}__brown__start.png")
            val box = BoardDetector.detect(px, w, h)
            val t = if (box == null) null else TemplateSet.calibrate(PositionReader.analyzeAll(px, w, h, box), true)
            if (t == null) { println("GAGAL kalibrasi $s"); continue }
            val seen = HashMap<String, Int>()
            for (sm in t.samples) {
                val k = "${sm.type}${sm.white}"
                val c = seen.getOrDefault(k, 0)
                if (c < 2) { sm.group = n; all.add(sm); seen[k] = c + 1 }
            }
            thr += t.lumThreshold; n++
            println("ok $s")
        }
        File(a[3]).writeText(TemplateSet(all, thr / n).serialize())
        println("sets=$n samples=${all.size}")
    } else {
        val t = TemplateSet.parse(File(a[2]).readText())!!
        var totalPos = 0; var okPos = 0; var totalErr = 0
        for (s in a[3].split(',')) {
            var ok = 0; var tot = 0; var err = 0; val bad = ArrayList<String>()
            for ((pn, fen) in POS) {
                if (pn == "start") continue
                for (f in File(dir).listFiles()!!.filter { it.name.startsWith("${s}__") && it.name.endsWith("__$pn.png") }.sortedBy { it.name }) {
                    tot++
                    val (px, w, h) = loadPng(f.path)
                    val box = BoardDetector.detect(px, w, h)
                    if (box == null) { bad.add("${f.name}:nobox"); err += 8; continue }
                    val rd = PositionReader.read(PositionReader.analyzeAll(px, w, h, box), box, t, true)
                    val got = Fen.build(rd.squares, true, 0).substringBefore(' ')
                    if (got == fen) ok++ else {
                        var d = 0
                        val ge = got.split('/'); val fe = fen.split('/')
                        // hitung petak berbeda
                        fun ex(r: String) = r.flatMap { if (it.isDigit()) List(it - '0') { ' ' } else listOf(it) }
                        for (i in 0 until 8) { val x = ex(ge[i]); val y = ex(fe[i]); for (j in 0 until 8) if (x.getOrNull(j) != y.getOrNull(j)) d++ }
                        if (System.getenv("VERBOSE") != null) {
                            for (i in 0 until 8) { val x = ex(ge[i]); val y = ex(fe[i]); for (j in 0 until 8) if (x.getOrNull(j) != y.getOrNull(j)) println("   ${f.name} ${'a' + j}${8 - i}: want '${y.getOrNull(j)}' got '${x.getOrNull(j)}'") }
                        }
                        err += d; bad.add("${f.name.substringAfter("__")}:$d")
                    }
                }
            }
            totalPos += tot; okPos += ok; totalErr += err
            println("%-18s %2d/%2d  %s".format(s, ok, tot, bad.joinToString(" ")))
        }
        println("TOTAL $okPos/$totalPos posisi benar, $totalErr petak salah")
    }
}
