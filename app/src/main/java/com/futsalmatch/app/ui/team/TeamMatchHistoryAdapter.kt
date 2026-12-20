package com.futsalmatch.app.ui.team

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.futsalmatch.app.R
import com.futsalmatch.app.databinding.ItemTeamMatchHistoryBinding
import com.futsalmatch.app.model.MatchWithTeams
import com.futsalmatch.app.util.FormatUtil

// Adapter untuk menampilkan 5 riwayat pertandingan terakhir pada halaman Detail Tim
class TeamMatchHistoryAdapter(
    private val targetTeamId: Int
) : RecyclerView.Adapter<TeamMatchHistoryAdapter.MatchViewHolder>() {

    private val items = mutableListOf<MatchWithTeams>()

    fun submitList(newItems: List<MatchWithTeams>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MatchViewHolder {
        val binding = ItemTeamMatchHistoryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return MatchViewHolder(binding)
    }

    override fun onBindViewHolder(holder: MatchViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class MatchViewHolder(
        private val binding: ItemTeamMatchHistoryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: MatchWithTeams) {
            val context = binding.root.context
            val homeName = item.homeTeam?.namaTim ?: "Tim #${item.match.teamHomeId}"
            val awayName = item.awayTeam?.namaTim ?: "Tim #${item.match.teamAwayId}"

            binding.tvMatchDate.text = FormatUtil.formatDate(item.match.tanggal)
            binding.tvMatchTeams.text = "$homeName vs $awayName"
            binding.tvMatchScore.text = "${item.match.skorHome} - ${item.match.skorAway}"
            binding.tvMatchLocation.text = item.match.lokasi

            // Hitung status Menang / Seri / Kalah relatif terhadap tim yang sedang dilihat
            val myScore = item.getMyScore(targetTeamId)
            val opponentScore = item.getOpponentScore(targetTeamId)

            val (resultText, bgRes, textRes) = when {
                myScore > opponentScore -> Triple("Menang", R.color.level_pemula_bg, R.color.level_pemula_text)
                myScore < opponentScore -> Triple("Kalah", R.color.level_jago_bg, R.color.level_jago_text)
                else -> Triple("Seri", R.color.level_sedang_bg, R.color.level_sedang_text)
            }

            binding.tvMatchResultBadge.text = resultText
            binding.tvMatchResultBadge.setTextColor(ContextCompat.getColor(context, textRes))
            binding.tvMatchResultBadge.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(context, bgRes)
            )
        }
    }
}
