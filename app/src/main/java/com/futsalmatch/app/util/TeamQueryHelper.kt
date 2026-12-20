package com.futsalmatch.app.util

import com.futsalmatch.app.data.SkillLevel
import com.futsalmatch.app.model.TeamSummary

// Utilitas lokal untuk menyaring, mencari, dan mengelompokkan daftar tim di UI
object TeamQueryHelper {

    const val ALL_CITIES = "Semua Kota"

    // Menyaring daftar tim berdasarkan kata kunci, level (opsional level berdekatan), dan kota
    fun filterTeams(
        teams: List<TeamSummary>,
        query: String = "",
        selectedLevel: SkillLevel? = null,
        includeNearby: Boolean = false,
        selectedCity: String? = null,
        excludeTeamId: Int? = null
    ): List<TeamSummary> {
        val cleanQuery = query.trim()
        val allowedLevels = when {
            selectedLevel == null -> null
            includeNearby -> selectedLevel.getNearbyLevels()
            else -> listOf(selectedLevel)
        }

        return teams.filter { summary ->
            val team = summary.team

            val matchExclude = excludeTeamId == null || team.id != excludeTeamId

            val matchQuery = cleanQuery.isEmpty() ||
                    team.namaTim.contains(cleanQuery, ignoreCase = true) ||
                    team.kota.contains(cleanQuery, ignoreCase = true)

            val matchLevel = allowedLevels == null ||
                    allowedLevels.contains(SkillLevel.fromValue(team.skillLevel))

            val matchCity = selectedCity.isNullOrBlank() ||
                    selectedCity.equals(ALL_CITIES, ignoreCase = true) ||
                    team.kota.equals(selectedCity, ignoreCase = true)

            matchExclude && matchQuery && matchLevel && matchCity
        }
    }

    // Mengambil daftar kota unik dari seluruh tim untuk mengisi dropdown filter kota
    fun extractCities(teams: List<TeamSummary>): List<String> {
        val cities = teams
            .map { it.team.kota.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sorted()
        return listOf(ALL_CITIES) + cities
    }

    // Menghitung jumlah tim per level skill (Jago, Sedang, Pemula) untuk ringkasan Beranda
    fun countByLevel(teams: List<TeamSummary>): Map<SkillLevel, Int> {
        return SkillLevel.entries.associateWith { level ->
            teams.count { SkillLevel.fromValue(it.team.skillLevel) == level }
        }
    }

    // Mengurutkan tim berdasarkan rata-rata rating tertinggi lalu jumlah ulasan terbanyak
    fun getTopRatedTeams(teams: List<TeamSummary>, limit: Int = 5): List<TeamSummary> {
        return teams
            .sortedWith(
                compareByDescending<TeamSummary> { it.averageRating }
                    .thenByDescending { it.totalReviews }
                    .thenBy { it.team.namaTim }
            )
            .take(limit)
    }
}
