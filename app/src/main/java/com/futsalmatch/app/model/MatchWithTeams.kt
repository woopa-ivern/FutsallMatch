package com.futsalmatch.app.model

import com.futsalmatch.app.data.model.Match
import com.futsalmatch.app.data.model.Review
import com.futsalmatch.app.data.model.Team

// Model gabungan pertandingan dengan data kedua tim dan daftar review (maksimal 2: Home & Away)
data class MatchWithTeams(
    val match: Match,
    val homeTeam: Team?,
    val awayTeam: Team?,
    val reviews: List<Review> = emptyList()
) {
    // Tetap disediakan untuk kompatibilitas jika ada bagian kode yang membaca review pertama
    val review: Review?
        get() = reviews.firstOrNull()

    fun getMyScore(myTeamId: Int): Int {
        return if (match.teamHomeId == myTeamId) match.skorHome else match.skorAway
    }

    fun getOpponentScore(myTeamId: Int): Int {
        return if (match.teamHomeId == myTeamId) match.skorAway else match.skorHome
    }

    fun getOpponentTeam(myTeamId: Int): Team? {
        return if (match.teamHomeId == myTeamId) awayTeam else homeTeam
    }

    // Mengambil review yang ditulis oleh tim tertentu
    fun getReviewByTeam(teamId: Int): Review? {
        return reviews.firstOrNull { it.reviewerTeamId == teamId }
    }

    // Mengambil review yang ditulis oleh tim lawan untuk tim kita
    fun getReviewFromOpponent(myTeamId: Int): Review? {
        return reviews.firstOrNull { it.reviewerTeamId != myTeamId }
    }

    // Mengecek apakah tim yang sedang login sudah mengirim review untuk pertandingan ini
    fun hasReviewedBy(teamId: Int): Boolean {
        return reviews.any { it.reviewerTeamId == teamId }
    }
}
