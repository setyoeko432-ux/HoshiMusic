package com.naomi.hoshimusic.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ListeningHistoryDao {
    @Insert
    suspend fun insertEvent(event: ListeningHistoryEntity)

    @Query("SELECT * FROM listening_history WHERE playedAtMs >= :sinceMs ORDER BY playedAtMs ASC")
    fun observeHistorySince(sinceMs: Long): Flow<List<ListeningHistoryEntity>>

    @Query("DELETE FROM listening_history WHERE playedAtMs < :beforeMs")
    suspend fun pruneOlderThan(beforeMs: Long)
}
