package com.enginechess.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** Layar penuh: seret untuk menandai kotak papan secara manual. */
class AreaPickerView(ctx: Context, private val onDone: (IntArray?) -> Unit) : View(ctx) {
    private var x0 = 0f
    private var y0 = 0f
    private var x1 = 0f
    private var y1 = 0f
    private var dragging = false

    private val dim = Paint().apply { color = 0x99000000.toInt() }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF7FD6C2.toInt(); style = Paint.Style.STROKE; strokeWidth = 4f
    }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textSize = 44f; textAlign = Paint.Align.CENTER
    }

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dim)
        if (dragging) {
            val r = RectF(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1))
            c.drawRect(r, line)
        } else {
            c.drawText("Seret dari pojok kiri-atas ke kanan-bawah papan", width / 2f, height / 2f, txt)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; x1 = e.x; y1 = e.y; dragging = true; invalidate() }
            MotionEvent.ACTION_MOVE -> { x1 = e.x; y1 = e.y; invalidate() }
            MotionEvent.ACTION_UP -> {
                dragging = false
                val l = minOf(x0, x1).toInt(); val t = minOf(y0, y1).toInt()
                val r = maxOf(x0, x1).toInt(); val b = maxOf(y0, y1).toInt()
                if (r - l >= 150 && b - t >= 150) onDone(intArrayOf(l, t, r, b)) else onDone(null)
            }
            MotionEvent.ACTION_CANCEL -> { dragging = false; onDone(null) }
        }
        return true
    }
}
