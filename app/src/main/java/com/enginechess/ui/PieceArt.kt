package com.enginechess.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Bidak catur yang digambar sendiri (vektor, kotak 100x100) — tidak bergantung font/emoji. */
object PieceArt {
    private val shapes = HashMap<Char, Path>()

    private fun rr(l: Float, t: Float, r: Float, b: Float, rad: Float) =
        Path().apply { addRoundRect(RectF(l, t, r, b), rad, rad, Path.Direction.CW) }

    private fun circle(x: Float, y: Float, r: Float) = Path().apply { addCircle(x, y, r, Path.Direction.CW) }

    private fun union(vararg p: Path): Path {
        val out = Path(p[0])
        for (i in 1 until p.size) out.op(p[i], Path.Op.UNION)
        return out
    }

    private fun poly(vararg pts: Float) = Path().apply {
        moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }
        close()
    }

    private fun base() = rr(24f, 80f, 76f, 90f, 4f)

    /** Siluet ksatria (juga dipakai sebagai logo). */
    fun knightBody(): Path = Path().apply {
        moveTo(28f, 82f); lineTo(28f, 74f)
        cubicTo(28f, 60f, 38f, 54f, 44f, 44f)
        cubicTo(34f, 44f, 26f, 50f, 20f, 58f)
        lineTo(14f, 52f)
        cubicTo(22f, 38f, 30f, 22f, 48f, 13f)
        lineTo(52f, 7f); lineTo(58f, 15f)
        cubicTo(76f, 19f, 86f, 38f, 86f, 58f)
        cubicTo(86f, 68f, 82f, 76f, 80f, 82f)
        close()
    }

    private fun build(type: Char): Path = when (type) {
        'P' -> union(
            circle(50f, 30f, 13f),
            Path().apply {
                moveTo(42f, 44f); lineTo(58f, 44f)
                cubicTo(58f, 54f, 66f, 62f, 68f, 80f); lineTo(32f, 80f)
                cubicTo(34f, 62f, 42f, 54f, 42f, 44f); close()
            },
            rr(36f, 42f, 64f, 49f, 3f), base()
        )
        'R' -> union(
            poly(33f, 80f, 36f, 38f, 64f, 38f, 67f, 80f),
            poly(28f, 22f, 41f, 22f, 41f, 30f, 47f, 30f, 47f, 22f, 53f, 22f, 53f, 30f, 59f, 30f, 59f, 22f, 72f, 22f, 72f, 40f, 28f, 40f),
            base()
        )
        'B' -> union(
            Path().apply {
                moveTo(50f, 20f)
                cubicTo(66f, 32f, 68f, 46f, 60f, 58f)
                cubicTo(58f, 64f, 64f, 72f, 68f, 80f); lineTo(32f, 80f)
                cubicTo(36f, 72f, 42f, 64f, 40f, 58f)
                cubicTo(32f, 46f, 34f, 32f, 50f, 20f); close()
            },
            circle(50f, 15f, 5f), rr(37f, 57f, 63f, 64f, 3f), base()
        )
        'N' -> union(knightBody(), base())
        'Q' -> union(
            poly(32f, 80f, 26f, 38f, 39f, 56f, 42f, 28f, 50f, 52f, 58f, 28f, 61f, 56f, 74f, 38f, 68f, 80f),
            circle(26f, 33f, 4.5f), circle(42f, 23f, 4.5f), circle(58f, 23f, 4.5f), circle(74f, 33f, 4.5f),
            rr(31f, 66f, 69f, 73f, 3f), base()
        )
        else -> union( // 'K'
            Path().apply {
                moveTo(33f, 80f)
                cubicTo(33f, 64f, 40f, 56f, 42f, 48f); lineTo(58f, 48f)
                cubicTo(60f, 56f, 67f, 64f, 67f, 80f); close()
            },
            rr(36f, 44f, 64f, 52f, 3f), rr(46f, 12f, 54f, 40f, 2f), rr(38f, 20f, 62f, 28f, 2f), base()
        )
    }

    private fun shape(t: Char): Path = shapes.getOrPut(t) { build(t) }

    /** Gambar satu bidak di kotak (left, top, size). p harus punya ANTI_ALIAS. */
    fun draw(c: Canvas, type: Char, white: Boolean, left: Float, top: Float, size: Float, p: Paint) {
        val t = type.uppercaseChar()
        val path = shape(t)
        c.save()
        c.translate(left, top)
        c.scale(size / 100f, size / 100f)
        p.style = Paint.Style.FILL_AND_STROKE
        p.strokeWidth = 5f
        p.strokeJoin = Paint.Join.ROUND
        p.color = 0xFF0B0D10.toInt()
        c.drawPath(path, p)
        p.style = Paint.Style.FILL
        p.color = if (white) 0xFFF7F7F7.toInt() else 0xFF2A2F36.toInt()
        c.drawPath(path, p)
        val detail = if (white) 0xFF222222.toInt() else 0xFF9AA6B4.toInt()
        p.color = detail
        if (t == 'N') c.drawCircle(55f, 30f, 3f, p)
        if (t == 'B') {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3f
            p.strokeCap = Paint.Cap.ROUND
            c.drawLine(47f, 32f, 55f, 44f, p)
        }
        c.restore()
    }
}
