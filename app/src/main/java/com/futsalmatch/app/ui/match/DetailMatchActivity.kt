package com.futsalmatch.app.ui.match

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.futsalmatch.app.R
import com.futsalmatch.app.data.model.Match
import com.futsalmatch.app.data.model.Report
import com.futsalmatch.app.data.model.Review
import com.futsalmatch.app.data.model.Team
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.ActivityDetailMatchBinding
import com.futsalmatch.app.databinding.DialogReportMatchBinding
import com.futsalmatch.app.util.AvatarHelper
import com.futsalmatch.app.util.FormatUtil
import com.futsalmatch.app.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// Halaman Detail Pertandingan: papan skor, verifikasi dua arah, saling review 2 tim, & fitur lapor/moderasi
class DetailMatchActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDetailMatchBinding
    private lateinit var sessionManager: SessionManager

    private var matchId: Int = -1
    private var currentMatch: Match? = null
    private var opponentTeamId: Int = -1
    private var opponentTeamName: String = "Tim Lawan"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDetailMatchBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)
        matchId = intent.getIntExtra(EXTRA_MATCH_ID, -1)

        if (matchId <= 0) {
            Toast.makeText(this, "ID pertandingan tidak valid.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding.btnBack.setOnClickListener { finish() }

        binding.btnGoToReview.setOnClickListener {
            val intent = Intent(this, FormReviewActivity::class.java).apply {
                putExtra(FormReviewActivity.EXTRA_MATCH_ID, matchId)
            }
            startActivity(intent)
        }

        binding.btnConfirmMatch.setOnClickListener { showConfirmDialog() }
        binding.btnRejectMatch.setOnClickListener { showRejectDialog() }
        binding.btnReportMatch.setOnClickListener { showReportDialog() }
    }

    override fun onResume() {
        super.onResume()
        loadMatchDetail()
    }

    // Memuat data match, daftar tim, seluruh review (maks 2), dan laporan moderasi secara paralel
    private fun loadMatchDetail() {
        binding.progressDetailMatch.visibility = View.VISIBLE
        binding.scrollDetailMatch.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val matchDeferred = async { SupabaseRepository.getMatchById(matchId) }
                val teamsDeferred = async { SupabaseRepository.getAllTeams() }
                val reviewsDeferred = async { SupabaseRepository.getReviewsByMatchId(matchId) }
                val reportsDeferred = async { SupabaseRepository.getReportsByMatchId(matchId) }

                val match = matchDeferred.await()
                if (match == null) {
                    Toast.makeText(
                        this@DetailMatchActivity,
                        "Data pertandingan tidak ditemukan.",
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                    return@launch
                }

                val teamMap = teamsDeferred.await().associateBy { it.id }
                val reviews = reviewsDeferred.await()
                val reports = reportsDeferred.await()

                currentMatch = match
                val myTeamId = sessionManager.getTeamId()
                opponentTeamId = if (match.teamHomeId == myTeamId) match.teamAwayId else match.teamHomeId
                opponentTeamName = teamMap[opponentTeamId]?.namaTim ?: "Tim #$opponentTeamId"

                bindMatchInfo(match, teamMap[match.teamHomeId], teamMap[match.teamAwayId], reports)
                bindVerificationAndReviewSections(match, reviews, reports, teamMap)
                bindReportSection(match, reports)

                binding.progressDetailMatch.visibility = View.GONE
                binding.scrollDetailMatch.visibility = View.VISIBLE
            } catch (e: Exception) {
                binding.progressDetailMatch.visibility = View.GONE
                Toast.makeText(
                    this@DetailMatchActivity,
                    e.message ?: "Gagal memuat detail pertandingan.",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }
        }
    }

    private fun bindMatchInfo(
        match: Match,
        homeTeam: Team?,
        awayTeam: Team?,
        reports: List<Report>
    ) {
        val homeName = homeTeam?.namaTim ?: "Tim #${match.teamHomeId}"
        val awayName = awayTeam?.namaTim ?: "Tim #${match.teamAwayId}"
        val isInvalidated = reports.any { it.isMatchInvalidated }

        binding.tvMatchDate.text = FormatUtil.formatDate(match.tanggal)
        binding.tvHomeTeamName.text = homeName
        binding.tvAwayTeamName.text = awayName
        binding.tvMatchScore.text = "${match.skorHome} - ${match.skorAway}"
        binding.tvMatchLocation.text = match.lokasi

        AvatarHelper.loadTeamAvatar(binding.ivHomeAvatar, homeName, homeTeam?.fotoPath)
        AvatarHelper.loadTeamAvatar(binding.ivAwayAvatar, awayName, awayTeam?.fotoPath)

        val (badgeLabel, bgRes, textRes) = when {
            isInvalidated -> Triple("Dimoderasi", R.color.level_jago_bg, R.color.level_jago_text)
            match.isPending -> Triple("Menunggu Konfirmasi", R.color.level_sedang_bg, R.color.level_sedang_text)
            match.isRejected -> Triple("Ditolak Lawan", R.color.level_jago_bg, R.color.level_jago_text)
            else -> {
                val myTeamId = sessionManager.getTeamId()
                val (myScore, oppScore) = if (match.teamHomeId == myTeamId) {
                    match.skorHome to match.skorAway
                } else {
                    match.skorAway to match.skorHome
                }
                when {
                    myScore > oppScore -> Triple("Menang", R.color.level_pemula_bg, R.color.level_pemula_text)
                    myScore < oppScore -> Triple("Kalah", R.color.level_jago_bg, R.color.level_jago_text)
                    else -> Triple("Seri", R.color.level_sedang_bg, R.color.level_sedang_text)
                }
            }
        }

        binding.tvMatchResultBadge.text = badgeLabel
        binding.tvMatchResultBadge.setTextColor(ContextCompat.getColor(this, textRes))
        binding.tvMatchResultBadge.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, bgRes)
        )
    }

    // Mengatur kartu verifikasi dua arah, saling review 2 tim, dan efek penyembunyian ulasan jika dimoderasi
    private fun bindVerificationAndReviewSections(
        match: Match,
        reviews: List<Review>,
        reports: List<Report>,
        teamMap: Map<Int, Team>
    ) {
        val myTeamId = sessionManager.getTeamId()
        val homeName = teamMap[match.teamHomeId]?.namaTim ?: "Tim #${match.teamHomeId}"
        val awayName = teamMap[match.teamAwayId]?.namaTim ?: "Tim #${match.teamAwayId}"
        val resolvedReports = reports.filter { it.isResolved }
        val isMatchInvalidated = resolvedReports.any { it.isMatchInvalidated }

        binding.cardPendingAction.visibility = View.GONE
        binding.cardWaitingOpponent.visibility = View.GONE
        binding.cardRejectedMatch.visibility = View.GONE
        binding.cardNeedReview.visibility = View.GONE
        binding.cardLockedReview.visibility = View.GONE
        binding.cardOpponentReview.visibility = View.GONE

        // Jika moderator menyatakan match fiktif/skor palsu (RESOLVED), nonaktifkan semua kartu aksi & review
        if (isMatchInvalidated) return

        when {
            match.isPending && match.teamAwayId == myTeamId -> {
                binding.cardPendingAction.visibility = View.VISIBLE
                binding.tvPendingActionDesc.text =
                    "$homeName mencatat skor pertandingan ini (${match.skorHome} - ${match.skorAway}). Konfirmasi jika laga ini benar terjadi, atau tolak jika fiktif/salah skor."
            }

            match.isPending -> {
                binding.cardWaitingOpponent.visibility = View.VISIBLE
                binding.tvWaitingOpponentDesc.text =
                    "Menunggu $awayName menyetujui catatan pertandingan ini. Statistik M-S-K dan fitur saling review otomatis terbuka setelah dikonfirmasi."
            }

            match.isRejected -> {
                binding.cardRejectedMatch.visibility = View.VISIBLE
            }

            else -> {
                val myReview = reviews.firstOrNull { it.reviewerTeamId == myTeamId }
                val opponentReview = reviews.firstOrNull { it.reviewerTeamId != myTeamId }

                // 1. Status review milik tim kita sendiri (untuk tim lawan)
                if (myReview != null) {
                    binding.cardLockedReview.visibility = View.VISIBLE
                    val reviewerName = teamMap[myReview.reviewerTeamId]?.namaTim ?: "Tim Kamu"
                    binding.tvReviewerInfo.text =
                        "Ulasan dari $reviewerName • ${FormatUtil.formatDate(myReview.tanggalSubmit)}"
                    binding.tvReviewOverallAvg.text = "${FormatUtil.formatRating(myReview.averageRating)} / 5.0"
                    binding.tvRatingSportivitas.text = "${myReview.ratingSportivitas}/5"
                    binding.tvRatingKetepatanWaktu.text = "${myReview.ratingKetepatanWaktu}/5"
                    binding.tvRatingSkillMatch.text = "${myReview.ratingSkillMatch}/5"
                    binding.tvReviewCatatan.text = myReview.catatanTeks.orEmpty().trim()
                        .ifEmpty { "Tidak ada catatan tertulis tambahan." }
                } else {
                    binding.cardNeedReview.visibility = View.VISIBLE
                }

                // 2. Review dari tim lawan — otomatis disembunyikan jika terbukti melanggar (RESOLVED)
                val isOppReviewHidden = opponentReview != null && resolvedReports.any {
                    it.reportedTeamId == opponentReview.reviewerTeamId
                }
                if (opponentReview != null && !isOppReviewHidden) {
                    binding.cardOpponentReview.visibility = View.VISIBLE
                    val oppReviewerName = teamMap[opponentReview.reviewerTeamId]?.namaTim
                        ?: "Tim Lawan"
                    binding.tvOpponentReviewerInfo.text =
                        "Diulas oleh $oppReviewerName • ${FormatUtil.formatDate(opponentReview.tanggalSubmit)}"
                    binding.tvOppReviewOverallAvg.text =
                        "${FormatUtil.formatRating(opponentReview.averageRating)} / 5.0"
                    binding.tvOppRatingSportivitas.text = "${opponentReview.ratingSportivitas}/5"
                    binding.tvOppRatingKetepatanWaktu.text = "${opponentReview.ratingKetepatanWaktu}/5"
                    binding.tvOppRatingSkillMatch.text = "${opponentReview.ratingSkillMatch}/5"
                    binding.tvOppReviewCatatan.text = opponentReview.catatanTeks.orEmpty().trim()
                        .ifEmpty { "Tidak ada catatan tertulis tambahan." }
                }
            }
        }
    }

    // Menampilkan status laporan moderasi atau tombol Lapor jika tim yang login terlibat dan belum melapor
    private fun bindReportSection(match: Match, reports: List<Report>) {
        val myTeamId = sessionManager.getTeamId()
        val isParticipant = sessionManager.isLoggedIn() &&
                (match.teamHomeId == myTeamId || match.teamAwayId == myTeamId)

        val myReport = reports.firstOrNull { it.reporterTeamId == myTeamId }
        val resolvedReport = reports.firstOrNull { it.isResolved }
        val reportToShow = resolvedReport ?: myReport

        if (reportToShow != null) {
            binding.cardReportStatus.visibility = View.VISIBLE
            binding.tvReportCategory.text = "Kategori: ${formatReportType(reportToShow.jenisLaporan)}"
            binding.tvReportReason.text =
                "\"${reportToShow.alasan}\" • ${FormatUtil.formatDate(reportToShow.tanggalLapor)}"

            val (statusLabel, bgRes, textRes, infoNote) = when {
                reportToShow.isResolved -> Quad(
                    "Moderasi Diterapkan",
                    R.color.level_jago_bg,
                    R.color.level_jago_text,
                    if (reportToShow.isMatchInvalidated) {
                        "Laporan terbukti valid. Pertandingan ini dikeluarkan dari statistik M-S-K dan ulasannya disembunyikan dari reputasi tim."
                    } else {
                        "Laporan terbukti valid. Ulasan bermasalah telah disembunyikan dan dikeluarkan dari perhitungan rating tim."
                    }
                )
                reportToShow.isDismissed -> Quad(
                    "Laporan Ditutup",
                    R.color.level_pemula_bg,
                    R.color.level_pemula_text,
                    "Moderator telah meninjau laporan ini dan tidak menemukan pelanggaran aturan."
                )
                else -> Quad(
                    "Sedang Ditinjau",
                    R.color.level_sedang_bg,
                    R.color.level_sedang_text,
                    "Laporan kamu telah diterima (status OPEN). Jika terbukti valid oleh moderator, skor/ulasan bermasalah otomatis dihapus dari reputasi tim."
                )
            }

            binding.tvReportStatusBadge.text = statusLabel
            binding.tvReportStatusBadge.setTextColor(ContextCompat.getColor(this, textRes))
            binding.tvReportStatusBadge.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, bgRes)
            )
            binding.tvReportInfoNote.text = infoNote
        } else {
            binding.cardReportStatus.visibility = View.GONE
        }

        // Tampilkan tombol Lapor hanya jika tim peserta belum melapor dan match belum dimoderasi RESOLVED
        binding.btnReportMatch.visibility =
            if (isParticipant && myReport == null && resolvedReport == null) View.VISIBLE else View.GONE
    }

    // Membuka dialog input laporan pelanggaran (match fiktif, skor palsu, review kasar, atau spam)
    private fun showReportDialog() {
        val dialogBinding = DialogReportMatchBinding.inflate(layoutInflater)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Laporkan $opponentTeamName")
            .setView(dialogBinding.root)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Kirim Laporan", null)
            .create()

        dialog.setOnShowListener {
            val btnPositive = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            val btnNegative = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)

            btnPositive.setOnClickListener {
                val reason = dialogBinding.etReportReason.text?.toString()?.trim().orEmpty()
                if (reason.length < 10 || !reason.any { it.isLetter() }) {
                    dialogBinding.tilReportReason.error =
                        "Jelaskan alasan minimal 10 karakter dan mengandung huruf"
                    return@setOnClickListener
                }
                dialogBinding.tilReportReason.error = null

                val reportType = when (dialogBinding.rgReportType.checkedRadioButtonId) {
                    R.id.rbSkorPalsu -> "SKOR_PALSU"
                    R.id.rbReviewKasar -> "REVIEW_KASAR"
                    R.id.rbSpam -> "SPAM"
                    else -> "MATCH_FIKTIF"
                }

                // Nonaktifkan tombol & tampilkan loading agar tidak double submit
                btnPositive.isEnabled = false
                btnNegative.isEnabled = false
                dialogBinding.progressSubmitReport.visibility = View.VISIBLE

                lifecycleScope.launch {
                    try {
                        SupabaseRepository.insertReport(
                            matchId = matchId,
                            reporterTeamId = sessionManager.getTeamId(),
                            reportedTeamId = opponentTeamId,
                            jenisLaporan = reportType,
                            alasan = reason
                        )
                        dialog.dismiss()
                        Toast.makeText(
                            this@DetailMatchActivity,
                            "Laporan berhasil dikirim untuk ditinjau moderasi.",
                            Toast.LENGTH_LONG
                        ).show()
                        loadMatchDetail()
                    } catch (e: Exception) {
                        btnPositive.isEnabled = true
                        btnNegative.isEnabled = true
                        dialogBinding.progressSubmitReport.visibility = View.GONE
                        Toast.makeText(
                            this@DetailMatchActivity,
                            e.message ?: "Gagal mengirim laporan.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }

        dialog.show()
    }

    private fun formatReportType(code: String): String {
        return when (code.uppercase()) {
            "MATCH_FIKTIF" -> "Pertandingan Fiktif"
            "SKOR_PALSU" -> "Skor Tidak Sesuai / Palsu"
            "REVIEW_KASAR" -> "Ulasan Kasar / Fitnah"
            "SPAM" -> "Spam / Penyalahgunaan"
            else -> code
        }
    }

    private fun showConfirmDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Konfirmasi Pertandingan?")
            .setMessage("Dengan mengonfirmasi, skor pertandingan ini akan resmi masuk ke statistik M-S-K kedua tim dan fitur saling review akan dibuka.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Ya, Konfirmasi") { _, _ ->
                updateConfirmationStatus("CONFIRMED")
            }
            .show()
    }

    private fun showRejectDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Tolak Pertandingan Ini?")
            .setMessage("Gunakan opsi ini jika pertandingan tidak pernah terjadi (fiktif) atau skornya tidak sesuai. Pertandingan yang ditolak tidak masuk statistik dan tidak bisa direview.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Ya, Tolak") { _, _ ->
                updateConfirmationStatus("REJECTED")
            }
            .show()
    }

    private fun updateConfirmationStatus(newStatus: String) {
        binding.btnConfirmMatch.isEnabled = false
        binding.btnRejectMatch.isEnabled = false

        lifecycleScope.launch {
            try {
                SupabaseRepository.updateMatchConfirmationStatus(matchId, newStatus)
                val msg = if (newStatus == "CONFIRMED") {
                    "Pertandingan dikonfirmasi! Sekarang kedua tim bisa saling mengisi review."
                } else {
                    "Pertandingan berhasil ditolak."
                }
                Toast.makeText(this@DetailMatchActivity, msg, Toast.LENGTH_LONG).show()
                binding.btnConfirmMatch.isEnabled = true
                binding.btnRejectMatch.isEnabled = true
                loadMatchDetail()
            } catch (e: Exception) {
                binding.btnConfirmMatch.isEnabled = true
                binding.btnRejectMatch.isEnabled = true
                Toast.makeText(
                    this@DetailMatchActivity,
                    e.message ?: "Gagal memperbarui status pertandingan.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    companion object {
        const val EXTRA_MATCH_ID = "extra_match_id"
    }
}
