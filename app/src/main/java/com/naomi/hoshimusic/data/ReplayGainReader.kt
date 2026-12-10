package com.naomi.hoshimusic.data

import android.content.Context
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileInputStream

/**
 * [Priority 6] Reader for ReplayGain tags with caching to reduce song transition latency.
 */
class ReplayGainReader(private val context: Context) {
    
    // [Priority 6.3] Small LRU cache to avoid re-reading recently played files
    private val cache = LruCache<String, ReplayGainInfo>(32)
    private val NONE = ReplayGainInfo(null, null, null)

    suspend fun read(uri: Uri): ReplayGainInfo? = withContext(Dispatchers.IO) {
        val cacheKey = uri.toString()
        val cached = cache.get(cacheKey)
        if (cached === NONE) return@withContext null
        if (cached != null) return@withContext cached

        runCatching {
            val bytes = readHeadAndTailBytes(uri) ?: return@runCatching null

            // Minimal allocation strategy: convert once to a ISO_8859_1 string for regex
            val searchable = bytes.toString(Charsets.ISO_8859_1)
                .replace("\u0000", "")
                .replace(',', '.')
            
            val track = TRACK_GAIN.find(searchable)?.groupValues?.getOrNull(1)?.toFloatOrNull()
                ?.takeIf { it.isFinite() && it in MIN_GAIN_DB..MAX_GAIN_DB }
            val album = ALBUM_GAIN.find(searchable)?.groupValues?.getOrNull(1)?.toFloatOrNull()
                ?.takeIf { it.isFinite() && it in MIN_GAIN_DB..MAX_GAIN_DB }
            val peak = (TRACK_PEAK.find(searchable)?.groupValues?.getOrNull(1)?.toFloatOrNull()
                ?: ALBUM_PEAK.find(searchable)?.groupValues?.getOrNull(1)?.toFloatOrNull())
                ?.takeIf { it.isFinite() && it in 0f..MAX_PEAK }
            
            val info = if (track == null && album == null) {
                NONE
            } else {
                ReplayGainInfo(track, album, peak)
            }
            cache.put(cacheKey, info)
            if (info === NONE) null else info
        }.getOrNull()
    }

    private fun readHeadAndTailBytes(uri: Uri): ByteArray? {
        val seekableBytes = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { fis ->
                    val channel = fis.channel
                    val fileSize = channel.size()
                    if (fileSize <= 0L) return@use null
                    val headLen = minOf(fileSize, MAX_SCAN_BYTES.toLong()).toInt()
                    val headBytes = ByteArray(headLen)
                    var headRead = 0
                    while (headRead < headLen) {
                        val n = fis.read(headBytes, headRead, headLen - headRead)
                        if (n <= 0) break
                        headRead += n
                    }
                    if (fileSize > MAX_SCAN_BYTES) {
                        val tailStart = maxOf(MAX_SCAN_BYTES.toLong(), fileSize - TAIL_SCAN_BYTES)
                        val tailLen = (fileSize - tailStart).toInt()
                        channel.position(tailStart)
                        val tailBytes = ByteArray(tailLen)
                        var tailRead = 0
                        while (tailRead < tailLen) {
                            val n = fis.read(tailBytes, tailRead, tailLen - tailRead)
                            if (n <= 0) break
                            tailRead += n
                        }
                        val out = ByteArrayOutputStream(headRead + 1 + tailRead)
                        out.write(headBytes, 0, headRead)
                        out.write('\n'.code)
                        out.write(tailBytes, 0, tailRead)
                        out.toByteArray()
                    } else {
                        if (headRead == headBytes.size) headBytes else headBytes.copyOf(headRead)
                    }
                }
            }
        }.getOrNull()

        if (seekableBytes != null) return seekableBytes

        return context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (total < MAX_SCAN_BYTES) {
                val count = input.read(buffer, 0, minOf(buffer.size, MAX_SCAN_BYTES - total))
                if (count <= 0) break
                output.write(buffer, 0, count)
                total += count
            }
            output.toByteArray()
        }
    }

    private companion object {
        const val MAX_SCAN_BYTES = 1 * 1024 * 1024 // [Priority 6] Reduced from 2MB to 1MB
        const val TAIL_SCAN_BYTES = 64 * 1024
        const val MIN_GAIN_DB = -50.0f
        const val MAX_GAIN_DB = 50.0f
        const val MAX_PEAK = 10.0f
        // Require decimal or 'dB' unit (and avoid crossing into another REPLAYGAIN_ key)
        // so MP4 binary atom length/flag bytes before 'data' don't false-match.
        val TRACK_GAIN = Regex("(?i)REPLAYGAIN_TRACK_GAIN(?:(?!REPLAYGAIN_)[\\s\\S]){0,48}?([+\\-]?\\d+\\.\\d+|[+\\-]?\\d+(?=\\s*db\\b))")
        val ALBUM_GAIN = Regex("(?i)REPLAYGAIN_ALBUM_GAIN(?:(?!REPLAYGAIN_)[\\s\\S]){0,48}?([+\\-]?\\d+\\.\\d+|[+\\-]?\\d+(?=\\s*db\\b))")
        val TRACK_PEAK = Regex("(?i)REPLAYGAIN_TRACK_PEAK(?:(?!REPLAYGAIN_)[\\s\\S]){0,48}?(\\d+\\.\\d+)")
        val ALBUM_PEAK = Regex("(?i)REPLAYGAIN_ALBUM_PEAK(?:(?!REPLAYGAIN_)[\\s\\S]){0,48}?(\\d+\\.\\d+)")
    }
}
