package com.futsalmatch.app.ui.team

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.futsalmatch.app.R
import com.futsalmatch.app.data.SkillLevel
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.FragmentDaftarTimBinding
import com.futsalmatch.app.model.TeamSummary
import com.futsalmatch.app.util.TeamQueryHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// Halaman Katalog Daftar Tim lengkap dengan pencarian nama/kota, filter chip level, & Pull-to-Refresh
class DaftarTimFragment : Fragment() {

    private var _binding: FragmentDaftarTimBinding? = null
    private val binding get() = _binding!!

    private lateinit var teamAdapter: TeamAdapter
    private var allTeams: List<TeamSummary> = emptyList()
    private var selectedLevel: SkillLevel? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDaftarTimBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        setupSwipeRefresh()
        setupFilters()
        loadTeams(isSwipeRefresh = false)
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            loadTeams(isSwipeRefresh = false)
        }
    }

    private fun setupRecyclerView() {
        teamAdapter = TeamAdapter { summary ->
            val ctx = context ?: return@TeamAdapter
            val intent = Intent(ctx, DetailTimActivity::class.java).apply {
                putExtra(DetailTimActivity.EXTRA_TEAM_ID, summary.team.id)
            }
            startActivity(intent)
        }

        binding.rvDaftarTim.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = teamAdapter
        }
    }

    // Mengatur indikator warna dan listener Pull-to-Refresh
    private fun setupSwipeRefresh() {
        binding.swipeRefreshDaftarTim.setColorSchemeResources(
            R.color.primary_green,
            R.color.accent_gold
        )
        binding.swipeRefreshDaftarTim.setOnRefreshListener {
            loadTeams(isSwipeRefresh = true)
        }
    }

    private fun setupFilters() {
        // Pencarian real-time lokal terhadap daftar tim yang sudah dimuat dari Supabase
        binding.etSearchTeam.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                applyFilter()
            }
        })

        // Filter berdasarkan chip level skill
        binding.chipGroupLevel.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedLevel = when (checkedIds.firstOrNull()) {
                R.id.chipJago -> SkillLevel.JAGO
                R.id.chipSedang -> SkillLevel.SEDANG
                R.id.chipPemula -> SkillLevel.PEMULA
                else -> null
            }
            applyFilter()
        }
    }

    private fun loadTeams(isSwipeRefresh: Boolean) {
        if (!isSwipeRefresh) {
            binding.progressDaftarTim.visibility = View.VISIBLE
        }
        binding.tvEmptyDaftarTim.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                allTeams = SupabaseRepository.getTeamSummaries()
                val currentBinding = _binding ?: return@launch
                currentBinding.progressDaftarTim.visibility = View.GONE
                currentBinding.swipeRefreshDaftarTim.isRefreshing = false
                applyFilter()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _binding?.progressDaftarTim?.visibility = View.GONE
                _binding?.swipeRefreshDaftarTim?.isRefreshing = false
                context?.let { ctx ->
                    Toast.makeText(
                        ctx,
                        e.message ?: "Gagal memuat daftar tim.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    // Menerapkan filter pencarian nama/kota dan level skill ke RecyclerView
    private fun applyFilter() {
        val currentBinding = _binding ?: return
        val query = currentBinding.etSearchTeam.text?.toString().orEmpty()
        val filtered = TeamQueryHelper.filterTeams(
            teams = allTeams,
            query = query,
            selectedLevel = selectedLevel,
            includeNearby = false
        )

        teamAdapter.submitList(filtered)
        currentBinding.tvResultCount.text = "Menampilkan ${filtered.size} tim"
        currentBinding.tvEmptyDaftarTim.visibility =
            if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
