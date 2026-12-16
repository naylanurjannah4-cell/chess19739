package com.enginechess.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager

/**
 * Potret layar satu kali per permintaan lewat MediaProjection.
 * Layar virtual dibuat sekali (Android 14+ melarang membuat ulang dari token yang sama),
 * tetapi permukaannya dilepas saat tidak dipakai sehingga tidak ada pekerjaan/baterai terbuang di antara potretan.
 */
class ScreenCapture(private val ctx: Context, private val projection: MediaProjection) {

    private val handler = Handler(Looper.getMainLooper())
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var w = 0
    private var h = 0
    private var dpi = 0
    @Volatile private var released = false
    @Volatile private var pending: ((IntArray?, Int, Int) -> Unit)? = null
    var onStopped: (() -> Unit)? = null

    private val callback = object : MediaProjection.Callback() {
        override fun onStop() {
            released = true
            Log.i("EngineChess", "projection stopped by system")
            main { onStopped?.invoke() }
        }
    }

    init { projection.registerCallback(callback, handler) }

    private fun main(r: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) r() else handler.post(r) }

    private fun ensureDisplay() {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val b = wm.maximumWindowMetrics.bounds
        val nw = b.width(); val nh = b.height()
        val nd = ctx.resources.displayMetrics.densityDpi
        if (display != null && nw == w && nh == h) return
        reader?.close()
        reader = ImageReader.newInstance(nw, nh, PixelFormat.RGBA_8888, 2)
        val d = display
        if (d == null) {
            display = projection.createVirtualDisplay(
                "EngineChessCapture", nw, nh, nd, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, handler
            )
        } else {
            d.resize(nw, nh, nd)
        }
        w = nw; h = nh; dpi = nd
    }

    /** Hasil: piksel ARGB, lebar, tinggi; atau (null, 0, 0) bila gagal. Selalu dipanggil di thread utama. */
    fun capture(cb: (IntArray?, Int, Int) -> Unit) {
        if (released) { cb(null, 0, 0); return }
        if (pending != null) { cb(null, 0, 0); return }
        try {
            ensureDisplay()
        } catch (e: Exception) {
            Log.e("EngineChess", "virtual display failed", e)
            cb(null, 0, 0); return
        }
        val rd = reader!!
        val dp = display!!
        pending = cb
        var done = false
        lateinit var timeoutRun: Runnable
        fun finish(px: IntArray?, ww: Int, hh: Int) {
            if (done) return
            done = true
            handler.removeCallbacks(timeoutRun)
            try { rd.setOnImageAvailableListener(null, null) } catch (_: Exception) {}
            try { dp.surface = null } catch (_: Exception) {}
            val p = pending
            pending = null
            p?.invoke(px, ww, hh)
        }
        rd.setOnImageAvailableListener({ r ->
            if (done) return@setOnImageAvailableListener
            val img = try { r.acquireLatestImage() } catch (_: Exception) { null } ?: return@setOnImageAvailableListener
            var px: IntArray? = null
            try {
                val pl = img.planes[0]
                val rowPx = pl.rowStride / pl.pixelStride
                val bmp = Bitmap.createBitmap(rowPx, img.height, Bitmap.Config.ARGB_8888)
                bmp.copyPixelsFromBuffer(pl.buffer)
                val out = IntArray(img.width * img.height)
                bmp.getPixels(out, 0, img.width, 0, 0, img.width, img.height)
                bmp.recycle()
                px = out
            } catch (e: Exception) {
                Log.e("EngineChess", "read frame failed", e)
            } finally {
                img.close()
            }
            finish(px, w, h)
        }, handler)
        timeoutRun = Runnable { finish(null, 0, 0) }
        handler.postDelayed(timeoutRun, 2500)
        try { dp.surface = rd.surface } catch (e: Exception) { finish(null, 0, 0) }
    }

    fun release() {
        released = true
        try { projection.unregisterCallback(callback) } catch (_: Exception) {}
        try { display?.release() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        try { projection.stop() } catch (_: Exception) {}
        display = null; reader = null
    }
}
