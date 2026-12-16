package com.enginechess.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.animation.CycleInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.enginechess.Prefs
import com.enginechess.core.Auth

/** Halaman login: harus lolos sebelum masuk ke halaman utama. */
class LoginActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var user: EditText
    private lateinit var pass: EditText
    private lateinit var error: TextView
    private lateinit var showBtn: TextView
    private lateinit var loginBtn: WideButton
    private val handler = Handler(Looper.getMainLooper())
    private var passVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        Look.glass = prefs.glass
        if (prefs.loggedIn) { openMain(); return }
        window.statusBarColor = C_BG
        window.navigationBarColor = C_BG
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val frame = FrameLayout(this)
        if (Look.glass) frame.addView(Backdrop(this), FrameLayout.LayoutParams(-1, -1)) else frame.setBackgroundColor(C_BG)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(48), dp(22), dp(32))
        }
        col.addView(LogoView(this, 72), LinearLayout.LayoutParams(dp(72), dp(72)))
        col.addView(TextView(this).apply {
            text = "Engine Chess"; setTextColor(C_TEXT); textSize = 26f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(2))
        })
        col.addView(TextView(this).apply {
            text = "Sign in to continue"; setTextColor(C_DIM); textSize = 14f; gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(26))
        })

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg(dpf(26f))
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        card.addView(fieldLabel("USERNAME"))
        user = field("Username", false)
        card.addView(user, LinearLayout.LayoutParams(-1, dp(50)))
        card.addView(fieldLabel("PASSWORD"))
        pass = field("Password", true)
        val passRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        passRow.addView(pass, LinearLayout.LayoutParams(0, dp(50), 1f))
        showBtn = TextView(this).apply {
            text = "Show"; setTextColor(C_ACCENT); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(dp(14), 0, dp(4), 0)
            setOnClickListener { togglePass() }
        }
        passRow.addView(showBtn, LinearLayout.LayoutParams(-2, dp(50)))
        card.addView(passRow, LinearLayout.LayoutParams(-1, -2))

        error = TextView(this).apply {
            setTextColor(C_WARN); textSize = 13f; setPadding(0, dp(12), 0, 0); visibility = View.GONE
        }
        card.addView(error)
        loginBtn = WideButton(this, Icons.Icon.PLAY, "Sign in", true) { attempt() }
        card.addView(loginBtn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        col.addView(card, LinearLayout.LayoutParams(-1, -2))

        pass.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_DONE) { attempt(); true } else false }
        frame.addView(ScrollView(this).apply { isFillViewport = true; addView(col) }, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
        refreshLock()
    }

    private fun fieldLabel(t: String) = TextView(this).apply {
        text = t; setTextColor(C_DIM); textSize = 11f; typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.1f; setPadding(0, dp(10), 0, dp(6))
    }

    private fun field(hintText: String, password: Boolean) = EditText(this).apply {
        hint = hintText
        setHintTextColor(0x66FFFFFF)
        setTextColor(C_TEXT); textSize = 16f
        background = btnBg(dpf(14f))
        setPadding(dp(14), 0, dp(14), 0)
        isSingleLine = true
        inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        imeOptions = if (password) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        setLines(1)
    }

    private fun togglePass() {
        passVisible = !passVisible
        val sel = pass.selectionEnd
        pass.inputType = InputType.TYPE_CLASS_TEXT or
            if (passVisible) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD
        pass.setSelection(sel.coerceAtLeast(0))
        showBtn.text = if (passVisible) "Hide" else "Show"
    }

    private fun lockLeft(): Long = ((prefs.lockUntil - System.currentTimeMillis()) / 1000L).coerceAtLeast(0)

    private fun refreshLock() {
        val left = lockLeft()
        if (left > 0) {
            showError("Too many attempts. Try again in ${left}s.")
            loginBtn.isEnabled = false; loginBtn.alpha = 0.5f
            handler.postDelayed({ refreshLock() }, 1000)
        } else {
            loginBtn.isEnabled = true; loginBtn.alpha = 1f
            if (error.text.startsWith("Too many")) error.visibility = View.GONE
        }
    }

    private fun showError(t: String) { error.text = t; error.visibility = View.VISIBLE }

    private fun attempt() {
        if (lockLeft() > 0) { refreshLock(); return }
        if (Auth.check(user.text.toString(), pass.text.toString())) {
            prefs.loginFails = 0
            android.util.Log.i("EngineChess", "login ok")
            prefs.loggedIn = true
            openMain()
            return
        }
        val fails = prefs.loginFails + 1
        prefs.loginFails = fails
        showError("Wrong username or password.")
        pass.setText("")
        loginBtn.animate().cancel()
        (loginBtn.parent as View).animate().translationX(0f).setDuration(0).start()
        val card = loginBtn.parent as View
        card.animate().translationX(dpf(10f)).setInterpolator(CycleInterpolator(3f)).setDuration(380).withEndAction { card.translationX = 0f }.start()
        if (fails % 5 == 0) {
            prefs.lockUntil = System.currentTimeMillis() + 30_000L * (fails / 5)
            refreshLock()
        }
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy() }
}
