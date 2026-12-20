package com.futsalmatch.app.auth

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.futsalmatch.app.BaseActivity
import com.futsalmatch.app.R
import com.futsalmatch.app.data.SkillLevel
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.ActivityRegisterBinding
import com.futsalmatch.app.databinding.ItemPlayerInputBinding
import com.futsalmatch.app.util.AvatarHelper
import com.futsalmatch.app.util.FormatUtil
import com.futsalmatch.app.util.ImageStorageUtil
import com.futsalmatch.app.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

// Halaman registrasi 3 langkah dengan validasi ketat username, nama pemain, ukuran foto, & konfirmasi keluar
class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private lateinit var sessionManager: SessionManager

    private var currentStep = 1
    private var selectedPhotoUri: Uri? = null

    // Menyimpan daftar binding baris input pemain agar mudah divalidasi dan dihapus
    private val playerRowBindings = mutableListOf<ItemPlayerInputBinding>()

    // State untuk fitur validasi real-time nama tim ganda dengan debounce 400ms
    private var teamNameCheckJob: Job? = null
    private var isCheckingTeamName = false
    private var isTeamNameAvailable = false
    private var lastCheckedTeamName = ""

    // Picker galeri modern dengan validasi batas ukuran foto maksimal 5 MB
    private val pickPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            if (!ImageStorageUtil.isPhotoSizeValid(this, uri)) {
                Toast.makeText(
                    this,
                    "Ukuran foto maksimal 5 MB. Silakan pilih foto yang lebih kecil.",
                    Toast.LENGTH_LONG
                ).show()
                return@registerForActivityResult
            }

            selectedPhotoUri = uri
            Glide.with(this)
                .load(uri)
                .apply(RequestOptions.circleCropTransform())
                .into(binding.ivTeamPhotoPreview)
            binding.btnRemovePhoto.visibility = View.VISIBLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)

        setupInitialState()
        setupBackProtection()
        setupListeners()
        setupRealtimeTeamNameValidation()
        renderStep()
    }

    // Menyiapkan avatar awal dan 5 baris pemain default pada Langkah 3
    private fun setupInitialState() {
        AvatarHelper.loadTeamAvatar(binding.ivTeamPhotoPreview, "FM", null)
        repeat(MIN_PLAYERS) {
            addPlayerRow()
        }
    }

    // Mencegah data registrasi hilang tidak sengaja saat user menekan tombol Back sistem/HP
    private fun setupBackProtection() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackNavigation()
            }
        })
    }

    private fun handleBackNavigation() {
        if (currentStep > 1) {
            currentStep--
            renderStep()
            return
        }

        if (hasUnsavedInput()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Batalkan Pendaftaran?")
                .setMessage("Data yang sudah kamu ketik di formulir pendaftaran akan hilang jika keluar sekarang.")
                .setNegativeButton("Lanjut Mengisi", null)
                .setPositiveButton("Ya, Batalkan") { _, _ -> finish() }
                .show()
        } else {
            finish()
        }
    }

    // Mengecek apakah kapten sudah mulai mengisi salah satu kolom formulir
    private fun hasUnsavedInput(): Boolean {
        val hasText = !binding.etUsername.text.isNullOrBlank() ||
                !binding.etPassword.text.isNullOrBlank() ||
                !binding.etTeamName.text.isNullOrBlank() ||
                !binding.etCity.text.isNullOrBlank() ||
                !binding.etWhatsapp.text.isNullOrBlank() ||
                selectedPhotoUri != null
        val hasPlayerText = playerRowBindings.any { !it.etPlayerName.text.isNullOrBlank() }
        return hasText || hasPlayerText
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            handleBackNavigation()
        }

        binding.tvGoToLogin.setOnClickListener {
            if (hasUnsavedInput()) {
                MaterialAlertDialogBuilder(this)
                    .setTitle("Kembali ke Halaman Masuk?")
                    .setMessage("Data pendaftaran yang sudah diisi akan dibatalkan.")
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Ya, Kembali") { _, _ -> finish() }
                    .show()
            } else {
                finish()
            }
        }

        binding.btnPickPhoto.setOnClickListener {
            pickPhotoLauncher.launch("image/*")
        }

        binding.btnRemovePhoto.setOnClickListener {
            selectedPhotoUri = null
            val currentName = binding.etTeamName.text?.toString()?.trim().ifNullOrEmpty("FM")
            AvatarHelper.loadTeamAvatar(binding.ivTeamPhotoPreview, currentName, null)
            binding.btnRemovePhoto.visibility = View.GONE
        }

        binding.btnAddPlayer.setOnClickListener {
            addPlayerRow()
        }

        binding.btnPrevStep.setOnClickListener {
            if (currentStep > 1) {
                currentStep--
                renderStep()
            }
        }

        binding.btnNextOrSubmit.setOnClickListener {
            when (currentStep) {
                1 -> validateStep1AndProceed()
                2 -> validateStep2AndProceed()
                3 -> validateStep3AndSubmit()
            }
        }
    }

    // Pengecekan real-time nama tim ganda ke Supabase dengan debounce 400ms
    private fun setupRealtimeTeamNameValidation() {
        binding.etTeamName.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                val inputName = s?.toString()?.trim().orEmpty()

                if (selectedPhotoUri == null) {
                    AvatarHelper.loadTeamAvatar(
                        binding.ivTeamPhotoPreview,
                        inputName.ifEmpty { "FM" },
                        null
                    )
                }

                teamNameCheckJob?.cancel()
                isTeamNameAvailable = false
                isCheckingTeamName = false
                binding.tilTeamName.error = null

                if (inputName.length < 3) {
                    binding.tvTeamNameStatus.visibility = View.GONE
                    return
                }

                isCheckingTeamName = true
                binding.tvTeamNameStatus.visibility = View.VISIBLE
                binding.tvTeamNameStatus.setTextColor(
                    ContextCompat.getColor(this@RegisterActivity, R.color.text_secondary)
                )
                binding.tvTeamNameStatus.text = "Mengecek ketersediaan nama tim..."

                teamNameCheckJob = lifecycleScope.launch {
                    try {
                        delay(400L)
                        val existing = SupabaseRepository.findTeamByNama(inputName)
                        lastCheckedTeamName = inputName

                        if (existing != null) {
                            isTeamNameAvailable = false
                            binding.tilTeamName.error = "Nama tim '${existing.namaTim}' sudah terdaftar"
                            binding.tvTeamNameStatus.setTextColor(
                                ContextCompat.getColor(this@RegisterActivity, R.color.status_error)
                            )
                            binding.tvTeamNameStatus.text = "Nama tim tidak tersedia"
                        } else {
                            isTeamNameAvailable = true
                            binding.tilTeamName.error = null
                            binding.tvTeamNameStatus.setTextColor(
                                ContextCompat.getColor(this@RegisterActivity, R.color.status_success)
                            )
                            binding.tvTeamNameStatus.text = "Nama tim tersedia"
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        isTeamNameAvailable = false
                        binding.tvTeamNameStatus.setTextColor(
                            ContextCompat.getColor(this@RegisterActivity, R.color.status_error)
                        )
                        binding.tvTeamNameStatus.text = "Gagal mengecek nama tim"
                    } finally {
                        isCheckingTeamName = false
                    }
                }
            }
        })
    }

    // Menampilkan section form, indikator langkah, dan teks tombol sesuai langkah aktif (1..3)
    private fun renderStep() {
        binding.layoutStep1.visibility = if (currentStep == 1) View.VISIBLE else View.GONE
        binding.layoutStep2.visibility = if (currentStep == 2) View.VISIBLE else View.GONE
        binding.layoutStep3.visibility = if (currentStep == 3) View.VISIBLE else View.GONE

        binding.progressStep.progress = currentStep
        binding.btnPrevStep.visibility = if (currentStep > 1) View.VISIBLE else View.GONE

        binding.tvStepIndicator.text = when (currentStep) {
            1 -> "Langkah 1 dari 3 • Akun Kapten"
            2 -> "Langkah 2 dari 3 • Data Tim"
            else -> "Langkah 3 dari 3 • Anggota Tim"
        }

        binding.btnNextOrSubmit.text = if (currentStep == 3) "Daftar Sekarang" else "Lanjut"
    }

    // Validasi Langkah 1: format username ketat (4-20 huruf/angka/underscore) & password min 6 karakter
    private fun validateStep1AndProceed() {
        val username = binding.etUsername.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()
        val confirm = binding.etConfirmPassword.text?.toString().orEmpty()

        binding.tilUsername.error = null
        binding.tilPassword.error = null
        binding.tilConfirmPassword.error = null

        var hasError = false
        if (!USERNAME_REGEX.matches(username)) {
            binding.tilUsername.error = "Gunakan 4–20 karakter (huruf, angka, atau garis bawah _)"
            hasError = true
        }
        if (password.length < 6) {
            binding.tilPassword.error = "Password minimal 6 karakter"
            hasError = true
        }
        if (confirm != password) {
            binding.tilConfirmPassword.error = "Konfirmasi password tidak sama"
            hasError = true
        }
        if (hasError) return

        // Samakan tampilan input username ke versi lowercase agar user tahu format tersimpannya
        binding.etUsername.setText(username)

        setLoading(true)
        lifecycleScope.launch {
            try {
                val existingUser = SupabaseRepository.findUserByUsername(username)
                setLoading(false)
                if (existingUser != null) {
                    binding.tilUsername.error = "Username '$username' sudah digunakan"
                } else {
                    currentStep = 2
                    renderStep()
                }
            } catch (e: Exception) {
                setLoading(false)
                Toast.makeText(
                    this@RegisterActivity,
                    e.message ?: "Gagal memeriksa username.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Validasi Langkah 2 (nama tim unik, kota minimal 2 huruf, dan format WhatsApp)
    private fun validateStep2AndProceed() {
        val teamName = binding.etTeamName.text?.toString()?.trim().orEmpty()
        val city = binding.etCity.text?.toString()?.trim().orEmpty()
        val whatsapp = binding.etWhatsapp.text?.toString()?.trim().orEmpty()

        binding.tilTeamName.error = null
        binding.tilCity.error = null
        binding.tilWhatsapp.error = null

        var hasError = false
        if (teamName.length < 3 || !teamName.any { it.isLetter() }) {
            binding.tilTeamName.error = "Nama tim minimal 3 karakter dan mengandung huruf"
            hasError = true
        }
        if (city.length < 2 || !city.any { it.isLetter() }) {
            binding.tilCity.error = "Nama kota tidak valid"
            hasError = true
        }
        if (!FormatUtil.isValidWhatsapp(whatsapp)) {
            binding.tilWhatsapp.error = "Nomor WhatsApp tidak valid (contoh: 081234567890)"
            hasError = true
        }
        if (hasError) return

        if (isCheckingTeamName) {
            Toast.makeText(this, "Sedang mengecek ketersediaan nama tim...", Toast.LENGTH_SHORT).show()
            return
        }

        if (isTeamNameAvailable && lastCheckedTeamName.equals(teamName, ignoreCase = true)) {
            currentStep = 3
            renderStep()
            return
        }

        setLoading(true)
        lifecycleScope.launch {
            try {
                val existing = SupabaseRepository.findTeamByNama(teamName)
                setLoading(false)
                if (existing != null) {
                    binding.tilTeamName.error = "Nama tim '${existing.namaTim}' sudah terdaftar"
                } else {
                    isTeamNameAvailable = true
                    lastCheckedTeamName = teamName
                    currentStep = 3
                    renderStep()
                }
            } catch (e: Exception) {
                setLoading(false)
                Toast.makeText(
                    this@RegisterActivity,
                    e.message ?: "Gagal memeriksa nama tim.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Menambahkan 1 baris input pemain ke container beserta tombol hapus berpenjagaan minimal 5 pemain
    private fun addPlayerRow() {
        val rowBinding = ItemPlayerInputBinding.inflate(
            layoutInflater,
            binding.layoutPlayersContainer,
            false
        )

        val positionAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            PLAYER_POSITIONS
        )
        rowBinding.spinnerPlayerPosition.adapter = positionAdapter

        val defaultPosIndex = playerRowBindings.size.coerceAtMost(PLAYER_POSITIONS.lastIndex)
        rowBinding.spinnerPlayerPosition.setSelection(defaultPosIndex)

        rowBinding.btnRemovePlayer.setOnClickListener {
            if (playerRowBindings.size <= MIN_PLAYERS) {
                Toast.makeText(
                    this,
                    "Minimal harus memiliki $MIN_PLAYERS pemain inti.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            playerRowBindings.remove(rowBinding)
            binding.layoutPlayersContainer.removeView(rowBinding.root)
            refreshPlayerRowsUi()
        }

        playerRowBindings.add(rowBinding)
        binding.layoutPlayersContainer.addView(rowBinding.root)
        refreshPlayerRowsUi()
    }

    private fun refreshPlayerRowsUi() {
        val canRemove = playerRowBindings.size > MIN_PLAYERS
        playerRowBindings.forEachIndexed { index, row ->
            row.tvPlayerNumber.text = "Pemain #${index + 1}"
            row.btnRemovePlayer.alpha = if (canRemove) 1.0f else 0.35f
        }
        binding.tvPlayerCountInfo.text =
            "Jumlah baris pemain: ${playerRowBindings.size} (Minimal $MIN_PLAYERS pemain inti)"
    }

    // Validasi Langkah 3: minimal 5 pemain, min 2 karakter berhuruf, & anti-duplikat nama dalam 1 tim
    private fun validateStep3AndSubmit() {
        if (playerRowBindings.size < MIN_PLAYERS) {
            Toast.makeText(
                this,
                "Minimal harus mengisi $MIN_PLAYERS pemain inti.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val players = mutableListOf<Pair<String, String>>()
        val seenNames = mutableSetOf<String>()
        var hasPlayerError = false

        playerRowBindings.forEach { row ->
            val name = row.etPlayerName.text?.toString()?.trim().orEmpty()
            val normalizedKey = name.lowercase(Locale.ROOT)
            val position = row.spinnerPlayerPosition.selectedItem?.toString() ?: "Flank"

            when {
                name.length < 2 -> {
                    row.tilPlayerName.error = "Nama pemain minimal 2 karakter"
                    hasPlayerError = true
                }
                !name.any { it.isLetter() } -> {
                    row.tilPlayerName.error = "Nama pemain harus mengandung huruf"
                    hasPlayerError = true
                }
                !seenNames.add(normalizedKey) -> {
                    row.tilPlayerName.error = "Nama pemain tidak boleh duplikat"
                    hasPlayerError = true
                }
                else -> {
                    row.tilPlayerName.error = null
                    players.add(Pair(name, position))
                }
            }
        }

        if (hasPlayerError) {
            Toast.makeText(
                this,
                "Periksa kembali daftar nama pemain yang bertanda merah.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val username = binding.etUsername.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()
        val teamName = binding.etTeamName.text?.toString()?.trim().orEmpty()
        val city = binding.etCity.text?.toString()?.trim().orEmpty()
        val whatsapp = FormatUtil.normalizeWhatsapp(binding.etWhatsapp.text?.toString().orEmpty())
        val description = binding.etDescription.text?.toString()?.trim().orEmpty()
        val skillLevel = when (binding.rgSkillLevel.checkedRadioButtonId) {
            R.id.rbJago -> SkillLevel.JAGO.value
            R.id.rbPemula -> SkillLevel.PEMULA.value
            else -> SkillLevel.SEDANG.value
        }

        // Kompresi dan salin foto pilihan ke penyimpanan internal jika kapten memilih foto
        val savedPhotoPath = if (selectedPhotoUri != null) {
            val path = ImageStorageUtil.savePhotoFromUri(this, selectedPhotoUri!!, null)
            if (path == null) {
                Toast.makeText(
                    this,
                    "Gagal memproses foto tim (pastikan format gambar valid & maks 5 MB).",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            path
        } else {
            null
        }

        setLoading(true)
        lifecycleScope.launch {
            try {
                val (createdUser, createdTeam) = SupabaseRepository.registerTeamWithCaptain(
                    username = username,
                    rawPassword = password,
                    namaTim = teamName,
                    kota = city,
                    skillLevel = skillLevel,
                    noWhatsapp = whatsapp,
                    deskripsiSingkat = description,
                    fotoPath = savedPhotoPath,
                    players = players
                )

                sessionManager.saveSession(createdUser, createdTeam)
                Toast.makeText(
                    this@RegisterActivity,
                    "Pendaftaran tim '${createdTeam.namaTim}' berhasil!",
                    Toast.LENGTH_SHORT
                ).show()

                val intent = Intent(this@RegisterActivity, BaseActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
                finish()
            } catch (e: Exception) {
                ImageStorageUtil.deletePhotoFile(savedPhotoPath)
                setLoading(false)
                Toast.makeText(
                    this@RegisterActivity,
                    e.message ?: "Gagal mendaftar. Coba lagi.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        binding.progressRegister.visibility = if (isLoading) View.VISIBLE else View.GONE
        binding.btnNextOrSubmit.isEnabled = !isLoading
        binding.btnPrevStep.isEnabled = !isLoading
    }

    private fun String?.ifNullOrEmpty(defaultValue: String): String {
        return if (this.isNullOrBlank()) defaultValue else this
    }

    companion object {
        private const val MIN_PLAYERS = 5
        private val USERNAME_REGEX = Regex("^[a-z0-9_]{4,20}$")
        private val PLAYER_POSITIONS = listOf("Kiper", "Anchor", "Flank", "Pivot")
    }
}
