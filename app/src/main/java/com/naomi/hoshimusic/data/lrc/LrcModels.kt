package com.naomi.hoshimusic.data.lrc

internal object LrcConstants {
    // Porsi dari jeda hening MURNI (setelah estimasi vokal selesai) yang wajib dilewati dulu
    const val SAFETY_MARGIN_GAP_RATIO = 0.40

    // Batas maksimum durasi vokal yang ditambah untuk kata yang teridentifikasi "rawan ditahan lama"
    const val SUSTAIN_PRONE_MAX_MS = 8_000L
}

/** [V32]: State presentasi lirik untuk sinkronisasi UI. */
sealed interface LyricPresentationState {
    data class Vocal(val lineIndex: Int) : LyricPresentationState
    data class SectionLabel(val lineIndex: Int, val text: String) : LyricPresentationState
    data object None : LyricPresentationState
}
