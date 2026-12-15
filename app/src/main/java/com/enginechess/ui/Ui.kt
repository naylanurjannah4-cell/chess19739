package com.enginechess.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.roundToInt

// ---- palet warna (gelap, aksen hijau-mint)
const val C_BG = 0xFF090B0E.toInt()
const val C_CARD = 0xFF12161C.toInt()
const val C_CARD2 = 0xFF181D24.toInt()
const val C_BTN = 0xFF1A2029.toInt()
const val C_BORDER = 0xFF262E38.toInt()
const val C_TEXT = 0xFFEAF0F6.toInt()
const val C_DIM = 0xFF8896A6.toInt()
const val C_ACCENT = 0xFF3DDC97.toInt()
const val C_ACCENT2 = 0xFF22B07A.toInt()
const val C_ON_ACCENT = 0xFF05150D.toInt()
const val C_WARN = 0xFFF0A93B.toInt()

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density
fun Context.sp(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

fun roundBg(color: Int, radiusPx: Float, strokeColor: Int = 0, strokePx: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        setColor(color); cornerRadius = radiusPx
        if (strokePx > 0) setStroke(strokePx, strokeColor)
    }

fun gradientBg(top: Int, bottom: Int, radiusPx: Float, strokeColor: Int = 0, strokePx: Int = 0): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
        cornerRadius = radiusPx
        if (strokePx > 0) setStroke(strokePx, strokeColor)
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
