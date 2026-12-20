package com.futsalmatch.app.model

import com.futsalmatch.app.data.model.Team

// Model gabungan untuk menampilkan kartu tim lengkap dengan statistik rating dan jumlah pemain
data class TeamSummary(
    val team: Team,
    val avgSportivitas: Double = 0.0,
    val avgKetepatanWaktu: Double = 0.0,
    val avgSkillMatch: Double = 0.0,
    val averageRating: Double = 0.0,
    val totalReviews: Int = 0,
    val totalMatches: Int = 0,
    val totalPlayers: Int = 0
)
