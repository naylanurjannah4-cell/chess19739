package com.enginechess.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.view.View.MeasureSpec

/** Papan kecil: menampilkan posisi yang TERBACA oleh aplikasi (untuk memeriksa hasil deteksi). */
class BoardPreviewView(ctx: Context) : View(ctx) {

    private var squares: Array<CharArray>? = null      // [rank][file]
    private var bottomWhite = true
    private var from = -1                               // rank*8+file
    private var to = -1

    private val sq = Paint()
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        color = 0xFF202020.toInt()
    }
    private val empty = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF; textAlign = Paint.Align.CENTER }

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

    private fun glyphOf(p: Char): String = when (p) {
        'K', 'k' -> "♚"
        'Q', 'q' -> "♛"
        'R', 'r' -> "♜"
        'B', 'b' -> "♝"
        'N', 'n' -> "♞"
        else -> "♟"
    }

    override fun onDraw(c: Canvas) {
        val cell = width / 8f
        glyph.textSize = cell * 0.82f
        outline.textSize = cell * 0.82f
        outline.strokeWidth = cell * 0.05f
        for (row in 0 until 8) for (col in 0 until 8) {
            val file = if (bottomWhite) col else 7 - col
            val rank = if (bottomWhite) 7 - row else row
            val light = (file + rank) % 2 == 1
            var color = if (light) 0xFFEEEED2.toInt() else 0xFF769656.toInt()
            val idx = rank * 8 + file
            if (idx == from || idx == to) color = if (light) 0xFFF6F669.toInt() else 0xFFBACA2B.toInt()
            sq.color = color
            val l = col * cell
            val t = row * cell
            c.drawRect(l, t, l + cell, t + cell, sq)
            val p = squares?.get(rank)?.get(file) ?: ' '
            if (p != ' ') {
                val cx = l + cell / 2
                val cy = t + cell * 0.76f
                val white = p.isUpperCase()
                glyph.color = if (white) 0xFFFFFFFF.toInt() else 0xFF111111.toInt()
                val g = glyphOf(p)
                c.drawText(g, cx, cy, outline)
                c.drawText(g, cx, cy, glyph)
            }
        }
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
