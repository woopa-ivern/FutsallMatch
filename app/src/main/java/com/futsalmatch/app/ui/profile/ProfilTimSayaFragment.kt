package com.futsalmatch.app.ui.profile

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.futsalmatch.app.BaseActivity
import com.futsalmatch.app.R
import com.futsalmatch.app.data.SkillLevel
import com.futsalmatch.app.data.model.Match
import com.futsalmatch.app.data.model.Player
import com.futsalmatch.app.data.model.Team
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.FragmentProfilTimSayaBinding
import com.futsalmatch.app.model.ReviewWithReviewer
import com.futsalmatch.app.util.AvatarHelper
import com.futsalmatch.app.util.FormatUtil
import com.futsalmatch.app.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// Halaman Profil Tim Saya (khusus Member): info tim sendiri, rating, rekor M-S-K, anggota, Edit, & Logout
class ProfilTimSayaFragment : Fragment() {

    private var _binding: FragmentProfilTimSayaBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfilTimSayaBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())

        setupListeners()
        loadMyTeamProfile()
    }

    override fun onResume() {
        super.onResume()
        // Muat ulang setiap kali kembali dari EditTimActivity agar foto/nama/pemain terbaru langsung tampil
        if (_binding != null && sessionManager.isLoggedIn()) {
            loadMyTeamProfile()
        }
    }

    private fun setupListeners() {
        binding.btnEditProfile.setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            startActivity(Intent(ctx, EditTimActivity::class.java))
        }

        binding.btnLogout.setOnClickListener {
            showLogoutConfirmationDialog()
        }
    }

    // Mengambil data tim sendiri, anggota, daftar match, dan ulasan dari Supabase secara paralel
    private fun loadMyTeamProfile() {
        val teamId = sessionManager.getTeamId()
        if (teamId <= 0) return

        binding.progressProfile.visibility = View.VISIBLE
        binding.scrollProfileContent.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val teamDeferred = async { SupabaseRepository.getTeamById(teamId) }
                val playersDeferred = async { SupabaseRepository.getPlayersByTeam(teamId) }
                val matchesDeferred = async {
                    SupabaseRepository.getMatchHistoryWithTeams(teamId = teamId, onlyConfirmed = true)
                        .map { it.match }
                }
                val reviewsDeferred = async { SupabaseRepository.getReviewsForTeam(teamId) }

                val team = teamDeferred.await()
                val players = playersDeferred.await()
                val matches = matchesDeferred.await()
                val reviews = reviewsDeferred.await()

                val currentBinding = _binding ?: return@launch
                currentBinding.progressProfile.visibility = View.GONE

                if (team == null) {
                    context?.let { ctx ->
                        Toast.makeText(ctx, "Profil tim tidak ditemukan.", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                // Sinkronkan cache sesi lokal dengan data terbaru dari server
                sessionManager.updateTeamInfo(team)

                bindTeamHeader(currentBinding, team)
                bindStats(currentBinding, reviews, matches, teamId)
                bindPlayersList(currentBinding, players)

                currentBinding.scrollProfileContent.visibility = View.VISIBLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _binding?.progressProfile?.visibility = View.GONE
                context?.let { ctx ->
                    Toast.makeText(
                        ctx,
                        e.message ?: "Gagal memuat profil tim.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun bindTeamHeader(binding: FragmentProfilTimSayaBinding, team: Team) {
        val ctx = context ?: return
        val skill = SkillLevel.fromValue(team.skillLevel)

        AvatarHelper.loadTeamAvatar(binding.ivTeamAvatar, team.namaTim, team.fotoPath)
        binding.tvTeamName.text = team.namaTim
        binding.tvUsernameCaptain.text = "Akun Kapten: @${sessionManager.getUsername()}"
        binding.tvTeamCity.text = team.kota
        binding.tvWhatsappNumber.text = "WhatsApp: +${FormatUtil.normalizeWhatsapp(team.noWhatsapp)}"
        binding.tvTeamDescription.text = team.deskripsiSingkat.orEmpty().trim()
            .ifEmpty { "Belum ada deskripsi singkat tim." }

        binding.tvSkillBadge.text = skill.label
        binding.tvSkillBadge.setTextColor(ContextCompat.getColor(ctx, skill.textColorRes))
        binding.tvSkillBadge.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(ctx, skill.bgColorRes)
        )
    }

    // Menampilkan rata-rata rating 3 aspek serta statistik Main, Menang, Seri, dan Kalah
    private fun bindStats(
        binding: FragmentProfilTimSayaBinding,
        reviews: List<ReviewWithReviewer>,
        matches: List<Match>,
        teamId: Int
    ) {
        // Hitung statistik Menang-Seri-Kalah relatif terhadap tim yang sedang login
        var wins = 0
        var draws = 0
        var losses = 0
        matches.forEach { match ->
            val myScore = if (match.teamHomeId == teamId) match.skorHome else match.skorAway
            val oppScore = if (match.teamHomeId == teamId) match.skorAway else match.skorHome
            when {
                myScore > oppScore -> wins++
                myScore < oppScore -> losses++
                else -> draws++
            }
        }

        binding.tvTotalMatches.text = matches.size.toString()
        binding.tvStatWins.text = wins.toString()
        binding.tvStatDraws.text = draws.toString()
        binding.tvStatLosses.text = losses.toString()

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

    private fun bindPlayersList(binding: FragmentProfilTimSayaBinding, players: List<Player>) {
        val ctx = context ?: return
        binding.tvPlayersTitle.text = "Anggota Tim Saya (${players.size})"
        binding.layoutPlayersList.removeAllViews()

        if (players.isEmpty()) {
            binding.tvEmptyPlayers.visibility = View.VISIBLE
            return
        }
        binding.tvEmptyPlayers.visibility = View.GONE

        players.forEachIndexed { index, player ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 10, 0, 10)
            }

            val tvName = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "${index + 1}. ${player.namaPemain}"
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                textSize = 14f
            }

            val tvPos = TextView(ctx).apply {
                text = player.posisi
                setTextColor(ContextCompat.getColor(ctx, R.color.primary_green))
                textSize = 12f
                setPadding(20, 6, 20, 6)
                setBackgroundResource(R.drawable.bg_badge_rounded)
                backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.level_pemula_bg)
                )
            }

            row.addView(tvName)
            row.addView(tvPos)
            binding.layoutPlayersList.addView(row)
        }
    }

    // Dialog konfirmasi sebelum menghapus sesi login dan kembali ke Mode Tamu (4 menu)
    private fun showLogoutConfirmationDialog() {
        val ctx = context ?: return
        MaterialAlertDialogBuilder(ctx)
            .setTitle("Keluar dari Akun?")
            .setMessage("Kamu akan kembali ke Mode Tamu. Kamu bisa masuk lagi kapan saja menggunakan username dan password kapten.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Ya, Keluar") { _, _ ->
                sessionManager.clearSession()
                Toast.makeText(ctx, "Berhasil keluar. Sekarang dalam Mode Tamu.", Toast.LENGTH_SHORT).show()

                val intent = Intent(ctx, BaseActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
