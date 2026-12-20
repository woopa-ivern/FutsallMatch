package com.futsalmatch.app

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.futsalmatch.app.data.supabase.SupabaseConfig
import com.futsalmatch.app.databinding.ActivitySplashScreenBinding
import com.futsalmatch.app.util.SessionManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Layar pembuka asimetris dengan animasi bola menggelinding ke logo dan tipografi sporty
class SplashScreenActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashScreenBinding
    private lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Samakan warna status bar dengan latar hijau solid agar tampilan menyatu penuh
        @Suppress("DEPRECATION")
        window.statusBarColor = ContextCompat.getColor(this, R.color.primary_green)

        sessionManager = SessionManager(this)
        playSplashAnimation()

        // Cek sesi lokal lalu pindah ke BaseActivity setelah durasi total ~1,55 detik
        lifecycleScope.launch {
            val mode = if (sessionManager.isLoggedIn()) {
                "MEMBER (${sessionManager.getTeamName()})"
            } else {
                "GUEST"
            }
            Log.d(SupabaseConfig.DEBUG_TAG, "SplashScreen: Sesi aktif = $mode")

            delay(1550L)

            val intent = Intent(this@SplashScreenActivity, BaseActivity::class.java)
            startActivity(intent)
            finish()
        }
    }

    // Rangkaian animasi: lapangan geser halus, bola menggelinding masuk, teks slide cepat, tagline fade in
    private fun playSplashAnimation() {
        val fastSnap = DecelerateInterpolator(2.0f)

        // 1. Latar lapangan masuk halus dari sisi kanan
        binding.ivPitchGraphic.apply {
            alpha = 0f
            translationX = 64f
            animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(550L)
                .setInterpolator(DecelerateInterpolator(1.5f))
                .start()
        }

        // 2. Bola menggelinding dan berputar dari kanan hingga berhenti di tengah logo
        binding.ivLogoBall.apply {
            alpha = 0f
            translationX = 200f
            rotation = 360f
            animate()
                .alpha(1f)
                .translationX(0f)
                .rotation(0f)
                .setStartDelay(80L)
                .setDuration(520L)
                .setInterpolator(DecelerateInterpolator(1.6f))
                .start()
        }

        // 3. Dua bentuk tim mengapit bola tepat saat bola berhenti
        binding.ivLogoOpponents.apply {
            alpha = 0f
            scaleX = 1.25f
            animate()
                .alpha(1f)
                .scaleX(1f)
                .setStartDelay(360L)
                .setDuration(320L)
                .setInterpolator(fastSnap)
                .start()
        }

        // 4. Judul FUTSAL dan MATCH masuk dengan slide cepat dari kiri
        binding.tvTitleFutsal.apply {
            alpha = 0f
            translationX = -48f
            animate()
                .alpha(1f)
                .translationX(0f)
                .setStartDelay(480L)
                .setDuration(360L)
                .setInterpolator(fastSnap)
                .start()
        }

        binding.tvTitleMatch.apply {
            alpha = 0f
            translationX = -68f
            animate()
                .alpha(1f)
                .translationX(0f)
                .setStartDelay(570L)
                .setDuration(380L)
                .setInterpolator(fastSnap)
                .start()
        }

        // 5. Tagline muncul lembut (fade in) di akhir rangkaian
        binding.tvTagline.apply {
            alpha = 0f
            translationY = 10f
            animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(840L)
                .setDuration(360L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }
}
