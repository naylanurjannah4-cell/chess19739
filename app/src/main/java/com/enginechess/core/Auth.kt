package com.enginechess.core

import java.security.MessageDigest

/** Pemeriksaan login lokal. Hanya hash SHA-256 yang disimpan, bukan kata sandi aslinya. */
object Auth {
    private const val HASH = "ffcf9ddbff606a7fb428bea98314acadbcd3650bc57997e52b87af86af67f095"

    fun hash(user: String, pass: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest("ec1:$user:$pass".toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }
    }

    fun check(user: String, pass: String): Boolean {
        val a = hash(user.trim(), pass.trim())
        // perbandingan waktu-konstan
        var diff = a.length xor HASH.length
        for (i in 0 until minOf(a.length, HASH.length)) diff = diff or (a[i].code xor HASH[i].code)
        return diff == 0
    }
}
