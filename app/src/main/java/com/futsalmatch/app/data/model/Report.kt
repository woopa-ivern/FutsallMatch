package com.futsalmatch.app.data.model

import com.google.gson.annotations.SerializedName

// Model data laporan pelanggaran (match fiktif, skor palsu, review kasar, atau spam)
data class Report(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("match_id")
    val matchId: Int,

    @SerializedName("reporter_team_id")
    val reporterTeamId: Int,

    @SerializedName("reported_team_id")
    val reportedTeamId: Int,

    @SerializedName("jenis_laporan")
    val jenisLaporan: String,

    @SerializedName("alasan")
    val alasan: String = "",

    @SerializedName("status_moderasi")
    val statusModerasi: String? = "OPEN",

    @SerializedName("tanggal_lapor")
    val tanggalLapor: Long = 0L
) {
    val isResolved: Boolean
        get() = statusModerasi.equals("RESOLVED", ignoreCase = true)

    val isDismissed: Boolean
        get() = statusModerasi.equals("DISMISSED", ignoreCase = true)

    val isOpen: Boolean
        get() = !isResolved && !isDismissed

    // True jika laporan yang terbukti valid (RESOLVED) menyangkut keabsahan pertandingan
    val isMatchInvalidated: Boolean
        get() = isResolved && (
                jenisLaporan.equals("MATCH_FIKTIF", ignoreCase = true) ||
                        jenisLaporan.equals("SKOR_PALSU", ignoreCase = true)
                )
}
