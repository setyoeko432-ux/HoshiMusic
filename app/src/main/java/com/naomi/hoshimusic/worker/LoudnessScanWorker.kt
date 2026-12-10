package com.naomi.hoshimusic.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.naomi.hoshimusic.data.MusicRepository
import com.naomi.hoshimusic.data.UserPreferences
import com.naomi.hoshimusic.playback.util.LoudnessAnalyzer
import java.util.concurrent.TimeUnit

class LoudnessScanWorker(
    private val appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val repository = MusicRepository(appContext)
    private val preferences = UserPreferences(appContext)

    override suspend fun doWork(): Result {
        if (runAttemptCount >= MAX_TOTAL_ATTEMPTS) {
            Log.w(TAG, "Giving up after $runAttemptCount attempts.")
            return Result.success()
        }

        val deadline = System.currentTimeMillis() + MAX_RUNTIME_MS
        val attempted = HashSet<String>()
        var success = 0
        var transient = 0
        var permanent = 0

        while (System.currentTimeMillis() < deadline && !isStopped) {
            val songs = repository.getPendingAnalysisBatch(BATCH_SIZE)
                .filter { it.stableId !in attempted }
            if (songs.isEmpty()) break

            for (song in songs) {
                if (isStopped || System.currentTimeMillis() >= deadline) break
                attempted += song.stableId

                val startedAt = System.currentTimeMillis()
                // Phase 3: Lazy loudness — sample only first 15 seconds for background scan
                val result = LoudnessAnalyzer.analyze(appContext, song.contentUri, song.mimeType, 15_000L)
                val elapsedMs = System.currentTimeMillis() - startedAt

                if (result != null) {
                    val (gain, peak) = result
                    repository.updateAnalysis(song.stableId, gain, peak, "SUCCESS")
                    success++
                } else if (isStopped || elapsedMs >= TIMEOUT_THRESHOLD_MS) {
                    // Timeout or worker stopped: do NOT stamp as PERMANENT_FAILURE
                    repository.updateAnalysis(song.stableId, 0f, 0f, "TRANSIENT_FAILURE")
                    transient++
                } else {
                    repository.updateAnalysis(song.stableId, 0f, 0f, "PERMANENT_FAILURE")
                    permanent++
                }
            }

            if (songs.size < BATCH_SIZE) break
        }

        preferences.setLoudnessScanProgress(
            System.currentTimeMillis(),
            success,
            transient,
            permanent
        )

        val hasFreshPending = repository.getPendingAnalysisBatch(1).any { it.stableId !in attempted }
        return when {
            isStopped -> Result.retry()
            hasFreshPending -> Result.retry()
            transient > 0 && runAttemptCount < MAX_TRANSIENT_ATTEMPTS -> Result.retry()
            else -> Result.success()
        }
    }

    private companion object {
        const val BATCH_SIZE = 50
        val MAX_RUNTIME_MS = TimeUnit.MINUTES.toMillis(8)
        val TIMEOUT_THRESHOLD_MS = LoudnessAnalyzer.DEFAULT_BUDGET_MS - 2_000L
        const val MAX_TRANSIENT_ATTEMPTS = 3
        const val MAX_TOTAL_ATTEMPTS = 8
        const val TAG = "HoshiLoudness"
    }
}
