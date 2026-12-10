package com.naomi.hoshimusic.ui.settings

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naomi.hoshimusic.data.LyricLine
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.LibraryUiState
import com.naomi.hoshimusic.ui.PlaybackViewModel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private val WORKBENCH_TS_REGEX = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.,:](\\d{1,3}))?\\]")
private val WORKBENCH_LINE_NUM_REGEX = Regex("^\\s*(?:\\[)?(\\d+)(?:\\])?[.):\\s-]+(.+)")
private const val AI_TIMESTAMP_MATCH_TOLERANCE_MS = 2_000L

@androidx.media3.common.util.UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TranslationWorkbenchScreen(
    libraryState: LibraryUiState,
    playbackViewModel: PlaybackViewModel,
    onBack: () -> Unit
) {
    var selectedSong by remember { mutableStateOf<Song?>(null) }
    var lyricsLines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var userCorrections by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    
    val configuration = LocalConfiguration.current
    val useSideBySide = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE || configuration.screenWidthDp >= 600

    LaunchedEffect(selectedSong) {
        selectedSong?.let { song ->
            val result = playbackViewModel.lyricsRepository.load(song, useTranslation = true)
            lyricsLines = result.lines
            val overrides = playbackViewModel.lyricsRepository.getTranslationOverrides(song.stableId)
            userCorrections = overrides.associate { it.timestampMs to it.correctedText }
        }
    }

    if (useSideBySide) {
        // Landscape / Tablet View: side-by-side 0.4 / 0.6
        Row(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            Box(Modifier.weight(0.4f).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                CollectionList(libraryState.songs, selectedSong) { selectedSong = it }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            Box(Modifier.weight(0.6f).fillMaxHeight()) {
                EditorGrid(selectedSong, lyricsLines, userCorrections, playbackViewModel) { userCorrections = it }
            }
        }
    } else {
        // Portrait View: Vertical Stack
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            Box(Modifier.weight(0.38f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                CollectionList(libraryState.songs, selectedSong) { selectedSong = it }
            }
            Box(Modifier.height(1.dp).fillMaxWidth().background(MaterialTheme.colorScheme.outlineVariant))
            Box(Modifier.weight(0.62f).fillMaxWidth()) {
                EditorGrid(selectedSong, lyricsLines, userCorrections, playbackViewModel) { userCorrections = it }
            }
        }
    }
}

@Composable
private fun CollectionList(songs: List<Song>, selected: Song?, onSelect: (Song) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(songs, key = { "tw_${it.id}_${it.stableId}" }) { song ->
            val isSelected = selected?.stableId == song.stableId
            ListItem(
                headlineContent = { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.clickable { onSelect(song) },
                colors = ListItemDefaults.colors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@androidx.media3.common.util.UnstableApi
@Composable
private fun EditorGrid(
    selectedSong: Song?,
    lyricsLines: List<LyricLine>,
    userCorrections: Map<Long, String>,
    playbackViewModel: PlaybackViewModel,
    onCorrectionsUpdate: (Map<Long, String>) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()

    if (selectedSong == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "Pilih lagu dari koleksi untuk mulai mengedit",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Editor: ${selectedSong.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                val clipboard = LocalClipboardManager.current
                OutlinedIconButton(onClick = {
                    val prompt = buildString {
                        append("Translate these lyrics into Indonesian.\n")
                        append("IMPORTANT: \n")
                        append("- DO NOT change the timestamps inside brackets [ ]\n")
                        append("- DO NOT CHANGE THE MEANING OF THESE LYRICS.\n")
                        append("Reply ONLY using the format: [timestamp] Translation\n\n")
                        lyricsLines.forEach { line ->
                            if (line.text != "♪") {
                                val ts = formatTimestampCorrection(line.timestampMs)
                                append("$ts ${line.text}\n")
                            }
                        }
                    }
                    clipboard.setText(AnnotatedString(prompt))
                }) {
                    Icon(Icons.Rounded.ContentCopy, "Salin Prompt AI")
                }

                var showPasteDialog by remember { mutableStateOf(false) }
                Button(
                    onClick = { showPasteDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tempel AI", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                
                            if (showPasteDialog) {
                                var pasteText by remember { mutableStateOf("") }
                                val clipboard = LocalClipboardManager.current
                                val screenHeightDp = LocalConfiguration.current.screenHeightDp
                                val maxFieldHeight = (screenHeightDp * 0.28f).dp.coerceIn(96.dp, 200.dp)
                                AlertDialog(
                                    onDismissRequest = { showPasteDialog = false },
                                    title = { Text("Tempel dari AI") },
                                    text = {
                                        Column(Modifier.verticalScroll(rememberScrollState())) {
                                            OutlinedTextField(
                                                value = pasteText,
                                                onValueChange = { pasteText = it },
                                                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = maxFieldHeight),
                                                placeholder = { Text("Klik tombol di bawah untuk tempel instan...") }
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Button(
                                                onClick = {
                                                    clipboard.getText()?.let { pasteText = it.text }
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                            ) {
                                                Icon(Icons.Rounded.ContentPaste, null)
                                                Spacer(Modifier.width(8.dp))
                                                Text("Paste dari Clipboard")
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            val text = pasteText
                                            var newMap = userCorrections
                                            val batchOverrides = mutableMapOf<Long, String>()
                                            
                                            // [V17]: Multi-segment parser using findAll
                                            val tsMatches = WORKBENCH_TS_REGEX.findAll(text).toList()
                                            val editableLines = lyricsLines.filter { it.text != "♪" }
                                            
                                            if (tsMatches.isNotEmpty()) {
                                                // Handle standard [mm:ss.ss] format with potential multiple segments per line
                                                tsMatches.forEachIndexed { i, match ->
                                                    val m = match.groupValues[1]
                                                    val s = match.groupValues[2]
                                                    val f = match.groupValues[3]
                                                    
                                                    val start = match.range.last + 1
                                                    val end = if (i + 1 < tsMatches.size) tsMatches[i + 1].range.first else text.length
                                                    val segmentText = text.substring(start, end).trim()
                                                    
                                                    val tsMs = com.naomi.hoshimusic.data.lrc.LrcTimestampParser.parseTimestamp(m, s, f)
                                                    val anchor = editableLines
                                                        .minByOrNull { abs(it.timestampMs - tsMs) }
                                                        ?.takeIf { abs(it.timestampMs - tsMs) <= AI_TIMESTAMP_MATCH_TOLERANCE_MS }
                                                    
                                                    if (anchor != null && segmentText.isNotEmpty()) {
                                                        batchOverrides[anchor.timestampMs] = segmentText
                                                        newMap = newMap + (anchor.timestampMs to segmentText)
                                                    }
                                                }
                                            } else {
                                                // Fallback to 1-based line-numbered parsing mapped to actual lyric timestamps
                                                text.split("\n").forEach { l ->
                                                    val match = WORKBENCH_LINE_NUM_REGEX.find(l)
                                                    if (match != null) {
                                                        val lineNumber = match.groupValues[1].toIntOrNull() ?: return@forEach
                                                        val targetLine = editableLines.getOrNull(lineNumber - 1) ?: return@forEach
                                                        val txt = match.groupValues[2].trim()
                                                        if (txt.isNotEmpty()) {
                                                            batchOverrides[targetLine.timestampMs] = txt
                                                            newMap = newMap + (targetLine.timestampMs to txt)
                                                        }
                                                    }
                                                }
                                            }
                                            
                                            if (batchOverrides.isNotEmpty()) {
                                                val entries = batchOverrides.entries.toList()
                                                val songId = selectedSong.stableId
                                                if (entries.size == 1) {
                                                    val (ts, txt) = entries[0]
                                                    playbackViewModel.saveTranslationOverride(songId, ts, txt)
                                                } else {
                                                    val bulk = entries.dropLast(1).associate { it.key to it.value }
                                                    val (lastTs, lastTxt) = entries.last()
                                                    coroutineScope.launch {
                                                        playbackViewModel.lyricsRepository.saveTranslationOverrides(songId, bulk)
                                                        playbackViewModel.saveTranslationOverride(songId, lastTs, lastTxt)
                                                    }
                                                }
                                            }
                                            
                                            onCorrectionsUpdate(newMap)
                                            showPasteDialog = false
                                        }) { Text("Proses") }
                                    }
                                )
                            }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Lirik (Parser)", modifier = Modifier.weight(0.45f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text("Koreksi Baru", modifier = Modifier.weight(0.55f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }

            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(
                    lyricsLines,
                    key = { index, line -> "${selectedSong.stableId}_${index}_${line.timestampMs}" }
                ) { _, line ->
                    if (line.text == "♪") return@itemsIndexed

                    val songId = selectedSong.stableId
                    val timestampMs = line.timestampMs
                    val savedText = userCorrections[timestampMs] ?: ""
                    val timestampStr = formatTimestampCorrection(timestampMs)
                    var currentText by remember(songId, timestampMs, savedText) {
                        mutableStateOf(savedText)
                    }
                    val editHolder = remember(songId, timestampMs) {
                        object {
                            var text = savedText
                            var lastCommitted = savedText
                        }
                    }
                    LaunchedEffect(savedText) {
                        editHolder.lastCommitted = savedText
                        editHolder.text = savedText
                    }
                    val latestSelectedSongId by rememberUpdatedState(selectedSong.stableId)
                    val latestCorrections by rememberUpdatedState(userCorrections)
                    val latestOnCorrectionsUpdate by rememberUpdatedState(onCorrectionsUpdate)

                    val commitIfChanged = {
                        val textToSave = editHolder.text
                        if (textToSave != editHolder.lastCommitted) {
                            editHolder.lastCommitted = textToSave
                            playbackViewModel.saveTranslationOverride(songId, timestampMs, textToSave)
                            if (latestSelectedSongId == songId) {
                                latestOnCorrectionsUpdate(latestCorrections + (timestampMs to textToSave))
                            }
                        }
                    }

                    var wasFocused by remember(songId, timestampMs) { mutableStateOf(false) }

                    DisposableEffect(songId, timestampMs) {
                        onDispose {
                            commitIfChanged()
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$timestampStr ${line.text}",
                            modifier = Modifier.weight(0.45f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = currentText,
                            onValueChange = {
                                currentText = it
                                editHolder.text = it
                            },
                            modifier = Modifier
                                .weight(0.55f)
                                .onFocusChanged { focusState ->
                                    if (wasFocused && !focusState.isFocused) {
                                        commitIfChanged()
                                    }
                                    wasFocused = focusState.isFocused
                                },
                            textStyle = MaterialTheme.typography.bodySmall,
                            placeholder = {
                                Text(
                                    "Koreksi Terjemahan",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                commitIfChanged()
                            })
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f))
                }
            }
        }
    }
}

private fun formatTimestampCorrection(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val millis = safeMs % 1000
    return String.format(Locale.US, "[%02d:%02d.%03d]", minutes, seconds, millis)
}
