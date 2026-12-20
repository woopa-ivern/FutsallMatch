package com.futsalmatch.app.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import java.io.File
import kotlin.math.abs

// Helper untuk memuat foto tim dengan Glide atau membuat avatar inisial jika foto belum ada
object AvatarHelper {

    private val paletteColors = listOf(
        "#1B5E20", "#2E7D32", "#00695C", "#1565C0",
        "#283593", "#6A1B9A", "#AD1457", "#D84315"
    )

    // Memuat foto lokal tim ke ImageView secara melingkar; jatuh ke avatar inisial bila file tidak ada
    fun loadTeamAvatar(imageView: ImageView, teamName: String, photoPath: String?) {
        val context = imageView.context
        if (!photoPath.isNullOrBlank()) {
            val file = File(photoPath)
            if (file.exists()) {
                Glide.with(context)
                    .load(file)
                    .apply(RequestOptions.circleCropTransform())
                    .into(imageView)
                return
            }
        }

        // Bersihkan request Glide sebelumnya agar foto tim lain tidak nyangkut saat RecyclerView di-recycle
        Glide.with(context).clear(imageView)
        val avatarBitmap = createInitialBitmap(teamName)
        imageView.setImageBitmap(avatarBitmap)
    }

    // Membuat gambar bitmap berbentuk lingkaran dengan maksimal 2 huruf inisial nama tim
    private fun createInitialBitmap(teamName: String, sizePx: Int = 160): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pickColor(teamName)
            style = Paint.Style.FILL
        }
        val radius = sizePx / 2f
        canvas.drawCircle(radius, radius, radius, bgPaint)

        val initials = extractInitials(teamName)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sizePx * 0.40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val textBounds = Rect()
        textPaint.getTextBounds(initials, 0, initials.length, textBounds)
        val yPos = radius - textBounds.exactCenterY()
        canvas.drawText(initials, radius, yPos, textPaint)

        return bitmap
    }

    private fun extractInitials(teamName: String): String {
        val words = teamName.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }
        return when {
            words.isEmpty() -> "FM"
            words.size == 1 -> words[0].take(2).uppercase()
            else -> "${words[0].first()}${words[1].first()}".uppercase()
        }
    }

    private fun pickColor(seed: String): Int {
        val index = abs(seed.lowercase().hashCode()) % paletteColors.size
        return Color.parseColor(paletteColors[index])
    }
}
