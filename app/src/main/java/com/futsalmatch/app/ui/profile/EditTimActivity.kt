package com.futsalmatch.app.ui.profile

import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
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
import com.futsalmatch.app.R
import com.futsalmatch.app.data.SkillLevel
import com.futsalmatch.app.data.model.Player
import com.futsalmatch.app.data.model.Team
import com.futsalmatch.app.data.supabase.SupabaseConfig
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.ActivityEditTimBinding
import com.futsalmatch.app.databinding.ItemPlayerInputBinding
import com.futsalmatch.app.util.AvatarHelper
import com.futsalmatch.app.util.FormatUtil
import com.futsalmatch.app.util.ImageStorageUtil
import com.futsalmatch.app.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

// Halaman Edit Profil & Anggota Tim: validasi real-time, anti-duplikat pemain, batas foto 5 MB, & konfirmasi batal
class EditTimActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEditTimBinding
    private lateinit var sessionManager: SessionManager

    private var teamId: Int = -1
    private var originalTeam: Team? = null
    private var originalPlayers: List<Pair<String, String>> = emptyList()
    private var originalTeamName: String = ""
    private var originalPhotoPath: String? = null

    // State perubahan foto lokal
    private var newSelectedPhotoUri: Uri? = null
    private var isPhotoMarkedForRemoval: Boolean = false

    // Daftar baris input pemain dinamis
    private val playerRowBindings = mutableListOf<ItemPlayerInputBinding>()

    // State validasi real-time nama tim ganda (debounce 400ms)
    private var teamNameCheckJob: Job? = null
    private var isCheckingTeamName = false
    private var isTeamNameAvailable = true
    private var lastCheckedTeamName = ""
    private var isInitialPopulation = true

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

            newSelectedPhotoUri = uri
            isPhotoMarkedForRemoval = false
            Glide.with(this)
                .load(uri)
                .apply(RequestOptions.circleCropTransform())
                .into(binding.ivTeamPhotoPreview)
            binding.btnRemovePhoto.visibility = View.VISIBLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEditTimBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)
        teamId = sessionManager.getTeamId()

        if (!sessionManager.isLoggedIn() || teamId <= 0) {
            Toast.makeText(this, "Sesi tidak valid.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setupBackProtection()
        setupListeners()
        setupRealtimeTeamNameValidation()
        loadCurrentTeamData()
    }

    // Mencegah perubahan edit profil hilang tidak sengaja saat menekan tombol Back HP
    private fun setupBackProtection() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackNavigation()
            }
        })
    }

    private fun handleBackNavigation() {
        if (hasUnsavedChanges()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Buang Perubahan?")
                .setMessage("Perubahan pada profil atau anggota tim belum disimpan. Yakin ingin keluar?")
                .setNegativeButton("Lanjut Edit", null)
                .setPositiveButton("Ya, Buang") { _, _ -> finish() }
                .show()
        } else {
            finish()
        }
    }

    // Membandingkan isi form saat ini dengan data asli dari Supabase untuk mendeteksi perubahan
    private fun hasUnsavedChanges(): Boolean {
        val team = originalTeam ?: return false
        val currentSkill = when (binding.rgSkillLevel.checkedRadioButtonId) {
            R.id.rbJago -> SkillLevel.JAGO.value
            R.id.rbPemula -> SkillLevel.PEMULA.value
            else -> SkillLevel.SEDANG.value
        }

        val profileChanged = binding.etTeamName.text?.toString()?.trim().orEmpty() != team.namaTim ||
                binding.etCity.text?.toString()?.trim().orEmpty() != team.kota ||
                binding.etWhatsapp.text?.toString()?.trim().orEmpty() != team.noWhatsapp ||
                binding.etDescription.text?.toString()?.trim().orEmpty() != team.deskripsiSingkat.orEmpty().trim() ||
                !currentSkill.equals(team.skillLevel, ignoreCase = true) ||
                newSelectedPhotoUri != null ||
                isPhotoMarkedForRemoval

        if (profileChanged) return true

        val currentPlayers = playerRowBindings.map { row ->
            Pair(
                row.etPlayerName.text?.toString()?.trim().orEmpty(),
                row.spinnerPlayerPosition.selectedItem?.toString() ?: "Flank"
            )
        }
        return currentPlayers != originalPlayers
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { handleBackNavigation() }

        binding.btnPickPhoto.setOnClickListener {
            pickPhotoLauncher.launch("image/*")
        }

        binding.btnRemovePhoto.setOnClickListener {
            newSelectedPhotoUri = null
            isPhotoMarkedForRemoval = true
            val currentName = binding.etTeamName.text?.toString()?.trim().orEmpty().ifEmpty { "FM" }
            AvatarHelper.loadTeamAvatar(binding.ivTeamPhotoPreview, currentName, null)
            binding.btnRemovePhoto.visibility = View.GONE
        }

        binding.btnAddPlayer.setOnClickListener {
            addPlayerRow()
        }

        binding.btnSaveChanges.setOnClickListener {
            validateAndSaveChanges()
        }
    }

    // Validasi real-time nama tim ganda dengan mengecualikan ID tim sendiri (excludeTeamId = teamId)
    private fun setupRealtimeTeamNameValidation() {
        binding.etTeamName.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                if (isInitialPopulation) return

                val inputName = s?.toString()?.trim().orEmpty()

                val hasActivePhoto = newSelectedPhotoUri != null ||
                        (!isPhotoMarkedForRemoval && ImageStorageUtil.isPhotoExists(originalPhotoPath))
                if (!hasActivePhoto) {
                    AvatarHelper.loadTeamAvatar(
                        binding.ivTeamPhotoPreview,
                        inputName.ifEmpty { "FM" },
                        null
                    )
                }

                teamNameCheckJob?.cancel()
                binding.tilTeamName.error = null
                isCheckingTeamName = false

                if (inputName.equals(originalTeamName, ignoreCase = true) && inputName.length >= 3) {
                    isTeamNameAvailable = true
                    lastCheckedTeamName = inputName
                    binding.tvTeamNameStatus.visibility = View.GONE
                    return
                }

                isTeamNameAvailable = false
                if (inputName.length < 3) {
                    binding.tvTeamNameStatus.visibility = View.GONE
                    return
                }

                isCheckingTeamName = true
                binding.tvTeamNameStatus.visibility = View.VISIBLE
                binding.tvTeamNameStatus.setTextColor(
                    ContextCompat.getColor(this@EditTimActivity, R.color.text_secondary)
                )
                binding.tvTeamNameStatus.text = "Mengecek ketersediaan nama tim..."

                teamNameCheckJob = lifecycleScope.launch {
                    try {
                        delay(400L)
                        val existing = SupabaseRepository.findTeamByNama(
                            namaTim = inputName,
                            excludeTeamId = teamId
                        )
                        lastCheckedTeamName = inputName

                        if (existing != null) {
                            isTeamNameAvailable = false
                            binding.tilTeamName.error = "Nama tim '${existing.namaTim}' sudah terdaftar"
                            binding.tvTeamNameStatus.setTextColor(
                                ContextCompat.getColor(this@EditTimActivity, R.color.status_error)
                            )
                            binding.tvTeamNameStatus.text = "Nama tim tidak tersedia"
                        } else {
                            isTeamNameAvailable = true
                            binding.tilTeamName.error = null
                            binding.tvTeamNameStatus.setTextColor(
                                ContextCompat.getColor(this@EditTimActivity, R.color.status_success)
                            )
                            binding.tvTeamNameStatus.text = "Nama tim tersedia"
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        isTeamNameAvailable = false
                        binding.tvTeamNameStatus.setTextColor(
                            ContextCompat.getColor(this@EditTimActivity, R.color.status_error)
                        )
                        binding.tvTeamNameStatus.text = "Gagal mengecek nama tim"
                    } finally {
                        isCheckingTeamName = false
                    }
                }
            }
        })
    }

    // Memuat data profil tim dan daftar pemain saat ini dari Supabase untuk mengisi form edit
    private fun loadCurrentTeamData() {
        binding.progressLoadEdit.visibility = View.VISIBLE
        binding.scrollEditContent.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val teamDeferred = async { SupabaseRepository.getTeamById(teamId) }
                val playersDeferred = async { SupabaseRepository.getPlayersByTeam(teamId) }

                val team = teamDeferred.await()
                if (team == null) {
                    Toast.makeText(
                        this@EditTimActivity,
                        "Data tim tidak ditemukan.",
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                    return@launch
                }

                val players = playersDeferred.await()
                populateForm(team, players)

                binding.progressLoadEdit.visibility = View.GONE
                binding.scrollEditContent.visibility = View.VISIBLE
            } catch (e: Exception) {
                binding.progressLoadEdit.visibility = View.GONE
                Toast.makeText(
                    this@EditTimActivity,
                    e.message ?: "Gagal memuat data tim.",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }
        }
    }

    private fun populateForm(team: Team, players: List<Player>) {
        isInitialPopulation = true

        originalTeam = team
        originalPlayers = players.map { Pair(it.namaPemain.trim(), it.posisi.trim()) }
        originalTeamName = team.namaTim
        originalPhotoPath = team.fotoPath
        lastCheckedTeamName = team.namaTim
        isTeamNameAvailable = true

        AvatarHelper.loadTeamAvatar(binding.ivTeamPhotoPreview, team.namaTim, team.fotoPath)
        binding.btnRemovePhoto.visibility =
            if (ImageStorageUtil.isPhotoExists(team.fotoPath)) View.VISIBLE else View.GONE

        binding.etTeamName.setText(team.namaTim)
        binding.etCity.setText(team.kota)
        binding.etWhatsapp.setText(team.noWhatsapp)
        binding.etDescription.setText(team.deskripsiSingkat.orEmpty())

        when (SkillLevel.fromValue(team.skillLevel)) {
            SkillLevel.JAGO -> binding.rbJago.isChecked = true
            SkillLevel.PEMULA -> binding.rbPemula.isChecked = true
            SkillLevel.SEDANG -> binding.rbSedang.isChecked = true
        }

        // Isi baris pemain dari database; lengkapi hingga minimal 5 baris jika kurang
        playerRowBindings.clear()
        binding.layoutPlayersContainer.removeAllViews()
        players.forEach { player ->
            addPlayerRow(initialName = player.namaPemain, initialPosition = player.posisi)
        }
        while (playerRowBindings.size < MIN_PLAYERS) {
            addPlayerRow()
        }

        isInitialPopulation = false
    }

    // Menambahkan baris input pemain dengan tombol hapus berpenjagaan minimal 5 pemain
    private fun addPlayerRow(initialName: String = "", initialPosition: String? = null) {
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

        if (initialName.isNotEmpty()) {
            rowBinding.etPlayerName.setText(initialName)
        }

        val posIndex = if (!initialPosition.isNullOrBlank()) {
            PLAYER_POSITIONS.indexOfFirst { it.equals(initialPosition, ignoreCase = true) }
                .takeIf { it >= 0 } ?: 2
        } else {
            playerRowBindings.size.coerceAtMost(PLAYER_POSITIONS.lastIndex)
        }
        rowBinding.spinnerPlayerPosition.setSelection(posIndex)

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

    // Validasi ketat seluruh perubahan lalu simpan ke Supabase + bersihkan file foto lama otomatis
    private fun validateAndSaveChanges() {
        val teamName = binding.etTeamName.text?.toString()?.trim().orEmpty()
        val city = binding.etCity.text?.toString()?.trim().orEmpty()
        val whatsappRaw = binding.etWhatsapp.text?.toString()?.trim().orEmpty()
        val description = binding.etDescription.text?.toString()?.trim().orEmpty()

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
        if (!FormatUtil.isValidWhatsapp(whatsappRaw)) {
            binding.tilWhatsapp.error = "Nomor WhatsApp tidak valid"
            hasError = true
        }

        if (playerRowBindings.size < MIN_PLAYERS) {
            Toast.makeText(this, "Minimal harus memiliki $MIN_PLAYERS pemain inti.", Toast.LENGTH_SHORT).show()
            return
        }

        // Validasi daftar pemain: min 2 karakter, mengandung huruf, dan tidak boleh duplikat
        val players = mutableListOf<Pair<String, String>>()
        val seenNames = mutableSetOf<String>()
        playerRowBindings.forEach { row ->
            val name = row.etPlayerName.text?.toString()?.trim().orEmpty()
            val normalizedKey = name.lowercase(Locale.ROOT)
            val position = row.spinnerPlayerPosition.selectedItem?.toString() ?: "Flank"

            when {
                name.length < 2 -> {
                    row.tilPlayerName.error = "Nama pemain minimal 2 karakter"
                    hasError = true
                }
                !name.any { it.isLetter() } -> {
                    row.tilPlayerName.error = "Nama pemain harus mengandung huruf"
                    hasError = true
                }
                !seenNames.add(normalizedKey) -> {
                    row.tilPlayerName.error = "Nama pemain tidak boleh duplikat"
                    hasError = true
                }
                else -> {
                    row.tilPlayerName.error = null
                    players.add(Pair(name, position))
                }
            }
        }

        if (hasError) {
            Toast.makeText(this, "Periksa kembali data yang bertanda merah.", Toast.LENGTH_SHORT).show()
            return
        }

        if (isCheckingTeamName) {
            Toast.makeText(this, "Sedang mengecek ketersediaan nama tim...", Toast.LENGTH_SHORT).show()
            return
        }

        val skillLevel = when (binding.rgSkillLevel.checkedRadioButtonId) {
            R.id.rbJago -> SkillLevel.JAGO.value
            R.id.rbPemula -> SkillLevel.PEMULA.value
            else -> SkillLevel.SEDANG.value
        }
        val normalizedWhatsapp = FormatUtil.normalizeWhatsapp(whatsappRaw)

        setSaving(true)

        lifecycleScope.launch {
            var newlyCreatedPhotoPath: String? = null
            try {
                if (!teamName.equals(originalTeamName, ignoreCase = true) &&
                    !(isTeamNameAvailable && lastCheckedTeamName.equals(teamName, ignoreCase = true))
                ) {
                    val existing = SupabaseRepository.findTeamByNama(teamName, excludeTeamId = teamId)
                    if (existing != null) {
                        setSaving(false)
                        binding.tilTeamName.error = "Nama tim '${existing.namaTim}' sudah terdaftar"
                        return@launch
                    }
                }

                // Kompresi dan simpan foto baru jika kapten mengganti foto
                val finalPhotoPath: String? = when {
                    newSelectedPhotoUri != null -> {
                        val saved = ImageStorageUtil.savePhotoFromUri(
                            context = this@EditTimActivity,
                            uri = newSelectedPhotoUri!!,
                            oldPhotoPath = null
                        )
                        if (saved == null) {
                            setSaving(false)
                            Toast.makeText(
                                this@EditTimActivity,
                                "Gagal memproses foto (pastikan gambar valid & maks 5 MB).",
                                Toast.LENGTH_LONG
                            ).show()
                            return@launch
                        }
                        newlyCreatedPhotoPath = saved
                        saved
                    }
                    isPhotoMarkedForRemoval -> null
                    else -> originalPhotoPath
                }

                val updatedTeam = SupabaseRepository.updateTeam(
                    teamId = teamId,
                    namaTim = teamName,
                    kota = city,
                    skillLevel = skillLevel,
                    noWhatsapp = normalizedWhatsapp,
                    deskripsiSingkat = description,
                    fotoPath = finalPhotoPath
                )

                SupabaseRepository.replacePlayersForTeam(teamId, players)

                // Pembersihan file foto lama otomatis via ImageStorageUtil.deletePhotoFile()
                val shouldDeleteOldPhoto = !originalPhotoPath.isNullOrBlank() &&
                        originalPhotoPath != finalPhotoPath
                if (shouldDeleteOldPhoto) {
                    val deleted = ImageStorageUtil.deletePhotoFile(originalPhotoPath)
                    Log.d(
                        SupabaseConfig.DEBUG_TAG,
                        "Pembersihan foto lama ($originalPhotoPath): deleted=$deleted"
                    )
                }

                sessionManager.updateTeamInfo(updatedTeam)

                Toast.makeText(
                    this@EditTimActivity,
                    "Profil & anggota tim berhasil diperbarui!",
                    Toast.LENGTH_SHORT
                ).show()
                finish()
            } catch (e: Exception) {
                if (newlyCreatedPhotoPath != null) {
                    ImageStorageUtil.deletePhotoFile(newlyCreatedPhotoPath)
                }
                setSaving(false)
                Toast.makeText(
                    this@EditTimActivity,
                    e.message ?: "Gagal menyimpan perubahan.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun setSaving(isSaving: Boolean) {
        binding.progressSaveEdit.visibility = if (isSaving) View.VISIBLE else View.GONE
        binding.btnSaveChanges.isEnabled = !isSaving
    }

    companion object {
        private const val MIN_PLAYERS = 5
        private val PLAYER_POSITIONS = listOf("Kiper", "Anchor", "Flank", "Pivot")
    }
}
