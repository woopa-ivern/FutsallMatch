package com.futsalmatch.app.util

import android.content.Context
import android.content.SharedPreferences
import com.futsalmatch.app.data.model.Team
import com.futsalmatch.app.data.model.User

// Pengelola sesi login user menggunakan SharedPreferences lokal
class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    // Menyimpan data sesi saat login atau registrasi berhasil
    fun saveSession(user: User, team: Team) {
        prefs.edit().apply {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putInt(KEY_USER_ID, user.id)
            putString(KEY_USERNAME, user.username)
            putInt(KEY_TEAM_ID, team.id)
            putString(KEY_TEAM_NAME, team.namaTim)
            putString(KEY_SKILL_LEVEL, team.skillLevel)
            putString(KEY_TEAM_PHOTO, team.fotoPath)
            apply()
        }
    }

    // Memperbarui info tim di sesi setelah kapten mengedit profil tim
    fun updateTeamInfo(team: Team) {
        prefs.edit().apply {
            putString(KEY_TEAM_NAME, team.namaTim)
            putString(KEY_SKILL_LEVEL, team.skillLevel)
            putString(KEY_TEAM_PHOTO, team.fotoPath)
            apply()
        }
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun getUserId(): Int = prefs.getInt(KEY_USER_ID, -1)

    fun getUsername(): String = prefs.getString(KEY_USERNAME, "").orEmpty()

    fun getTeamId(): Int = prefs.getInt(KEY_TEAM_ID, -1)

    fun getTeamName(): String = prefs.getString(KEY_TEAM_NAME, "").orEmpty()

    fun getSkillLevel(): String = prefs.getString(KEY_SKILL_LEVEL, "SEDANG").orEmpty()

    fun getTeamPhotoPath(): String? = prefs.getString(KEY_TEAM_PHOTO, null)

    // Menghapus seluruh data sesi saat kapten logout (kembali ke mode tamu)
    fun clearSession() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREF_NAME = "futsalmatch_session"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "username"
        private const val KEY_TEAM_ID = "team_id"
        private const val KEY_TEAM_NAME = "team_name"
        private const val KEY_SKILL_LEVEL = "skill_level"
        private const val KEY_TEAM_PHOTO = "team_photo_path"
    }
}
