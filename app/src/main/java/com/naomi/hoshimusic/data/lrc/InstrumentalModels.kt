package com.naomi.hoshimusic.data.lrc

/**
 * [V33]: Tipe anotasi lirik untuk klasifikasi struktural.
 */
enum class LyricAnnotationType {
    /** Baris berisi vokal/lirik yang dinyanyikan. */
    VOCAL,
    /** Label struktur lagu seperti [Chorus], [Verse], [Bridge]. */
    SECTION_LABEL,
    /** Pemisah visual seperti "---" atau "...". */
    SEPARATOR
}
