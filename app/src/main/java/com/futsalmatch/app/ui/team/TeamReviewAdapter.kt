package com.futsalmatch.app.ui.team

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.futsalmatch.app.databinding.ItemTeamReviewBinding
import com.futsalmatch.app.model.ReviewWithReviewer
import com.futsalmatch.app.util.FormatUtil

// Fitur Tambahan UAS: Adapter daftar komentar ulasan tertulis dari tim lawan di Detail Tim
class TeamReviewAdapter : RecyclerView.Adapter<TeamReviewAdapter.ReviewViewHolder>() {

    private val items = mutableListOf<ReviewWithReviewer>()

    fun submitList(newItems: List<ReviewWithReviewer>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReviewViewHolder {
        val binding = ItemTeamReviewBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ReviewViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ReviewViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ReviewViewHolder(
        private val binding: ItemTeamReviewBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ReviewWithReviewer) {
            val review = item.review
            val reviewerName = item.reviewerTeam?.namaTim ?: "Tim Lawan #${review.reviewerTeamId}"

            binding.tvReviewerName.text = reviewerName
            binding.tvReviewAvg.text = FormatUtil.formatRating(review.averageRating)

            val lockSuffix = if (review.isLocked) " • Terkunci Permanen" else ""
            binding.tvReviewDate.text = "${FormatUtil.formatDate(review.tanggalSubmit)}$lockSuffix"

            binding.tvReviewBreakdown.text =
                "Sportivitas: ${review.ratingSportivitas}  •  " +
                        "Tepat Waktu: ${review.ratingKetepatanWaktu}  •  " +
                        "Skill Match: ${review.ratingSkillMatch}"

            val note = review.catatanTeks.orEmpty().trim()
            binding.tvReviewNote.text = note.ifEmpty { "Tidak ada catatan tertulis tambahan." }
        }
    }
}
