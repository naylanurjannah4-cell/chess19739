package com.enginechess.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.enginechess.Prefs

/** Panel mengambang. Seret hanya lewat area judul; tombol minimize/tutup berdiri sendiri. */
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
        fun onMarkers()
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
    private val side: Segmented
    private val brain: Segmented
    private val volBtn: ActionButton
    private val areaBtn: ActionButton
    private val speedBtn: ActionButton
    private val boardBtn: ActionButton
    private val speedNames = listOf("Instant", "Fast", "Smart", "Deep")

    init {
        orientation = VERTICAL
        background = roundBg(0xF2101419.toInt(), ctx.dpf(24f), C_BORDER, 1)
        setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(14))

        // Kepala
        val head = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val dragArea = LinearLayout(ctx).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setOnTouchListener(DragTouch(ctx.dp(4), { dx, dy -> cb.onDrag(dx, dy) }))
        }
        dragArea.addView(LogoView(ctx, 34))
        val titles = LinearLayout(ctx).apply { orientation = VERTICAL; setPadding(ctx.dp(10), 0, 0, 0) }
        titles.addView(TextView(ctx).apply {
            text = "Engine Chess"; setTextColor(C_TEXT); textSize = 16f; typeface = Typeface.DEFAULT_BOLD
        })
        titles.addView(TextView(ctx).apply { text = "Stockfish 11  ·  drag to move"; setTextColor(C_DIM); textSize = 11f })
        dragArea.addView(titles, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        head.addView(dragArea, LayoutParams(0, ctx.dp(44), 1f))
        head.addView(IconButton(ctx, Icons.Icon.MINIMIZE, 40, 18) { cb.onCollapse() },
            LayoutParams(ctx.dp(40), ctx.dp(40)).apply { leftMargin = ctx.dp(6) })
        head.addView(IconButton(ctx, Icons.Icon.CLOSE, 40, 18) { cb.onClose() },
            LayoutParams(ctx.dp(40), ctx.dp(40)).apply { leftMargin = ctx.dp(6) })
        addView(head)

        status.apply {
            text = "Ready. Show a chess board, then tap Analyze."
            setTextColor(C_TEXT); textSize = 14f
            setPadding(0, ctx.dp(10), 0, ctx.dp(2)); minLines = 2
        }
        addView(status)
        info.apply { setTextColor(C_DIM); textSize = 12f }
        addView(info)
        addView(winBar, LayoutParams(LayoutParams.MATCH_PARENT, ctx.dp(20)).apply { topMargin = ctx.dp(8) })

        side = Segmented(ctx, listOf("White", "Black"), if (prefs.whiteToMove) 0 else 1) { cb.onSide() }
        addView(TextView(ctx).apply {
            text = "SIDE TO MOVE"; setTextColor(C_DIM); textSize = 10f; typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.1f; setPadding(0, ctx.dp(12), 0, ctx.dp(6))
        })
        addView(side, LayoutParams(LayoutParams.MATCH_PARENT, ctx.dp(42)))

        addView(TextView(ctx).apply {
            text = "BRAIN"; setTextColor(C_DIM); textSize = 10f; typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.1f; setPadding(0, ctx.dp(12), 0, ctx.dp(6))
        })
        brain = Segmented(ctx, listOf("Standard", "Fast Checkmate"), prefs.brain) { prefs.brain = it }
        addView(brain, LayoutParams(LayoutParams.MATCH_PARENT, ctx.dp(42)))

        levelLabel.apply { setTextColor(C_TEXT); textSize = 13f; setPadding(0, ctx.dp(12), 0, 0) }
        addView(levelLabel)
        seek.max = 41
        seek.progressTintList = android.content.res.ColorStateList.valueOf(C_ACCENT)
        seek.thumbTintList = android.content.res.ColorStateList.valueOf(C_ACCENT)
        seek.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(C_BORDER)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) prefs.elo = 1350 + p * 50
                updateLabels()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        addView(seek, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(2); bottomMargin = ctx.dp(6)
        })

        addView(WideButton(ctx, Icons.Icon.CAMERA, "Analyze now", true) { cb.onAnalyze() },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(6) })

        volBtn = ActionButton(ctx, Icons.Icon.ARROW, "Arrows") { cb.onMarkers() }
        areaBtn = ActionButton(ctx, Icons.Icon.AREA, "Area") { cb.onArea() }
        areaBtn.setOnLongClickListener { cb.onAreaClear(); true }
        speedBtn = ActionButton(ctx, Icons.Icon.BOLT, "Smart") {
            prefs.speed = (prefs.speed + 1) % 4
            updateLabels()
        }
        boardBtn = ActionButton(ctx, Icons.Icon.BOARD, "Board") { togglePreview() }

        addView(grid(
            ActionButton(ctx, Icons.Icon.FLIP, "Flip") { cb.onFlip() },
            ActionButton(ctx, Icons.Icon.CLEAR, "Clear") { cb.onClear() },
            ActionButton(ctx, Icons.Icon.STOP, "Stop") { cb.onStop() },
            areaBtn))
        addView(grid(volBtn, speedBtn, ActionButton(ctx, Icons.Icon.CALIBRATE, "Calibrate") { cb.onCalibrate() }, boardBtn))

        preview.visibility = if (prefs.previewOpen) View.VISIBLE else View.GONE
        boardBtn.setActive(prefs.previewOpen)
        addView(preview, LayoutParams(ctx.dp(210), ctx.dp(210)).apply { topMargin = ctx.dp(10); gravity = Gravity.CENTER_HORIZONTAL })
        refresh()
    }

    private fun grid(vararg v: View): LinearLayout = LinearLayout(ctx).apply {
        orientation = HORIZONTAL
        for ((i, x) in v.withIndex()) addView(x, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            if (i > 0) leftMargin = ctx.dp(8)
        })
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(8) }
    }

    private fun togglePreview() {
        val open = preview.visibility != View.VISIBLE
        preview.visibility = if (open) View.VISIBLE else View.GONE
        prefs.previewOpen = open
        boardBtn.setActive(open)
    }

    fun setStatus(t: String) { status.text = t }
    fun setInfo(t: String) { info.text = t }
    fun setWin(pct: Float, label: String) { if (pct < 0f) winBar.clear() else winBar.set(pct, label) }
    fun setPreview(squares: Array<CharArray>?, bottomWhite: Boolean, move: String?) { preview.set(squares, bottomWhite, move) }

    fun refresh() {
        seek.progress = (prefs.elo - 1350) / 50
        side.selected = if (prefs.whiteToMove) 0 else 1
        brain.selected = prefs.brain
        updateLabels()
    }

    private fun updateLabels() {
        levelLabel.text = "Player level  ·  Elo ${prefs.elo}  ·  ${Prefs.levelName(prefs.elo)}"
        side.selected = if (prefs.whiteToMove) 0 else 1
        volBtn.setLabel(if (prefs.arrows) "Arrows" else "Squares")
        volBtn.setIcon(if (prefs.arrows) Icons.Icon.ARROW else Icons.Icon.BOARD)
        volBtn.setActive(true)
        areaBtn.setActive(prefs.area != null)
        areaBtn.setLabel(if (prefs.area != null) "Area set" else "Area")
        speedBtn.setLabel(speedNames[prefs.speed.coerceIn(0, 3)])
    }
}
