package com.futsalmatch.app.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.futsalmatch.app.BaseActivity
import com.futsalmatch.app.data.supabase.SupabaseRepository
import com.futsalmatch.app.databinding.ActivityLoginBinding
import com.futsalmatch.app.util.SessionManager
import kotlinx.coroutines.launch
import java.util.Locale

// Halaman login kapten tim yang mencocokkan username (case-insensitive) dan hash SHA-256 ke tabel users
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)
        setupListeners()
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.tvContinueGuest.setOnClickListener {
            finish()
        }

        binding.tvGoToRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        binding.btnLogin.setOnClickListener {
            attemptLogin()
        }
    }

    // Validasi input lalu kirim permintaan autentikasi ke Supabase
    private fun attemptLogin() {
        val username = binding.etUsername.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()

        binding.tilUsername.error = null
        binding.tilPassword.error = null

        var hasError = false
        if (username.isEmpty()) {
            binding.tilUsername.error = "Username tidak boleh kosong"
            hasError = true
        }
        if (password.isEmpty()) {
            binding.tilPassword.error = "Password tidak boleh kosong"
            hasError = true
        }
        if (hasError) return

        setLoading(true)

        lifecycleScope.launch {
            try {
                // Cocokkan username dan SHA-256(password) ke tabel users
                val user = SupabaseRepository.login(username, password)
                if (user == null) {
                    setLoading(false)
                    binding.tilPassword.error = "Username atau password salah"
                    return@launch
                }

                // Ambil data tim yang terhubung dengan akun kapten (1 akun = 1 tim)
                val team = SupabaseRepository.getTeamById(user.teamId)
                if (team == null) {
                    setLoading(false)
                    Toast.makeText(
                        this@LoginActivity,
                        "Data tim tidak ditemukan di server.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                // Simpan sesi login ke SharedPreferences lalu buka BaseActivity dalam Mode Member
                sessionManager.saveSession(user, team)
                Toast.makeText(
                    this@LoginActivity,
                    "Selamat datang, ${team.namaTim}!",
                    Toast.LENGTH_SHORT
                ).show()

                val intent = Intent(this@LoginActivity, BaseActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
                finish()
            } catch (e: Exception) {
                setLoading(false)
                Toast.makeText(
                    this@LoginActivity,
                    e.message ?: "Gagal masuk. Periksa koneksi internet kamu.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        binding.progressLogin.visibility = if (isLoading) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !isLoading
        binding.etUsername.isEnabled = !isLoading
        binding.etPassword.isEnabled = !isLoading
    }
}
