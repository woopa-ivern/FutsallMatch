package com.futsalmatch.app.model

import com.futsalmatch.app.data.model.Match
import com.futsalmatch.app.data.model.Review
import com.futsalmatch.app.data.model.Team

// Model gabungan ulasan tertulis beserta informasi tim pemberi ulasan dan pertandingannya
data class ReviewWithReviewer(
    val review: Review,
    val reviewerTeam: Team?,
    val match: Match? = null
)
