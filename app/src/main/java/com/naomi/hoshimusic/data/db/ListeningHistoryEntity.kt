package com.naomi.hoshimusic.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "listening_history",
    indices = [
        Index(value = ["playedAtMs"]),
        Index(value = ["mediaId"])
    ]
)
data class ListeningHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaId: String,
    val title: String,
    val artist: String,
    val genre: String,
    val durationMs: Long,
    val playedAtMs: Long
)
