package com.enginechess.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.roundToInt

const val C_BG = 0xFF0F0F11.toInt()
const val C_CARD = 0xFF1A1A1D.toInt()
const val C_BTN = 0xFF2A2A2F.toInt()
const val C_TEXT = 0xFFEDEDED.toInt()
const val C_DIM = 0xFF9A9AA3.toInt()
const val C_ACCENT = 0xFF7FD6C2.toInt()

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

fun roundBg(color: Int, radiusPx: Float): GradientDrawable =
    GradientDrawable().apply { setColor(color); cornerRadius = radiusPx }

/** Tombol gelap berbentuk pil. */
fun Context.pill(text: String, onClick: () -> Unit): TextView = TextView(this).apply {
    this.text = text
    setTextColor(C_TEXT)
    textSize = 14f
    gravity = Gravity.CENTER
    setPadding(dp(14), dp(9), dp(14), dp(9))
    background = roundBg(C_BTN, dp(12).toFloat())
    setOnClickListener { onClick() }
}

/**
 * Menangani seret (drag), ketuk, dan tekan lama pada satu View.
 * onMove menerima selisih piksel sejak event sebelumnya.
 */
class DragTouch(
    private val slopPx: Int,
    private val onMove: (Int, Int) -> Unit,
    private val onTap: (() -> Unit)? = null,
    private val onLong: (() -> Unit)? = null
) : View.OnTouchListener {
    private val handler = Handler(Looper.getMainLooper())
    private var sx = 0f
    private var sy = 0f
    private var lx = 0f
    private var ly = 0f
    private var moved = false
    private var longFired = false
    private val longRun = Runnable { if (!moved) { longFired = true; onLong?.invoke() } }

    override fun onTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sx = e.rawX; sy = e.rawY; lx = sx; ly = sy
                moved = false; longFired = false
                if (onLong != null) handler.postDelayed(longRun, 600)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!moved && hypot(e.rawX - sx, e.rawY - sy) < slopPx) return true
                moved = true
                handler.removeCallbacks(longRun)
                onMove((e.rawX - lx).toInt(), (e.rawY - ly).toInt())
                lx = e.rawX; ly = e.rawY
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longRun)
                if (!moved && !longFired) onTap?.invoke()
            }
            MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(longRun)
        }
        return true
    }
}
