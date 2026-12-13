package com.naomi.hoshimusic.util

import androidx.compose.ui.graphics.Color
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.data.metadata.ScanStatus
import java.time.Instant
import java.time.ZoneId

/**
 * Unified Quality Resolver & Metadata Formatter (v1.4.6 cleanup).
 * 
 * Provides a single source of truth for audio quality badges and 
 * metadata display across the app.
 */
object QualityResolver {

    enum class AudioQuality(val label: String, val color: Color) {
        HI_RES("HI-RES", Color(0xFFFFD700)),
        LOSSLESS("LOSSLESS", Color(0xFFFF4081)),
        HQ("HQ", Color(0xFF2196F3)),
        NONE("", Color.Transparent)
    }

    fun resolve(song: Song): AudioQuality {
        // Fast-path: MediaStore provides sampleRate (API 31+), bitrate (API 30+), mimeType (always).
        // Use these for immediate classification without waiting for heavy deep scan.
        val sampleRate = song.sampleRate ?: 0
        val bitrate = song.bitrate ?: 0
        val mimeType = song.mimeType?.uppercase() ?: ""
        
        // Lossless detection: trust verified codec/container when verified, else MIME fallback
        val losslessCodecs = listOf("FLAC", "ALAC", "WAV", "PCM", "AIFF", "DSF", "DFF", "DSD")
        val isLosslessMime = losslessCodecs.any { mimeType.contains(it) }
        val isVerified = song.isFormatVerified
        val container = song.container?.uppercase()
        val codec = song.codec?.uppercase()
        val isVerifiedLossless = losslessCodecs.any { it == codec || it == container }
        val isLossless = if (isVerified) isVerifiedLossless else isLosslessMime
        val isDsd = codec in listOf("DSF", "DFF", "DSD") ||
            container in listOf("DSF", "DFF", "DSD") ||
            (!isVerified && (mimeType.contains("DSF") || mimeType.contains("DFF") || mimeType.contains("DSD")))

        val bitDepth = song.bitDepth ?: 0

        return when {
            // Policy [C3]: Lossless (>= 24-bit AND >= 48kHz) or 1-bit DSD (>= 2.8224 MHz)
            isLossless && ((bitDepth >= 24 && sampleRate >= 48000) || (isDsd && sampleRate >= 2_822_400)) -> AudioQuality.HI_RES
            isLossless -> AudioQuality.LOSSLESS
            // Policy [C3]: HQ for high bitrate lossy (>= 320 kbps)
            bitrate >= 320_000 -> AudioQuality.HQ
            else -> AudioQuality.NONE
        }
    }

    fun formatYearAdded(dateAddedSeconds: Long?): String {
        if (dateAddedSeconds == null || dateAddedSeconds <= 0L) return ""
        return try {
            Instant.ofEpochSecond(dateAddedSeconds)
                .atZone(ZoneId.systemDefault())
                .year
                .toString()
        } catch (_: Exception) {
            ""
        }
    }

    fun getTechnicalSummary(song: Song): String {
        val parts = mutableListOf<String>()
        val level = resolve(song)
        if (level != AudioQuality.NONE) parts.add(level.label)

        song.sampleRate?.takeIf { it > 0 }?.let {
            val khz = it.toFloat() / 1000f
            val formatted = if (khz % 1.0f == 0.0f) "%.0f".format(java.util.Locale.ROOT, khz) else "%.1f".format(java.util.Locale.ROOT, khz)
            parts.add("$formatted kHz")
        }

        song.bitDepth?.takeIf { it > 0 }?.let {
            parts.add("$it-bit")
        }

        val resolvedBitrate = song.bitrate?.takeIf { it > 0 } ?: if (song.durationMs > 1000 && song.fileSize > 0) {
            ((song.fileSize * 8L) / (song.durationMs / 1000L)).toInt()
        } else 0
        if (resolvedBitrate > 0) {
            val kbps = (resolvedBitrate + 500) / 1000
            if (kbps > 0) parts.add("$kbps kbps")
        }

        song.getCleanFormat().takeIf { it.isNotBlank() }?.let {
            parts.add(it)
        }

        return parts.joinToString(" • ")
    }
}
