package com.enginechess.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Ikon bergambar sendiri dalam satu View. */
class IconView(ctx: Context, var icon: Icons.Icon, var tint: Int = C_TEXT, private val sizeDp: Int = 20) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(w: Int, h: Int) {
        val s = context.dp(sizeDp)
        setMeasuredDimension(s, s)
    }

    override fun onDraw(c: Canvas) { Icons.draw(c, icon, width.toFloat(), tint, p) }

    fun set(icon: Icons.Icon, tint: Int) { this.icon = icon; this.tint = tint; invalidate() }
}

/** Tombol ikon persegi membulat (minimize, tutup, ...). Area sentuh = box. */
class IconButton(ctx: Context, icon: Icons.Icon, boxDp: Int = 40, iconDp: Int = 18, onClick: () -> Unit) : FrameLayout(ctx) {
    val iv = IconView(ctx, icon, C_TEXT, iconDp)

    init {
        addView(iv, LayoutParams(ctx.dp(iconDp), ctx.dp(iconDp), Gravity.CENTER))
        background = btnBg(ctx.dpf(12f))
        isClickable = true
        setOnClickListener { onClick() }
        minimumWidth = ctx.dp(boxDp)
        minimumHeight = ctx.dp(boxDp)
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        alpha = if (pressed) 0.55f else 1f
    }
}

/** Ubin aksi: ikon di atas, label di bawah. */
class ActionButton(ctx: Context, icon: Icons.Icon, label: String, onClick: () -> Unit) : LinearLayout(ctx) {
    private val iv = IconView(ctx, icon, C_TEXT, 20)
    private val tv = TextView(ctx)
    private var active = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(0, ctx.dp(10), 0, ctx.dp(9))
        background = btnBg(ctx.dpf(14f))
        isClickable = true
        setOnClickListener { onClick() }
        addView(iv, LayoutParams(ctx.dp(20), ctx.dp(20)))
        tv.apply {
            text = label; setTextColor(C_DIM); textSize = 11f; gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD; maxLines = 1
            setPadding(0, ctx.dp(5), 0, 0)
        }
        addView(tv)
    }

    fun setActive(on: Boolean) {
        active = on
        iv.set(iv.icon, if (on) C_ACCENT else C_TEXT)
        tv.setTextColor(if (on) C_ACCENT else C_DIM)
        background = btnBg(context.dpf(14f), on)
    }

    fun setIcon(icon: Icons.Icon) = iv.set(icon, if (active) C_ACCENT else C_TEXT)
    fun setLabel(t: String) { tv.text = t }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        alpha = if (pressed) 0.55f else 1f
    }
}

/** Tombol lebar: utama (aksen) atau sekunder. */
class WideButton(ctx: Context, icon: Icons.Icon, label: String, primary: Boolean, onClick: () -> Unit) : LinearLayout(ctx) {
    private val iv = IconView(ctx, icon, if (primary) C_ON_ACCENT else C_TEXT, 20)
    private val tv = TextView(ctx)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(ctx.dp(16), ctx.dp(13), ctx.dp(16), ctx.dp(13))
        background = if (primary) gradientBg(C_ACCENT, C_ACCENT2, ctx.dpf(16f))
        else btnBg(ctx.dpf(16f))
        isClickable = true
        setOnClickListener { onClick() }
        addView(iv, LayoutParams(ctx.dp(20), ctx.dp(20)))
        tv.apply {
            text = label; textSize = 16f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (primary) C_ON_ACCENT else C_TEXT)
            setPadding(ctx.dp(10), 0, 0, 0)
        }
        addView(tv)
    }

    fun set(icon: Icons.Icon, label: String) { iv.set(icon, iv.tint); tv.text = label }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        alpha = if (pressed) 0.7f else 1f
    }
}

/** Pilihan satu-dari-banyak berbentuk kapsul. */
class Segmented(ctx: Context, private val options: List<String>, selected: Int, private val onChange: (Int) -> Unit) : View(ctx) {
    var selected: Int = selected
        set(v) { field = v; invalidate() }

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (Look.glass) 0x30000000 else C_BTN }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (Look.glass) 0x44FFFFFF else C_BORDER; style = Paint.Style.STROKE; strokeWidth = 2f }
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C_ACCENT }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; textSize = ctx.sp(13f)
    }
    private val r = RectF()

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), context.dp(42))
    }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        val wd = width.toFloat()
        r.set(1f, 1f, wd - 1f, h - 1f)
        c.drawRoundRect(r, context.dpf(14f), context.dpf(14f), track)
        c.drawRoundRect(r, context.dpf(14f), context.dpf(14f), border)
        val pad = context.dpf(3f)
        val seg = (wd - 2 * pad) / options.size
        for ((i, o) in options.withIndex()) {
            val l = pad + i * seg
            if (i == selected) {
                r.set(l, pad, l + seg, h - pad)
                c.drawRoundRect(r, context.dpf(11f), context.dpf(11f), pill)
            }
            txt.color = if (i == selected) C_ON_ACCENT else C_DIM
            c.drawText(o, l + seg / 2, h / 2 + txt.textSize * 0.35f, txt)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val i = ((e.x / width) * options.size).toInt().coerceIn(0, options.size - 1)
                if (i != selected) { selected = i; onChange(i) }
                performClick()
                return true
            }
        }
        return super.onTouchEvent(e)
    }
}

/** Saklar hidup/mati. */
class Toggle(ctx: Context, checked: Boolean, private val onChange: (Boolean) -> Unit) : View(ctx) {
    var checked: Boolean = checked
        set(v) { field = v; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(context.dp(48), context.dp(28)) }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        val wd = width.toFloat()
        r.set(0f, 0f, wd, h)
        p.style = Paint.Style.FILL
        p.color = if (checked) C_ACCENT else if (Look.glass) 0x33FFFFFF else C_BTN
        c.drawRoundRect(r, h / 2, h / 2, p)
        if (!checked) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = C_BORDER
            r.set(1f, 1f, wd - 1f, h - 1f)
            c.drawRoundRect(r, h / 2, h / 2, p)
            p.style = Paint.Style.FILL
        }
        val rad = h / 2 - context.dpf(4f)
        val cx = if (checked) wd - h / 2 else h / 2
        p.color = if (checked) C_ON_ACCENT else C_DIM
        c.drawCircle(cx, h / 2, rad, p)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            checked = !checked
            onChange(checked)
            performClick()
            return true
        }
        return super.onTouchEvent(e)
    }
}

/** Tiga titik warna contoh marker. */
class Swatches(ctx: Context, var colors: IntArray) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(context.dp(84), context.dp(22)) }

    override fun onDraw(c: Canvas) {
        val r = height / 2f
        for ((i, col) in colors.withIndex()) {
            p.color = col
            c.drawCircle(r + i * (r * 2 + context.dpf(6f)), r, r, p)
        }
    }

    fun set(colors: IntArray) { this.colors = colors; invalidate() }
}

/** Tombol bulat mengambang (panel diminimalkan). */
class FabView(ctx: Context) : View(ctx) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = 0x66FFFFFF }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(w: Int, h: Int) {
        val s = context.dp(56)
        setMeasuredDimension(s, s)
    }

    override fun onDraw(c: Canvas) {
        val s = width.toFloat()
        fill.shader = android.graphics.LinearGradient(0f, 0f, 0f, s, C_ACCENT, C_ACCENT2, android.graphics.Shader.TileMode.CLAMP)
        c.drawCircle(s / 2, s / 2, s / 2 - 2f, fill)
        c.drawCircle(s / 2, s / 2, s / 2 - 2f, ring)
        val isz = s * 0.5f
        c.save()
        c.translate((s - isz) / 2, (s - isz) / 2)
        Icons.draw(c, Icons.Icon.CAMERA, isz, C_ON_ACCENT, icon)
        c.restore()
    }
}

/** Logo: bidak kuda di lingkaran aksen. */
class LogoView(ctx: Context, private val sizeDp: Int = 32) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onMeasure(w: Int, h: Int) { val s = context.dp(sizeDp); setMeasuredDimension(s, s) }
    override fun onDraw(c: Canvas) {
        val s = width.toFloat()
        p.style = Paint.Style.FILL
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, s, C_ACCENT, C_ACCENT2, android.graphics.Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(0f, 0f, s, s), s * 0.3f, s * 0.3f, p)
        p.shader = null
        PieceArt.draw(c, 'N', true, s * 0.12f, s * 0.1f, s * 0.8f, p)
    }
}


/** Latar kaca cair: gelap dengan bola cahaya warna-warni yang lembut (diblur lewat gradien radial). */
class Backdrop(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.shader = null
        p.color = 0xFF070A10.toInt()
        c.drawRect(0f, 0f, w, h, p)
        fun orb(cx: Float, cy: Float, r: Float, col: Int) {
            p.shader = android.graphics.RadialGradient(cx, cy, r, intArrayOf(col, col and 0x00FFFFFF), floatArrayOf(0f, 1f), android.graphics.Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r, p)
        }
        orb(w * 0.15f, h * 0.10f, w * 0.95f, 0x663DDC97)
        orb(w * 0.95f, h * 0.38f, w * 0.85f, 0x553A6BFF)
        orb(w * 0.10f, h * 0.70f, w * 0.90f, 0x55A855F7)
        orb(w * 0.85f, h * 0.95f, w * 0.80f, 0x4422D3EE)
        p.shader = null
    }
}
