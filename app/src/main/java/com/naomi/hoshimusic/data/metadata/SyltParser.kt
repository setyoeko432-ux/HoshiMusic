package com.naomi.hoshimusic.data.metadata

import com.naomi.hoshimusic.data.LyricLine
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * [V17]: Binary Decoder for ID3v2 SYLT (Synchronized Lyrics) frames.
 *
 * SYLT is a sequence of [Null-Terminated String][4-byte Big-Endian Timestamp].
 * Support both Milliseconds (Type 2) and MPEG Frames (Type 1).
 */
internal object SyltParser {

    /**
     * Parses the binary SYLT payload.
     * @param bytes The raw SYLT lyrics data.
     * @param format 1 = MPEG frames, 2 = Milliseconds.
     * @param sampleRate Used only for Type 1 conversion.
     * @param textEncoding Optional ID3v2 text encoding byte (0=ISO-8859-1, 1=UTF-16 BOM, 2=UTF-16BE, 3=UTF-8).
     */
    fun parse(
        bytes: ByteArray,
        format: Int,
        sampleRate: Int? = null,
        textEncoding: Int? = null
    ): List<LyricLine> {
        if (bytes.isEmpty()) return emptyList()

        val lines = mutableListOf<LyricLine>()
        val buffer = ByteBuffer.wrap(bytes)

        // Conversion factor for MPEG frames (Type 1):
        // MPEG-1 Layer III (>24kHz) uses 1152 samples/frame; MPEG-2/2.5 (<=24kHz) uses 576.
        val frameMsFactor = if (format == 1) {
            val effectiveSampleRate = if (sampleRate != null && sampleRate > 0) sampleRate else 44100
            val samplesPerFrame = if (effectiveSampleRate > 24000) 1152.0 else 576.0
            samplesPerFrame * 1000.0 / effectiveSampleRate
        } else 1.0

        val detectedUtf16 = detectUtf16Charset(bytes, textEncoding)
        var currentUtf16Charset = detectedUtf16

        while (buffer.hasRemaining()) {
            val text: String
            if (detectedUtf16 != null) {
                // 1a. Read UTF-16 text until 2-byte null terminator (0x00 0x00)
                val textBytes = mutableListOf<Byte>()
                while (buffer.remaining() >= 2) {
                    val b0 = buffer.get()
                    val b1 = buffer.get()
                    if (b0 == 0.toByte() && b1 == 0.toByte()) break
                    textBytes.add(b0)
                    textBytes.add(b1)
                }

                if (textBytes.isEmpty() && buffer.remaining() < 4) break

                val raw = textBytes.toByteArray()
                val (startOffset, entryCharset) = when {
                    raw.size >= 2 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte() -> {
                        currentUtf16Charset = StandardCharsets.UTF_16LE
                        2 to StandardCharsets.UTF_16LE
                    }
                    raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte() -> {
                        currentUtf16Charset = StandardCharsets.UTF_16BE
                        2 to StandardCharsets.UTF_16BE
                    }
                    else -> 0 to (currentUtf16Charset ?: detectedUtf16)
                }
                text = String(raw, startOffset, raw.size - startOffset, entryCharset)
                    .replace("\uFEFF", "")
                    .trim()
            } else {
                // 1b. Read 1-byte-terminated text (ISO-8859-1 or UTF-8) until 0x00
                val textBytes = mutableListOf<Byte>()
                while (buffer.hasRemaining()) {
                    val b = buffer.get()
                    if (b == 0.toByte()) break
                    textBytes.add(b)
                }

                if (textBytes.isEmpty() && !buffer.hasRemaining()) break

                val raw = textBytes.toByteArray()
                text = decodeSingleByteOrUtf8(raw, textEncoding).trim()
            }

            // 2. Read 4-byte unsigned big-endian timestamp
            if (buffer.remaining() >= 4) {
                val rawTimestamp = buffer.getInt().toLong() and 0xFFFFFFFFL
                val timestampMs = if (format == 1) {
                    (rawTimestamp * frameMsFactor).toLong()
                } else {
                    rawTimestamp
                }

                if (text.isNotEmpty()) {
                    lines.add(
                        LyricLine(
                            timestampMs = timestampMs.coerceAtLeast(0L),
                            text = text
                        )
                    )
                }
            }
        }

        return lines.sortedBy { it.timestampMs }
    }

    private fun detectUtf16Charset(bytes: ByteArray, textEncoding: Int?): Charset? {
        if (textEncoding == 0 || textEncoding == 3) return null
        if (textEncoding == 1) {
            return when {
                bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> StandardCharsets.UTF_16LE
                bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> StandardCharsets.UTF_16BE
                else -> StandardCharsets.UTF_16BE
            }
        }
        if (textEncoding == 2) return StandardCharsets.UTF_16BE

        // Auto-detect BOM
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return StandardCharsets.UTF_16LE
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return StandardCharsets.UTF_16BE
        }

        // Heuristic for BOM-less UTF-16 in SYLT
        val sampleLen = minOf(bytes.size, 64) and -2
        if (sampleLen >= 4) {
            var evenZeroes = 0
            var oddZeroes = 0
            for (i in 0 until sampleLen step 2) {
                if (bytes[i] == 0.toByte()) evenZeroes++
                if (bytes[i + 1] == 0.toByte()) oddZeroes++
            }
            val pairs = sampleLen / 2
            if (oddZeroes > evenZeroes * 2 && oddZeroes >= (pairs / 2).coerceAtLeast(2)) {
                return StandardCharsets.UTF_16LE
            }
            if (evenZeroes > oddZeroes * 2 && evenZeroes >= (pairs / 2).coerceAtLeast(2)) {
                return StandardCharsets.UTF_16BE
            }
        }
        return null
    }

    private fun decodeSingleByteOrUtf8(raw: ByteArray, textEncoding: Int?): String {
        if (textEncoding == 0) return String(raw, StandardCharsets.ISO_8859_1)
        if (textEncoding == 3) return String(raw, StandardCharsets.UTF_8)

        return try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(raw))
                .toString()
        } catch (_: CharacterCodingException) {
            String(raw, StandardCharsets.ISO_8859_1)
        }
    }
}
