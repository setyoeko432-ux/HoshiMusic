package com.naomi.hoshimusic.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.naomi.hoshimusic.data.db.HoshiDatabase
import androidx.media3.common.util.UnstableApi
import com.naomi.hoshimusic.data.db.LyricsCacheEntity
import com.naomi.hoshimusic.data.lrc.LyricAnnotationType
import com.naomi.hoshimusic.data.metadata.LrcLoader
import com.naomi.hoshimusic.util.HoshiRomanizer
import android.util.LruCache
import com.naomi.hoshimusic.util.NonLexicalVocalizationDetector
import com.naomi.hoshimusic.util.RomajiHelper
import com.naomi.hoshimusic.util.RomanizationLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * LyricsRepository (V10 - With Romanization & Translation)
 */
private val LYRIC_WHITESPACE_REGEX = Regex("\\s+")
private val LRC_TIMESTAMP_REGEX = Regex("\\[\\d+:\\d+[.:]\\d+\\]")

@UnstableApi
class LyricsRepository(private val context: Context) {

    private val db = HoshiDatabase.getDatabase(context)
    private val lyricsDao = db.lyricsDao()
    private val overrideDao = db.translationOverrideDao()

    // [V17]: In-memory cache for parsed lyrics results to speed up UI switching
    private val memoryCache = LruCache<String, LyricsResult>(256)

    suspend fun saveTranslationOverride(mediaId: String, timestampMs: Long, text: String) {
        if (text.isBlank()) {
            overrideDao.deleteOverride(mediaId, timestampMs)
        } else {
            overrideDao.saveOverride(com.naomi.hoshimusic.data.db.TranslationOverrideEntity(mediaId, timestampMs, text))
        }
        // [V16]: Invalidate cache to force a fresh merge of the correction
        lyricsDao.deleteLyrics(mediaId)
        memoryCache.evictAll() // Clear all to be safe, or we could filter by mediaId prefix
    }

    suspend fun saveTranslationOverrides(mediaId: String, overrides: Map<Long, String>) {
        if (overrides.isEmpty()) return
        val toDelete = mutableListOf<Long>()
        val toSave = mutableListOf<com.naomi.hoshimusic.data.db.TranslationOverrideEntity>()
        overrides.forEach { (timestampMs, text) ->
            if (text.isBlank()) {
                toDelete.add(timestampMs)
            } else {
                toSave.add(com.naomi.hoshimusic.data.db.TranslationOverrideEntity(mediaId, timestampMs, text))
            }
        }
        toDelete.forEach { overrideDao.deleteOverride(mediaId, it) }
        if (toSave.isNotEmpty()) {
            overrideDao.saveOverrides(toSave)
        }
        lyricsDao.deleteLyrics(mediaId)
        memoryCache.evictAll()
    }

    suspend fun getTranslationOverrides(mediaId: String) = overrideDao.getOverridesForSong(mediaId)

    suspend fun load(
        song: Song, 
        priority: LyricSourcePriority = LyricSourcePriority.EXTERNAL_FIRST, 
        romanize: Boolean = true,
        useTranslation: Boolean = false
    ): LyricsResult = withContext(Dispatchers.IO) {
        val translationVersion = 1
        val sidecarName = song.displayName.substringBeforeLast('.') + ".lrc"
        val sidecarData = findSidecarData(song, sidecarName)
        val sidecarModified = sidecarData?.second ?: 0L
        val audioModifiedMs = resolveAudioModified(song)
        val cacheKey = "${song.stableId}_${priority.name}_${romanize}_${useTranslation}_m${sidecarModified}_a${audioModifiedMs}_tr${translationVersion}_v${HoshiRomanizer.VERSION}_p${LrcParser.VERSION}"

        // Check memory cache after resolving sidecar & audio file timestamps so edited metadata invalidates cache
        memoryCache.get(cacheKey)?.let { return@withContext it }

        // [V16]: Refactor to allow override merge even on cache hits
        val cached = lyricsDao.getLyrics(cacheKey)
        val latestSourceMs = maxOf(song.dateAddedMs, audioModifiedMs, sidecarModified * 1_000L)

        var result: LyricsResult? = if (cached != null && cached.lastUpdatedMs >= latestSourceMs) {
            LyricsResult(
                lines = jsonToLines(cached.linesJson),
                plainText = cached.plainText,
                sourceName = cached.sourceName
            )
        } else null

        if (result == null) {
            if (priority == LyricSourcePriority.EXTERNAL_FIRST) {
                val content = sidecarData?.first?.let(::readText) ?: loadLegacyExternal(song, sidecarName)
                if (!content.isNullOrBlank()) {
                    val lines = LrcParser.parse(content, lang = song.detectedLanguage)
                    result = LyricsResult(
                        lines = lines,
                        plainText = lines.joinToString("\n") { it.text },
                        sourceName = sidecarName
                    )
                } else {
                    result = loadDeepMetadata(song)
                }
            } else {
                result = loadDeepMetadata(song)
                if (result == null || result!!.lines.isEmpty()) {
                    val content = sidecarData?.first?.let(::readText) ?: loadLegacyExternal(song, sidecarName)
                    if (!content.isNullOrBlank()) {
                        val lines = LrcParser.parse(content, lang = song.detectedLanguage)
                        result = LyricsResult(
                            lines = lines,
                            plainText = lines.joinToString("\n") { it.text },
                            sourceName = sidecarName
                        )
                    }
                }
            }

            if (result == null) {
                result = LyricsResult(sourceName = null)
            } else {
                // [1b] Fallback deteksi bahasa dari lirik jika metadata masih UNKNOWN
                val effectiveLang = if (song.detectedLanguage == RomanizationLanguage.UNKNOWN) {
                    HoshiRomanizer.detectLyricsLanguage(result!!.plainText)
                } else song.detectedLanguage

                if (romanize && (HoshiRomanizer.isSupported() || effectiveLang == RomanizationLanguage.JA)) {
                    result = applyRomanizationRealTime(result!!, effectiveLang)
                }

                // Save to cache
                lyricsDao.insertLyrics(LyricsCacheEntity(
                    mediaId = cacheKey,
                    linesJson = linesToJson(result!!.lines),
                    plainText = result!!.plainText,
                    sourceName = result!!.sourceName,
                    lastUpdatedMs = System.currentTimeMillis()
                ))
            }
        }

        // [Smart Merge] Apply User Corrections with Highest Priority - ALWAYS runs
        val overrides = overrideDao.getOverridesForSong(song.stableId)
            .associateBy { it.timestampMs }
        
        if (overrides.isNotEmpty() && result != null) {
            val linesWithOverrides = result.lines.map { line ->
                val correction = overrides[line.timestampMs]?.correctedText
                if (!correction.isNullOrBlank()) {
                    line.copy(translation = correction)
                } else line
            }
            result = result.copy(lines = linesWithOverrides)
        }
        if (useTranslation && result != null) {
            result = applySecondaryTranslation(result)
        }

        val finalResult = result ?: LyricsResult(sourceName = null)
        memoryCache.put(cacheKey, finalResult)
        finalResult
    }

    private fun linesToJson(lines: List<LyricLine>): String {
        val array = JSONArray()
        lines.forEach { line ->
            val obj = JSONObject().apply {
                put("ts", line.timestampMs)
                put("txt", line.text)
                if (line.agent != null) put("agent", line.agent)
                if (line.vocalEndMs > 0) put("vEnd", line.vocalEndMs)
                if (line.translation != null) put("trans", line.translation)
                if (line.romanizedText != null) put("rom", line.romanizedText)
                if (line.annotationType != LyricAnnotationType.VOCAL) put("annType", line.annotationType.name)
                if (line.tokens.isNotEmpty()) {
                    val tokensArray = JSONArray()
                    line.tokens.forEach { token ->
                        tokensArray.put(JSONObject().apply {
                            put("ts", token.timestampMs)
                            put("txt", token.text)
                            put("end", token.endMs)
                            if (token.romanized != null) put("rom", token.romanized)
                            if (token.isMorphemeInterior) put("int", true)
                        })
                    }
                    put("tokens", tokensArray)
                }
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun jsonToLines(json: String): List<LyricLine> {
        val array = JSONArray(json)
        val lines = mutableListOf<LyricLine>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val tokensArray = obj.optJSONArray("tokens")
            val tokens = mutableListOf<LyricToken>()
            if (tokensArray != null) {
                for (j in 0 until tokensArray.length()) {
                    val tObj = tokensArray.getJSONObject(j)
                    tokens.add(
                        LyricToken(
                            timestampMs = tObj.getLong("ts"),
                            text = tObj.getString("txt"),
                            endMs = tObj.getLong("end"),
                            romanized = if (tObj.has("rom") && !tObj.isNull("rom")) tObj.getString("rom") else null,
                            isMorphemeInterior = tObj.optBoolean("int", false)
                        )
                    )
                }
            }
            val annotationType = obj.optString("annType", "").let { name ->
                if (name.isEmpty()) LyricAnnotationType.VOCAL
                else runCatching { LyricAnnotationType.valueOf(name) }.getOrDefault(LyricAnnotationType.VOCAL)
            }
            lines.add(LyricLine(
                timestampMs = obj.getLong("ts"),
                text = obj.getString("txt"),
                tokens = tokens,
                agent = if (obj.has("agent") && !obj.isNull("agent")) obj.getString("agent") else null,
                vocalEndMs = obj.optLong("vEnd", 0L),
                translation = if (obj.has("trans") && !obj.isNull("trans")) obj.getString("trans") else null,
                romanizedText = if (obj.has("rom") && !obj.isNull("rom")) obj.getString("rom") else null,
                annotationType = annotationType
            ))
        }
        return lines
    }

    private fun applyRomanizationRealTime(result: LyricsResult, lang: RomanizationLanguage): LyricsResult {
        // Japanese uses Kuromoji plus the pure-JVM kana converter and is
        // available on minSdk 26. Chinese/Korean still require Android ICU.
        if (!HoshiRomanizer.isSupported() && lang != RomanizationLanguage.JA) return result

        return result.copy(lines = result.lines.map { line ->
            val rawText = line.text.trim()

            // 1. Skip baris kosong dan baris format "asli|romaji"
            if (rawText.isBlank() || rawText.contains("|")) {
                return@map line
            }

            // [V18]: Sanitize mark before romanization engine
            val cleanForRomanizer = rawText.trim()
            val lineLang = HoshiRomanizer.detectLanguage(cleanForRomanizer)

            // Jangan paksa baris Latin/Inggris/Unknown masuk ke tokenizer Kuromoji
            when {
                lineLang == RomanizationLanguage.LATIN ||
                lineLang == RomanizationLanguage.EN ||
                lineLang == RomanizationLanguage.UNKNOWN ||
                lineLang == RomanizationLanguage.INSTRUMENTAL -> line
                lang == RomanizationLanguage.JA &&
                    (lineLang == RomanizationLanguage.JA || lineLang == RomanizationLanguage.HAN_AMBIGUOUS) ->
                    applyJaRomanization(line, cleanForRomanizer)
                else -> {
                    val effectiveLineLang = if (lineLang == RomanizationLanguage.HAN_AMBIGUOUS) lang else lineLang
                    applyGenericRomanization(line, cleanForRomanizer, effectiveLineLang)
                }
            }
        })
    }

    private fun applyJaRomanization(line: LyricLine, rawText: String): LyricLine {
        val morphemes = HoshiRomanizer.furiganaTokens(rawText)
        if (morphemes.isEmpty()) return line

        val normalizedText = HoshiRomanizer.normalizeFullWidth(rawText)

        // [3b] Penyatuan mesin JA: derive romanizedText dari morfem yang sama
        val lineRomanized = morphemes
            .joinToString(" ") { it.romaji ?: it.surface }
            .replace(LYRIC_WHITESPACE_REGEX, " ")
            .trim()
        val lineHasRomaji = lineRomanized.isNotEmpty() && lineRomanized != normalizedText

        if (line.tokens.isEmpty()) {
            return line.copy(romanizedText = if (lineHasRomaji) lineRomanized else null)
        }

        // [3a] Algoritma Alignment Offset (berbasis normalizedText agar selaras dengan m.surface dari furiganaTokens)
        val morphemeRanges = mutableListOf<Pair<IntRange, String>>()
        var mOffset = 0
        morphemes.forEach { m ->
            val start = normalizedText.indexOf(m.surface, mOffset)
            if (start != -1) {
                val end = start + m.surface.length
                morphemeRanges.add(IntRange(start, end - 1) to (m.romaji ?: m.surface))
                mOffset = end
            }
        }

        // Track cumulative normalized length across tokens so NFKC
        // dakuten merging (e.g. "ｶ" + "ﾞ" -> "ガ") stays aligned with mOffset.
        val cleanRawSb = StringBuilder()
        var prevNormLen = 0
        val updatedTokens = line.tokens.map { token ->
            val cleanToken = token.text
            if (cleanRawSb.isEmpty()) {
                cleanRawSb.append(cleanToken.trimStart())
            } else {
                cleanRawSb.append(cleanToken)
            }
            val currNormLen = HoshiRomanizer.normalizeFullWidth(cleanRawSb.toString()).length
            val tStart = prevNormLen
            val tEnd = currNormLen
            prevNormLen = currNormLen

            if (cleanToken.trim().isEmpty()) return@map token
            if (tEnd <= tStart) {
                val prevIdx = (tStart - 1).coerceAtLeast(0)
                val inMorpheme = morphemeRanges.any { it.first.contains(prevIdx) }
                return@map if (inMorpheme) token.copy(romanized = null, isMorphemeInterior = true) else token
            }

            val tRange = IntRange(tStart, tEnd - 1)
            val overlaps = morphemeRanges.filter { it.first.first <= tRange.last && it.first.last >= tRange.first }
            if (overlaps.isEmpty()) return@map token

            val romaji = buildString {
                overlaps.forEach { (mRange, mRomaji) ->
                    // Jika token ini mengandung AKHIR dari morfem, tulis romajinya (Fase 3a)
                    if (tRange.contains(mRange.last)) {
                        append(mRomaji).append(" ")
                    }
                }
            }.trim()

            // Jika token ada di dalam morfem tapi bukan bagian akhirnya,
            // beri isMorphemeInterior=true agar UI tidak fallback ke Kanji mentah (Audit A5)
            // tanpa menghilangkan seluruh line di Romaji mode.
            if (romaji.isNotEmpty()) token.copy(romanized = romaji, isMorphemeInterior = false)
            else token.copy(romanized = null, isMorphemeInterior = true)
        }

        return line.copy(
            romanizedText = if (lineHasRomaji) lineRomanized else line.romanizedText,
            tokens = updatedTokens
        )
    }

    private fun applyGenericRomanization(line: LyricLine, rawText: String, lang: RomanizationLanguage): LyricLine {
        if (lang == RomanizationLanguage.JA) return applyJaRomanization(line, rawText)

        val romanized = romanizeFragment(rawText, lang)
        val lineHasRomaji = romanized.isNotBlank() && !romanized.equals(rawText, ignoreCase = true)

        val romanizedTokens = if (line.tokens.isEmpty()) {
            line.tokens
        } else {
            line.tokens.map { token ->
                val fragment = token.text.trim()
                if (fragment.isBlank()) token
                else {
                    val tokenRomaji = romanizeFragment(fragment, lang)
                    if (tokenRomaji.isNotBlank() && !tokenRomaji.equals(fragment, ignoreCase = true)) {
                        token.copy(romanized = tokenRomaji)
                    } else token
                }
            }
        }

        val tokensChanged = romanizedTokens.any { it.romanized != null }
        return if (lineHasRomaji || tokensChanged) {
            line.copy(
                romanizedText = if (lineHasRomaji) romanized else line.romanizedText,
                tokens = romanizedTokens
            )
        } else line
    }

    internal fun applySecondaryTranslationLines(lines: List<LyricLine>): List<LyricLine> =
        lines.map { line ->
            val translated = line.translation?.trim()
            if (!translated.isNullOrBlank()) {
                // [Audit V14]: Stop copy ke romanizedText. Gunakan field translation asli.
                // Kosongkan tokens: cegah Jalur 2 buildLyricAnnotatedString menduplikat
                // romaji ke baris utama. Karaoke per-kata mati di baris ini.
                line.copy(tokens = emptyList())
            } else if (line.text.contains("|")) {
                // Cegah kebocoran mode: buang bagian romaji inline supaya
                // resolvedRomanizedText() tidak jatuh ke sana saat mode Terjemahan aktif.
                line.copy(text = line.text.substringBefore("|").trim())
            } else {
                line
            }
        }

    private fun applySecondaryTranslation(result: LyricsResult): LyricsResult =
        result.copy(
            lines = result.lines.map { line ->
                val translated = line.translation?.trim()
                if (translated.isNullOrBlank() && line.text.contains("|")) {
                    line.copy(text = line.text.substringBefore("|").trim())
                } else {
                    line
                }
            }
        )

    private fun romanizeFragment(text: String, lang: RomanizationLanguage): String =
        when (lang) {
            RomanizationLanguage.JA -> RomajiHelper.toRomaji(text)
            // HoshiRomanizer.romanize() butuh API 29 sementara minSdk 26.
            // @SuppressLint hanya membungkam lint, bukan mencegah crash.
            RomanizationLanguage.KO,
            RomanizationLanguage.ZH -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                HoshiRomanizer.romanize(text, lang).romanized ?: ""
            } else ""
            else -> "" // [1a] Stop paksa JA untuk Mandarin/Unknown/Mixed
        }.trim()

    private fun loadLegacyExternal(song: Song, sidecarName: String): String? {
        return song.absolutePath?.let(::File)?.parentFile?.resolve(sidecarName)?.let(LrcLoader::loadRaw)
    }

    private suspend fun loadDeepMetadata(song: Song): LyricsResult? {
        val tag = TagMetadataReader.read(context, song.contentUri)
        if (tag != null) {
            // 1. Priority: Official Synchronized SYLT binary frame
            if (tag.syltBytes != null && tag.syltTimestampFormat != null) {
                val syltLines = com.naomi.hoshimusic.data.metadata.SyltParser.parse(
                    tag.syltBytes,
                    tag.syltTimestampFormat,
                    song.sampleRate
                )
                if (syltLines.isNotEmpty()) {
                    val plain = tag.lyrics ?: syltLines.joinToString("\n") { it.text }
                    if (plain != song.embeddedLyrics) {
                        runCatching { db.musicDao().updateEmbeddedLyrics(song.stableId, plain) }
                    }
                    return LyricsResult(
                        lines = syltLines,
                        plainText = plain,
                        sourceName = "Embedded (SYLT)"
                    )
                }
            }

            // 2. Fallback: Merged TagEngine lyrics (USLT, LYRICS, SYNCEDLYRICS, etc.)
            if (!tag.lyrics.isNullOrBlank()) {
                if (tag.lyrics != song.embeddedLyrics) {
                    runCatching { db.musicDao().updateEmbeddedLyrics(song.stableId, tag.lyrics) }
                }
                return parseEmbeddedLyricsText(tag.lyrics, song.detectedLanguage)
            }

            if (!song.embeddedLyrics.isNullOrBlank()) {
                runCatching { db.musicDao().updateEmbeddedLyrics(song.stableId, null) }
            }
            return null
        }

        // Fallback only if file tags could not be read from disk
        if (!song.embeddedLyrics.isNullOrBlank()) {
            return parseEmbeddedLyricsText(song.embeddedLyrics, song.detectedLanguage)
        }

        return null
    }

    private fun parseEmbeddedLyricsText(lyrics: String, lang: RomanizationLanguage): LyricsResult {
        val lines = LrcParser.parse(lyrics, lang = lang)

        // [Smart Auto-Detect]: Check for LRC timestamps (e.g. [00:00.00] or [00:00:00])
        val hasLrcTimestamps = LRC_TIMESTAMP_REGEX.containsMatchIn(lyrics)
        val isStatic = lines.isNotEmpty() && lines.all { it.timestampMs < lines.size } && !hasLrcTimestamps

        val sourceName = when {
            hasLrcTimestamps -> "Embedded (Synchronized)"
            isStatic -> "Embedded (Static)"
            else -> "Embedded"
        }

        return LyricsResult(
            lines = lines,
            plainText = lyrics,
            sourceName = sourceName
        )
    }

    private fun findSidecarData(song: Song, sidecarName: String): Pair<Uri, Long>? {
        val col = runCatching { MediaStore.Files.getContentUri(song.volumeName) }.getOrElse { MediaStore.Files.getContentUri("external") }
        val projection = arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DATE_MODIFIED)
        val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} = ? AND ${MediaStore.Files.FileColumns.RELATIVE_PATH} = ?"
        context.contentResolver.query(col, projection, selection, arrayOf(sidecarName, song.relativePath), null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                val modified = cursor.getLong(1)
                return ContentUris.withAppendedId(col, id) to modified
            }
        }
        return null
    }

    private fun resolveAudioModified(song: Song): Long {
        val mediaStoreModifiedMs = runCatching {
            context.contentResolver.query(
                song.contentUri,
                arrayOf(MediaStore.Audio.Media.DATE_MODIFIED),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0).coerceAtLeast(0L) * 1_000L else 0L
            } ?: 0L
        }.getOrDefault(0L)

        val fileModifiedMs = song.absolutePath
            ?.takeIf { it.isNotBlank() }
            ?.let { path -> runCatching { File(path).lastModified().coerceAtLeast(0L) }.getOrDefault(0L) }
            ?: 0L

        return maxOf(mediaStoreModifiedMs, fileModifiedMs)
    }

    private fun readText(uri: Uri): String? = runCatching<String?> {
        context.contentResolver.openInputStream(uri)?.use { LrcLoader.decodeSmart(it.readBytes()) }
    }.getOrNull()

    internal fun LyricLine.originalLyricText(): String {
        val cleanText = text.trim()
        return cleanText.substringBefore("|").trim()
    }
}
