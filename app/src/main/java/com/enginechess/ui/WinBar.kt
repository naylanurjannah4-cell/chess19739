package com.enginechess.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/** Batang peluang menang: bagian terang = pihak yang jalan. */
class WinBar(ctx: Context) : View(ctx) {
    private var pct = -1f
    private var label = ""
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2A2F.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7FD6C2.toInt() }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }

    fun set(pct: Float, label: String) { this.pct = pct; this.label = label; invalidate() }
    fun clear() { pct = -1f; label = ""; invalidate() }

    override fun onDraw(c: Canvas) {
        val r = height / 2f
        c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, track)
        if (pct < 0f) return
        val w = (width * (pct / 100f)).coerceIn(height.toFloat(), width.toFloat())
        fill.color = when {
            pct >= 60f -> 0xFF2ECC71.toInt()
            pct >= 40f -> 0xFF7FD6C2.toInt()
            else -> 0xFFE67E22.toInt()
        }
        c.drawRoundRect(RectF(0f, 0f, w, height.toFloat()), r, r, fill)
        txt.textSize = height * 0.62f
        c.drawText(label, width / 2f, height / 2f + txt.textSize * 0.34f, txt)
    }
}
