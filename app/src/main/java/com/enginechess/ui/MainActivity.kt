package com.enginechess.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.enginechess.Prefs
import com.enginechess.service.EngineChessService
import java.io.File

/** Layar pengaturan (isi dan urutannya mengikuti aplikasi contoh di video). */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var root: LinearLayout
    private lateinit var startBtn: WideButton
    private lateinit var statusTv: TextView
    private lateinit var levelTv: TextView
    private lateinit var chip: TextView
    private lateinit var lastCard: LinearLayout
    private lateinit var lastBoard: BoardPreviewView
    private lateinit var lastInfo: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        Look.glass = prefs.glass
        // Halaman login dulu. Build debug dengan auto_start (tes otomatis) melewatinya.
        val debugBypass = intent?.getBooleanExtra("auto_start", false) == true &&
            applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (!prefs.loggedIn && !debugBypass) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        window.statusBarColor = C_BG
        window.navigationBarColor = C_BG

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(28))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(if (Look.glass) 0 else C_BG)
            addView(root)
        }
        val frame = android.widget.FrameLayout(this)
        if (Look.glass) frame.addView(Backdrop(this), android.widget.FrameLayout.LayoutParams(-1, -1))
        else frame.setBackgroundColor(C_BG)
        frame.addView(scroll, android.widget.FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
        build()
    }

    private var autoStarted = false

    override fun onResume() {
        super.onResume()
        if (!::startBtn.isInitialized) return
        updateStart()
        refreshLast()
        // hanya build debug: tes otomatis (adb) bisa memulai tanpa mengetuk layar
        if (!autoStarted && intent?.getBooleanExtra("auto_start", false) == true &&
            applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            autoStarted = true
            onStartClicked()
        }
    }

    private fun refreshLast() {
        val fen = prefs.lastFen
        if (fen == null) { lastCard.visibility = View.GONE; return }
        lastCard.visibility = View.VISIBLE
        lastBoard.set(BoardPreviewView.fromFen(fen), prefs.lastBottomWhite, prefs.lastBest)
        val side = if (fen.split(' ').getOrNull(1) == "b") "Black" else "White"
        lastInfo.text = "$side to move  \u00B7  best ${prefs.lastBest ?: "-"}\n${prefs.lastInfo}\n$fen"
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = cardBg(dpf(24f))
        setPadding(dp(16), dp(14), dp(16), dp(16))
        root.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }

    private fun label(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            setTextColor(C_DIM); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setPadding(0, dp(10), 0, dp(8))
        })
    }

    /** Pilihan kapsul gambar sendiri. */
    private fun segmented(parent: LinearLayout, options: List<String>, selected: () -> Int, onPick: (Int) -> Unit) {
        parent.addView(Segmented(this, options, selected()) {
            onPick(it); EngineChessService.instance?.refreshPanel()
        }, LinearLayout.LayoutParams(-1, dp(42)))
    }

    private fun switchRow(parent: LinearLayout, title: String, sub: String, get: () -> Boolean, set: (Boolean) -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(4))
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply { text = title; setTextColor(C_TEXT); textSize = 15f })
        col.addView(TextView(this).apply { text = sub; setTextColor(C_DIM); textSize = 12f })
        val sw = Toggle(this, get()) { c -> set(c); EngineChessService.instance?.refreshPanel() }
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(sw)
        parent.addView(row)
    }

    private fun build() {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, 0, dp(14))
        }
        header.addView(LogoView(this, 40), LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(12) })
        header.addView(TextView(this).apply {
            text = "Engine Chess"
            setTextColor(C_TEXT); textSize = 24f; typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, -2, 1f))
        chip = TextView(this).apply {
            textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        header.addView(chip)
        root.addView(header)

        // --- kartu 1: side, level, engine
        val c1 = card()
        label(c1, "SIDE TO MOVE")
        segmented(c1, listOf("White", "Black"), { if (prefs.whiteToMove) 0 else 1 }) {
            prefs.whiteToMove = it == 0
            prefs.flipped = it == 1
        }

        label(c1, "BRAIN")
        segmented(c1, listOf("Standard", "Fast Mode"), { prefs.brain }) { prefs.brain = it }
        c1.addView(TextView(this).apply {
            text = "Fast Mode: checkmate speed. The goal is to mate as fast as possible: the shortest forced mate first; otherwise the safe move that keeps checking, capturing and pressuring the enemy king. Full strength (ignores Player level)."
            setTextColor(C_DIM); textSize = 12f
            setPadding(0, dp(6), 0, 0)
        })

        label(c1, "PLAYER LEVEL")
        levelTv = TextView(this).apply { setTextColor(C_TEXT); textSize = 15f }
        c1.addView(levelTv)
        val seek = SeekBar(this).apply {
            max = 41
            progress = (prefs.elo - 1350) / 50
            progressTintList = android.content.res.ColorStateList.valueOf(C_ACCENT)
            thumbTintList = android.content.res.ColorStateList.valueOf(C_ACCENT)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(C_BORDER)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) prefs.elo = 1350 + p * 50
                    levelTv.text = "${prefs.elo}  ${Prefs.levelName(prefs.elo)}"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { EngineChessService.instance?.refreshPanel() }
            })
        }
        levelTv.text = "${prefs.elo}  ${Prefs.levelName(prefs.elo)}"
        c1.addView(seek)

        label(c1, "ENGINE")
        c1.addView(TextView(this).apply {
            text = "Stockfish 11  —  bundled, runs on your phone (offline)"
            setTextColor(C_TEXT); textSize = 14f
            background = btnBg(dpf(14f))
            setPadding(dp(14), dp(12), dp(14), dp(12))
        })
        c1.addView(TextView(this).apply {
            text = "Elo 2850+ = full strength. Below that the engine plays like a human of that rating."
            setTextColor(C_DIM); textSize = 12f
            setPadding(0, dp(6), 0, 0)
        })

        // --- kartu 2: speed, markers
        val c2 = card()
        label(c2, "SPEED")
        segmented(c2, listOf("Instant", "Fast", "Smart", "Deep"), { prefs.speed }) { prefs.speed = it }

        label(c2, "MARKERS")
        segmented(c2, listOf("Arrows", "Squares"), { if (prefs.arrows) 0 else 1 }) { prefs.arrows = it == 0 }
        c2.addView(View(this), LinearLayout.LayoutParams(-1, dp(8)))
        segmented(c2, listOf("Good only", "All three"), { if (prefs.allThree) 1 else 0 }) { prefs.allThree = it == 1 }

        label(c2, "MARKER COLORS")
        segmented(c2, listOf("Green / Yellow / Red", "Blue / Orange / Purple"), { prefs.palette }) { prefs.palette = it }

        switchRow(c2, "Show percentages", "a number on each marker", { prefs.showPercent }) { prefs.showPercent = it }

        // --- tampilan & akun
        val c3 = card()
        label(c3, "APPEARANCE")
        switchRow(c3, "Liquid Glass", "frosted, blurred look (applies right away)", { prefs.glass }) {
            prefs.glass = it; Look.glass = it; recreate()
        }
        c3.addView(WideButton(this, Icons.Icon.CLOSE, "Log out", false) {
            EngineChessService.instance?.shutdown()
            prefs.loggedIn = false
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        // --- Start
        startBtn = WideButton(this, Icons.Icon.PLAY, "Start", true) { onStartClicked() }
        root.addView(startBtn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        statusTv = TextView(this).apply {
            setTextColor(C_DIM); textSize = 13f; gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(16))
        }
        root.addView(statusTv)

        // --- analisa terakhir (data nyata dari layanan)
        lastCard = card()
        label(lastCard, "LAST ANALYSIS")
        lastBoard = BoardPreviewView(this)
        lastCard.addView(lastBoard, LinearLayout.LayoutParams(dp(240), dp(240)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        lastInfo = TextView(this).apply { setTextColor(C_DIM); textSize = 13f; setPadding(0, dp(10), 0, dp(8)) }
        lastCard.addView(lastInfo)
        val lastRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        lastRow.addView(WideButton(this, Icons.Icon.COPY, "Copy FEN", false) {
            val fen = prefs.lastFen
            if (fen != null) {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("FEN", fen))
                Toast.makeText(this, "FEN copied", Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        lastRow.addView(WideButton(this, Icons.Icon.EXTERNAL, "Lichess", false) {
            val fen = prefs.lastFen
            if (fen != null) {
                val url = "https://lichess.org/analysis/" + Uri.encode(fen.replace(' ', '_'), "/_-")
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
            }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8) })
        lastCard.addView(lastRow)
        refreshLast()

        // --- How to use / Advanced
        expandable("How to use", """
            1. Tap Start. Allow "Display over other apps" once, then allow screen capture when asked.
            2. Open your chess app. A floating panel / camera button appears. A notification shows while it runs (tap Stop there to end).
            3. FIRST TIME: start a new game (starting position) and tap Calibrate. This teaches the app your piece set.
            4. Tap the camera button or "Analyze now". The app captures ONE frame of the screen, finds the board, and draws the 3 best moves with win %.
            5. Flip = board shown from the other side. Side = whose move it is. Area = drag a box around the board if auto-detect fails (long-press Area to reset).
            6. The "–" button shrinks the panel to a camera button. Long-press the camera button to open the panel again.
            Use it for analysis, practice and games against bots. Do not use it in rated games against people: that is cheating.
        """.trimIndent())

        expandable("Advanced", "") { box ->
            box.addView(WideButton(this, Icons.Icon.TRASH, "Reset piece calibration", false) {
                File(filesDir, EngineChessService.USER_TEMPLATES).delete()
                EngineChessService.instance?.reloadTemplates()
                Toast.makeText(this, "Back to default (Chess.com) pieces", Toast.LENGTH_SHORT).show()
            }, LinearLayout.LayoutParams(-1, -2))
            box.addView(WideButton(this, Icons.Icon.AREA, "Reset board Area", false) {
                prefs.area = null
                EngineChessService.instance?.refreshPanel()
                Toast.makeText(this, "Area: automatic", Toast.LENGTH_SHORT).show()
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
    }

    private fun expandable(title: String, body: String, fill: ((LinearLayout) -> Unit)? = null) {
        val c = card()
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        if (body.isNotEmpty()) content.addView(TextView(this).apply {
            text = body; setTextColor(C_DIM); textSize = 13f; setLineSpacing(0f, 1.15f)
            setPadding(0, dp(10), 0, 0)
        })
        fill?.invoke(content)
        val chev = IconView(this, Icons.Icon.CHEVRON_RIGHT, C_DIM, 20)
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply { text = title; setTextColor(C_TEXT); textSize = 15f; typeface = Typeface.DEFAULT_BOLD },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(chev, LinearLayout.LayoutParams(dp(20), dp(20)))
            setOnClickListener {
                val open = content.visibility == View.GONE
                content.visibility = if (open) View.VISIBLE else View.GONE
                chev.set(if (open) Icons.Icon.CHEVRON_DOWN else Icons.Icon.CHEVRON_RIGHT, C_DIM)
            }
        }
        c.addView(head)
        c.addView(content)
    }

    private fun running() = EngineChessService.instance?.isUiVisible() == true

    private fun updateStart() {
        val on = running()
        chip.text = if (on) "Running" else "Stopped"
        chip.setTextColor(if (on) C_ON_ACCENT else C_DIM)
        chip.background = roundBg(if (on) C_ACCENT else C_BTN, dpf(16f), C_BORDER, if (on) 0 else 1)
        when {
            on -> { startBtn.set(Icons.Icon.STOP, "Stop floating window"); statusTv.text = "Running. Open your chess app." }
            !Settings.canDrawOverlays(this) -> { startBtn.set(Icons.Icon.PLAY, "Start"); statusTv.text = "Step 1: allow \"Display over other apps\", then come back." }
            else -> { startBtn.set(Icons.Icon.PLAY, "Start"); statusTv.text = "Ready. Tap Start, then allow screen capture." }
        }
    }

    private val reqCapture = 41

    private fun onStartClicked() {
        val svc = EngineChessService.instance
        if (svc != null && svc.isUiVisible()) { svc.shutdown(); updateStart(); return }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Turn on \"Display over other apps\" for Engine Chess, then come back", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 42)
            return
        }
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(mpm.createScreenCaptureIntent(), reqCapture)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 42) onStartClicked()   // lanjut walau notifikasi ditolak (layanan tetap jalan)
    }

    @Deprecated("dipakai untuk izin potret layar")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != reqCapture) return
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Screen capture was not allowed", Toast.LENGTH_LONG).show()
            return
        }
        val i = Intent(this, EngineChessService::class.java)
            .putExtra(EngineChessService.EXTRA_CODE, resultCode)
            .putExtra(EngineChessService.EXTRA_DATA, data)
        startForegroundService(i)
        statusTv.postDelayed({ updateStart() }, 700)
    }
}
