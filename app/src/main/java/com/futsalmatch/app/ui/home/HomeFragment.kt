package com.futsalmatch.app.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.futsalmatch.app.BaseActivity
import com.futsalmatch.app.R
import com.futsalmatch.app.auth.LoginActivity
import com.futsalmatch.app.data.SkillLevel
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.FragmentHomeBinding
import com.futsalmatch.app.ui.team.DetailTimActivity
import com.futsalmatch.app.ui.team.TeamAdapter
import com.futsalmatch.app.util.SessionManager
import com.futsalmatch.app.util.TeamQueryHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// Halaman Beranda: Hero Banner Wave, pengingat konfirmasi dua arah & review, statistik level, & top rating
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager
    private lateinit var topTeamsAdapter: TeamAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())

        setupBanner()
        setupRecyclerView()
        setupSwipeRefresh()
        setupListeners()
        loadHomeData(isSwipeRefresh = false)
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            setupBanner()
            loadHomeData(isSwipeRefresh = false)
        }
    }

    private fun setupBanner() {
        if (sessionManager.isLoggedIn()) {
            binding.tvGreetingTitle.text = "Halo, ${sessionManager.getTeamName()}!"
            binding.tvGreetingSubtitle.text = "Siap cari lawan tanding seimbang minggu ini?"
            binding.btnBannerAction.text = "Cari Lawan"
        } else {
            binding.tvGreetingTitle.text = "Selamat Datang di FutsalMatch"
            binding.tvGreetingSubtitle.text = "Temukan lawan sparring seimbang di kotamu"
            binding.btnBannerAction.text = "Masuk / Daftar Tim"
        }
    }

    private fun setupRecyclerView() {
        topTeamsAdapter = TeamAdapter { summary ->
            val ctx = context ?: return@TeamAdapter
            val intent = Intent(ctx, DetailTimActivity::class.java).apply {
                putExtra(DetailTimActivity.EXTRA_TEAM_ID, summary.team.id)
            }
            startActivity(intent)
        }

        binding.rvTopTeams.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = topTeamsAdapter
        }
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefreshHome.setColorSchemeResources(
            R.color.primary_green,
            R.color.accent_gold
        )
        binding.swipeRefreshHome.setOnRefreshListener {
            setupBanner()
            loadHomeData(isSwipeRefresh = true)
        }
    }

    private fun setupListeners() {
        binding.btnBannerAction.setOnClickListener {
            if (sessionManager.isLoggedIn()) {
                (activity as? BaseActivity)?.navigateToTab(R.id.nav_search)
            } else {
                val ctx = context ?: return@setOnClickListener
                startActivity(Intent(ctx, LoginActivity::class.java))
            }
        }

        binding.tvSeeAllTeams.setOnClickListener {
            (activity as? BaseActivity)?.navigateToTab(R.id.nav_teams)
        }

        binding.btnOpenPendingConfirm.setOnClickListener {
            (activity as? BaseActivity)?.navigateToTab(R.id.nav_history)
        }

        binding.btnOpenPendingReview.setOnClickListener {
            (activity as? BaseActivity)?.navigateToTab(R.id.nav_history)
        }
    }

    // Mengambil ringkasan tim, pengingat konfirmasi dua arah, dan pengingat review secara paralel
    private fun loadHomeData(isSwipeRefresh: Boolean) {
        if (!isSwipeRefresh) {
            binding.progressHome.visibility = View.VISIBLE
        }
        binding.tvEmptyTopTeams.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val summariesDeferred = async { SupabaseRepository.getTeamSummaries() }
                val pendingConfirmDeferred = async {
                    if (sessionManager.isLoggedIn()) {
                        SupabaseRepository.getPendingConfirmationsForTeam(sessionManager.getTeamId())
                    } else {
                        emptyList()
                    }
                }
                val unreviewedDeferred = async {
                    if (sessionManager.isLoggedIn()) {
                        SupabaseRepository.getUnreviewedMatchesForTeam(sessionManager.getTeamId())
                    } else {
                        emptyList()
                    }
                }

                val summaries = summariesDeferred.await()
                val pendingConfirmations = pendingConfirmDeferred.await()
                val unreviewedMatches = unreviewedDeferred.await()

                val currentBinding = _binding ?: return@launch
                currentBinding.progressHome.visibility = View.GONE
                currentBinding.swipeRefreshHome.isRefreshing = false

                // Tampilkan jumlah tim per level skill
                val counts = TeamQueryHelper.countByLevel(summaries)
                currentBinding.tvCountJago.text = (counts[SkillLevel.JAGO] ?: 0).toString()
                currentBinding.tvCountSedang.text = (counts[SkillLevel.SEDANG] ?: 0).toString()
                currentBinding.tvCountPemula.text = (counts[SkillLevel.PEMULA] ?: 0).toString()

                // Tampilkan tim dengan rating tertinggi
                val topTeams = TeamQueryHelper.getTopRatedTeams(summaries, limit = 5)
                topTeamsAdapter.submitList(topTeams)
                currentBinding.tvEmptyTopTeams.visibility =
                    if (topTeams.isEmpty()) View.VISIBLE else View.GONE

                // Kartu pengingat Konfirmasi Match Masuk (kita sebagai team_away)
                if (sessionManager.isLoggedIn() && pendingConfirmations.isNotEmpty()) {
                    currentBinding.cardPendingConfirmation.visibility = View.VISIBLE
                    currentBinding.tvPendingConfirmTitle.text =
                        "Konfirmasi Match Masuk (${pendingConfirmations.size})"
                    currentBinding.tvPendingConfirmSubtitle.text =
                        "Ada ${pendingConfirmations.size} skor pertandingan dari lawan yang menunggu persetujuan tim kamu."
                } else {
                    currentBinding.cardPendingConfirmation.visibility = View.GONE
                }

                // Kartu pengingat Review (hanya untuk match yang sudah CONFIRMED)
                if (sessionManager.isLoggedIn() && unreviewedMatches.isNotEmpty()) {
                    currentBinding.cardPendingReview.visibility = View.VISIBLE
                    currentBinding.tvPendingReviewTitle.text =
                        "Perlu direview (${unreviewedMatches.size})"
                    currentBinding.tvPendingReviewSubtitle.text =
                        "Ada ${unreviewedMatches.size} pertandingan terkonfirmasi yang menunggu ulasan permanen."
                } else {
                    currentBinding.cardPendingReview.visibility = View.GONE
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _binding?.progressHome?.visibility = View.GONE
                _binding?.swipeRefreshHome?.isRefreshing = false
                context?.let { ctx ->
                    Toast.makeText(
                        ctx,
                        e.message ?: "Gagal memuat data Beranda.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
