package com.futsalmatch.app.ui.team

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.futsalmatch.app.R
import com.futsalmatch.app.data.SkillLevel
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.FragmentCariLawanBinding
import com.futsalmatch.app.model.TeamSummary
import com.futsalmatch.app.util.SessionManager
import com.futsalmatch.app.util.TeamQueryHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// Halaman Matchmaking Cari Lawan: filter level berdekatan, kota, kecualikan tim sendiri, & Pull-to-Refresh
class CariLawanFragment : Fragment() {

    private var _binding: FragmentCariLawanBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager
    private lateinit var opponentAdapter: TeamAdapter

    private var allTeams: List<TeamSummary> = emptyList()
    private var cityOptions: List<String> = listOf(TeamQueryHelper.ALL_CITIES)
    private var selectedLevel: SkillLevel? = null
    private var selectedCity: String = TeamQueryHelper.ALL_CITIES
    private var hasAppliedInitialMemberLevel = false

    private val levelLabels = listOf("Semua Level", "Jago", "Sedang", "Pemula")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCariLawanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())

        setupRecyclerView()
        setupSwipeRefresh()
        setupLevelSpinner()
        setupCitySpinner(cityOptions)
        setupListeners()
        loadOpponents(isSwipeRefresh = false)
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            loadOpponents(isSwipeRefresh = false)
        }
    }

    private fun setupRecyclerView() {
        opponentAdapter = TeamAdapter { summary ->
            val ctx = context ?: return@TeamAdapter
            val intent = Intent(ctx, DetailTimActivity::class.java).apply {
                putExtra(DetailTimActivity.EXTRA_TEAM_ID, summary.team.id)
            }
            startActivity(intent)
        }

        binding.rvCariLawan.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = opponentAdapter
        }
    }

    // Mengatur warna indikator dan aksi Pull-to-Refresh untuk memuat ulang calon lawan
    private fun setupSwipeRefresh() {
        binding.swipeRefreshCariLawan.setColorSchemeResources(
            R.color.primary_green,
            R.color.accent_gold
        )
        binding.swipeRefreshCariLawan.setOnRefreshListener {
            loadOpponents(isSwipeRefresh = true)
        }
    }

    private fun setupLevelSpinner() {
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            levelLabels
        )
        binding.spinnerSkillLevel.adapter = adapter

        // Jika Member login, otomatis pilih level timnya agar langsung dapat rekomendasi lawan seimbang
        if (sessionManager.isLoggedIn() && !hasAppliedInitialMemberLevel) {
            hasAppliedInitialMemberLevel = true
            val myLevel = SkillLevel.fromValue(sessionManager.getSkillLevel())
            val defaultIndex = when (myLevel) {
                SkillLevel.JAGO -> 1
                SkillLevel.SEDANG -> 2
                SkillLevel.PEMULA -> 3
            }
            selectedLevel = myLevel
            binding.spinnerSkillLevel.setSelection(defaultIndex)
        }

        binding.spinnerSkillLevel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedLevel = when (position) {
                    1 -> SkillLevel.JAGO
                    2 -> SkillLevel.SEDANG
                    3 -> SkillLevel.PEMULA
                    else -> null
                }
                applyFilter()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun setupCitySpinner(cities: List<String>) {
        val ctx = context ?: return
        cityOptions = cities
        val adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            cityOptions
        )
        binding.spinnerCity.adapter = adapter

        val currentIndex = cityOptions.indexOfFirst { it.equals(selectedCity, ignoreCase = true) }
        if (currentIndex >= 0) {
            binding.spinnerCity.setSelection(currentIndex)
        }

        binding.spinnerCity.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedCity = cityOptions.getOrElse(position) { TeamQueryHelper.ALL_CITIES }
                applyFilter()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun setupListeners() {
        binding.etSearchOpponent.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                applyFilter()
            }
        })

        binding.switchNearbyLevel.setOnCheckedChangeListener { _, _ ->
            applyFilter()
        }

        binding.btnResetFilter.setOnClickListener {
            binding.etSearchOpponent.text?.clear()
            selectedLevel = null
            selectedCity = TeamQueryHelper.ALL_CITIES
            binding.spinnerSkillLevel.setSelection(0)
            binding.spinnerCity.setSelection(0)
            binding.switchNearbyLevel.isChecked = true
            applyFilter()
        }
    }

    private fun loadOpponents(isSwipeRefresh: Boolean) {
        if (!isSwipeRefresh) {
            binding.progressCariLawan.visibility = View.VISIBLE
        }
        binding.tvEmptyCariLawan.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                allTeams = SupabaseRepository.getTeamSummaries()
                val currentBinding = _binding ?: return@launch
                currentBinding.progressCariLawan.visibility = View.GONE
                currentBinding.swipeRefreshCariLawan.isRefreshing = false

                // Isi dropdown kota secara dinamis dari data tim yang tersedia di Supabase
                val extractedCities = TeamQueryHelper.extractCities(allTeams)
                setupCitySpinner(extractedCities)
                applyFilter()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _binding?.progressCariLawan?.visibility = View.GONE
                _binding?.swipeRefreshCariLawan?.isRefreshing = false
                context?.let { ctx ->
                    Toast.makeText(
                        ctx,
                        e.message ?: "Gagal memuat calon lawan.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    // Menyaring calon lawan dengan opsi level berdekatan dan mengecualikan tim sendiri jika login
    private fun applyFilter() {
        val currentBinding = _binding ?: return
        val query = currentBinding.etSearchOpponent.text?.toString().orEmpty()
        val includeNearby = currentBinding.switchNearbyLevel.isChecked
        val excludeId = if (sessionManager.isLoggedIn()) sessionManager.getTeamId() else null

        updateNearbyHint(includeNearby)

        val filtered = TeamQueryHelper.filterTeams(
            teams = allTeams,
            query = query,
            selectedLevel = selectedLevel,
            includeNearby = includeNearby,
            selectedCity = selectedCity,
            excludeTeamId = excludeId
        )

        opponentAdapter.submitList(filtered)
        currentBinding.tvOpponentCount.text = "Ditemukan ${filtered.size} calon lawan"
        currentBinding.tvEmptyCariLawan.visibility =
            if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun updateNearbyHint(includeNearby: Boolean) {
        val currentBinding = _binding ?: return
        val level = selectedLevel
        currentBinding.tvNearbyHint.text = when {
            level == null -> "Menampilkan semua level tim"
            includeNearby -> {
                val labels = level.getNearbyLevels().joinToString(", ") { it.label }
                "Filter level berdekatan aktif: $labels"
            }
            else -> "Hanya menampilkan level: ${level.label}"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
