package com.enginechess.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import com.enginechess.core.BoardBox
import com.enginechess.core.Uci
import kotlin.math.hypot

/** Lapisan transparan di atas papan: panah / kotak langkah terbaik + persentase menang. */
class MarkerView(ctx: Context) : View(ctx) {

    class Marker(val move: String, val pct: Float, val color: Int, val label: String? = null)

    private var box: BoardBox? = null
    private var markers: List<Marker> = emptyList()
    private var bottomWhite = true
    private var arrows = true
    private var showPct = true

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        color = 0xFFFFFFFF.toInt()
    }
    private val path = Path()

    fun show(box: BoardBox, bottomWhite: Boolean, markers: List<Marker>, arrows: Boolean, showPct: Boolean) {
        this.box = box; this.bottomWhite = bottomWhite; this.markers = markers
        this.arrows = arrows; this.showPct = showPct
        invalidate()
    }

    fun clear() {
        markers = emptyList(); box = null
        invalidate()
    }

    private fun col(file: Int) = if (bottomWhite) file else 7 - file
    private fun row(rank: Int) = if (bottomWhite) 7 - rank else rank

    override fun onDraw(canvas: Canvas) {
        val b = box ?: return
        if (markers.isEmpty()) return
        val cell = b.size / 8f

        // gambar dari yang terburuk supaya yang terbaik ada di atas
        for (m in markers.reversed()) {
            val s = Uci.squares(m.move)
            val fx = b.x + (col(s[0]) + 0.5f) * cell
            val fy = b.y + (row(s[1]) + 0.5f) * cell
            val tx = b.x + (col(s[2]) + 0.5f) * cell
            val ty = b.y + (row(s[3]) + 0.5f) * cell
            val color = m.color
            if (arrows) {
                drawArrow(canvas, fx, fy, tx, ty, cell, color)
            } else {
                fill.color = (color and 0x00FFFFFF) or 0x99000000.toInt()
                canvas.drawRect(fx - cell / 2, fy - cell / 2, fx + cell / 2, fy + cell / 2, fill)
                canvas.drawRect(tx - cell / 2, ty - cell / 2, tx + cell / 2, ty + cell / 2, fill)
            }
        }

        if (showPct) {
            text.textSize = cell * 0.24f
            for (m in markers) {
                val s = Uci.squares(m.move)
                val left = b.x + col(s[2]) * cell
                val top = b.y + row(s[3]) * cell
                val label = m.label ?: "${m.pct.toInt()}%"
                val tw = text.measureText(label)
                val r = RectF(left + cell * 0.04f, top + cell * 0.04f, left + cell * 0.04f + tw + cell * 0.16f, top + cell * 0.04f + cell * 0.32f)
                fill.color = (m.color and 0x00FFFFFF) or 0xEE000000.toInt()
                canvas.drawRoundRect(r, cell * 0.1f, cell * 0.1f, fill)
                canvas.drawText(label, r.centerX(), r.centerY() + text.textSize * 0.35f, text)
            }
        }
    }

    private fun drawArrow(c: Canvas, fx: Float, fy: Float, tx: Float, ty: Float, cell: Float, color: Int) {
        val len = hypot(tx - fx, ty - fy)
        if (len < 1f) return
        val ux = (tx - fx) / len
        val uy = (ty - fy) / len
        val col = (color and 0x00FFFFFF) or 0xC8000000.toInt()
        val headLen = cell * 0.5f
        val headHalf = cell * 0.3f
        val tipX = tx - ux * cell * 0.08f
        val tipY = ty - uy * cell * 0.08f
        val baseX = tipX - ux * headLen
        val baseY = tipY - uy * headLen
        val startX = fx + ux * cell * 0.2f
        val startY = fy + uy * cell * 0.2f

        stroke.color = col
        stroke.strokeWidth = cell * 0.17f
        c.drawLine(startX, startY, baseX, baseY, stroke)

        path.reset()
        path.moveTo(tipX, tipY)
        path.lineTo(baseX - uy * headHalf, baseY + ux * headHalf)
        path.lineTo(baseX + uy * headHalf, baseY - ux * headHalf)
        path.close()
        fill.color = col
        c.drawPath(path, fill)
    }
}
