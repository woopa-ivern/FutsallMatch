package com.futsalmatch.app.ui.team

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.futsalmatch.app.data.SkillLevel
import com.futsalmatch.app.databinding.ItemTeamBinding
import com.futsalmatch.app.model.TeamSummary
import com.futsalmatch.app.util.AvatarHelper
import com.futsalmatch.app.util.FormatUtil

// Adapter RecyclerView untuk menampilkan daftar kartu tim di Beranda, Daftar Tim, dan Cari Lawan
class TeamAdapter(
    private val onTeamClick: (TeamSummary) -> Unit
) : RecyclerView.Adapter<TeamAdapter.TeamViewHolder>() {

    private val items = mutableListOf<TeamSummary>()

    // Memperbarui daftar tim yang ditampilkan
    fun submitList(newItems: List<TeamSummary>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TeamViewHolder {
        val binding = ItemTeamBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TeamViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TeamViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class TeamViewHolder(
        private val binding: ItemTeamBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(summary: TeamSummary) {
            val team = summary.team
            val context = binding.root.context
            val skill = SkillLevel.fromValue(team.skillLevel)

            AvatarHelper.loadTeamAvatar(binding.ivTeamAvatar, team.namaTim, team.fotoPath)
            binding.tvTeamName.text = team.namaTim
            binding.tvTeamCity.text = team.kota
            binding.tvPlayerCount.text = "• ${summary.totalPlayers} pemain"

            val desc = team.deskripsiSingkat.orEmpty().trim()
            binding.tvTeamDesc.text = desc.ifEmpty { "Belum ada deskripsi singkat." }

            // Warnai badge sesuai level skill (Jago, Sedang, Pemula)
            binding.tvSkillBadge.text = skill.label
            binding.tvSkillBadge.setTextColor(ContextCompat.getColor(context, skill.textColorRes))
            binding.tvSkillBadge.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(context, skill.bgColorRes)
            )

            binding.tvRatingValue.text = FormatUtil.formatRating(summary.averageRating)
            binding.tvReviewCount.text = "(${summary.totalReviews} ulasan)"

            binding.root.setOnClickListener {
                onTeamClick(summary)
            }
        }
    }
}
