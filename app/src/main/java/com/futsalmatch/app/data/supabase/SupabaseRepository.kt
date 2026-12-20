package com.futsalmatch.app.data.supabase

import com.futsalmatch.app.data.model.Match
import com.futsalmatch.app.data.model.Player
import com.futsalmatch.app.data.model.Report
import com.futsalmatch.app.data.model.Review
import com.futsalmatch.app.data.model.Team
import com.futsalmatch.app.data.model.User
import com.futsalmatch.app.model.MatchWithTeams
import com.futsalmatch.app.model.ReviewWithReviewer
import com.futsalmatch.app.model.TeamSummary
import com.futsalmatch.app.util.SecurityUtil
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.net.URLEncoder
import java.util.Locale

// Repository tunggal untuk CRUD, konfirmasi dua arah, saling review per tim, laporan, & agregasi UI
object SupabaseRepository {

    private val gson = Gson()
    private val gsonWithNulls = GsonBuilder().serializeNulls().create()

    private fun encodeQueryValue(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }

    private fun normalizeUsername(raw: String): String {
        return raw.trim().lowercase(Locale.ROOT)
    }

    // ========================== TEAMS ==========================

    suspend fun getAllTeams(): List<Team> {
        val json = SupabaseHttpClient.get("${SupabaseConfig.TABLE_TEAMS}?select=*&order=nama_tim.asc")
        val type = object : TypeToken<List<Team>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun getTeamById(teamId: Int): Team? {
        val json = SupabaseHttpClient.get(
            "${SupabaseConfig.TABLE_TEAMS}?select=*&id=eq.$teamId&limit=1"
        )
        val type = object : TypeToken<List<Team>>() {}.type
        val list: List<Team> = gson.fromJson(json, type) ?: emptyList()
        return list.firstOrNull()
    }

    suspend fun findTeamByNama(namaTim: String, excludeTeamId: Int? = null): Team? {
        val trimmed = namaTim.trim()
        if (trimmed.isEmpty()) return null

        val encoded = encodeQueryValue(trimmed)
        val excludeFilter = if (excludeTeamId != null) "&id=neq.$excludeTeamId" else ""
        val endpoint = "${SupabaseConfig.TABLE_TEAMS}?select=*&nama_tim=ilike.$encoded$excludeFilter&limit=5"

        val json = SupabaseHttpClient.get(endpoint)
        val type = object : TypeToken<List<Team>>() {}.type
        val list: List<Team> = gson.fromJson(json, type) ?: emptyList()

        return list.firstOrNull { it.namaTim.equals(trimmed, ignoreCase = true) }
    }

    suspend fun insertTeam(
        namaTim: String,
        kota: String,
        skillLevel: String,
        noWhatsapp: String,
        deskripsiSingkat: String,
        fotoPath: String?
    ): Team {
        val payload = mapOf(
            "nama_tim" to namaTim.trim(),
            "kota" to kota.trim(),
            "skill_level" to skillLevel.uppercase(Locale.ROOT),
            "no_whatsapp" to noWhatsapp.trim(),
            "deskripsi_singkat" to deskripsiSingkat.trim(),
            "foto_path" to fotoPath
        )
        val json = SupabaseHttpClient.post(
            endpoint = SupabaseConfig.TABLE_TEAMS,
            jsonBody = gsonWithNulls.toJson(payload)
        )
        val type = object : TypeToken<List<Team>>() {}.type
        val inserted: List<Team> = gson.fromJson(json, type) ?: emptyList()
        return inserted.firstOrNull()
            ?: throw SupabaseException(500, "Gagal membaca data tim yang baru dibuat.")
    }

    suspend fun updateTeam(
        teamId: Int,
        namaTim: String,
        kota: String,
        skillLevel: String,
        noWhatsapp: String,
        deskripsiSingkat: String,
        fotoPath: String?
    ): Team {
        val payload = mapOf(
            "nama_tim" to namaTim.trim(),
            "kota" to kota.trim(),
            "skill_level" to skillLevel.uppercase(Locale.ROOT),
            "no_whatsapp" to noWhatsapp.trim(),
            "deskripsi_singkat" to deskripsiSingkat.trim(),
            "foto_path" to fotoPath
        )
        val json = SupabaseHttpClient.patch(
            endpoint = "${SupabaseConfig.TABLE_TEAMS}?id=eq.$teamId",
            jsonBody = gsonWithNulls.toJson(payload)
        )
        val type = object : TypeToken<List<Team>>() {}.type
        val updated: List<Team> = gson.fromJson(json, type) ?: emptyList()
        return updated.firstOrNull()
            ?: throw SupabaseException(500, "Gagal membaca data tim setelah diperbarui.")
    }

    suspend fun deleteTeam(teamId: Int) {
        SupabaseHttpClient.delete("${SupabaseConfig.TABLE_TEAMS}?id=eq.$teamId")
    }

    // ========================== USERS (AUTH) ==========================

    suspend fun findUserByUsername(username: String): User? {
        val normalized = normalizeUsername(username)
        if (normalized.isEmpty()) return null

        val encoded = encodeQueryValue(normalized)
        val json = SupabaseHttpClient.get(
            "${SupabaseConfig.TABLE_USERS}?select=*&username=ilike.$encoded&limit=5"
        )
        val type = object : TypeToken<List<User>>() {}.type
        val list: List<User> = gson.fromJson(json, type) ?: emptyList()
        return list.firstOrNull { it.username.equals(normalized, ignoreCase = true) }
    }

    suspend fun login(username: String, rawPassword: String): User? {
        val normalized = normalizeUsername(username)
        val passwordHash = SecurityUtil.sha256(rawPassword)
        val encodedUser = encodeQueryValue(normalized)
        val endpoint =
            "${SupabaseConfig.TABLE_USERS}?select=*&username=ilike.$encodedUser&password_hash=eq.$passwordHash&limit=5"

        val json = SupabaseHttpClient.get(endpoint)
        val type = object : TypeToken<List<User>>() {}.type
        val list: List<User> = gson.fromJson(json, type) ?: emptyList()
        return list.firstOrNull { it.username.equals(normalized, ignoreCase = true) }
    }

    suspend fun insertUser(username: String, rawPassword: String, teamId: Int): User {
        val payload = mapOf(
            "username" to normalizeUsername(username),
            "password_hash" to SecurityUtil.sha256(rawPassword),
            "team_id" to teamId
        )
        val json = SupabaseHttpClient.post(
            endpoint = SupabaseConfig.TABLE_USERS,
            jsonBody = gson.toJson(payload)
        )
        val type = object : TypeToken<List<User>>() {}.type
        val inserted: List<User> = gson.fromJson(json, type) ?: emptyList()
        return inserted.firstOrNull()
            ?: throw SupabaseException(500, "Gagal menyimpan akun kapten.")
    }

    suspend fun registerTeamWithCaptain(
        username: String,
        rawPassword: String,
        namaTim: String,
        kota: String,
        skillLevel: String,
        noWhatsapp: String,
        deskripsiSingkat: String,
        fotoPath: String?,
        players: List<Pair<String, String>>
    ): Pair<User, Team> {
        val cleanUsername = normalizeUsername(username)
        if (players.size < 5) {
            throw SupabaseException(400, "Minimal harus mengisi 5 pemain inti.")
        }

        if (findUserByUsername(cleanUsername) != null) {
            throw SupabaseException(409, "Username '$cleanUsername' sudah digunakan.")
        }

        if (findTeamByNama(namaTim) != null) {
            throw SupabaseException(409, "Nama tim '$namaTim' sudah terdaftar.")
        }

        val createdTeam = insertTeam(
            namaTim = namaTim,
            kota = kota,
            skillLevel = skillLevel,
            noWhatsapp = noWhatsapp,
            deskripsiSingkat = deskripsiSingkat,
            fotoPath = fotoPath
        )

        return try {
            val createdUser = insertUser(cleanUsername, rawPassword, createdTeam.id)
            insertPlayers(players, createdTeam.id)
            Pair(createdUser, createdTeam)
        } catch (e: Exception) {
            runCatching { deleteTeam(createdTeam.id) }
            throw e
        }
    }

    // ========================== PLAYERS ==========================

    suspend fun getAllPlayers(): List<Player> {
        val json = SupabaseHttpClient.get("${SupabaseConfig.TABLE_PLAYERS}?select=*&order=id.asc")
        val type = object : TypeToken<List<Player>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun getPlayersByTeam(teamId: Int): List<Player> {
        val json = SupabaseHttpClient.get(
            "${SupabaseConfig.TABLE_PLAYERS}?select=*&team_id=eq.$teamId&order=id.asc"
        )
        val type = object : TypeToken<List<Player>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun insertPlayers(players: List<Pair<String, String>>, teamId: Int): List<Player> {
        val payload = players.map { (nama, posisi) ->
            mapOf(
                "team_id" to teamId,
                "nama_pemain" to nama.trim(),
                "posisi" to posisi.trim()
            )
        }
        val json = SupabaseHttpClient.post(
            endpoint = SupabaseConfig.TABLE_PLAYERS,
            jsonBody = gson.toJson(payload)
        )
        val type = object : TypeToken<List<Player>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun replacePlayersForTeam(
        teamId: Int,
        players: List<Pair<String, String>>
    ): List<Player> {
        if (players.size < 5) {
            throw SupabaseException(400, "Minimal harus memiliki 5 pemain inti.")
        }
        SupabaseHttpClient.delete("${SupabaseConfig.TABLE_PLAYERS}?team_id=eq.$teamId")
        return insertPlayers(players, teamId)
    }

    // ========================== MATCHES ==========================

    suspend fun getAllMatches(): List<Match> {
        val json = SupabaseHttpClient.get("${SupabaseConfig.TABLE_MATCHES}?select=*&order=tanggal.desc")
        val type = object : TypeToken<List<Match>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun getMatchesByTeam(teamId: Int): List<Match> {
        val endpoint =
            "${SupabaseConfig.TABLE_MATCHES}?select=*&or=(team_home_id.eq.$teamId,team_away_id.eq.$teamId)&order=tanggal.desc"
        val json = SupabaseHttpClient.get(endpoint)
        val type = object : TypeToken<List<Match>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun getMatchById(matchId: Int): Match? {
        val json = SupabaseHttpClient.get(
            "${SupabaseConfig.TABLE_MATCHES}?select=*&id=eq.$matchId&limit=1"
        )
        val type = object : TypeToken<List<Match>>() {}.type
        val list: List<Match> = gson.fromJson(json, type) ?: emptyList()
        return list.firstOrNull()
    }

    // Match baru selalu dimulai dengan status PENDING sampai tim lawan (team_away) mengonfirmasi
    suspend fun insertMatch(
        teamHomeId: Int,
        teamAwayId: Int,
        skorHome: Int,
        skorAway: Int,
        tanggal: Long,
        lokasi: String
    ): Match {
        val payload = mapOf(
            "team_home_id" to teamHomeId,
            "team_away_id" to teamAwayId,
            "skor_home" to skorHome,
            "skor_away" to skorAway,
            "tanggal" to tanggal,
            "lokasi" to lokasi.trim(),
            "sudah_di_review" to false,
            "status_konfirmasi" to "PENDING"
        )
        val json = SupabaseHttpClient.post(
            endpoint = SupabaseConfig.TABLE_MATCHES,
            jsonBody = gson.toJson(payload)
        )
        val type = object : TypeToken<List<Match>>() {}.type
        val inserted: List<Match> = gson.fromJson(json, type) ?: emptyList()
        return inserted.firstOrNull()
            ?: throw SupabaseException(500, "Gagal membaca data match yang baru disimpan.")
    }

    suspend fun updateMatchConfirmationStatus(matchId: Int, status: String): Match {
        val normalizedStatus = status.uppercase(Locale.ROOT)
        if (normalizedStatus !in listOf("CONFIRMED", "REJECTED")) {
            throw SupabaseException(400, "Status konfirmasi tidak valid.")
        }
        val payload = mapOf("status_konfirmasi" to normalizedStatus)
        val json = SupabaseHttpClient.patch(
            endpoint = "${SupabaseConfig.TABLE_MATCHES}?id=eq.$matchId",
            jsonBody = gson.toJson(payload)
        )
        val type = object : TypeToken<List<Match>>() {}.type
        val updated: List<Match> = gson.fromJson(json, type) ?: emptyList()
        return updated.firstOrNull()
            ?: throw SupabaseException(500, "Gagal memperbarui status konfirmasi pertandingan.")
    }

    suspend fun markMatchReviewed(matchId: Int): Match {
        val payload = mapOf("sudah_di_review" to true)
        val json = SupabaseHttpClient.patch(
            endpoint = "${SupabaseConfig.TABLE_MATCHES}?id=eq.$matchId",
            jsonBody = gson.toJson(payload)
        )
        val type = object : TypeToken<List<Match>>() {}.type
        val updated: List<Match> = gson.fromJson(json, type) ?: emptyList()
        return updated.firstOrNull()
            ?: throw SupabaseException(500, "Gagal memperbarui status review pertandingan.")
    }

    // ========================== REVIEWS ==========================

    suspend fun getAllReviews(): List<Review> {
        val json = SupabaseHttpClient.get(
            "${SupabaseConfig.TABLE_REVIEWS}?select=*&order=tanggal_submit.desc"
        )
        val type = object : TypeToken<List<Review>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    // Mengambil seluruh review pada satu pertandingan (maksimal 2: dari tim Home dan tim Away)
    suspend fun getReviewsByMatchId(matchId: Int): List<Review> {
        val json = SupabaseHttpClient.get(
            "${SupabaseConfig.TABLE_REVIEWS}?select=*&match_id=eq.$matchId&order=tanggal_submit.desc"
        )
        val type = object : TypeToken<List<Review>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun getReviewByMatchId(matchId: Int): Review? {
        return getReviewsByMatchId(matchId).firstOrNull()
    }

    // Menyimpan review terkunci permanen: tiap tim yang bertanding berhak memberi 1 review untuk lawannya
    suspend fun submitLockedReview(
        matchId: Int,
        reviewerTeamId: Int,
        ratingSportivitas: Int,
        ratingKetepatanWaktu: Int,
        ratingSkillMatch: Int,
        catatanTeks: String
    ): Review {
        val match = getMatchById(matchId)
            ?: throw SupabaseException(404, "Pertandingan tidak ditemukan.")

        if (match.teamHomeId != reviewerTeamId && match.teamAwayId != reviewerTeamId) {
            throw SupabaseException(403, "Hanya tim yang bertanding yang dapat memberikan review.")
        }
        if (!match.isConfirmed) {
            throw SupabaseException(
                400,
                "Pertandingan harus dikonfirmasi kedua tim terlebih dahulu sebelum diberi review."
            )
        }

        val existingReviews = getReviewsByMatchId(matchId)
        if (existingReviews.any { it.reviewerTeamId == reviewerTeamId }) {
            throw SupabaseException(
                409,
                "Tim kamu sudah memberikan review untuk pertandingan ini dan bersifat terkunci permanen."
            )
        }

        val payload = mapOf(
            "match_id" to matchId,
            "reviewer_team_id" to reviewerTeamId,
            "rating_sportivitas" to ratingSportivitas,
            "rating_ketepatan_waktu" to ratingKetepatanWaktu,
            "rating_skill_match" to ratingSkillMatch,
            "catatan_teks" to catatanTeks.trim(),
            "tanggal_submit" to System.currentTimeMillis(),
            "is_locked" to true
        )
        val json = SupabaseHttpClient.post(
            endpoint = SupabaseConfig.TABLE_REVIEWS,
            jsonBody = gson.toJson(payload)
        )
        val type = object : TypeToken<List<Review>>() {}.type
        val inserted: List<Review> = gson.fromJson(json, type) ?: emptyList()
        val savedReview = inserted.firstOrNull()
            ?: throw SupabaseException(500, "Gagal menyimpan review.")

        // Tandai flag sudah_di_review = true jika kedua tim sudah saling memberi review
        if (existingReviews.size + 1 >= 2) {
            markMatchReviewed(matchId)
        }
        return savedReview
    }

    // ========================== REPORTS & MODERASI ==========================

    suspend fun getAllReports(): List<Report> {
        val json = SupabaseHttpClient.get(
            "${SupabaseConfig.TABLE_REPORTS}?select=*&order=tanggal_lapor.desc"
        )
        val type = object : TypeToken<List<Report>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun getReportsByMatchId(matchId: Int): List<Report> {
        val json = SupabaseHttpClient.get(
            "${SupabaseConfig.TABLE_REPORTS}?select=*&match_id=eq.$matchId&order=tanggal_lapor.desc"
        )
        val type = object : TypeToken<List<Report>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun insertReport(
        matchId: Int,
        reporterTeamId: Int,
        reportedTeamId: Int,
        jenisLaporan: String,
        alasan: String
    ): Report {
        val existing = getReportsByMatchId(matchId)
            .firstOrNull { it.reporterTeamId == reporterTeamId }
        if (existing != null) {
            throw SupabaseException(409, "Tim kamu sudah pernah melaporkan pertandingan ini.")
        }

        val payload = mapOf(
            "match_id" to matchId,
            "reporter_team_id" to reporterTeamId,
            "reported_team_id" to reportedTeamId,
            "jenis_laporan" to jenisLaporan.uppercase(Locale.ROOT),
            "alasan" to alasan.trim(),
            "status_moderasi" to "OPEN",
            "tanggal_lapor" to System.currentTimeMillis()
        )
        val json = SupabaseHttpClient.post(
            endpoint = SupabaseConfig.TABLE_REPORTS,
            jsonBody = gson.toJson(payload)
        )
        val type = object : TypeToken<List<Report>>() {}.type
        val inserted: List<Report> = gson.fromJson(json, type) ?: emptyList()
        return inserted.firstOrNull()
            ?: throw SupabaseException(500, "Gagal mengirim laporan.")
    }

    // Mengecek apakah sebuah review harus disembunyikan karena terbukti melanggar (RESOLVED)
    private fun isReviewHiddenByModeration(review: Review, resolvedReports: List<Report>): Boolean {
        return resolvedReports.any { report ->
            report.matchId == review.matchId &&
                    (report.isMatchInvalidated || report.reportedTeamId == review.reviewerTeamId)
        }
    }

    // ========================== AGREGASI UI ==========================

    suspend fun getTeamSummaries(): List<TeamSummary> = coroutineScope {
        val teamsDeferred = async { getAllTeams() }
        val matchesDeferred = async { getAllMatches() }
        val reviewsDeferred = async { getAllReviews() }
        val playersDeferred = async { getAllPlayers() }
        val reportsDeferred = async { getAllReports() }

        val teams = teamsDeferred.await()
        val matches = matchesDeferred.await()
        val reviews = reviewsDeferred.await()
        val players = playersDeferred.await()
        val resolvedReports = reportsDeferred.await().filter { it.isResolved }

        val matchById = matches.associateBy { it.id }
        val invalidatedMatchIds = resolvedReports
            .filter { it.isMatchInvalidated }
            .map { it.matchId }
            .toSet()

        teams.map { team ->
            val teamMatches = matches.filter {
                it.isConfirmed &&
                        !invalidatedMatchIds.contains(it.id) &&
                        (it.teamHomeId == team.id || it.teamAwayId == team.id)
            }
            val teamReviews = reviews.filter { review ->
                val match = matchById[review.matchId]
                match != null &&
                        match.isConfirmed &&
                        !isReviewHiddenByModeration(review, resolvedReports) &&
                        (match.teamHomeId == team.id || match.teamAwayId == team.id) &&
                        review.reviewerTeamId != team.id
            }
            val playerCount = players.count { it.teamId == team.id }

            val avgSport = if (teamReviews.isNotEmpty()) {
                teamReviews.map { it.ratingSportivitas }.average()
            } else 0.0

            val avgOnTime = if (teamReviews.isNotEmpty()) {
                teamReviews.map { it.ratingKetepatanWaktu }.average()
            } else 0.0

            val avgSkill = if (teamReviews.isNotEmpty()) {
                teamReviews.map { it.ratingSkillMatch }.average()
            } else 0.0

            val overallAvg = if (teamReviews.isNotEmpty()) {
                (avgSport + avgOnTime + avgSkill) / 3.0
            } else 0.0

            TeamSummary(
                team = team,
                avgSportivitas = avgSport,
                avgKetepatanWaktu = avgOnTime,
                avgSkillMatch = avgSkill,
                averageRating = overallAvg,
                totalReviews = teamReviews.size,
                totalMatches = teamMatches.size,
                totalPlayers = playerCount
            )
        }
    }

    // Mengelompokkan review per match (groupBy) agar kedua review dari Home & Away terbawa lengkap
    suspend fun getMatchHistoryWithTeams(
        teamId: Int? = null,
        limit: Int? = null,
        onlyConfirmed: Boolean = false
    ): List<MatchWithTeams> = coroutineScope {
        val teamsDeferred = async { getAllTeams() }
        val matchesDeferred = async {
            if (teamId != null) getMatchesByTeam(teamId) else getAllMatches()
        }
        val reviewsDeferred = async { getAllReviews() }
        val reportsDeferred = async { getAllReports() }

        val teamMap = teamsDeferred.await().associateBy { it.id }
        val reviewsByMatch = reviewsDeferred.await().groupBy { it.matchId }
        val invalidatedMatchIds = reportsDeferred.await()
            .filter { it.isMatchInvalidated }
            .map { it.matchId }
            .toSet()

        val matches = matchesDeferred.await().filter { match ->
            if (onlyConfirmed) {
                match.isConfirmed && !invalidatedMatchIds.contains(match.id)
            } else {
                true
            }
        }

        val result = matches.map { match ->
            MatchWithTeams(
                match = match,
                homeTeam = teamMap[match.teamHomeId],
                awayTeam = teamMap[match.teamAwayId],
                reviews = reviewsByMatch[match.id].orEmpty()
            )
        }

        if (limit != null) result.take(limit) else result
    }

    // Mengambil daftar ulasan tertulis dari tim lawan untuk profil publik tim
    suspend fun getReviewsForTeam(teamId: Int): List<ReviewWithReviewer> = coroutineScope {
        val teamsDeferred = async { getAllTeams() }
        val matchesDeferred = async { getMatchesByTeam(teamId) }
        val reviewsDeferred = async { getAllReviews() }
        val reportsDeferred = async { getAllReports() }

        val teamMap = teamsDeferred.await().associateBy { it.id }
        val confirmedMatchMap = matchesDeferred.await()
            .filter { it.isConfirmed }
            .associateBy { it.id }
        val resolvedReports = reportsDeferred.await().filter { it.isResolved }

        reviewsDeferred.await()
            .filter { review ->
                confirmedMatchMap.containsKey(review.matchId) &&
                        !isReviewHiddenByModeration(review, resolvedReports) &&
                        review.reviewerTeamId != teamId
            }
            .map { review ->
                ReviewWithReviewer(
                    review = review,
                    reviewerTeam = teamMap[review.reviewerTeamId],
                    match = confirmedMatchMap[review.matchId]
                )
            }
    }

    // Match CONFIRMED yang belum direview oleh tim yang sedang login
    suspend fun getUnreviewedMatchesForTeam(teamId: Int): List<MatchWithTeams> {
        return getMatchHistoryWithTeams(teamId = teamId, onlyConfirmed = true)
            .filter { !it.hasReviewedBy(teamId) }
    }

    // Match baru dari tim lain yang menunggu konfirmasi dari tim kita (kita berperan sebagai team_away)
    suspend fun getPendingConfirmationsForTeam(teamId: Int): List<MatchWithTeams> {
        return getMatchHistoryWithTeams(teamId = teamId)
            .filter { it.match.isPending && it.match.teamAwayId == teamId }
    }
}
