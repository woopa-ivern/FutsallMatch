package com.futsalmatch.app.data.supabase

// Menyimpan konfigurasi koneksi project Supabase dan konstanta nama tabel
object SupabaseConfig {
    // URL dasar project Supabase (tanpa akhiran /rest/v1/)
    const val SUPABASE_URL = "https://svtwdzojsafodcphxowc.supabase.co"

    // Legacy anon public JWT key agar header apikey dan Authorization Bearer diterima PostgREST
    const val SUPABASE_ANON_KEY =
        "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InN2dHdkem9qc2Fmb2RjcGh4b3djIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTc1OTk4OTIsImV4cCI6MjExMzE3NTg5Mn0.LK79Kk7s_UTI3gtmQzFuo4LfpZqXCaxX8MDxv2l9Idk"

    // Endpoint dasar PostgREST API
    const val REST_BASE_URL = "$SUPABASE_URL/rest/v1"

    // Tag Logcat untuk memantau request/response HTTP Supabase saat debugging
    const val DEBUG_TAG = "SUPABASE_DEBUG"

    // Nama tabel pada schema public
    const val TABLE_TEAMS = "teams"
    const val TABLE_USERS = "users"
    const val TABLE_PLAYERS = "players"
    const val TABLE_MATCHES = "matches"
    const val TABLE_REVIEWS = "reviews"

    const val TABLE_REPORTS = "reports"

}
