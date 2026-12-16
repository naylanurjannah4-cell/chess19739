package com.enginechess.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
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


/** Gaya tampilan: true = "Liquid Glass" (kaca buram transparan), false = gelap polos. */
object Look {
    @Volatile var glass = true
    /** true bila jendela mengambang benar-benar bisa mengaburkan isi di belakangnya (Android 12+ dan diizinkan perangkat) */
    @Volatile var blur = false
}

/** Permukaan kaca: tinta gelap tipis + kilau lembut dari atas + bingkai cahaya tipis. */
fun glassBg(radiusPx: Float, tint: Int = 0xA0121A24.toInt(), rim: Int = 0x55FFFFFF, sheenTop: Int = 0x30FFFFFF): Drawable {
    val base = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(tint, (tint and 0x00FFFFFF) or ((((tint ushr 24) * 85) / 100) shl 24))).apply { cornerRadius = radiusPx }
    val sheen = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(sheenTop, 0x06FFFFFF)).apply { cornerRadius = radiusPx }
    val edge = GradientDrawable().apply { cornerRadius = radiusPx; setColor(0); setStroke(2, rim) }
    return LayerDrawable(arrayOf(base, sheen, edge))
}

fun cardBg(r: Float): Drawable = if (Look.glass) glassBg(r) else roundBg(C_CARD, r, C_BORDER, 1)

fun panelBg(r: Float): Drawable = if (Look.glass) glassBg(r, if (Look.blur) 0xA80C121A.toInt() else 0xF20C121A.toInt(), 0x66FFFFFF, if (Look.blur) 0x38FFFFFF else 0x22FFFFFF) else roundBg(0xF2101419.toInt(), r, C_BORDER, 1)

fun btnBg(r: Float, on: Boolean = false): Drawable = when {
    Look.glass && on -> glassBg(r, 0x6629D69B, 0xAA3DDC97.toInt(), 0x30FFFFFF)
    Look.glass -> glassBg(r, 0x40FFFFFF, 0x40FFFFFF, 0x20FFFFFF)
    on -> roundBg(0xFF15251E.toInt(), r, 0xFF24523F.toInt(), 1)
    else -> roundBg(C_BTN, r, C_BORDER, 1)
}
