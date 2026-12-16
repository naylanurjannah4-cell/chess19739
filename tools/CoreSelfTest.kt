import com.enginechess.core.*
import java.io.File
import javax.imageio.ImageIO

var fails = 0
fun check(name: String, ok: Boolean, extra: String = "") {
    println((if (ok) "PASS " else "FAIL ") + name + (if (extra.isNotEmpty()) "  [$extra]" else ""))
    if (!ok) fails++
}

fun load(path: String): Triple<IntArray, Int, Int> {
    val im = ImageIO.read(File(path))
    val w = im.width; val h = im.height
    val px = IntArray(w * h)
    im.getRGB(0, 0, w, h, px, 0, w)
    return Triple(px, w, h)
}

fun expand(row: String): String { val sb = StringBuilder(); for (ch in row) if (ch.isDigit()) repeat(ch - '0') { sb.append(' ') } else sb.append(ch); return sb.toString().padEnd(8, ' ') }
fun grid(rows: List<String>): Array<CharArray> = Array(8) { r -> expand(rows[7 - r]).toCharArray() }  // rows[0] = rank 8, angka = petak kosong

fun readFen(path: String, t: TemplateSet, bottomWhite: Boolean = true, hint: BoardBox? = null): Pair<String, Reading>? {
    val (px, w, h) = load(path)
    val b = BoardDetector.detect(px, w, h, null, hint) ?: return null
    val rd = PositionReader.read(PositionReader.analyzeAll(px, w, h, b), b, t, bottomWhite)
    return Pair(Fen.build(rd.squares, true, 0).substringBefore(' '), rd)
}

fun main(args: Array<String>) {
    val dir = args[0]
    // --- kalibrasi dari posisi awal
    val (px, w, h) = load("$dir/f_074.png")
    val box = BoardDetector.detect(px, w, h)!!
    val tpl = TemplateSet.calibrate(PositionReader.analyzeAll(px, w, h, box), true)!!
    File(args[1]).writeText(tpl.serialize())
    val t = TemplateSet.parse(File(args[1]).readText())!!

    val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"
    val f80 = "rnbqkbnr/pppp1ppp/8/4p3/2P5/8/PP1PPPPP/RNBQKBNR"
    val f83 = "rnbqkb1r/pppp1ppp/5n2/4p3/2P5/4P3/PP1P1PPP/RNBQKBNR"
    for ((f, exp) in listOf("f_074" to start, "f_080" to f80, "f_083" to f83,
        "lichess83" to f83, "blue83" to f83, "big83" to f83, "noisy83" to f83, "offset83" to f83, "small83" to f83)) {
        if (!File("$dir/$f.png").exists()) { println("SKIP frame $f"); continue }
        val r = readFen("$dir/$f.png", t)
        check("frame $f", r != null && r.first == exp, r?.first ?: "no board")
    }

    // --- jalur cepat (hint)
    run {
        val (p, ww, hh) = load("$dir/f_083.png")
        val full = BoardDetector.detect(p, ww, hh)!!
        val t0 = System.nanoTime()
        val fast = BoardDetector.detect(p, ww, hh, null, full)!!
        val ms = (System.nanoTime() - t0) / 1_000_000
        check("hint fast path", fast.x == full.x && fast.y == full.y && fast.size == full.size, "${ms}ms")
        if (!File("$dir/offset83.png").exists()) return@run
        val (p2, w2, h2) = load("$dir/offset83.png")
        val moved = BoardDetector.detect(p2, w2, h2, null, full)!!   // hint salah -> harus jatuh ke deteksi penuh
        check("stale hint falls back", moved.x == 70 && moved.y == 60 + 381, moved.toString())
    }

    // --- bit IoU identik dengan silhouette sendiri
    run {
        val c = PositionReader.analyzeAll(px, w, h, box)[7][4]
        check("iou self = 1", Bits.iou(c.rows, c.rows) > 0.999f)
    }

    // --- FEN & validasi
    val startG = grid(listOf("rnbqkbnr", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR"))
    check("start valid", Fen.validate(startG) == null && Fen.checkTurn(startG, true) == null)
    check("start FEN", Fen.build(startG, true, Fen.inferCastling(startG)) == "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
    check("isStart", Fen.isStartPosition(startG))

    val noKing = grid(listOf("rnbq1bnr", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR"))
    check("missing king rejected", Fen.validate(noKing) != null)
    val pawnBack = grid(listOf("rnbqkbnP", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR"))
    check("pawn on 8th rejected", Fen.validate(pawnBack) != null)
    val nineP = grid(listOf("rnbqkbnr", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR")); nineP[2][0] = 'P'
    check("9 pawns rejected", Fen.validate(nineP) != null)
    val adj = grid(listOf("", "", "", "", "", "Kk", "", ""))
    check("adjacent kings rejected", Fen.validate(adj) != null)

    // skak: raja hitam di e8 diserang benteng putih e1; giliran putih -> tidak sah
    val chk = grid(listOf("4k3", "", "", "", "", "", "", "4R1K1"))
    check("opponent in check detected", Fen.checkTurn(chk, true) != null)
    check("same position, black to move ok", Fen.checkTurn(chk, false) == null)
    // blok oleh bidak
    val blocked = grid(listOf("4k3", "", "", "", "4p3", "", "", "4R1K1"))
    check("blocked ray not check", !Fen.inCheck(blocked, false))
    // kuda & pion
    val kn = grid(listOf("4k3", "", "3N4", "", "", "", "", "6K1"))
    check("knight check", Fen.inCheck(kn, false))
    val pw = grid(listOf("4k3", "3P4", "", "", "", "", "", "6K1"))
    check("pawn check (white pawn d7 hits e8)", Fen.inCheck(pw, false))
    val pb = grid(listOf("4k3", "5p2", "", "", "", "", "", "4K3"))
    check("pawn does not check backwards", !Fen.inCheck(pb, true))

    // perbaikan: ratu terbaca sebagai raja hitam (dua raja hitam)
    val twoK = grid(listOf("rnbkkbnr", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR"))
    check("two black kings rejected", Fen.validate(twoK) != null)
    val rep = Fen.repair(twoK, listOf(Alt(7, 3, 'q', 0.1f), Alt(7, 4, 'q', 0.05f))) { Fen.validate(it) == null }
    check("repair finds valid alt", rep != null && Fen.build(rep, true, 0).startsWith("rnbqkbnr/") , rep?.let { Fen.build(it, true, 0) } ?: "null")
    check("repair gives up when none fit", Fen.repair(twoK, listOf(Alt(0, 0, 'N', 0.1f))) { Fen.validate(it) == null } == null)

    // en passant
    val before = grid(listOf("rnbqkbnr", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR"))
    val afterE4 = grid(listOf("rnbqkbnr", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR"))
    afterE4[1][4] = ' '; afterE4[3][4] = 'P'; afterE4[3][3] = 'p'; afterE4[6][3] = ' '   // hitam sudah di d4
    val prev = grid(listOf("rnbqkbnr", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR")); prev[6][3] = ' '; prev[3][3] = 'p'
    check("en passant e3 detected", Fen.enPassant(prev, afterE4, false) == "e3", Fen.enPassant(prev, afterE4, false) ?: "null")
    check("no ep without adjacent pawn", Fen.enPassant(before, grid(listOf("rnbqkbnr", "pppppppp", "", "", "", "    P", "PPPP1PPP", "RNBQKBNR")).also { it[1][4] = ' '; it[3][4] = 'P' }, false) == null)
    check("no ep when more than one change", Fen.enPassant(prev, startG, false) == null)
    check("FEN has ep", Fen.build(afterE4, false, 0, "e3").contains(" b - e3 0 1"))

    // win%
    val pl = Uci.parseInfo("info depth 15 seldepth 29 multipv 2 score cp 32 nodes 1848179 nps 1231298 hashfull 689 tbhits 0 time 1501 pv b1c3 f8b4 g1e2")!!
    check("uci parse", pl.multipv == 2 && pl.depth == 15 && pl.cp == 32 && pl.move == "b1c3")
    check("win% at cp 0 = 50", PvLine(1, 1, 0, null, listOf("e2e4")).winPercent.let { Math.abs(it - 50f) < 0.01f })
    check("win% mate = 100/0", PvLine(1, 1, null, 3, listOf("e2e4")).winPercent == 100f && PvLine(1, 1, null, -2, listOf("e2e4")).winPercent == 0f)
    check("uci parse mate", Uci.parseInfo("info depth 9 multipv 1 score mate -2 pv a1a2")?.mate == -2)

    // templat bawaan (Chess.com + 41 set bidak Lichess) harus tetap membaca bingkai video dengan benar
    run {
        val dflt = TemplateSet.parse(File("../app/src/main/assets/templates_default.txt").readText())
        check("default templates parse", dflt != null)
        if (dflt != null) for ((f, exp) in listOf("f_074" to start, "f_080" to f80, "f_083" to f83, "lichess83" to f83, "blue83" to f83, "noisy83" to f83)) {
            if (!File("$dir/$f.png").exists()) continue
            val r = readFen("$dir/$f.png", dflt)
            check("default templates frame $f", r != null && r.first == exp, r?.first ?: "no board")
        }
    }

    // Login: hanya hash yang ada di kode; uji penolakan (penerimaan kredensial asli diuji manual, di luar repo)
    check("auth reject empty", !Auth.check("", ""))
    check("auth reject wrong", !Auth.check("A16", "salah") && !Auth.check("admin", "admin"))
    check("auth hash stable", Auth.hash("u", "p") == Auth.hash("u", "p") && Auth.hash("u", "p") != Auth.hash("u", "q"))

    // Fast Checkmate
    val scholar = "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"
    val ps = FastCheckmate.parseFen(scholar)!!
    check("fc parse", ps.whiteToMove && ps.squares[0][4] == 'K' && ps.squares[4][7] == 'Q')
    val (afterQxf7, cap) = FastCheckmate.apply(ps.squares, "h5f7")
    check("fc apply capture+check", cap && afterQxf7[6][5] == 'Q' && Fen.inCheck(afterQxf7, false))
    val mateL = PvLine(3, 10, null, 1, listOf("h5f7"))
    val quiet = PvLine(1, 10, 50, null, listOf("g1f3", "f6h5"))
    val chkL = PvLine(2, 10, 30, null, listOf("c4f7", "e8f7", "h5f7"))
    val bad = PvLine(4, 10, -300, null, listOf("h5h7", "h8h7"))
    check("fc mate first", FastCheckmate.rank(scholar, listOf(quiet, chkL, mateL), 3).first() === mateL)
    val r2 = FastCheckmate.rank(scholar, listOf(quiet, chkL, bad), 3)
    check("fc prefers forcing line within margin", r2.first() === chkL)
    val q2 = PvLine(1, 10, 200, null, listOf("g1f3", "f6h5")); val c2 = PvLine(2, 10, -100, null, listOf("c4f7", "e8f7", "h5f7"))
    check("fc keeps safe move when forcing one loses eval", FastCheckmate.rank(scholar, listOf(q2, c2), 3).first() === q2)
    check("fc shorter mate wins", FastCheckmate.rank(scholar, listOf(PvLine(1, 10, null, 4, listOf("g1f3")), PvLine(2, 10, null, 1, listOf("h5f7"))), 3).first().mate == 1)

    // kecepatan
    val t0 = System.nanoTime()
    repeat(5) { readFen("$dir/f_083.png", t) }
    println("avg full pipeline (incl. PNG decode): ${(System.nanoTime() - t0) / 5_000_000} ms")
    println(if (fails == 0) "ALL PASSED" else "$fails FAILED")
    System.exit(if (fails == 0) 0 else 1)
}
