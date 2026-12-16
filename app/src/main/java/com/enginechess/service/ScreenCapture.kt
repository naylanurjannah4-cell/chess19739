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

    private var latest: android.media.Image? = null
    /** bertambah setiap ada bingkai baru dari layar */
    @Volatile var seq = 0L
        private set

    private fun closeLatest() { try { latest?.close() } catch (_: Exception) {}; latest = null }

    private fun attachListener(rd: ImageReader) {
        rd.setOnImageAvailableListener({ r ->
            val img = try { r.acquireLatestImage() } catch (_: Exception) { null } ?: return@setOnImageAvailableListener
            closeLatest()
            latest = img
            seq++
        }, handler)
    }

    /**
     * Layar virtual dibiarkan terpasang selama layanan hidup: layar hanya menghasilkan bingkai bila isinya berubah
     * (saat diam hampir tanpa biaya), dan potretan tinggal mengambil bingkai terbaru. Memasang-lepas permukaan setiap
     * potretan membuat layar yang diam tidak mengirim bingkai sama sekali (potretan kedua dst. gagal di HP asli).
     */
    fun start() { if (!released) try { ensureDisplay() } catch (e: Exception) { Log.e("EngineChess", "virtual display failed", e) } }

    private fun ensureDisplay() {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val b = wm.maximumWindowMetrics.bounds
        val nw = b.width(); val nh = b.height()
        val nd = ctx.resources.displayMetrics.densityDpi
        if (display != null && nw == w && nh == h) return
        closeLatest()
        reader?.setOnImageAvailableListener(null, null)
        reader?.close()
        val rd = ImageReader.newInstance(nw, nh, PixelFormat.RGBA_8888, 3)
        reader = rd
        attachListener(rd)
        val d = display
        if (d == null) {
            display = projection.createVirtualDisplay(
                "EngineChessCapture", nw, nh, nd, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, rd.surface, null, handler
            )
        } else {
            d.surface = rd.surface
            d.resize(nw, nh, nd)
        }
        w = nw; h = nh; dpi = nd
    }

    /** Layar diputar / ukuran berubah. */
    fun refresh() { if (!released) try { ensureDisplay() } catch (_: Exception) {} }

    /**
     * Ambil bingkai terbaru yang lebih baru dari [minSeq] (supaya jendela kita yang sudah disembunyikan tidak ikut terpotret).
     * Hasil: piksel ARGB, lebar, tinggi; atau (null, 0, 0). Selalu dipanggil di thread utama.
     */
    fun capture(minSeq: Long, cb: (IntArray?, Int, Int) -> Unit) {
        if (released) { cb(null, 0, 0); return }
        if (pending != null) { cb(null, 0, 0); return }
        try { ensureDisplay() } catch (e: Exception) {
            Log.e("EngineChess", "virtual display failed", e); cb(null, 0, 0); return
        }
        pending = cb
        val t0 = System.currentTimeMillis()
        lateinit var poll: Runnable
        poll = Runnable {
            val waited = System.currentTimeMillis() - t0
            val img = latest
            val fresh = img != null && seq >= minSeq
            if (fresh || (img != null && waited > 1200) || waited > 3500) {
                val p = pending; pending = null
                var px: IntArray? = null
                if (img != null) {
                    try {
                        val pl = img.planes[0]
                        val rowPx = pl.rowStride / pl.pixelStride
                        val bmp = Bitmap.createBitmap(rowPx, img.height, Bitmap.Config.ARGB_8888)
                        pl.buffer.rewind()
                        bmp.copyPixelsFromBuffer(pl.buffer)
                        val out = IntArray(img.width * img.height)
                        bmp.getPixels(out, 0, img.width, 0, 0, img.width, img.height)
                        bmp.recycle()
                        px = out
                    } catch (e: Exception) { Log.e("EngineChess", "read frame failed", e) }
                } else Log.w("EngineChess", "no frame received from the screen")
                p?.invoke(px, if (px != null) img!!.width else 0, if (px != null) img!!.height else 0)
            } else handler.postDelayed(poll, 40)
        }
        handler.post(poll)
    }

    fun release() {
        released = true
        try { projection.unregisterCallback(callback) } catch (_: Exception) {}
        try { display?.release() } catch (_: Exception) {}
        closeLatest()
        try { reader?.close() } catch (_: Exception) {}
        try { projection.stop() } catch (_: Exception) {}
        display = null; reader = null
    }
}
