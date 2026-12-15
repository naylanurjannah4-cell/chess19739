package com.enginechess.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Ikon garis yang digambar sendiri (kotak 24x24), tanpa emoji / font ikon. */
object Icons {
    enum class Icon {
        CAMERA, FLIP, CLEAR, STOP, AREA, VOL_ON, VOL_OFF, CALIBRATE, BOARD, MINIMIZE, CLOSE, PLAY,
        CHEVRON_RIGHT, CHEVRON_DOWN, COPY, EXTERNAL, GRIP, SIDE, BOLT, CHIP, ARROW, KNIGHT, TRASH, INFO
    }

    private val path = Path()
    private val rect = RectF()

    private fun poly(c: Canvas, p: Paint, close: Boolean, vararg pts: Float) {
        path.reset()
        path.moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) { path.lineTo(pts[i], pts[i + 1]); i += 2 }
        if (close) path.close()
        c.drawPath(path, p)
    }

    fun draw(c: Canvas, icon: Icon, size: Float, color: Int, p: Paint) {
        c.save()
        c.scale(size / 24f, size / 24f)
        p.color = color
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        when (icon) {
            Icon.CAMERA -> {
                rect.set(3f, 7f, 21f, 19f); c.drawRoundRect(rect, 3f, 3f, p)
                poly(c, p, false, 8f, 7f, 9.5f, 4.5f, 14.5f, 4.5f, 16f, 7f)
                c.drawCircle(12f, 13f, 3.2f, p)
            }
            Icon.FLIP -> {
                c.drawLine(8f, 19f, 8f, 5f, p); poly(c, p, false, 4f, 9f, 8f, 5f, 12f, 9f)
                c.drawLine(16f, 5f, 16f, 19f, p); poly(c, p, false, 12f, 15f, 16f, 19f, 20f, 15f)
            }
            Icon.CLEAR -> {
                c.drawCircle(12f, 12f, 9f, p)
                c.drawLine(8.5f, 8.5f, 15.5f, 15.5f, p); c.drawLine(15.5f, 8.5f, 8.5f, 15.5f, p)
            }
            Icon.STOP -> { rect.set(6f, 6f, 18f, 18f); c.drawRoundRect(rect, 2.5f, 2.5f, p) }
            Icon.AREA -> {
                poly(c, p, false, 3f, 8f, 3f, 3f, 8f, 3f)
                poly(c, p, false, 16f, 3f, 21f, 3f, 21f, 8f)
                poly(c, p, false, 21f, 16f, 21f, 21f, 16f, 21f)
                poly(c, p, false, 8f, 21f, 3f, 21f, 3f, 16f)
                p.style = Paint.Style.FILL; c.drawCircle(12f, 12f, 1.6f, p); p.style = Paint.Style.STROKE
            }
            Icon.VOL_ON, Icon.VOL_OFF -> {
                poly(c, p, true, 4f, 9f, 8f, 9f, 13f, 5f, 13f, 19f, 8f, 15f, 4f, 15f)
                if (icon == Icon.VOL_ON) {
                    path.reset(); path.moveTo(16.2f, 9.2f); path.quadTo(18.4f, 12f, 16.2f, 14.8f); c.drawPath(path, p)
                    path.reset(); path.moveTo(18.6f, 6.4f); path.quadTo(22.8f, 12f, 18.6f, 17.6f); c.drawPath(path, p)
                } else {
                    c.drawLine(16.5f, 9.5f, 21.5f, 14.5f, p); c.drawLine(21.5f, 9.5f, 16.5f, 14.5f, p)
                }
            }
            Icon.CALIBRATE -> {
                c.drawCircle(12f, 12f, 6f, p)
                c.drawLine(12f, 2f, 12f, 6f, p); c.drawLine(12f, 18f, 12f, 22f, p)
                c.drawLine(2f, 12f, 6f, 12f, p); c.drawLine(18f, 12f, 22f, 12f, p)
                p.style = Paint.Style.FILL; c.drawCircle(12f, 12f, 1.8f, p); p.style = Paint.Style.STROKE
            }
            Icon.BOARD -> {
                rect.set(3f, 3f, 21f, 21f); c.drawRoundRect(rect, 3f, 3f, p)
                p.style = Paint.Style.FILL
                c.drawRect(12f, 3f, 21f, 12f, p); c.drawRect(3f, 12f, 12f, 21f, p)
                p.style = Paint.Style.STROKE
            }
            Icon.MINIMIZE -> c.drawLine(6f, 12f, 18f, 12f, p)
            Icon.CLOSE -> { c.drawLine(6.5f, 6.5f, 17.5f, 17.5f, p); c.drawLine(17.5f, 6.5f, 6.5f, 17.5f, p) }
            Icon.PLAY -> {
                p.style = Paint.Style.FILL
                poly(c, p, true, 8f, 5f, 19f, 12f, 8f, 19f)
            }
            Icon.CHEVRON_RIGHT -> poly(c, p, false, 9f, 5f, 16f, 12f, 9f, 19f)
            Icon.CHEVRON_DOWN -> poly(c, p, false, 5f, 9f, 12f, 16f, 19f, 9f)
            Icon.COPY -> {
                rect.set(9f, 9f, 20f, 20f); c.drawRoundRect(rect, 2.5f, 2.5f, p)
                path.reset(); path.moveTo(5f, 15f); path.lineTo(5f, 6.5f); path.quadTo(5f, 4f, 7.5f, 4f); path.lineTo(15f, 4f)
                c.drawPath(path, p)
            }
            Icon.EXTERNAL -> {
                poly(c, p, false, 14f, 4f, 20f, 4f, 20f, 10f)
                c.drawLine(20f, 4f, 11f, 13f, p)
                path.reset(); path.moveTo(18f, 14f); path.lineTo(18f, 17.5f); path.quadTo(18f, 20f, 15.5f, 20f)
                path.lineTo(6.5f, 20f); path.quadTo(4f, 20f, 4f, 17.5f); path.lineTo(4f, 8.5f); path.quadTo(4f, 6f, 6.5f, 6f)
                path.lineTo(10f, 6f); c.drawPath(path, p)
            }
            Icon.GRIP -> {
                p.style = Paint.Style.FILL
                for (x in floatArrayOf(9f, 15f)) for (y in floatArrayOf(6f, 12f, 18f)) c.drawCircle(x, y, 1.6f, p)
            }
            Icon.SIDE -> {
                c.drawCircle(12f, 12f, 8f, p)
                p.style = Paint.Style.FILL
                rect.set(4f, 4f, 20f, 20f); c.drawArc(rect, 90f, 180f, true, p)
                p.style = Paint.Style.STROKE
            }
            Icon.BOLT -> poly(c, p, true, 13f, 3f, 6f, 14f, 12f, 14f, 11f, 21f, 18f, 10f, 12f, 10f)
            Icon.CHIP -> {
                rect.set(7f, 7f, 17f, 17f); c.drawRoundRect(rect, 2f, 2f, p)
                for (v in floatArrayOf(10f, 14f)) {
                    c.drawLine(v, 3f, v, 7f, p); c.drawLine(v, 17f, v, 21f, p)
                    c.drawLine(3f, v, 7f, v, p); c.drawLine(17f, v, 21f, v, p)
                }
            }
            Icon.ARROW -> {
                c.drawLine(5f, 19f, 19f, 5f, p); poly(c, p, false, 9f, 5f, 19f, 5f, 19f, 15f)
            }
            Icon.KNIGHT -> {
                p.style = Paint.Style.FILL
                c.save(); c.scale(0.24f, 0.24f); c.drawPath(PieceArt.knightBody(), p); c.restore()
            }
            Icon.TRASH -> {
                c.drawLine(4f, 7f, 20f, 7f, p)
                poly(c, p, false, 6f, 7f, 7f, 20f, 17f, 20f, 18f, 7f)
                poly(c, p, false, 9f, 7f, 9f, 4f, 15f, 4f, 15f, 7f)
            }
            Icon.INFO -> {
                c.drawCircle(12f, 12f, 9f, p)
                c.drawLine(12f, 11f, 12f, 17f, p)
                p.style = Paint.Style.FILL; c.drawCircle(12f, 7.6f, 1.3f, p); p.style = Paint.Style.STROKE
            }
        }
        c.restore()
    }
}
