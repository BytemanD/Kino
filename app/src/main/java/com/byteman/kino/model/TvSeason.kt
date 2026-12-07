package com.byteman.kino.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "media_seasons")
data class TvSeason(
    @PrimaryKey
    val id: String,
    val mediaId: String,
    val session: Int,
    val episode: Int,
)
