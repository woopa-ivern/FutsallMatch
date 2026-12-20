package com.futsalmatch.app.data.model

import com.google.gson.annotations.SerializedName

// Model yang memetakan baris tabel 'teams' di Supabase
data class Team(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("nama_tim")
    val namaTim: String = "",

    @SerializedName("kota")
    val kota: String = "",

    @SerializedName("skill_level")
    val skillLevel: String = "PEMULA",

    @SerializedName("no_whatsapp")
    val noWhatsapp: String = "",

    @SerializedName("deskripsi_singkat")
    val deskripsiSingkat: String? = "",

    @SerializedName("foto_path")
    val fotoPath: String? = null
)
