package com.futsalmatch.app.ui.team

import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.futsalmatch.app.R
import com.futsalmatch.app.auth.LoginActivity
import com.futsalmatch.app.data.SkillLevel
import com.futsalmatch.app.data.model.Player
import com.futsalmatch.app.data.model.Team
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.ActivityDetailTimBinding
import com.futsalmatch.app.model.MatchWithTeams
import com.futsalmatch.app.model.ReviewWithReviewer
import com.futsalmatch.app.util.AvatarHelper
import com.futsalmatch.app.util.FormatUtil
import com.futsalmatch.app.util.SessionManager
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// Halaman Detail Tim: profil, rating 3 aspek, rekor M-S-K, anggota, 5 match terakhir, ulasan, & WhatsApp
class DetailTimActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDetailTimBinding
    private lateinit var sessionManager: SessionManager

    private lateinit var matchHistoryAdapter: TeamMatchHistoryAdapter
    private lateinit var reviewAdapter: TeamReviewAdapter

    private var teamId: Int = -1
    private var currentTeam: Team? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDetailTimBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)
        teamId = intent.getIntExtra(EXTRA_TEAM_ID, -1)

        if (teamId <= 0) {
            Toast.makeText(this, "ID tim tidak valid.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setupViews()
        loadTeamDetail()
    }

    private fun setupViews() {
        binding.btnBack.setOnClickListener { finish() }

        matchHistoryAdapter = TeamMatchHistoryAdapter(teamId)
        binding.rvRecentMatches.apply {
            layoutManager = LinearLayoutManager(this@DetailTimActivity)
            adapter = matchHistoryAdapter
        }

        reviewAdapter = TeamReviewAdapter()
        binding.rvTeamReviews.apply {
            layoutManager = LinearLayoutManager(this@DetailTimActivity)
            adapter = reviewAdapter
        }
    }

    // Memuat profil tim, daftar pemain, seluruh riwayat match untuk statistik M-S-K, dan ulasan lawan
    private fun loadTeamDetail() {
        binding.progressDetail.visibility = View.VISIBLE
        binding.scrollDetailContent.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val teamDeferred = async { SupabaseRepository.getTeamById(teamId) }
                val playersDeferred = async { SupabaseRepository.getPlayersByTeam(teamId) }
                val matchesDeferred = async {
                    SupabaseRepository.getMatchHistoryWithTeams(teamId = teamId, onlyConfirmed = true)
                }

                val reviewsDeferred = async { SupabaseRepository.getReviewsForTeam(teamId) }

                val team = teamDeferred.await()
                if (team == null) {
                    Toast.makeText(
                        this@DetailTimActivity,
                        "Data tim tidak ditemukan.",
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                    return@launch
                }

                val players = playersDeferred.await()
                val allMatches = matchesDeferred.await()
                val recentMatches = allMatches.take(5)
                val reviews = reviewsDeferred.await()

                currentTeam = team
                bindTeamProfile(team)
                bindWhatsappButton(team)
                bindRatingSummary(reviews)
                bindMatchStats(allMatches)
                bindPlayersList(players)

                matchHistoryAdapter.submitList(recentMatches)
                binding.tvEmptyMatches.visibility =
                    if (recentMatches.isEmpty()) View.VISIBLE else View.GONE

                reviewAdapter.submitList(reviews)
                binding.tvReviewsSectionTitle.text = "Ulasan dari Tim Lawan (${reviews.size})"
                binding.tvEmptyReviews.visibility =
                    if (reviews.isEmpty()) View.VISIBLE else View.GONE

                binding.progressDetail.visibility = View.GONE
                binding.scrollDetailContent.visibility = View.VISIBLE
            } catch (e: Exception) {
                binding.progressDetail.visibility = View.GONE
                Toast.makeText(
                    this@DetailTimActivity,
                    e.message ?: "Gagal memuat detail tim.",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }
        }
    }

    private fun bindTeamProfile(team: Team) {
        val skill = SkillLevel.fromValue(team.skillLevel)
        AvatarHelper.loadTeamAvatar(binding.ivTeamAvatar, team.namaTim, team.fotoPath)
        binding.tvTeamName.text = team.namaTim
        binding.tvTeamCity.text = team.kota
        binding.tvTeamDescription.text = team.deskripsiSingkat.orEmpty().trim()
            .ifEmpty { "Belum ada deskripsi singkat untuk tim ini." }

        binding.tvSkillBadge.text = skill.label
        binding.tvSkillBadge.setTextColor(ContextCompat.getColor(this, skill.textColorRes))
        binding.tvSkillBadge.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, skill.bgColorRes)
        )
    }

    // Aturan hak akses WhatsApp: Member bisa buka wa.me, Tamu dikunci dan diarahkan ke LoginActivity
    private fun bindWhatsappButton(team: Team) {
        val isOwnTeam = sessionManager.isLoggedIn() && sessionManager.getTeamId() == team.id

        if (isOwnTeam) {
            binding.btnWhatsapp.visibility = View.GONE
            binding.tvWhatsappNote.visibility = View.VISIBLE
            binding.tvWhatsappNote.text = "Ini adalah profil tim kamu sendiri."
            return
        }

        binding.btnWhatsapp.visibility = View.VISIBLE
        if (sessionManager.isLoggedIn()) {
            binding.btnWhatsapp.text = "Hubungi via WhatsApp"
            binding.btnWhatsapp.setIconResource(R.drawable.ic_whatsapp)
            binding.btnWhatsapp.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.whatsapp_green)
            )
            binding.tvWhatsappNote.visibility = View.GONE

            binding.btnWhatsapp.setOnClickListener {
                openWhatsappChat(team)
            }
        } else {
            binding.btnWhatsapp.text = "Masuk untuk Hubungi via WhatsApp"
            binding.btnWhatsapp.setIconResource(R.drawable.ic_lock)
            binding.btnWhatsapp.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.text_secondary)
            )
            binding.tvWhatsappNote.visibility = View.VISIBLE
            binding.tvWhatsappNote.text =
                "Nomor WhatsApp kapten dikunci pada Mode Tamu. Masuk sebagai Member untuk mengajak tanding."

            binding.btnWhatsapp.setOnClickListener {
                Toast.makeText(
                    this,
                    "Silakan masuk terlebih dahulu untuk menghubungi kapten tim.",
                    Toast.LENGTH_SHORT
                ).show()
                startActivity(Intent(this, LoginActivity::class.java))
            }
        }
    }

    // Membuka aplikasi WhatsApp menggunakan Implicit Intent https://wa.me/...
    private fun openWhatsappChat(team: Team) {
        val myTeamName = sessionManager.getTeamName().ifBlank { "tim saya" }
        val message = "Halo kapten ${team.namaTim}, saya dari$myTeamName (via aplikasi FutsalMatch). Apakah tertarik untuk sparring futsal?"
        val waUrl = FormatUtil.buildWhatsappUrl(team.noWhatsapp, message)

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(waUrl))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Tidak ditemukan aplikasi browser/WhatsApp untuk membuka tautan.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Menghitung rata-rata rating 3 aspek dari seluruh ulasan tim lawan
    private fun bindRatingSummary(reviews: List<ReviewWithReviewer>) {
        binding.tvTotalReviews.text = "(${reviews.size} ulasan)"
        if (reviews.isEmpty()) {
            binding.tvOverallRating.text = "-"
            binding.tvAvgSportivitas.text = "-"
            binding.tvAvgKetepatanWaktu.text = "-"
            binding.tvAvgSkillMatch.text = "-"
            return
        }

        val avgSport = reviews.map { it.review.ratingSportivitas }.average()
        val avgOnTime = reviews.map { it.review.ratingKetepatanWaktu }.average()
        val avgSkill = reviews.map { it.review.ratingSkillMatch }.average()
        val overall = (avgSport + avgOnTime + avgSkill) / 3.0

        binding.tvOverallRating.text = FormatUtil.formatRating(overall)
        binding.tvAvgSportivitas.text = FormatUtil.formatRating(avgSport)
        binding.tvAvgKetepatanWaktu.text = FormatUtil.formatRating(avgOnTime)
        binding.tvAvgSkillMatch.text = FormatUtil.formatRating(avgSkill)
    }

    // Menghitung statistik total main, menang, seri, dan kalah dari seluruh riwayat pertandingan tim
    private fun bindMatchStats(matches: List<MatchWithTeams>) {
        var wins = 0
        var draws = 0
        var losses = 0

        matches.forEach { item ->
            val myScore = item.getMyScore(teamId)
            val opponentScore = item.getOpponentScore(teamId)
            when {
                myScore > opponentScore -> wins++
                myScore < opponentScore -> losses++
                else -> draws++
            }
        }

        binding.tvStatTotalMatches.text = matches.size.toString()
        binding.tvStatWins.text = wins.toString()
        binding.tvStatDraws.text = draws.toString()
        binding.tvStatLosses.text = losses.toString()
    }

    // Menampilkan daftar seluruh anggota tim beserta posisinya
    private fun bindPlayersList(players: List<Player>) {
        binding.tvPlayersTitle.text = "Daftar Anggota Tim (${players.size})"
        binding.layoutPlayersList.removeAllViews()

        if (players.isEmpty()) {
            binding.tvEmptyPlayers.visibility = View.VISIBLE
            return
        }
        binding.tvEmptyPlayers.visibility = View.GONE

        players.forEachIndexed { index, player ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 10, 0, 10)
            }

            val tvName = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "${index + 1}.${player.namaPemain}"
                setTextColor(ContextCompat.getColor(this@DetailTimActivity, R.color.text_primary))
                textSize = 14f
            }

            val tvPos = TextView(this).apply {
                text = player.posisi
                setTextColor(ContextCompat.getColor(this@DetailTimActivity, R.color.primary_green))
                textSize = 12f
                setPadding(20, 6, 20, 6)
                setBackgroundResource(R.drawable.bg_badge_rounded)
                backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this@DetailTimActivity, R.color.level_pemula_bg)
                )
            }

            row.addView(tvName)
            row.addView(tvPos)
            binding.layoutPlayersList.addView(row)
        }
    }

    companion object {
        const val EXTRA_TEAM_ID = "extra_team_id"
    }
}
