package com.futsalmatch.app

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.futsalmatch.app.auth.LoginActivity
import com.futsalmatch.app.databinding.ActivityBaseBinding
import com.futsalmatch.app.ui.home.HomeFragment
import com.futsalmatch.app.ui.match.RiwayatFragment
import com.futsalmatch.app.ui.profile.ProfilTimSayaFragment
import com.futsalmatch.app.ui.team.CariLawanFragment
import com.futsalmatch.app.ui.team.DaftarTimFragment
import com.futsalmatch.app.util.SessionManager

// Activity induk yang mengelola Bottom Navigation dinamis untuk Mode Tamu (4 menu) & Mode Member (5 menu)
class BaseActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBaseBinding
    private lateinit var sessionManager: SessionManager

    private var lastLoggedInState: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBaseBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)

        val initialTab = intent.getIntExtra(EXTRA_INITIAL_TAB, R.id.nav_home)
        setupBottomNavigation(initialTab)
    }

    override fun onResume() {
        super.onResume()
        // Perbarui menu Bottom Navigation jika status login berubah setelah Login atau Logout
        val currentLoggedIn = sessionManager.isLoggedIn()
        if (lastLoggedInState != null && lastLoggedInState != currentLoggedIn) {
            setupBottomNavigation(R.id.nav_home)
        }
    }

    // Memasang menu Bottom Navigation sesuai hak akses (4 menu Guest vs 5 menu Member)
    fun setupBottomNavigation(selectedTabId: Int = R.id.nav_home) {
        val isLoggedIn = sessionManager.isLoggedIn()
        lastLoggedInState = isLoggedIn

        binding.bottomNavigation.setOnItemSelectedListener(null)
        binding.bottomNavigation.menu.clear()

        if (isLoggedIn) {
            binding.bottomNavigation.inflateMenu(R.menu.menu_bottom_member)
        } else {
            binding.bottomNavigation.inflateMenu(R.menu.menu_bottom_guest)
        }

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            handleTabSelection(item.itemId)
        }

        val targetTab = if (binding.bottomNavigation.menu.findItem(selectedTabId) != null) {
            selectedTabId
        } else {
            R.id.nav_home
        }
        binding.bottomNavigation.selectedItemId = targetTab
    }

    // Fungsi bantuan agar Fragment anak bisa memindahkan tab secara programatik
    fun navigateToTab(menuItemId: Int) {
        if (binding.bottomNavigation.menu.findItem(menuItemId) != null) {
            binding.bottomNavigation.selectedItemId = menuItemId
        }
    }

    // Menangani perpindahan ke seluruh Fragment asli sesuai menu Bottom Navigation
    private fun handleTabSelection(itemId: Int): Boolean {
        return when (itemId) {
            R.id.nav_home -> {
                loadFragment(HomeFragment())
                true
            }
            R.id.nav_teams -> {
                loadFragment(DaftarTimFragment())
                true
            }
            R.id.nav_search -> {
                loadFragment(CariLawanFragment())
                true
            }
            R.id.nav_login -> {
                startActivity(Intent(this, LoginActivity::class.java))
                false
            }
            R.id.nav_history -> {
                loadFragment(RiwayatFragment())
                true
            }
            R.id.nav_profile -> {
                loadFragment(ProfilTimSayaFragment())
                true
            }
            else -> false
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
    }
}
