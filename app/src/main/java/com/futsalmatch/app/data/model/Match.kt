package com.futsalmatch.app.data.model

import com.google.gson.annotations.SerializedName

data class Match(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("team_home_id")
    val teamHomeId: Int,

    @SerializedName("team_away_id")
    val teamAwayId: Int,

    @SerializedName("skor_home")
    val skorHome: Int,

    @SerializedName("skor_away")
    val skorAway: Int,

    @SerializedName("tanggal")
    val tanggal: Long,

    @SerializedName("lokasi")
    val lokasi: String,

    @SerializedName("sudah_di_review")
    val sudahDiReview: Boolean = false,

    @SerializedName("status_konfirmasi")
    val statusKonfirmasi: String? = "CONFIRMED"
) {
    val isPending: Boolean
        get() = statusKonfirmasi.equals("PENDING", ignoreCase = true)

    val isRejected: Boolean
        get() = statusKonfirmasi.equals("REJECTED", ignoreCase = true)

    val isConfirmed: Boolean
        get() = statusKonfirmasi.isNullOrBlank() ||
                statusKonfirmasi.equals("CONFIRMED", ignoreCase = true)
}
