package com.futsalmatch.app.ui.match

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.futsalmatch.app.data.model.Team
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.ActivityTambahMatchBinding
import com.futsalmatch.app.util.FormatUtil
import com.futsalmatch.app.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.util.Calendar

// Halaman pencatatan pertandingan baru dengan proteksi tanggal masa depan, skor wajar (0-50), & konfirmasi batal
class TambahMatchActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTambahMatchBinding
    private lateinit var sessionManager: SessionManager

    private var opponentTeams: List<Team> = emptyList()
    private var selectedDateMillis: Long = System.currentTimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTambahMatchBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)
        if (!sessionManager.isLoggedIn()) {
            Toast.makeText(this, "Silakan login terlebih dahulu.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setupInitialUi()
        setupBackProtection()
        setupListeners()
        loadOpponentTeams()
    }

    private fun setupInitialUi() {
        binding.tvMyTeamName.text = sessionManager.getTeamName()
        binding.etMatchDate.setText(FormatUtil.formatDate(selectedDateMillis))
    }

    // Mencegah data match yang sedang diketik hilang tidak sengaja saat menekan tombol Back HP
    private fun setupBackProtection() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackNavigation()
            }
        })
    }

    private fun handleBackNavigation() {
        val hasInput = !binding.etScoreHome.text.isNullOrBlank() ||
                !binding.etScoreAway.text.isNullOrBlank() ||
                !binding.etLocation.text.isNullOrBlank()

        if (hasInput) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Batalkan Pencatatan Match?")
                .setMessage("Data skor dan lokasi yang sudah diisi tidak akan disimpan.")
                .setNegativeButton("Lanjut Mengisi", null)
                .setPositiveButton("Ya, Batalkan") { _, _ -> finish() }
                .show()
        } else {
            finish()
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { handleBackNavigation() }

        binding.etMatchDate.setOnClickListener { showDatePicker() }
        binding.tilMatchDate.setEndIconOnClickListener { showDatePicker() }

        binding.btnSaveMatch.setOnClickListener { validateAndSaveMatch() }
    }

    // Mengambil seluruh daftar tim lawan dari Supabase (mengecualikan tim sendiri)
    private fun loadOpponentTeams() {
        val myTeamId = sessionManager.getTeamId()
        binding.progressOpponents.visibility = View.VISIBLE
        binding.btnSaveMatch.isEnabled = false

        lifecycleScope.launch {
            try {
                val allTeams = SupabaseRepository.getAllTeams()
                opponentTeams = allTeams.filter { it.id != myTeamId }

                binding.progressOpponents.visibility = View.GONE
                if (opponentTeams.isEmpty()) {
                    Toast.makeText(
                        this@TambahMatchActivity,
                        "Belum ada tim lawan lain yang terdaftar.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                val labels = opponentTeams.map { "${it.namaTim} (${it.kota} • ${it.skillLevel})" }
                val adapter = ArrayAdapter(
                    this@TambahMatchActivity,
                    android.R.layout.simple_spinner_dropdown_item,
                    labels
                )
                binding.spinnerOpponent.adapter = adapter
                binding.btnSaveMatch.isEnabled = true
            } catch (e: Exception) {
                binding.progressOpponents.visibility = View.GONE
                Toast.makeText(
                    this@TambahMatchActivity,
                    e.message ?: "Gagal memuat daftar tim lawan.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Membuka DatePickerDialog dengan batas maksimal hari ini agar tidak bisa mencatat match masa depan
    private fun showDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
        val dialog = DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                // Pastikan tanggal terpilih tidak melebihi akhir hari ini
                if (picked.timeInMillis > getEndOfTodayMillis()) {
                    Toast.makeText(
                        this,
                        "Tanggal pertandingan tidak boleh melebihi hari ini.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@DatePickerDialog
                }

                selectedDateMillis = picked.timeInMillis
                binding.tilMatchDate.error = null
                binding.etMatchDate.setText(FormatUtil.formatDate(selectedDateMillis))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )

        // Kunci tanggal di kalender agar tanggal besok dan seterusnya tidak bisa diklik
        dialog.datePicker.maxDate = getEndOfTodayMillis()
        dialog.show()
    }

    // Mengembalikan timestamp akhir hari ini (23:59:59) sebagai batas atas tanggal pertandingan
    private fun getEndOfTodayMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    // Validasi skor (0-50), tanggal (maksimal hari ini), dan lokasi sebelum simpan ke Supabase
    private fun validateAndSaveMatch() {
        if (opponentTeams.isEmpty()) {
            Toast.makeText(this, "Pilih tim lawan terlebih dahulu.", Toast.LENGTH_SHORT).show()
            return
        }

        val scoreHomeText = binding.etScoreHome.text?.toString()?.trim().orEmpty()
        val scoreAwayText = binding.etScoreAway.text?.toString()?.trim().orEmpty()
        val location = binding.etLocation.text?.toString()?.trim().orEmpty()

        binding.tilScoreHome.error = null
        binding.tilScoreAway.error = null
        binding.tilMatchDate.error = null
        binding.tilLocation.error = null

        val scoreHome = scoreHomeText.toIntOrNull()
        val scoreAway = scoreAwayText.toIntOrNull()

        var hasError = false
        if (scoreHome == null || scoreHome !in 0..MAX_SCORE) {
            binding.tilScoreHome.error = "Skor harus 0–$MAX_SCORE"
            hasError = true
        }
        if (scoreAway == null || scoreAway !in 0..MAX_SCORE) {
            binding.tilScoreAway.error = "Skor harus 0–$MAX_SCORE"
            hasError = true
        }
        if (selectedDateMillis > getEndOfTodayMillis()) {
            binding.tilMatchDate.error = "Tanggal tidak boleh di masa depan"
            hasError = true
        }
        if (location.length < 3 || !location.any { it.isLetter() }) {
            binding.tilLocation.error = "Lokasi minimal 3 karakter dan mengandung huruf"
            hasError = true
        }
        if (hasError) return

        val selectedOpponent = opponentTeams[binding.spinnerOpponent.selectedItemPosition]
        val myTeamId = sessionManager.getTeamId()

        // Pengaman lapis kedua agar mustahil bertanding melawan tim sendiri
        if (selectedOpponent.id == myTeamId) {
            Toast.makeText(this, "Tidak bisa mencatat pertandingan melawan tim sendiri.", Toast.LENGTH_SHORT).show()
            return
        }

        setSaving(true)
        lifecycleScope.launch {
            try {
                SupabaseRepository.insertMatch(
                    teamHomeId = myTeamId,
                    teamAwayId = selectedOpponent.id,
                    skorHome = scoreHome!!,
                    skorAway = scoreAway!!,
                    tanggal = selectedDateMillis,
                    lokasi = location
                )

                Toast.makeText(
                    this@TambahMatchActivity,
                    "Pertandingan dicatat! Menunggu konfirmasi dari ${selectedOpponent.namaTim}.",
                    Toast.LENGTH_LONG
                ).show()

                finish()
            } catch (e: Exception) {
                setSaving(false)
                Toast.makeText(
                    this@TambahMatchActivity,
                    e.message ?: "Gagal menyimpan pertandingan.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun setSaving(isSaving: Boolean) {
        binding.progressSaveMatch.visibility = if (isSaving) View.VISIBLE else View.GONE
        binding.btnSaveMatch.isEnabled = !isSaving
    }

    companion object {
        private const val MAX_SCORE = 50
    }
}
