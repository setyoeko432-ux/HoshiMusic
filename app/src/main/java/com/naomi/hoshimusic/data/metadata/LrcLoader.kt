package com.naomi.hoshimusic.data.metadata

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.Locale

/**
 * [C11][C12] Smart .lrc loading + structured parsing.
 *
 * C11: Real-world .lrc files arrive as UTF-8 (with/without BOM), UTF-16,
 * or legacy ANSI codecs (GB18030/EUC-KR/Shift_JIS/Big5/windows-1252) from Chinese-market
 * players. Blind UTF-8 reading produces garbage. We cascade:
 * BOM sniff → BOM-less UTF-16 sniff → strict UTF-8 validation → scored legacy-codec candidates.
 *
 * C12: The stored form is a NORMALIZED LRC (timestamps canonicalized,
 * lines time-sorted, enhanced word-tags stripped, offset applied) instead
 * of the raw file dump, so consumers get predictable text.
 */
private val LRC_LOADER_TIMESTAMP = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]")
private val LRC_LOADER_ENHANCED_WORD_TAG = Regex("<\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?>")
private val LRC_LOADER_OFFSET_TAG = Regex("\\[offset:\\s*([+-]?\\d+)\\s*\\]", RegexOption.IGNORE_CASE)

internal object LrcLoader {

    /** Refuse to slurp absurd sidecar files (corrupt/misnamed). */
    private const val MAX_BYTES = 5L * 1024 * 1024

    data class LrcLine(val timeMs: Long, val text: String)

    /** Reads + decodes + normalizes an .lrc file. Null when unreadable. */
    fun loadSmart(file: File): String? = try {
        if (!file.isFile || file.length() <= 0 || file.length() > MAX_BYTES) null
        else file.readBytes().let(::decodeSmart)?.let(::normalize)
    } catch (_: Exception) {
        null
    }

    /** Reads + decodes an .lrc file without stripping enhanced karaoke word tags. */
    fun loadRaw(file: File): String? = try {
        if (!file.isFile || file.length() <= 0 || file.length() > MAX_BYTES) null
        else file.readBytes().let(::decodeSmart)
    } catch (_: Exception) {
        null
    }

    /**
     * Decodes raw .lrc bytes with the cascade described above.
     * Returns null only when every strategy fails.
     */
    fun decodeSmart(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null

        // 1. BOM sniffing is authoritative when present.
        when {
            bytes.hasPrefix(0xEF, 0xBB, 0xBF) ->
                return strictDecode(bytes, 3, Charsets.UTF_8) ?: utf8Lenient(bytes, 3)
            bytes.hasPrefix(0xFF, 0xFE) ->
                return strictDecode(bytes, 2, Charsets.UTF_16LE)
                    ?: strictDecode(bytes, 2, Charsets.UTF_16BE)
            bytes.hasPrefix(0xFE, 0xFF) ->
                return strictDecode(bytes, 2, Charsets.UTF_16BE)
                    ?: strictDecode(bytes, 2, Charsets.UTF_16LE)
        }

        // 2. BOM-less UTF-16 detection (must run before UTF-8 since 0x00 + ASCII is valid UTF-8).
        detectBomlessUtf16(bytes)?.let { utf16Charset ->
            strictDecode(bytes, 0, utf16Charset)?.let { decoded ->
                if ('\u0000' !in decoded) return decoded.replace("\uFEFF", "")
            }
        }

        // 3. Strict UTF-8 — rejects legacy ANSI bytes outright.
        strictDecode(bytes, 0, Charsets.UTF_8)?.let { return it.replace("\uFEFF", "") }

        // 4. Legacy candidates: score all clean decodes so GB18030 doesn't greedily shadow
        //    Shift_JIS, EUC-KR, Big5, or windows-1252.
        var bestText: String? = null
        var bestScore = Int.MIN_VALUE
        for (cs in legacyCandidates()) {
            val decoded = strictDecode(bytes, 0, cs) ?: continue
            val score = scoreLegacyDecode(decoded)
            if (score > bestScore) {
                bestScore = score
                bestText = decoded
            }
        }
        if (bestText != null) return bestText

        // 5. Never-fail last resort so a weird sidecar never blocks lyrics.
        return utf8Lenient(bytes, 0)
    }

    /**
     * [C12] Parses raw LRC content into timed lines:
     * applies [offset:], strips enhanced word-tags, supports multiple
     * timestamps per line, sorts by time, drops empty/meta lines.
     */
    fun parse(content: String): List<LrcLine> {
        val offsetMs = LRC_LOADER_OFFSET_TAG.find(content)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

        val lines = mutableListOf<LrcLine>()
        for (rawLine in content.lineSequence()) {
            val stamps = LRC_LOADER_TIMESTAMP.findAll(rawLine).toList()
            if (stamps.isEmpty()) continue

            val text = rawLine.substring(stamps.last().range.last + 1)
                .replace(LRC_LOADER_ENHANCED_WORD_TAG, "")
                .trim()
            if (text.isEmpty()) continue

            for (m in stamps) {
                val minutes = m.groupValues[1].toLong()
                val seconds = m.groupValues[2].toLong()
                val fracRaw = m.groupValues[3]
                val fracMs = when (fracRaw.length) {
                    0 -> 0L
                    1 -> fracRaw.toLong() * 100
                    2 -> fracRaw.toLong() * 10
                    else -> fracRaw.take(3).toLong()
                }
                val timeMs = minutes * 60_000 + seconds * 1_000 + fracMs - offsetMs
                lines += LrcLine(timeMs.coerceAtLeast(0L), text)
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    /**
     * Canonical persisted form: "[mm:ss.SSS] text" per line, sorted,
     * metadata-free. Keeps DB payload stable across rescans.
     */
    fun normalize(content: String): String {
        val parsed = parse(content)
        if (parsed.isEmpty()) return content.trim()
        return parsed.joinToString("\n") { line ->
            val min = line.timeMs / 60_000
            val sec = (line.timeMs % 60_000) / 1_000
            val ms = line.timeMs % 1_000
            String.format(Locale.US, "[%02d:%02d.%03d] %s", min, sec, ms, line.text)
        }
    }

    // ---- internals -------------------------------------------------------

    private fun detectBomlessUtf16(bytes: ByteArray): Charset? {
        if (bytes.size < 2 || bytes.size % 2 != 0) return null
        val sampleLen = minOf(bytes.size, 512) and -2
        if (sampleLen < 2) return null

        var evenZeroes = 0
        var oddZeroes = 0
        for (i in 0 until sampleLen step 2) {
            if (bytes[i] == 0.toByte()) evenZeroes++
            if (bytes[i + 1] == 0.toByte()) oddZeroes++
        }
        val pairs = sampleLen / 2
        val threshold = (pairs * 0.25).toInt().coerceAtLeast(1)
        return when {
            oddZeroes >= threshold && oddZeroes > evenZeroes * 2 -> Charsets.UTF_16LE
            evenZeroes >= threshold && evenZeroes > oddZeroes * 2 -> Charsets.UTF_16BE
            else -> null
        }
    }

    private fun scoreLegacyDecode(text: String): Int {
        var score = 0
        var nonAsciiRun = 0
        for (ch in text) {
            val code = ch.code
            if (code >= 0x80) nonAsciiRun++ else nonAsciiRun = 0

            score += when {
                code in 0x3040..0x30FF -> 6 // Hiragana & Katakana (Shift_JIS)
                code in 0xAC00..0xD7AF -> 6 // Hangul Syllables (EUC-KR)
                code in 0x4E00..0x9FFF -> 3 // Common CJK Unified Ideographs
                code in 0x3000..0x303F || code in 0xFF01..0xFF5E -> 2 // CJK punctuation / fullwidth
                code in 0x0020..0x007E -> 1 // Preserved ASCII (penalizes codecs that swallow ASCII trail bytes)
                code in 0x00C0..0x00FF && Character.isLetter(ch) ->
                    if (nonAsciiRun >= 2) -1 else 2 // Isolated Latin-1 letters vs CJK mojibake runs
                code in 0x2013..0x2026 -> 1 // Windows-1252 smart quotes / dashes
                code in 0x3400..0x4DBF || code in 0xE000..0xF8FF -> -4 // CJK Ext A / PUA
                code in 0x0080..0x00BF -> -2 // C1 controls / Latin-1 symbols from CJK mojibake
                code < 0x20 && ch != '\n' && ch != '\r' && ch != '\t' -> -6
                code == 0xFFFD -> -10
                else -> 0
            }
        }
        return score
    }

    private fun legacyCandidates(): List<Charset> = listOf(
        "Shift_JIS", "EUC-KR", "GB18030", "Big5", "windows-1252"
    ).mapNotNull { name -> runCatching { charset(name) }.getOrNull() }

    private fun strictDecode(bytes: ByteArray, offset: Int, cs: Charset): String? = try {
        cs.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    } catch (_: IndexOutOfBoundsException) {
        null
    } catch (_: Exception) {
        null
    }

    private fun utf8Lenient(bytes: ByteArray, offset: Int): String =
        String(bytes, offset, bytes.size - offset, Charsets.UTF_8)

    private fun ByteArray.hasPrefix(vararg prefix: Int): Boolean {
        if (size < prefix.size) return false
        prefix.forEachIndexed { i, p -> if ((this[i].toInt() and 0xFF) != p) return false }
        return true
    }
}
