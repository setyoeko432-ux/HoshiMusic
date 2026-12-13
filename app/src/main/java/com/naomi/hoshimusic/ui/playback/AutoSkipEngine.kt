package com.naomi.hoshimusic.ui.playback

import com.naomi.hoshimusic.data.LyricLine
import com.naomi.hoshimusic.data.LyricsResult
import com.naomi.hoshimusic.data.lrc.LyricAnnotationType
import com.naomi.hoshimusic.playback.dsp.VocalTelemetryState

sealed interface AutoSkipAction {
    data object None : AutoSkipAction
    data class SeekTo(val positionMs: Long) : AutoSkipAction
    data object RestartTrack : AutoSkipAction
    data object SkipToNext : AutoSkipAction
}

/**
 * Engine terstruktur untuk Auto Skip Intro & Outro.
 * - Menggunakan guard per-track (`introHandled`, `outroTriggered`) agar tidak
 *   berulang kali melompat jika pengguna sengaja seek mundur atau saat transisi track.
 * - Mendukung reset otomatis saat lagu berulang (REPEAT_MODE_ONE).
 * - Menggabungkan batas vokal dari LRC tersinkron dengan gate energi vokal DSP.
 */
internal class AutoSkipEngine {
    private var currentMediaId: String? = null
    private var lastPositionMs: Long = -1L
    private var introHandled: Boolean = false
    private var outroTriggered: Boolean = false
    private var silentTickCount: Int = 0

    fun reset() {
        currentMediaId = null
        lastPositionMs = -1L
        introHandled = false
        outroTriggered = false
        silentTickCount = 0
    }

    fun evaluate(
        mediaId: String,
        positionMs: Long,
        durationMs: Long,
        lyricsResult: LyricsResult,
        isStaticLyrics: Boolean,
        vocalState: VocalTelemetryState?,
        repeatModeOne: Boolean,
        canSkipNext: Boolean,
    ): AutoSkipAction {
        if (mediaId.isBlank() || durationMs <= 0L || positionMs < 0L) {
            return AutoSkipAction.None
        }

        if (mediaId != currentMediaId) {
            currentMediaId = mediaId
            introHandled = false
            outroTriggered = false
            silentTickCount = 0
            lastPositionMs = positionMs
        } else if (positionMs < LOOP_RESET_THRESHOLD_MS && lastPositionMs > LOOP_PREVIOUS_MIN_MS) {
            // Track diulang dari awal (mis. REPEAT_MODE_ONE atau user restart)
            introHandled = false
            outroTriggered = false
            silentTickCount = 0
        }
        lastPositionMs = positionMs

        val lines = lyricsResult.lines
        val hasSyncedLyrics = lines.isNotEmpty() && !isStaticLyrics

        if (hasSyncedLyrics) {
            return evaluateWithSyncedLyrics(
                positionMs = positionMs,
                durationMs = durationMs,
                lines = lines,
                vocalState = vocalState,
                repeatModeOne = repeatModeOne,
                canSkipNext = canSkipNext
            )
        }

        return evaluateWithoutSyncedLyrics(
            positionMs = positionMs,
            durationMs = durationMs,
            vocalState = vocalState,
            repeatModeOne = repeatModeOne,
            canSkipNext = canSkipNext
        )
    }

    private fun evaluateWithSyncedLyrics(
        positionMs: Long,
        durationMs: Long,
        lines: List<LyricLine>,
        vocalState: VocalTelemetryState?,
        repeatModeOne: Boolean,
        canSkipNext: Boolean,
    ): AutoSkipAction {
        val vocalLines = lines.filter {
            it.annotationType == LyricAnnotationType.VOCAL && it.text.isNotBlank()
        }
        val firstVocalMs = vocalLines.firstOrNull()?.timestampMs
        val lastVocal = vocalLines.lastOrNull()
        val vocalEndMs = lastVocal?.let { resolveVocalEndMs(it) }

        // 1. Intro Skip: hanya di awal lagu (<= 2.5 detik), sekali per putaran track
        if (!introHandled) {
            introHandled = true
            if (positionMs <= INTRO_WINDOW_MS &&
                firstVocalMs != null &&
                firstVocalMs >= MIN_INTRO_TO_SKIP_MS &&
                firstVocalMs < durationMs - MIN_REMAINING_AFTER_INTRO_MS
            ) {
                val targetMs = (firstVocalMs - INTRO_LEAD_IN_MS).coerceAtLeast(0L)
                if (targetMs > positionMs + MIN_SKIP_GAIN_MS) {
                    return AutoSkipAction.SeekTo(targetMs)
                }
            }
        }

        // 2. Outro Skip: setelah baris vokal terakhir selesai
        if (!outroTriggered && vocalEndMs != null && durationMs > MIN_TRACK_DURATION_FOR_OUTRO_MS) {
            val remainingMs = durationMs - positionMs
            if (remainingMs <= MIN_REMAINING_FOR_OUTRO_SKIP_MS) {
                return AutoSkipAction.None
            }

            val hasValidDsp = vocalState != null && vocalState.isValid && vocalState.isProcessingAudio
            if (hasValidDsp) {
                if (positionMs >= vocalEndMs + OUTRO_SILENCE_BUFFER_MS) {
                    if (vocalState!!.vocalEnergy < VOCAL_SILENCE_THRESHOLD) {
                        silentTickCount++
                    } else {
                        silentTickCount = 0
                    }
                    if (silentTickCount >= REQUIRED_SILENT_TICKS) {
                        outroTriggered = true
                        return resolveOutroAction(repeatModeOne, canSkipNext)
                    }
                } else {
                    silentTickCount = 0
                }
            } else if (positionMs >= vocalEndMs + OUTRO_BYPASS_BUFFER_MS) {
                outroTriggered = true
                return resolveOutroAction(repeatModeOne, canSkipNext)
            }
        }

        return AutoSkipAction.None
    }

    private fun evaluateWithoutSyncedLyrics(
        positionMs: Long,
        durationMs: Long,
        vocalState: VocalTelemetryState?,
        repeatModeOne: Boolean,
        canSkipNext: Boolean,
    ): AutoSkipAction {
        // Tanpa lirik tersinkron, jangan lompat intro secara buta agar tidak memotong vokal awal.
        // Outro hanya dilewati di 4.5 detik terakhir jika DSP mengonfirmasi keheningan vokal.
        if (outroTriggered || durationMs <= NO_LYRICS_MIN_DURATION_MS) {
            return AutoSkipAction.None
        }

        val remainingMs = durationMs - positionMs
        if (positionMs >= durationMs - NO_LYRICS_OUTRO_WINDOW_MS &&
            remainingMs > MIN_REMAINING_FOR_OUTRO_SKIP_MS
        ) {
            val hasValidDsp = vocalState != null && vocalState.isValid && vocalState.isProcessingAudio
            if (hasValidDsp && vocalState!!.vocalEnergy < STRICT_SILENCE_THRESHOLD) {
                silentTickCount++
                if (silentTickCount >= REQUIRED_SILENT_TICKS) {
                    outroTriggered = true
                    return resolveOutroAction(repeatModeOne, canSkipNext)
                }
            } else {
                silentTickCount = 0
            }
        } else {
            silentTickCount = 0
        }

        return AutoSkipAction.None
    }

    private fun resolveVocalEndMs(line: LyricLine): Long {
        if (line.vocalEndMs > line.timestampMs) return line.vocalEndMs
        val lastToken = line.tokens.lastOrNull()
        if (lastToken != null) {
            return if (lastToken.endMs > lastToken.timestampMs) {
                lastToken.endMs
            } else {
                lastToken.timestampMs + DEFAULT_TAIL_MS
            }
        }
        return line.timestampMs + DEFAULT_LINE_DURATION_MS
    }

    private fun resolveOutroAction(repeatModeOne: Boolean, canSkipNext: Boolean): AutoSkipAction {
        return when {
            repeatModeOne -> AutoSkipAction.RestartTrack
            canSkipNext -> AutoSkipAction.SkipToNext
            else -> AutoSkipAction.None
        }
    }

    companion object {
        private const val LOOP_RESET_THRESHOLD_MS = 1_500L
        private const val LOOP_PREVIOUS_MIN_MS = 5_000L

        private const val INTRO_WINDOW_MS = 2_500L
        private const val MIN_INTRO_TO_SKIP_MS = 3_500L
        private const val INTRO_LEAD_IN_MS = 300L
        private const val MIN_SKIP_GAIN_MS = 500L
        private const val MIN_REMAINING_AFTER_INTRO_MS = 2_000L

        private const val MIN_TRACK_DURATION_FOR_OUTRO_MS = 10_000L
        private const val MIN_REMAINING_FOR_OUTRO_SKIP_MS = 1_200L
        private const val OUTRO_SILENCE_BUFFER_MS = 2_500L
        private const val OUTRO_BYPASS_BUFFER_MS = 4_000L
        private const val VOCAL_SILENCE_THRESHOLD = 0.015f
        private const val STRICT_SILENCE_THRESHOLD = 0.012f
        private const val REQUIRED_SILENT_TICKS = 2

        private const val NO_LYRICS_MIN_DURATION_MS = 20_000L
        private const val NO_LYRICS_OUTRO_WINDOW_MS = 4_500L

        private const val DEFAULT_TAIL_MS = 2_000L
        private const val DEFAULT_LINE_DURATION_MS = 2_500L
    }
}
