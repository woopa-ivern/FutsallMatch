package com.futsalmatch.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

// Utilitas penyimpanan foto tim dengan validasi ukuran maks 5 MB, kompresi otomatis, & hapus foto lama
object ImageStorageUtil {

    private const val PHOTO_DIR_NAME = "team_photos"
    const val MAX_PHOTO_SIZE_BYTES = 5L * 1024L * 1024L // Batas maksimal 5 MB
    private const val MAX_IMAGE_DIMENSION = 1024        // Resolusi sisi terpanjang maksimal 1024 px
    private const val JPEG_QUALITY = 85                 // Kualitas kompresi JPEG (0-100)

    // Mengecek ukuran file dari URI galeri agar tidak melebihi batas 5 MB
    fun isPhotoSizeValid(context: Context, uri: Uri): Boolean {
        val sizeBytes = getFileSizeBytes(context, uri)
        // Jika metadata ukuran tersedia dan melebihi 5 MB, tolak file
        if (sizeBytes != null && sizeBytes > MAX_PHOTO_SIZE_BYTES) {
            return false
        }
        return true
    }

    // Membaca ukuran file dalam byte melalui ContentResolver
    private fun getFileSizeBytes(context: Context, uri: Uri): Long? {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex != -1 && cursor.moveToFirst() && !cursor.isNull(sizeIndex)) {
                    val size = cursor.getLong(sizeIndex)
                    if (size > 0L) return size
                }
            }
        } catch (_: Exception) {
            // Lanjut ke fallback AssetFileDescriptor
        }

        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length > 0L) afd.length else null
            }
        } catch (_: Exception) {
            null
        }
    }

    // Mengompresi dan menyalin foto dari galeri ke penyimpanan internal (filesDir/team_photos)
    fun savePhotoFromUri(context: Context, uri: Uri, oldPhotoPath: String? = null): String? {
        if (!isPhotoSizeValid(context, uri)) return null

        return try {
            // Tahap 1: Baca dimensi asli gambar tanpa memuat piksel penuh ke RAM
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOptions)
            }

            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return null
            }

            // Tahap 2: Hitung faktor downsampling agar gambar beresolusi besar tidak memicu OutOfMemoryError
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(
                    boundsOptions.outWidth,
                    boundsOptions.outHeight,
                    MAX_IMAGE_DIMENSION
                )
            }

            val decodedBitmap = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOptions)
            } ?: return null

            // Tahap 3: Perkecil proporsional jika sisi terpanjang masih di atas 1024 px
            val finalBitmap = scaleBitmapIfNeeded(decodedBitmap, MAX_IMAGE_DIMENSION)

            val directory = File(context.filesDir, PHOTO_DIR_NAME)
            if (!directory.exists()) {
                directory.mkdirs()
            }

            val fileName = "team_${System.currentTimeMillis()}.jpg"
            val destFile = File(directory, fileName)

            FileOutputStream(destFile).use { output ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            }

            // Lepaskan memori bitmap sementara
            if (finalBitmap !== decodedBitmap) {
                finalBitmap.recycle()
            }
            decodedBitmap.recycle()

            // Bersihkan file foto lama agar penyimpanan internal tidak menumpuk
            if (!oldPhotoPath.isNullOrBlank() && oldPhotoPath != destFile.absolutePath) {
                deletePhotoFile(oldPhotoPath)
            }

            destFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val largestSide = max(width, height)
        while ((largestSide / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleBitmapIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val largestSide = max(source.width, source.height)
        if (largestSide <= maxDim) return source

        val scale = maxDim.toFloat() / largestSide.toFloat()
        val newWidth = (source.width * scale).roundToInt().coerceAtLeast(1)
        val newHeight = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newWidth, newHeight, true)
    }

    // Menghapus file foto dari penyimpanan internal secara aman
    fun deletePhotoFile(photoPath: String?): Boolean {
        if (photoPath.isNullOrBlank()) return false
        return try {
            val file = File(photoPath)
            if (file.exists()) file.delete() else false
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // Mengecek apakah path foto masih menunjuk ke file yang tersedia
    fun isPhotoExists(photoPath: String?): Boolean {
        if (photoPath.isNullOrBlank()) return false
        return File(photoPath).exists()
    }
}
