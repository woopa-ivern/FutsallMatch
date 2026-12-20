package com.futsalmatch.app.util

import java.security.MessageDigest

// Utilitas keamanan untuk mengubah password menjadi hash SHA-256 sebelum dikirim ke Supabase
object SecurityUtil {

    // Menghasilkan string hex lowercase sepanjang 64 karakter dari SHA-256
    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }
}
