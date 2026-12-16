package com.enginechess.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.Build
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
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
import com.enginechess.ui.Look
import com.enginechess.ui.MainActivity
import com.enginechess.ui.MarkerView
import com.enginechess.ui.PanelView
import com.enginechess.ui.dp
import com.enginechess.ui.roundBg
import java.io.File
import java.util.concurrent.Executors

/**
 * Layanan latar depan: jendela mengambang ("Tampilkan di atas aplikasi lain") + potret layar
 * lewat MediaProjection (satu potretan per tekan Analyze) + overlay panah.
 * Tidak memakai Aksesibilitas dan tidak membaca isi aplikasi lain.
 */
class EngineChessService : Service() {

    companion object {
        @Volatile var instance: EngineChessService? = null
        const val USER_TEMPLATES = "templates_user.txt"
        const val DEFAULT_TEMPLATES = "templates_default.txt"
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        const val ACTION_STOP = "com.enginechess.STOP"
        private const val CHANNEL = "engine_chess"
        private const val NOTIF_ID = 7
    }

    private var capturer: ScreenCapture? = null

    private val main = Handler(Looper.getMainLooper())
    private val vision = Executors.newSingleThreadExecutor()
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs

    private var panel: PanelView? = null
    private var fab: View? = null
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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        Look.glass = prefs.glass
        posX = dp(12)
        posY = dp(140)
        Log.i("EngineChess", "service created")
        registerDebugHooks()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { shutdown(); return START_NOT_STICKY }
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val data = intent?.getParcelableExtra<Intent>(EXTRA_DATA)
        startAsForeground()
        if (capturer == null && data != null) {
            try {
                val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val proj = mpm.getMediaProjection(code, data)
                capturer = ScreenCapture(this, proj).also { c ->
                    c.onStopped = { Log.i("EngineChess", "capture permission ended"); shutdown() }
                }
                capturer?.start()
                Log.i("EngineChess", "screen capture ready")
            } catch (e: Exception) {
                Log.e("EngineChess", "projection failed", e)
                Toast.makeText(this, "Screen capture permission failed: ${e.message}", Toast.LENGTH_LONG).show()
                shutdown(); return START_NOT_STICKY
            }
        }
        if (capturer == null) { shutdown(); return START_NOT_STICKY }
        showUi()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Engine Chess", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, EngineChessService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(com.enginechess.R.drawable.ic_launcher_foreground)
            .setContentTitle("Engine Chess is running")
            .setContentText("Floating window active. Tap to open settings.")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(NOTIF_ID, n)
    }

    /** Tutup jendela, lepas izin potret layar, dan hentikan layanan. */
    fun shutdown() {
        hideUi()
        capturer?.release(); capturer = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Hanya untuk build debug: memungkinkan tes otomatis (adb) memicu panel & analisa tanpa mengetuk layar. */
    private var debugReceiver: BroadcastReceiver? = null

    private fun registerDebugHooks() {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0 || debugReceiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                when (i?.action) {
                    "com.enginechess.DEBUG_SHOW" -> main.post { showUi() }
                    "com.enginechess.DEBUG_STOP" -> main.post { shutdown() }
                    "com.enginechess.DEBUG_ANALYZE" -> main.post { analyzeNow() }
                }
            }
        }
        val f = IntentFilter().apply { addAction("com.enginechess.DEBUG_SHOW"); addAction("com.enginechess.DEBUG_ANALYZE"); addAction("com.enginechess.DEBUG_STOP") }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_EXPORTED) else registerReceiver(r, f)
        debugReceiver = r
    }

    /** Layar diputar: ukuran jendela marker berubah, posisi panel perlu dijepit ke layar. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!uiVisible) return
        main.post {
            capturer?.refresh()
            val s = screenSize()
            markerView?.let { mv ->
                mv.clear()
                try { wm.updateViewLayout(mv, overlayParams(s[0], s[1], false)) } catch (_: Exception) {}
            }
            movePos(0, 0)
        }
    }

    override fun onDestroy() {
        debugReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        debugReceiver = null
        hideUi()
        capturer?.release(); capturer = null
        instance = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------- tampilan

    fun isUiVisible() = uiVisible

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
        Log.i("EngineChess", "floating UI hidden")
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
            w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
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
        val blurOn = Look.glass && Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled
        Look.blur = blurOn
        val p = PanelView(this, prefs, panelCallbacks)
        val lp = overlayParams(dp(320), WindowManager.LayoutParams.WRAP_CONTENT, true).apply {
            flags = flags and WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN.inv()
            x = posX; y = posY
            // Liquid Glass: kaburkan isi di belakang jendela panel (Android 12+ bila perangkat mengizinkan)
            if (blurOn) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = dp(28)
            }
        }
        panel = p; panelParams = lp
        wm.addView(p, lp)
        prefs.collapsed = false
    }

    private fun showFab() {
        removeSafely(panel); panel = null
        val f = com.enginechess.ui.FabView(this)
        val lp = overlayParams(dp(56), dp(56), true).apply {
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
        val vw = if (panel != null) dp(320) else dp(56)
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
        override fun onMarkers() { prefs.arrows = !prefs.arrows; panel?.refresh(); status("Markers: " + if (prefs.arrows) "Arrows" else "Squares") }
        override fun onCalibrate() = calibrateNow()
        override fun onCollapse() { Log.i("EngineChess", "click: collapse"); showFab() }
        override fun onClose() { Log.i("EngineChess", "click: close"); shutdown() }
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
        if (now - lastCaptureAt < 1200) { status("One moment..."); return }
        lastCaptureAt = now
        busy = true
        main.removeCallbacks(busyWatchdog)
        main.postDelayed(busyWatchdog, 25000)
        clearMarkers()
        panel?.setWin(-1f, "")
        panel?.setInfo("")
        status(if (calibrate) "Calibrating..." else "Capturing screen...")
        val seq0 = capturer?.seq ?: 0L
        hideForCapture()
        main.postDelayed({
            val c = capturer
            if (c == null) { restoreAfterCapture(); busy = false; status("Screen capture is not active. Start again from the app."); return@postDelayed }
            c.capture(seq0 + 1) { px, w, h ->
                restoreAfterCapture()
                if (px == null) { busy = false; status("Could not capture the screen (no frame received). Tap Analyze again; if it keeps failing, stop and Start again."); return@capture }
                vision.execute { if (calibrate) doCalibrate(px, w, h) else doAnalyze(px, w, h) }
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
        Engine.analyze(fen, speed, prefs.elo, prefs.brain == 1,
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
        val mateTag = if (best.mate != null && best.mate > 0) "  \u2022  MATE IN ${best.mate}" else ""
        status("Best: ${m.substring(0, 2)} \u2192 ${m.substring(2, 4)}$promo$mateTag$extra")
        val secs = "%.1f".format(res.elapsedMs / 1000f)
        val brainTag = if (prefs.brain == 1) "Fast Mode  \u2022  " else ""
        val info = brainTag + "depth ${res.depth}  \u2022  $evalText  \u2022  ${secs}s" + if (res.stoppedEarly) "  \u2022  stable" else ""
        panel?.setInfo(info)
        panel?.setWin(bestPct, "${bestPct.toInt()}%  ${if (whiteToMove) "White" else "Black"} to move")
        panel?.setPreview(squares, bottomWhite, m)

        prefs.lastFen = fen
        prefs.lastBest = m
        prefs.lastInfo = info
        prefs.lastBottomWhite = bottomWhite
    }
}
