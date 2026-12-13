package com.naomi.hoshimusic.playback.route

/**
 * Pure function yang menentukan apakah BT Clarity Guard harus aktif.
 */
object BtClarityPolicy {
    const val MODE_AUTO = 0
    const val MODE_ALWAYS_ON_BT = 1
    const val MODE_OFF = 2

    fun shouldEngage(
        isSpeakerLike: Boolean,
        isSbcOrUnknown: Boolean
    ): Boolean {
        // Berdasarkan verifikasi: SBC merusak koherensi 200-500 Hz pada speaker bluetooth.
        return isSpeakerLike && isSbcOrUnknown
    }

    fun resolveEffective(
        guardMode: Int,
        autoActive: Boolean,
        btPresent: Boolean
    ): Boolean {
        return when (guardMode) {
            MODE_ALWAYS_ON_BT -> btPresent
            MODE_OFF -> false
            else -> autoActive
        }
    }
}
