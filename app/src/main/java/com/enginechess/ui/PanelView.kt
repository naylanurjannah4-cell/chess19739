package com.enginechess.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.enginechess.Prefs

/** Panel mengambang: Side, Elo, Analyze now, Flip, Clear, Stop, Area, Volume (+ Calibrate, Board). */
class PanelView(
    private val ctx: Context,
    private val prefs: Prefs,
    private val cb: Callbacks
) : LinearLayout(ctx) {

    interface Callbacks {
        fun onAnalyze()
        fun onFlip()
        fun onClear()
        fun onStop()
        fun onArea()
        fun onAreaClear()
        fun onVolume()
        fun onCalibrate()
        fun onCollapse()
        fun onClose()
        fun onSide()
        fun onDrag(dx: Int, dy: Int)
    }

    private val status = TextView(ctx)
    private val info = TextView(ctx)
    private val levelLabel = TextView(ctx)
    private val seek = SeekBar(ctx)
    private val winBar = WinBar(ctx)
    private val preview = BoardPreviewView(ctx)
    private val sideBtn: TextView
    private val volBtn: TextView
    private val areaBtn: TextView
    private val boardBtn: TextView

    init {
        orientation = VERTICAL
        background = roundBg(0xF2121214.toInt(), ctx.dp(22).toFloat())
        setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(14))

        // Kepala: judul (bisa diseret) + minimize + tutup
        val head = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val title = TextView(ctx).apply {
            text = "♞  Engine Chess  ⠇"
            setTextColor(C_TEXT); textSize = 16f; typeface = Typeface.DEFAULT_BOLD
        }
        val minimize = iconBtn("–", 20f) { cb.onCollapse() }
        val closeBtn = iconBtn("✕", 15f) { cb.onClose() }
        head.addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        head.addView(minimize, LayoutParams(ctx.dp(36), ctx.dp(36)).apply { rightMargin = ctx.dp(6) })
        head.addView(closeBtn, LayoutParams(ctx.dp(36), ctx.dp(36)))
        head.setOnTouchListener(DragTouch(ctx.dp(4), { dx, dy -> cb.onDrag(dx, dy) }))
        addView(head)

        status.apply {
            text = "Ready. Show a chess board, then tap Analyze."
            setTextColor(C_TEXT); textSize = 14f
            setPadding(0, ctx.dp(10), 0, ctx.dp(2))
            minLines = 2
        }
        addView(status)
        info.apply { setTextColor(C_DIM); textSize = 12f; text = "" }
        addView(info)
        addView(winBar, LayoutParams(LayoutParams.MATCH_PARENT, ctx.dp(18)).apply { topMargin = ctx.dp(8) })

        levelLabel.apply { setTextColor(C_TEXT); textSize = 14f; setPadding(0, ctx.dp(12), 0, 0) }
        addView(levelLabel)
        seek.max = 41 // 1350..3400 per 50
        seek.progress = (prefs.elo - 1350) / 50
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) prefs.elo = 1350 + p * 50
                updateLabels()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        addView(seek, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(2); bottomMargin = ctx.dp(8)
        })

        sideBtn = ctx.pill("") { cb.onSide() }
        addView(sideBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        val analyze = ctx.pill("📷  Analyze now") { cb.onAnalyze() }
        analyze.textSize = 17f
        analyze.typeface = Typeface.DEFAULT_BOLD
        analyze.setTextColor(0xFF08130F.toInt())
        analyze.background = roundBg(C_ACCENT, ctx.dp(14).toFloat())
        addView(analyze, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(10)
        })

        volBtn = ctx.pill("") { cb.onVolume() }
        areaBtn = ctx.pill("") { cb.onArea() }
        areaBtn.setOnLongClickListener { cb.onAreaClear(); true }
        boardBtn = ctx.pill("▦  Board") { togglePreview() }

        addView(row(ctx.pill("⇅  Flip") { cb.onFlip() }, ctx.pill("✕  Clear") { cb.onClear() }, ctx.pill("□  Stop") { cb.onStop() }))
        addView(row(areaBtn, volBtn, ctx.pill("⚙  Calibrate") { cb.onCalibrate() }))
        addView(row(boardBtn))

        preview.visibility = if (prefs.previewOpen) View.VISIBLE else View.GONE
        addView(preview, LayoutParams(ctx.dp(200), ctx.dp(200)).apply { topMargin = ctx.dp(10); gravity = Gravity.CENTER_HORIZONTAL })
        refresh()
    }

    private fun iconBtn(t: String, size: Float, onClick: () -> Unit) = TextView(ctx).apply {
        text = t; setTextColor(C_TEXT); textSize = size; gravity = Gravity.CENTER
        background = roundBg(C_BTN, ctx.dp(10).toFloat())
        setOnClickListener { onClick() }
    }

    private fun row(vararg v: View): LinearLayout = LinearLayout(ctx).apply {
        orientation = HORIZONTAL
        for (x in v) addView(x, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            rightMargin = ctx.dp(8)
        })
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(8) }
    }

    private fun togglePreview() {
        val open = preview.visibility != View.VISIBLE
        preview.visibility = if (open) View.VISIBLE else View.GONE
        prefs.previewOpen = open
    }

    fun setStatus(t: String) { status.text = t }
    fun setInfo(t: String) { info.text = t }

    /** pct < 0 = kosongkan batang */
    fun setWin(pct: Float, label: String) { if (pct < 0f) winBar.clear() else winBar.set(pct, label) }

    fun setPreview(squares: Array<CharArray>?, bottomWhite: Boolean, move: String?) {
        preview.set(squares, bottomWhite, move)
    }

    /** Muat ulang label dari Prefs. */
    fun refresh() {
        seek.progress = (prefs.elo - 1350) / 50
        updateLabels()
    }

    private fun updateLabels() {
        levelLabel.text = "Player level: Elo ${prefs.elo}  •  ${Prefs.levelName(prefs.elo)}"
        sideBtn.text = "◐  Side: " + (if (prefs.whiteToMove) "White" else "Black")
        volBtn.text = if (prefs.volumeKeys) "🔊  Volume" else "🔇  Volume"
        areaBtn.text = if (prefs.area != null) "⛶  Area ✓" else "⛶  Area"
    }
}
