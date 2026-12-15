package com.enginechess.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/** Batang peluang menang untuk pihak yang sedang jalan. */
class WinBar(ctx: Context) : View(ctx) {
    private var pct = -1f
    private var label = ""
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C_BTN }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = C_TEXT; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }
    private val r = RectF()

    fun set(pct: Float, label: String) { this.pct = pct; this.label = label; invalidate() }
    fun clear() { pct = -1f; label = ""; invalidate() }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        r.set(0f, 0f, width.toFloat(), h)
        c.drawRoundRect(r, h / 2, h / 2, track)
        if (pct < 0f) return
        val w = (width * (pct / 100f)).coerceIn(h, width.toFloat())
        fill.color = when {
            pct >= 60f -> 0xFF2FBF7F.toInt()
            pct >= 40f -> 0xFF3A8F7A.toInt()
            else -> 0xFFC9822B.toInt()
        }
        r.set(0f, 0f, w, h)
        c.drawRoundRect(r, h / 2, h / 2, fill)
        txt.textSize = h * 0.6f
        c.drawText(label, width / 2f, h / 2f + txt.textSize * 0.34f, txt)
    }
}
