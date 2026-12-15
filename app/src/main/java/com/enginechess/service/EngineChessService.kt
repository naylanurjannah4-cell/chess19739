package com.enginechess.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.Build
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.os.Handler
import android.util.Log
import android.os.Looper
import android.widget.TextView
import android.widget.Toast
import com.enginechess.Prefs
import com.enginechess.core.BoardBox
import com.enginechess.core.BoardDetector
import com.enginechess.core.Fen
import com.enginechess.core.PositionReader
import com.enginechess.core.Reading
import com.enginechess.core.TemplateSet
import com.enginechess.engine.AnalysisResult
import com.enginechess.engine.Engine
import com.enginechess.engine.Speed
import com.enginechess.ui.AreaPickerView
import com.enginechess.ui.DragTouch
import com.enginechess.ui.MarkerView
import com.enginechess.ui.PanelView
import com.enginechess.ui.dp
import com.enginechess.ui.roundBg
import java.io.File
import java.util.concurrent.Executors

/**
 * Layanan aksesibilitas: jendela mengambang + potret layar + overlay panah.
 * Tidak membaca isi aplikasi lain (canRetrieveWindowContent = false).
 */
class EngineChessService : AccessibilityService() {

    companion object {
        @Volatile var instance: EngineChessService? = null
        const val USER_TEMPLATES = "templates_user.txt"
        const val DEFAULT_TEMPLATES = "templates_chesscom.txt"
    }

    private val main = Handler(Looper.getMainLooper())
    private val vision = Executors.newSingleThreadExecutor()
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs

    private var panel: PanelView? = null
    private var fab: TextView? = null
    private var markerView: MarkerView? = null
    private var areaPicker: AreaPickerView? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var fabParams: WindowManager.LayoutParams? = null

    private var posX = 0
    private var posY = 0
    private var uiVisible = false

    @Volatile private var busy = false
    private var castleMemory = 15
    private var templates: TemplateSet? = null
    private var lastBox: BoardBox? = null
    private var prevSquares: Array<CharArray>? = null
    private var lastCaptureAt = 0L
    private val busyWatchdog = Runnable {
        if (busy) { busy = false; Engine.stop(); status("Timed out. Try again.") }
    }

    // ---------------------------------------------------------------- siklus hidup

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        posX = dp(12)
        posY = dp(140)
        Log.i("EngineChess", "service connected")
        registerDebugHooks()
    }

    /** Hanya untuk build debug: memungkinkan tes otomatis (adb) memicu panel & analisa tanpa mengetuk layar. */
    private var debugReceiver: BroadcastReceiver? = null

    private fun registerDebugHooks() {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0 || debugReceiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                when (i?.action) {
                    "com.enginechess.DEBUG_SHOW" -> main.post { showUi() }
                    "com.enginechess.DEBUG_ANALYZE" -> main.post { analyzeNow() }
                }
            }
        }
        val f = IntentFilter().apply { addAction("com.enginechess.DEBUG_SHOW"); addAction("com.enginechess.DEBUG_ANALYZE") }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_EXPORTED) else registerReceiver(r, f)
        debugReceiver = r
    }

    /** Layar diputar: ukuran jendela marker berubah, posisi panel perlu dijepit ke layar. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!uiVisible) return
        main.post {
            val s = screenSize()
            markerView?.let { mv ->
                mv.clear()
                try { wm.updateViewLayout(mv, overlayParams(s[0], s[1], false)) } catch (_: Exception) {}
            }
            movePos(0, 0)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        debugReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        debugReceiver = null
        hideUi()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hideUi()
        instance = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------- tampilan

    fun isUiVisible() = uiVisible

    fun toggleUi() { if (uiVisible) hideUi() else showUi() }

    fun showUi() {
        if (uiVisible || !::wm.isInitialized) return
        Engine.start()
        addMarkerWindow()
        if (prefs.collapsed) showFab() else showPanel()
        uiVisible = true
        Log.i("EngineChess", "floating UI shown")
    }

    fun hideUi() {
        if (!::wm.isInitialized) return
        removeSafely(panel); panel = null
        removeSafely(fab); fab = null
        removeSafely(markerView); markerView = null
        removeSafely(areaPicker); areaPicker = null
        uiVisible = false
        busy = false
        Engine.stop()
    }

    /** Dipanggil layar utama bila pengaturan berubah. */
    fun refreshPanel() { main.post { panel?.refresh() } }

    fun reloadTemplates() { templates = null }

    private fun removeSafely(v: View?) {
        if (v == null) return
        try { wm.removeView(v) } catch (_: Exception) {}
    }

    private fun screenSize(): IntArray {
        val b = wm.maximumWindowMetrics.bounds
        return intArrayOf(b.width(), b.height())
    }

    private fun overlayParams(w: Int, h: Int, touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }

    private fun addMarkerWindow() {
        val s = screenSize()
        val v = MarkerView(this)
        markerView = v
        wm.addView(v, overlayParams(s[0], s[1], false))
    }

    private fun showPanel() {
        removeSafely(fab); fab = null
        val p = PanelView(this, prefs, panelCallbacks)
        val lp = overlayParams(dp(320), WindowManager.LayoutParams.WRAP_CONTENT, true).apply {
            flags = flags and WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN.inv()
            x = posX; y = posY
        }
        panel = p; panelParams = lp
        wm.addView(p, lp)
        prefs.collapsed = false
    }

    private fun showFab() {
        removeSafely(panel); panel = null
        val f = TextView(this).apply {
            text = "📷"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = roundBg(0xE61B1B1E.toInt(), dp(30).toFloat())
        }
        val lp = overlayParams(dp(60), dp(60), true).apply {
            flags = flags and WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN.inv()
            x = posX; y = posY
        }
        f.setOnTouchListener(
            DragTouch(
                dp(6),
                { dx, dy -> movePos(dx, dy) },
                { analyzeNow() },
                { showPanel() }   // tekan lama = buka panel
            )
        )
        fab = f; fabParams = lp
        wm.addView(f, lp)
        prefs.collapsed = true
    }

    private fun movePos(dx: Int, dy: Int) {
        val sz = screenSize()
        val vw = if (panel != null) dp(320) else dp(60)
        posX = (posX + dx).coerceIn(0, maxOf(0, sz[0] - vw))
        posY = (posY + dy).coerceIn(0, maxOf(0, sz[1] - dp(80)))
        val pv = panel
        val fv = fab
        if (pv != null) { panelParams?.let { it.x = posX; it.y = posY; wm.updateViewLayout(pv, it) } }
        if (fv != null) { fabParams?.let { it.x = posX; it.y = posY; wm.updateViewLayout(fv, it) } }
    }

    private fun status(t: String) {
        Log.i("EngineChess", "status: $t")
        main.post { panel?.setStatus(t) }
    }

    // ---------------------------------------------------------------- tombol panel

    private val panelCallbacks = object : PanelView.Callbacks {
        override fun onAnalyze() = analyzeNow()
        override fun onFlip() { prefs.flipped = !prefs.flipped; status("Board view: " + if (prefs.flipped) "Black at bottom" else "White at bottom") }
        override fun onClear() = clearMarkers()
        override fun onStop() = stopAnalysis()
        override fun onArea() = pickArea()
        override fun onAreaClear() { prefs.area = null; panel?.refresh(); status("Area: automatic") }
        override fun onVolume() { prefs.volumeKeys = !prefs.volumeKeys; panel?.refresh(); status("Volume buttons " + if (prefs.volumeKeys) "ON (down = analyze, up = clear, hold up = side)" else "OFF") }
        override fun onCalibrate() = calibrateNow()
        override fun onCollapse() { Log.i("EngineChess", "click: collapse"); showFab() }
        override fun onClose() { Log.i("EngineChess", "click: close"); hideUi() }
        override fun onSide() = toggleSide()
        override fun onDrag(dx: Int, dy: Int) = movePos(dx, dy)
    }

    private fun toggleSide() {
        prefs.whiteToMove = !prefs.whiteToMove
        prefs.flipped = !prefs.whiteToMove   // main sebagai hitam -> papan biasanya terbalik
        panel?.refresh()
        status("Side: " + if (prefs.whiteToMove) "White" else "Black")
    }

    private fun clearMarkers() { markerView?.clear() }

    private fun stopAnalysis() {
        Engine.stop()
        clearMarkers()
        status("Stopped.")
    }

    private fun pickArea() {
        if (areaPicker != null) return
        val s = screenSize()
        panel?.visibility = View.INVISIBLE
        fab?.visibility = View.INVISIBLE
        val v = AreaPickerView(this) { rect ->
            main.post {
                removeSafely(areaPicker); areaPicker = null
                panel?.visibility = View.VISIBLE
                fab?.visibility = View.VISIBLE
                if (rect != null) { prefs.area = rect; status("Area saved.") } else status("Area cancelled.")
                panel?.refresh()
            }
        }
        areaPicker = v
        wm.addView(v, overlayParams(s[0], s[1], true))
    }

    // ---------------------------------------------------------------- tombol volume (opsional)

    private var upLongFired = false
    private val upLongRun = Runnable { upLongFired = true; toggleSide() }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!uiVisible || !prefs.volumeKeys) return false
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) main.post { analyzeNow() }
                return true
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    upLongFired = false
                    main.postDelayed(upLongRun, 600)
                } else if (event.action == KeyEvent.ACTION_UP) {
                    main.removeCallbacks(upLongRun)
                    if (!upLongFired) main.post { clearMarkers() }
                }
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------- analisis

    private fun hideForCapture() {
        panel?.visibility = View.INVISIBLE
        fab?.visibility = View.INVISIBLE
        markerView?.visibility = View.INVISIBLE
    }

    private fun restoreAfterCapture() {
        panel?.visibility = View.VISIBLE
        fab?.visibility = View.VISIBLE
        markerView?.visibility = View.VISIBLE
    }

    fun analyzeNow() {
        if (!uiVisible) return
        if (busy) { stopAnalysis(); busy = false; return }   // tekan lagi = jeda
        capture(calibrate = false)
    }

    private fun calibrateNow() {
        if (busy) return
        capture(calibrate = true)
    }

    private fun capture(calibrate: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastCaptureAt < 1200) { status("One moment... (screenshots are limited to 1 per second)"); return }
        lastCaptureAt = now
        busy = true
        main.removeCallbacks(busyWatchdog)
        main.postDelayed(busyWatchdog, 25000)
        clearMarkers()
        panel?.setWin(-1f, "")
        panel?.setInfo("")
        status(if (calibrate) "Calibrating..." else "Capturing screen...")
        hideForCapture()
        main.postDelayed({
            try {
                takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val hb = result.hardwareBuffer
                        var soft: Bitmap? = null
                        try {
                            val hw = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                            soft = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                        } finally {
                            hb.close()
                        }
                        restoreAfterCapture()
                        if (soft == null) { busy = false; status("Could not read the screenshot."); return }
                        val w = soft.width
                        val h = soft.height
                        val px = IntArray(w * h)
                        soft.getPixels(px, 0, w, 0, 0, w, h)
                        soft.recycle()
                        vision.execute { if (calibrate) doCalibrate(px, w, h) else doAnalyze(px, w, h) }
                    }

                    override fun onFailure(errorCode: Int) {
                        restoreAfterCapture()
                        busy = false
                        status(if (errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT)
                            "Too fast - wait a second and try again." else "Screenshot failed (code $errorCode).")
                    }
                })
            } catch (e: Exception) {
                restoreAfterCapture(); busy = false; status("Screenshot error: ${e.message}")
            }
        }, 200)
    }

    private fun loadTemplates(): TemplateSet? {
        templates?.let { return it }
        val user = File(filesDir, USER_TEMPLATES)
        val text = try {
            if (user.exists()) user.readText() else assets.open(DEFAULT_TEMPLATES).bufferedReader().use { it.readText() }
        } catch (_: Exception) { return null }
        templates = TemplateSet.parse(text)
        return templates
    }

    private fun findBoard(px: IntArray, w: Int, h: Int): BoardBox? {
        val area = prefs.area
        val found = BoardDetector.detect(px, w, h, area, lastBox)
        if (found != null || area == null) return found
        // Area manual tapi deteksi gagal: anggap kotak Area itu sendiri adalah papan
        val size = minOf(area[2] - area[0], area[3] - area[1])
        return BoardBox(area[0], area[1], size)
    }

    private fun doCalibrate(px: IntArray, w: Int, h: Int) {
        val box = findBoard(px, w, h)
        if (box == null) { finish("Board not found."); return }
        val cells = PositionReader.analyzeAll(px, w, h, box)
        val t = TemplateSet.calibrate(cells, !prefs.flipped)
        if (t == null) {
            finish("Calibration failed. Show the STARTING position (all 32 pieces) and match Side/Flip.")
            return
        }
        try { File(filesDir, USER_TEMPLATES).writeText(t.serialize()) } catch (_: Exception) {}
        templates = t
        lastBox = box
        finish("Calibrated for this piece set. You can analyze now.")
    }

    /** Posisi layak dianalisis untuk salah satu giliran? */
    private fun legal(s: Array<CharArray>, whiteToMove: Boolean) =
        Fen.validate(s) == null && Fen.checkTurn(s, whiteToMove) == null

    private fun doAnalyze(px: IntArray, w: Int, h: Int) {
        val box = findBoard(px, w, h)
        if (box == null) { finish("Board not found. Make sure the full board is visible, or use Area."); return }
        lastBox = box
        val t = loadTemplates()
        if (t == null) { finish("Piece templates missing. Use Calibrate on the starting position."); return }

        val cells = PositionReader.analyzeAll(px, w, h, box)
        var reading: Reading = PositionReader.read(cells, box, t, !prefs.flipped)
        if (Fen.looksUpsideDown(reading.squares)) {
            prefs.flipped = !prefs.flipped
            reading = PositionReader.read(cells, box, t, !prefs.flipped)
            main.post { Toast.makeText(this, "Board orientation auto-corrected", Toast.LENGTH_SHORT).show() }
        }

        // ---- validasi posisi: jangan pernah mengirim papan yang salah baca ke engine
        var squares = reading.squares
        var repaired = false
        val side0 = prefs.whiteToMove
        if (!(legal(squares, side0) || legal(squares, !side0))) {
            val fixed = Fen.repair(squares, reading.alts) { legal(it, side0) || legal(it, !side0) }
            if (fixed != null) { squares = fixed; repaired = true }
        }
        val structural = Fen.validate(squares)
        if (structural != null) { finish("Position looks wrong: $structural. Try Flip / Calibrate / Area."); return }
        var whiteToMove = side0
        var switched = false
        val turnErr = Fen.checkTurn(squares, whiteToMove)
        if (turnErr != null) {
            if (Fen.checkTurn(squares, !whiteToMove) == null) {
                whiteToMove = !whiteToMove
                switched = true
                prefs.whiteToMove = whiteToMove
                main.post { panel?.refresh() }
            } else {
                finish("Illegal position: $turnErr. Check the board is fully visible.")
                return
            }
        }

        // ---- FEN: hak rok diingat selama game, en passant dari perbandingan dengan posisi sebelumnya
        if (Fen.isStartPosition(squares)) { castleMemory = 15; Engine.newGame(); prevSquares = null }
        castleMemory = castleMemory and Fen.inferCastling(squares)
        val ep = Fen.enPassant(prevSquares, squares, whiteToMove)
        prevSquares = Array(8) { squares[it].clone() }
        val fen = Fen.build(squares, whiteToMove, castleMemory, ep)
        Log.i("EngineChess", "fen: $fen")

        val notes = ArrayList<String>()
        if (repaired) notes.add("auto-corrected a misread piece")
        if (switched) notes.add("side set to ${if (whiteToMove) "White" else "Black"} (other king was in check)")
        if (reading.lowConfidence > 0) notes.add("${reading.lowConfidence} uncertain")
        val bottomWhite = !prefs.flipped
        main.post {
            panel?.setPreview(squares, bottomWhite, null)
            panel?.setStatus("Analyzing..." + if (notes.isEmpty()) "" else "  (${notes.joinToString(", ")})")
        }

        val speed = Speed.of(prefs.speed)
        Engine.analyze(fen, speed, prefs.elo,
            onProgress = { depth, cp, mate ->
                val ev = when { mate != null -> "mate $mate"; cp != null -> "%+.2f".format(cp / 100f); else -> "" }
                main.post { panel?.setInfo("depth $depth  \u2022  $ev") }
            },
            onDone = { res -> main.post { showResult(box, fen, squares, bottomWhite, whiteToMove, notes, res) } })
    }

    private fun finish(msg: String) {
        busy = false
        main.removeCallbacks(busyWatchdog)
        status(msg)
    }

    private fun showResult(
        box: BoardBox, fen: String, squares: Array<CharArray>, bottomWhite: Boolean,
        whiteToMove: Boolean, notes: List<String>, res: AnalysisResult
    ) {
        busy = false
        main.removeCallbacks(busyWatchdog)
        if (res.error != null) { status(res.error); return }
        if (res.cancelled) { status("Stopped."); return }
        if (res.noLegalMoves || res.lines.isEmpty()) {
            status("No legal moves: checkmate or stalemate."); return
        }
        val best = res.lines.first()
        val bestPct = best.winPercent
        val shown = if (prefs.allThree) res.lines else res.lines.filter { it.winPercent >= bestPct - 3f }
        val colors = Prefs.palette(prefs.palette)
        val markers = shown.mapIndexed { i, l ->
            val label = l.mate?.let { m -> if (m > 0) "M$m" else "-M${-m}" }
            MarkerView.Marker(l.move, l.winPercent, colors[i.coerceAtMost(2)], label)
        }
        markerView?.show(box, bottomWhite, markers, prefs.arrows, prefs.showPercent)

        val m = best.move
        val promo = if (m.length > 4) "=" + m[4].uppercaseChar() else ""
        val evalText = when {
            best.mate != null -> "mate in ${Math.abs(best.mate)}"
            best.cp != null -> "%+.2f".format(best.cp / 100f)
            else -> ""
        }
        val extra = if (notes.isEmpty()) "" else "  (${notes.joinToString(", ")})"
        status("Best: ${m.substring(0, 2)} \u2192 ${m.substring(2, 4)}$promo$extra")
        val secs = "%.1f".format(res.elapsedMs / 1000f)
        val info = "depth ${res.depth}  \u2022  $evalText  \u2022  ${secs}s" + if (res.stoppedEarly) "  \u2022  stable" else ""
        panel?.setInfo(info)
        panel?.setWin(bestPct, "${bestPct.toInt()}%  ${if (whiteToMove) "White" else "Black"} to move")
        panel?.setPreview(squares, bottomWhite, m)

        prefs.lastFen = fen
        prefs.lastBest = m
        prefs.lastInfo = info
        prefs.lastBottomWhite = bottomWhite
    }
}
