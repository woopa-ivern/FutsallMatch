package com.futsalmatch.app.data.model

import com.google.gson.annotations.SerializedName

// Model yang memetakan baris tabel 'reviews' di Supabase (1 match = 1 review terkunci permanen)
data class Review(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("match_id")
    val matchId: Int = 0,

    @SerializedName("reviewer_team_id")
    val reviewerTeamId: Int = 0,

    @SerializedName("rating_sportivitas")
    val ratingSportivitas: Int = 0,

    @SerializedName("rating_ketepatan_waktu")
    val ratingKetepatanWaktu: Int = 0,

    @SerializedName("rating_skill_match")
    val ratingSkillMatch: Int = 0,

    @SerializedName("catatan_teks")
    val catatanTeks: String? = "",

    @SerializedName("tanggal_submit")
    val tanggalSubmit: Long = 0L,

    @SerializedName("is_locked")
    val isLocked: Boolean = true
) {
    // Menghitung rata-rata dari 3 aspek rating (skala 1-5)
    val averageRating: Double
        get() = (ratingSportivitas + ratingKetepatanWaktu + ratingSkillMatch) / 3.0
}
