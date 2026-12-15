package com.enginechess.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/** Papan kecil: menampilkan posisi yang TERBACA oleh aplikasi (untuk memeriksa hasil deteksi). */
class BoardPreviewView(ctx: Context) : View(ctx) {

    private var squares: Array<CharArray>? = null      // [rank][file]
    private var bottomWhite = true
    private var from = -1                               // rank*8+file
    private var to = -1

    private val sq = Paint()
    private val piece = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = C_BORDER; strokeWidth = 3f }

    fun set(squares: Array<CharArray>?, bottomWhite: Boolean, move: String? = null) {
        this.squares = squares
        this.bottomWhite = bottomWhite
        if (move != null && move.length >= 4) {
            from = (move[1] - '1') * 8 + (move[0] - 'a')
            to = (move[3] - '1') * 8 + (move[2] - 'a')
        } else { from = -1; to = -1 }
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, s)
    }

    override fun onDraw(c: Canvas) {
        val cell = width / 8f
        label.textSize = cell * 0.2f
        for (row in 0 until 8) for (col in 0 until 8) {
            val file = if (bottomWhite) col else 7 - col
            val rank = if (bottomWhite) 7 - row else row
            val light = (file + rank) % 2 == 1
            var color = if (light) 0xFFEDEED2.toInt() else 0xFF6F9650.toInt()
            val idx = rank * 8 + file
            if (idx == from || idx == to) color = if (light) 0xFFF5F56B.toInt() else 0xFFB9CB2E.toInt()
            sq.color = color
            val l = col * cell
            val t = row * cell
            c.drawRect(l, t, l + cell, t + cell, sq)
            val p = squares?.get(rank)?.get(file) ?: ' '
            if (p != ' ') PieceArt.draw(c, p, p.isUpperCase(), l + cell * 0.04f, t + cell * 0.04f, cell * 0.92f, piece)
            // koordinat kecil di tepi
            if (col == 0) { label.color = if (light) 0xFF6F9650.toInt() else 0xFFEDEED2.toInt(); c.drawText("${rank + 1}", l + cell * 0.06f, t + cell * 0.24f, label) }
            if (row == 7) { label.color = if (light) 0xFF6F9650.toInt() else 0xFFEDEED2.toInt(); c.drawText("${'a' + file}", l + cell * 0.8f, t + cell * 0.96f, label) }
        }
        c.drawRect(1.5f, 1.5f, width - 1.5f, height - 1.5f, frame)
    }

    companion object {
        /** Ubah bagian penempatan bidak dari FEN menjadi [rank][file]. */
        fun fromFen(fen: String): Array<CharArray>? {
            val rows = fen.substringBefore(' ').split('/')
            if (rows.size != 8) return null
            val out = Array(8) { CharArray(8) { ' ' } }
            for ((i, r) in rows.withIndex()) {
                var f = 0
                for (ch in r) {
                    if (ch.isDigit()) f += ch - '0' else { if (f > 7) return null; out[7 - i][f++] = ch }
                }
            }
            return out
        }
    }
}
