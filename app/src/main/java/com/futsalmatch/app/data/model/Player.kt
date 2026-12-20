package com.futsalmatch.app.data.model

import com.google.gson.annotations.SerializedName

// Model yang memetakan baris tabel 'players' di Supabase (aturan: minimal 5 pemain per tim)
data class Player(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("team_id")
    val teamId: Int = 0,

    @SerializedName("nama_pemain")
    val namaPemain: String = "",

    @SerializedName("posisi")
    val posisi: String = ""
)
