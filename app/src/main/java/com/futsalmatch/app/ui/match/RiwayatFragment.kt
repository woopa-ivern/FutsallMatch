package com.futsalmatch.app.ui.match

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.futsalmatch.app.R
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.FragmentRiwayatBinding
import com.futsalmatch.app.model.MatchWithTeams
import com.futsalmatch.app.util.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// Halaman Riwayat Pertandingan khusus Member: filter konfirmasi dua arah, filter review, FAB '+', & Pull-to-Refresh
class RiwayatFragment : Fragment() {

    private var _binding: FragmentRiwayatBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager
    private lateinit var matchAdapter: MatchHistoryAdapter

    private var allMatches: List<MatchWithTeams> = emptyList()
    private var currentFilter = FilterMode.ALL

    private enum class FilterMode { ALL, PENDING_CONFIRM, NEED_REVIEW, REVIEWED }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRiwayatBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())

        setupHeader()
        setupRecyclerView()
        setupSwipeRefresh()
        setupListeners()
        loadMatches(isSwipeRefresh = false)
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            loadMatches(isSwipeRefresh = false)
        }
    }

    private fun setupHeader() {
        val teamName = sessionManager.getTeamName()
        if (teamName.isNotBlank()) {
            binding.tvRiwayatSubtitle.text = "Riwayat sparring tim $teamName"
        }
    }

    private fun setupRecyclerView() {
        matchAdapter = MatchHistoryAdapter(
            myTeamId = sessionManager.getTeamId(),
            onMatchClick = { item ->
                val ctx = context ?: return@MatchHistoryAdapter
                val intent = Intent(ctx, DetailMatchActivity::class.java).apply {
                    putExtra(DetailMatchActivity.EXTRA_MATCH_ID, item.match.id)
                }
                startActivity(intent)
            },
            onQuickReviewClick = { item ->
                val ctx = context ?: return@MatchHistoryAdapter
                val intent = Intent(ctx, FormReviewActivity::class.java).apply {
                    putExtra(FormReviewActivity.EXTRA_MATCH_ID, item.match.id)
                }
                startActivity(intent)
            }
        )

        binding.rvMatchHistory.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = matchAdapter
        }
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefreshRiwayat.setColorSchemeResources(
            R.color.primary_green,
            R.color.accent_gold
        )
        binding.swipeRefreshRiwayat.setOnRefreshListener {
            loadMatches(isSwipeRefresh = true)
        }
    }

    private fun setupListeners() {
        binding.fabAddMatch.setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            startActivity(Intent(ctx, TambahMatchActivity::class.java))
        }

        binding.chipGroupMatchFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            currentFilter = when (checkedIds.firstOrNull()) {
                R.id.chipMatchPending -> FilterMode.PENDING_CONFIRM
                R.id.chipMatchNeedReview -> FilterMode.NEED_REVIEW
                R.id.chipMatchReviewed -> FilterMode.REVIEWED
                else -> FilterMode.ALL
            }
            applyFilter()
        }
    }

    private fun loadMatches(isSwipeRefresh: Boolean) {
        val teamId = sessionManager.getTeamId()
        if (teamId <= 0) {
            binding.swipeRefreshRiwayat.isRefreshing = false
            binding.tvEmptyRiwayat.visibility = View.VISIBLE
            return
        }

        if (!isSwipeRefresh) {
            binding.progressRiwayat.visibility = View.VISIBLE
        }
        binding.tvEmptyRiwayat.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                allMatches = SupabaseRepository.getMatchHistoryWithTeams(teamId = teamId)
                val currentBinding = _binding ?: return@launch
                currentBinding.progressRiwayat.visibility = View.GONE
                currentBinding.swipeRefreshRiwayat.isRefreshing = false
                applyFilter()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _binding?.progressRiwayat?.visibility = View.GONE
                _binding?.swipeRefreshRiwayat?.isRefreshing = false
                context?.let { ctx ->
                    Toast.makeText(
                        ctx,
                        e.message ?: "Gagal memuat riwayat pertandingan.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun applyFilter() {
        val currentBinding = _binding ?: return
        val myTeamId = sessionManager.getTeamId()
        val filtered = when (currentFilter) {
            FilterMode.ALL -> allMatches
            FilterMode.PENDING_CONFIRM -> allMatches.filter { it.match.isPending }
            FilterMode.NEED_REVIEW -> allMatches.filter { it.match.isConfirmed && !it.hasReviewedBy(myTeamId) }
            FilterMode.REVIEWED -> allMatches.filter { it.match.isConfirmed && it.hasReviewedBy(myTeamId) }
        }

        matchAdapter.submitList(filtered)
        currentBinding.tvMatchCount.text = "${filtered.size} pertandingan"
        currentBinding.tvEmptyRiwayat.visibility =
            if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }


    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
