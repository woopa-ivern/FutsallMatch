package com.futsalmatch.app.ui.match

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.ActivityFormReviewBinding
import com.futsalmatch.app.util.FormatUtil
import com.futsalmatch.app.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// Halaman Form Review Terkunci Permanen dengan proteksi konfirmasi keluar & validasi catatan tertulis
class FormReviewActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFormReviewBinding
    private lateinit var sessionManager: SessionManager

    private var matchId: Int = -1
    private var hasRatingChanged: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFormReviewBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)
        matchId = intent.getIntExtra(EXTRA_MATCH_ID, -1)

        if (!sessionManager.isLoggedIn() || matchId <= 0) {
            Toast.makeText(this, "Akses review tidak valid.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setupBackProtection()
        setupListeners()
        loadMatchHeader()
    }

    // Mencegah teks ulasan yang sudah ditulis hilang akibat salah pencet tombol Back
    private fun setupBackProtection() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackNavigation()
            }
        })
    }

    private fun handleBackNavigation() {
        val hasDraftNote = !binding.etReviewNote.text.isNullOrBlank()
        if (hasDraftNote || hasRatingChanged) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Batalkan Pengisian Review?")
                .setMessage("Penilaian dan catatan ulasan yang sudah diisi akan hilang jika kamu keluar sekarang.")
                .setNegativeButton("Lanjut Mengisi", null)
                .setPositiveButton("Ya, Batalkan") { _, _ -> finish() }
                .show()
        } else {
            finish()
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { handleBackNavigation() }

        // Perbarui teks angka bintang secara real-time saat pengguna menggeser RatingBar
        binding.rbSportivitas.setOnRatingBarChangeListener { _, rating, fromUser ->
            if (fromUser) hasRatingChanged = true
            val value = rating.toInt().coerceAtLeast(1)
            binding.tvLabelSportivitas.text = "1. Sportivitas ($value / 5)"
        }

        binding.rbKetepatanWaktu.setOnRatingBarChangeListener { _, rating, fromUser ->
            if (fromUser) hasRatingChanged = true
            val value = rating.toInt().coerceAtLeast(1)
            binding.tvLabelKetepatanWaktu.text = "2. Ketepatan Waktu ($value / 5)"
        }

        binding.rbSkillMatch.setOnRatingBarChangeListener { _, rating, fromUser ->
            if (fromUser) hasRatingChanged = true
            val value = rating.toInt().coerceAtLeast(1)
            binding.tvLabelSkillMatch.text = "3. Kesesuaian Level Skill ($value / 5)"
        }

        binding.btnSubmitReview.setOnClickListener {
            validateAndConfirmSubmit()
        }
    }

    // Memuat info ringkas pertandingan dan memastikan match belum pernah direview sebelumnya
    private fun loadMatchHeader() {
        lifecycleScope.launch {
            try {
                val matchDeferred = async { SupabaseRepository.getMatchById(matchId) }
                val teamsDeferred = async { SupabaseRepository.getAllTeams() }
                val reviewsDeferred = async { SupabaseRepository.getReviewsByMatchId(matchId) }

                val match = matchDeferred.await()
                if (match == null) {
                    Toast.makeText(
                        this@FormReviewActivity,
                        "Pertandingan tidak ditemukan.",
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                    return@launch
                }

                if (!match.isConfirmed) {
                    Toast.makeText(
                        this@FormReviewActivity,
                        "Pertandingan ini belum dikonfirmasi kedua tim sehingga belum bisa direview.",
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                    return@launch
                }

                // Aturan saling review: 1 tim hanya boleh mengirim 1 review terkunci per match
                val myTeamId = sessionManager.getTeamId()
                val existingReviews = reviewsDeferred.await()
                if (existingReviews.any { it.reviewerTeamId == myTeamId }) {
                    Toast.makeText(
                        this@FormReviewActivity,
                        "Tim kamu sudah mengirim review untuk pertandingan ini dan terkunci permanen.",
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                    return@launch
                }

                val teamMap = teamsDeferred.await().associateBy { it.id }
                val homeName = teamMap[match.teamHomeId]?.namaTim ?: "Tim #${match.teamHomeId}"
                val awayName = teamMap[match.teamAwayId]?.namaTim ?: "Tim #${match.teamAwayId}"
                val opponentId = if (match.teamHomeId == myTeamId) match.teamAwayId else match.teamHomeId
                val opponentName = teamMap[opponentId]?.namaTim ?: "Tim Lawan"

                binding.tvMatchSummaryTeams.text =
                    "$homeName ${match.skorHome} - ${match.skorAway} $awayName"
                binding.tvMatchSummaryMeta.text =
                    "Menilai $opponentName • ${FormatUtil.formatDate(match.tanggal)} • ${match.lokasi}"
            } catch (e: Exception) {

                Toast.makeText(
                    this@FormReviewActivity,
                    e.message ?: "Gagal memuat info pertandingan.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Validasi nilai bintang (1-5) & catatan tertulis, lalu tampilkan dialog konfirmasi permanen
    private fun validateAndConfirmSubmit() {
        val ratingSport = binding.rbSportivitas.rating.toInt()
        val ratingOnTime = binding.rbKetepatanWaktu.rating.toInt()
        val ratingSkill = binding.rbSkillMatch.rating.toInt()
        val note = binding.etReviewNote.text?.toString()?.trim().orEmpty()

        if (ratingSport !in 1..5 || ratingOnTime !in 1..5 || ratingSkill !in 1..5) {
            Toast.makeText(
                this,
                "Semua 3 aspek penilaian harus bernilai antara 1 hingga 5 bintang.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (note.length < 5 || !note.any { it.isLetter() }) {
            binding.tilReviewNote.error = "Tuliskan catatan minimal 5 karakter dan mengandung huruf"
            return
        }
        binding.tilReviewNote.error = null

        // Dialog konfirmasi wajib sebelum review dikunci permanen
        MaterialAlertDialogBuilder(this)
            .setTitle("Kirim Review Permanen?")
            .setMessage(
                "Sportivitas: $ratingSport/5\n" +
                        "Ketepatan Waktu: $ratingOnTime/5\n" +
                        "Skill Match: $ratingSkill/5\n\n" +
                        "Setelah dikirim, review ini akan terkunci permanen dan tidak bisa diubah atau dihapus."
            )
            .setNegativeButton("Batal", null)
            .setPositiveButton("Ya, Kirim & Kunci") { _, _ ->
                submitLockedReview(ratingSport, ratingOnTime, ratingSkill, note)
            }
            .show()
    }

    // Mengirim review (is_locked = true) dan mengubah matches.sudah_di_review = true di Supabase
    private fun submitLockedReview(
        ratingSport: Int,
        ratingOnTime: Int,
        ratingSkill: Int,
        note: String
    ) {
        setSubmitting(true)
        lifecycleScope.launch {
            try {
                SupabaseRepository.submitLockedReview(
                    matchId = matchId,
                    reviewerTeamId = sessionManager.getTeamId(),
                    ratingSportivitas = ratingSport,
                    ratingKetepatanWaktu = ratingOnTime,
                    ratingSkillMatch = ratingSkill,
                    catatanTeks = note
                )

                Toast.makeText(
                    this@FormReviewActivity,
                    "Review berhasil dikirim dan dikunci permanen!",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            } catch (e: Exception) {
                setSubmitting(false)
                Toast.makeText(
                    this@FormReviewActivity,
                    e.message ?: "Gagal mengirim review.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun setSubmitting(isSubmitting: Boolean) {
        binding.progressSubmitReview.visibility = if (isSubmitting) View.VISIBLE else View.GONE
        binding.btnSubmitReview.isEnabled = !isSubmitting
    }

    companion object {
        const val EXTRA_MATCH_ID = "extra_match_id"
    }
}
