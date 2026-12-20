package com.futsalmatch.app.data

import androidx.annotation.ColorRes
import com.futsalmatch.app.R

// Enum untuk merepresentasikan level skill tim sesuai constraint CHECK di database Supabase
enum class SkillLevel(
    val value: String,
    val label: String,
    @ColorRes val bgColorRes: Int,
    @ColorRes val textColorRes: Int
) {
    JAGO("JAGO", "Jago", R.color.level_jago_bg, R.color.level_jago_text),
    SEDANG("SEDANG", "Sedang", R.color.level_sedang_bg, R.color.level_sedang_text),
    PEMULA("PEMULA", "Pemula", R.color.level_pemula_bg, R.color.level_pemula_text);

    // Mengembalikan daftar level yang berdekatan untuk fitur filter matchmaking seimbang
    fun getNearbyLevels(): List<SkillLevel> {
        return when (this) {
            JAGO -> listOf(JAGO, SEDANG)
            SEDANG -> listOf(JAGO, SEDANG, PEMULA)
            PEMULA -> listOf(SEDANG, PEMULA)
        }
    }

    companion object {
        // Mengubah teks dari database menjadi enum SkillLevel secara aman
        fun fromValue(raw: String?): SkillLevel {
            return entries.firstOrNull {
                it.value.equals(raw?.trim(), ignoreCase = true)
            } ?: SEDANG
        }
    }
}
