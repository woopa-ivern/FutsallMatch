package com.futsalmatch.app.ui.match

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.futsalmatch.app.R
import com.futsalmatch.app.databinding.ItemMatchHistoryBinding
import com.futsalmatch.app.model.MatchWithTeams
import com.futsalmatch.app.util.FormatUtil

// Adapter daftar riwayat pertandingan dengan dukungan status verifikasi dua arah (PENDING/CONFIRMED/REJECTED)
class MatchHistoryAdapter(
    private val myTeamId: Int,
    private val onMatchClick: (MatchWithTeams) -> Unit,
    private val onQuickReviewClick: (MatchWithTeams) -> Unit
) : RecyclerView.Adapter<MatchHistoryAdapter.MatchHistoryViewHolder>() {

    private val items = mutableListOf<MatchWithTeams>()

    fun submitList(newItems: List<MatchWithTeams>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MatchHistoryViewHolder {
        val binding = ItemMatchHistoryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return MatchHistoryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: MatchHistoryViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class MatchHistoryViewHolder(
        private val binding: ItemMatchHistoryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: MatchWithTeams) {
            val context = binding.root.context
            val match = item.match

            binding.tvMatchDate.text = FormatUtil.formatDate(match.tanggal)
            binding.tvHomeTeamName.text = item.homeTeam?.namaTim ?: "Tim #${match.teamHomeId}"
            binding.tvAwayTeamName.text = item.awayTeam?.namaTim ?: "Tim #${match.teamAwayId}"
            binding.tvScore.text = "${match.skorHome} - ${match.skorAway}"
            binding.tvMatchLocation.text = match.lokasi

            // Badge hasil Menang/Seri/Kalah hanya ditampilkan jika match sudah CONFIRMED
            if (match.isConfirmed) {
                binding.tvMatchResultBadge.visibility = View.VISIBLE
                val myScore = item.getMyScore(myTeamId)
                val opponentScore = item.getOpponentScore(myTeamId)
                val (resultLabel, resultBg, resultText) = when {
                    myScore > opponentScore -> Triple("Menang", R.color.level_pemula_bg, R.color.level_pemula_text)
                    myScore < opponentScore -> Triple("Kalah", R.color.level_jago_bg, R.color.level_jago_text)
                    else -> Triple("Seri", R.color.level_sedang_bg, R.color.level_sedang_text)
                }
                binding.tvMatchResultBadge.text = resultLabel
                binding.tvMatchResultBadge.setTextColor(ContextCompat.getColor(context, resultText))
                binding.tvMatchResultBadge.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(context, resultBg)
                )
            } else {
                binding.tvMatchResultBadge.visibility = View.GONE
            }

            // Badge status utama & tombol aksi cepat berdasarkan status konfirmasi dan review
            when {
                match.isPending && match.teamAwayId == myTeamId -> {
                    binding.tvReviewStatusBadge.text = "Perlu Konfirmasi Kamu"
                    binding.tvReviewStatusBadge.setTextColor(
                        ContextCompat.getColor(context, R.color.primary_green_dark)
                    )
                    binding.tvReviewStatusBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.level_pemula_bg)
                    )

                    binding.btnQuickReview.visibility = View.VISIBLE
                    binding.btnQuickReview.text = "Tinjau & Konfirmasi Match"
                    binding.btnQuickReview.setTextColor(ContextCompat.getColor(context, R.color.text_white))
                    binding.btnQuickReview.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.primary_green)
                    )
                    binding.btnQuickReview.setOnClickListener { onMatchClick(item) }
                }

                match.isPending -> {
                    binding.tvReviewStatusBadge.text = "Menunggu Konfirmasi Lawan"
                    binding.tvReviewStatusBadge.setTextColor(
                        ContextCompat.getColor(context, R.color.level_sedang_text)
                    )
                    binding.tvReviewStatusBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.level_sedang_bg)
                    )
                    binding.btnQuickReview.visibility = View.GONE
                }

                match.isRejected -> {
                    binding.tvReviewStatusBadge.text = "Ditolak Lawan"
                    binding.tvReviewStatusBadge.setTextColor(
                        ContextCompat.getColor(context, R.color.level_jago_text)
                    )
                    binding.tvReviewStatusBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.level_jago_bg)
                    )
                    binding.btnQuickReview.visibility = View.GONE
                }

                item.hasReviewedBy(myTeamId) -> {
                    binding.tvReviewStatusBadge.text = "Sudah Direview"
                    binding.tvReviewStatusBadge.setTextColor(
                        ContextCompat.getColor(context, R.color.level_pemula_text)
                    )
                    binding.tvReviewStatusBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.level_pemula_bg)
                    )
                    binding.btnQuickReview.visibility = View.GONE
                }


                else -> {
                    binding.tvReviewStatusBadge.text = "Perlu direview"
                    binding.tvReviewStatusBadge.setTextColor(
                        ContextCompat.getColor(context, R.color.level_sedang_text)
                    )
                    binding.tvReviewStatusBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.level_sedang_bg)
                    )

                    binding.btnQuickReview.visibility = View.VISIBLE
                    binding.btnQuickReview.text = "Beri Review Pertandingan"
                    binding.btnQuickReview.setTextColor(
                        ContextCompat.getColor(context, R.color.level_sedang_text)
                    )
                    binding.btnQuickReview.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.level_sedang_bg)
                    )
                    binding.btnQuickReview.setOnClickListener { onQuickReviewClick(item) }
                }
            }

            binding.root.setOnClickListener {
                onMatchClick(item)
            }
        }
    }
}
