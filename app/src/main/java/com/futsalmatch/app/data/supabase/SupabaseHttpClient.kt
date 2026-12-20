package com.futsalmatch.app.data.supabase

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

// Exception khusus agar layer UI dapat membaca status HTTP dan pesan error dengan jelas
class SupabaseException(
    val statusCode: Int,
    override val message: String
) : IOException(message)

// HTTP client berbasis OkHttp untuk berkomunikasi dengan REST API Supabase (PostgREST)
object SupabaseHttpClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    // Mengirim request GET ke PostgREST
    suspend fun get(endpoint: String): String {
        return executeRequest(method = "GET", endpoint = endpoint, body = null, prefer = null)
    }

    // Mengirim request POST untuk menambah data baru (default mengembalikan data hasil insert)
    suspend fun post(
        endpoint: String,
        jsonBody: String,
        prefer: String = "return=representation"
    ): String {
        val body = jsonBody.toRequestBody(jsonMediaType)
        return executeRequest(method = "POST", endpoint = endpoint, body = body, prefer = prefer)
    }

    // Mengirim request PATCH untuk memperbarui data yang sudah ada
    suspend fun patch(
        endpoint: String,
        jsonBody: String,
        prefer: String = "return=representation"
    ): String {
        val body = jsonBody.toRequestBody(jsonMediaType)
        return executeRequest(method = "PATCH", endpoint = endpoint, body = body, prefer = prefer)
    }

    // Mengirim request DELETE untuk menghapus data
    suspend fun delete(endpoint: String): String {
        return executeRequest(method = "DELETE", endpoint = endpoint, body = null, prefer = null)
    }

    // Menjalankan eksekusi OkHttp di thread latar (Dispatchers.IO) beserta logging SUPABASE_DEBUG
    private suspend fun executeRequest(
        method: String,
        endpoint: String,
        body: RequestBody?,
        prefer: String?
    ): String = withContext(Dispatchers.IO) {
        val url = "${SupabaseConfig.REST_BASE_URL}/$endpoint"
        val requestBuilder = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.SUPABASE_ANON_KEY}")
            .addHeader("Accept", "application/json")

        if (body != null) {
            requestBuilder.addHeader("Content-Type", "application/json")
        }
        if (!prefer.isNullOrBlank()) {
            requestBuilder.addHeader("Prefer", prefer)
        }

        requestBuilder.method(method, body)
        val request = requestBuilder.build()

        Log.d(SupabaseConfig.DEBUG_TAG, "--> $method $url")

        try {
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                val preview = if (responseBody.length > 300) {
                    "${responseBody.take(300)}..."
                } else {
                    responseBody
                }

                if (response.isSuccessful) {
                    Log.d(
                        SupabaseConfig.DEBUG_TAG,
                        "<-- ${response.code} $method $endpoint | $preview"
                    )
                    responseBody
                } else {
                    Log.e(
                        SupabaseConfig.DEBUG_TAG,
                        "<-- ERROR ${response.code} $method $endpoint | $responseBody"
                    )
                    throw SupabaseException(
                        statusCode = response.code,
                        message = buildErrorMessage(response.code, responseBody)
                    )
                }
            }
        } catch (e: SupabaseException) {
            throw e
        } catch (e: Exception) {
            Log.e(SupabaseConfig.DEBUG_TAG, "<-- NETWORK ERROR $method $endpoint | ${e.message}")
            throw SupabaseException(
                statusCode = -1,
                message = "Gagal terhubung ke server. Periksa koneksi internet kamu."
            )
        }
    }

    // Mengubah status error HTTP Supabase menjadi pesan ramah pengguna
    private fun buildErrorMessage(code: Int, body: String): String {
        return when (code) {
            401 -> "Akses ditolak (401). Periksa kembali anon key Supabase."
            404 -> "Tabel atau data tidak ditemukan (404). Pastikan SQL schema sudah dijalankan."
            409 -> "Data duplikat terdeteksi (409). Silakan gunakan nilai yang berbeda."
            else -> "Terjadi kesalahan server ($code): $body"
        }
    }
}
