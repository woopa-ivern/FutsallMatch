package com.futsalmatch.app.util

import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Utilitas pemformatan tanggal, angka rating, dan URL WhatsApp
object FormatUtil {

    private val idLocale: Locale = Locale.forLanguageTag("id-ID")

    // Memformat timestamp millis menjadi tanggal singkat bahasa Indonesia (contoh: 18 Des 2026)
    fun formatDate(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", idLocale)
        return sdf.format(Date(epochMillis))
    }

    // Memformat timestamp millis menjadi tanggal beserta jam
    fun formatDateTime(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", idLocale)
        return sdf.format(Date(epochMillis))
    }

    // Memformat nilai rating ke 1 angka di belakang koma atau tanda '-' jika belum ada rating
    fun formatRating(rating: Double): String {
        return if (rating <= 0.0) {
            "-"
        } else {
            String.format(Locale.US, "%.1f", rating)
        }
    }

    // Menormalkan nomor telepon ke format internasional Indonesia (628xxxx) untuk wa.me
    fun normalizeWhatsapp(raw: String): String {
        val digitsOnly = raw.filter { it.isDigit() }
        return when {
            digitsOnly.startsWith("62") -> digitsOnly
            digitsOnly.startsWith("0") -> "62${digitsOnly.substring(1)}"
            digitsOnly.startsWith("8") -> "62$digitsOnly"
            else -> digitsOnly
        }
    }

    // Mengecek panjang nomor WhatsApp agar minimal 9 digit dan maksimal 15 digit
    fun isValidWhatsapp(raw: String): Boolean {
        val normalized = normalizeWhatsapp(raw)
        return normalized.length in 9..15
    }

    // Menyusun tautan implicit intent WhatsApp lengkap dengan pesan pembuka
    fun buildWhatsappUrl(phone: String, message: String): String {
        val normalizedPhone = normalizeWhatsapp(phone)
        val encodedMessage = URLEncoder.encode(message, "UTF-8").replace("+", "%20")
        return "https://wa.me/$normalizedPhone?text=$encodedMessage"
    }
}
