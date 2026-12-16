package com.enginechess

import android.content.Context

/** Semua pengaturan disimpan di sini (dibagi antara layar utama dan layanan mengambang). */
class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("engine_chess", Context.MODE_PRIVATE)

    var whiteToMove: Boolean
        get() = sp.getBoolean("white", true)
        set(v) = sp.edit().putBoolean("white", v).apply()

    /** true = papan di layar dilihat dari sisi hitam (hitam di bawah) */
    var flipped: Boolean
        get() = sp.getBoolean("flipped", false)
        set(v) = sp.edit().putBoolean("flipped", v).apply()

    var elo: Int
        get() = sp.getInt("elo", 2600)
        set(v) = sp.edit().putInt("elo", v.coerceIn(1350, 3400)).apply()

    /** 0 Instant, 1 Fast, 2 Smart, 3 Deep */
    var speed: Int
        get() = sp.getInt("speed", 2)
        set(v) = sp.edit().putInt("speed", v).apply()

    /** 0 = Standard (Stockfish biasa), 1 = Fast Checkmate (menang secepat mungkin) */
    var brain: Int
        get() = sp.getInt("brain", 0)
        set(v) = sp.edit().putInt("brain", v).apply()

    var arrows: Boolean
        get() = sp.getBoolean("arrows", true)
        set(v) = sp.edit().putBoolean("arrows", v).apply()

    var allThree: Boolean
        get() = sp.getBoolean("allThree", true)
        set(v) = sp.edit().putBoolean("allThree", v).apply()

    var palette: Int
        get() = sp.getInt("palette", 0)
        set(v) = sp.edit().putInt("palette", v).apply()

    var showPercent: Boolean
        get() = sp.getBoolean("showPercent", true)
        set(v) = sp.edit().putBoolean("showPercent", v).apply()

    var glass: Boolean
        get() = sp.getBoolean("glass", true)
        set(v) = sp.edit().putBoolean("glass", v).apply()

    var loggedIn: Boolean
        get() = sp.getBoolean("loggedIn", false)
        set(v) = sp.edit().putBoolean("loggedIn", v).apply()

    var loginFails: Int
        get() = sp.getInt("loginFails", 0)
        set(v) = sp.edit().putInt("loginFails", v).apply()

    var lockUntil: Long
        get() = sp.getLong("lockUntil", 0L)
        set(v) = sp.edit().putLong("lockUntil", v).apply()

    var volumeKeys: Boolean
        get() = sp.getBoolean("volumeKeys", false)
        set(v) = sp.edit().putBoolean("volumeKeys", v).apply()

    var collapsed: Boolean
        get() = sp.getBoolean("collapsed", false)
        set(v) = sp.edit().putBoolean("collapsed", v).apply()

    /** Area papan manual [x0,y0,x1,y1] dalam piksel layar, atau null = otomatis */
    var area: IntArray?
        get() {
            val s = sp.getString("area", null) ?: return null
            val p = s.split(',').mapNotNull { it.toIntOrNull() }
            return if (p.size == 4) p.toIntArray() else null
        }
        set(v) = sp.edit().apply {
            if (v == null) remove("area") else putString("area", v.joinToString(","))
        }.apply()

    /** Analisa terakhir (untuk layar utama): FEN, langkah terbaik, ringkasan, sisi bawah papan. */
    var lastFen: String?
        get() = sp.getString("lastFen", null)
        set(v) = sp.edit().putString("lastFen", v).apply()
    var lastBest: String?
        get() = sp.getString("lastBest", null)
        set(v) = sp.edit().putString("lastBest", v).apply()
    var lastInfo: String
        get() = sp.getString("lastInfo", "") ?: ""
        set(v) = sp.edit().putString("lastInfo", v).apply()
    var lastBottomWhite: Boolean
        get() = sp.getBoolean("lastBottomWhite", true)
        set(v) = sp.edit().putBoolean("lastBottomWhite", v).apply()

    var previewOpen: Boolean
        get() = sp.getBoolean("previewOpen", false)
        set(v) = sp.edit().putBoolean("previewOpen", v).apply()

    companion object {
        fun levelName(elo: Int) = when {
            elo >= 2850 -> "Stockfish max"
            elo >= 2500 -> "Grandmaster"
            elo >= 2400 -> "Master"
            elo >= 2000 -> "Expert"
            elo >= 1600 -> "Advanced"
            else -> "Club"
        }

        /** warna: terbaik, kedua, ketiga */
        fun palette(i: Int): IntArray = if (i == 0)
            intArrayOf(0xFF2ECC71.toInt(), 0xFFF1C40F.toInt(), 0xFFE74C3C.toInt())
        else
            intArrayOf(0xFF3498DB.toInt(), 0xFFE67E22.toInt(), 0xFF9B59B6.toInt())
    }
}
