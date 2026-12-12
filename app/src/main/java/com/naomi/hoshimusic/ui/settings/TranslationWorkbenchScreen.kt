package com.naomi.hoshimusic.ui.settings

import android.content.pm.ActivityInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naomi.hoshimusic.data.LyricLine
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.LibraryUiState
import com.naomi.hoshimusic.ui.PlaybackViewModel
import com.naomi.hoshimusic.ui.util.LockScreenOrientation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private val WORKBENCH_TS_REGEX = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.,:](\\d{1,3}))?\\]")
private val WORKBENCH_LINE_NUM_REGEX = Regex("^\\s*(?:\\[)?(\\d+)(?:\\])?[.):\\s-]+(.+)")
private const val AI_TIMESTAMP_MATCH_TOLERANCE_MS = 2_000L

private enum class WorkbenchSongFilter {
    ALL,
    EDITED
}

@androidx.media3.common.util.UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TranslationWorkbenchScreen(
    libraryState: LibraryUiState,
    playbackViewModel: PlaybackViewModel,
    onBack: () -> Unit
) {
    // Force landscape orientation while inside the lyrics editor workbench
    LockScreenOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)

    val playbackState by playbackViewModel.uiState.collectAsStateWithLifecycle()
    val positionState = playbackViewModel.positionMsFlow.collectAsStateWithLifecycle()

    var selectedSongId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedSong = remember(selectedSongId, libraryState.songs) {
        libraryState.songs.find { it.stableId == selectedSongId }
    }

    var lyricsLines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var userCorrections by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var songEditCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var isSidebarCollapsed by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(selectedSong?.stableId) {
        val song = selectedSong ?: return@LaunchedEffect
        val result = playbackViewModel.lyricsRepository.load(song, useTranslation = true)
        lyricsLines = result.lines
        val overrides = playbackViewModel.lyricsRepository.getTranslationOverrides(song.stableId)
        val map = overrides.associate { it.timestampMs to it.correctedText }
        userCorrections = map
        songEditCounts = songEditCounts + (song.stableId to map.count { it.value.isNotBlank() })
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .displayCutoutPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (!isSidebarCollapsed) {
                Row(modifier = Modifier.fillMaxHeight()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.34f)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        CollectionList(
                            songs = libraryState.songs,
                            selected = selectedSong,
                            playingMediaId = playbackState.mediaId,
                            songEditCounts = songEditCounts,
                            onBack = onBack,
                            onSelect = { selectedSongId = it.stableId }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                EditorGrid(
                    selectedSong = selectedSong,
                    lyricsLines = lyricsLines,
                    userCorrections = userCorrections,
                    isSidebarCollapsed = isSidebarCollapsed,
                    onToggleSidebar = { isSidebarCollapsed = !isSidebarCollapsed },
                    onBack = onBack,
                    playbackViewModel = playbackViewModel,
                    isCurrentSongPlaying = playbackState.mediaId == selectedSong?.stableId && playbackState.isPlaying,
                    isCurrentSongLoaded = playbackState.mediaId == selectedSong?.stableId,
                    positionState = positionState,
                    onShowMessage = { msg ->
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(msg)
                        }
                    },
                    onCorrectionsUpdate = { updated ->
                        userCorrections = updated
                        selectedSong?.let { song ->
                            songEditCounts = songEditCounts + (song.stableId to updated.count { it.value.isNotBlank() })
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CollectionList(
    songs: List<Song>,
    selected: Song?,
    playingMediaId: String?,
    songEditCounts: Map<String, Int>,
    onBack: () -> Unit,
    onSelect: (Song) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(WorkbenchSongFilter.ALL) }

    val filteredSongs = remember(songs, searchQuery, filter, songEditCounts) {
        val q = searchQuery.trim().lowercase()
        songs.filter { song ->
            val matchesQuery = q.isEmpty() ||
                song.title.lowercase().contains(q) ||
                song.artist.lowercase().contains(q)
            val matchesFilter = when (filter) {
                WorkbenchSongFilter.ALL -> true
                WorkbenchSongFilter.EDITED -> (songEditCounts[song.stableId] ?: 0) > 0
            }
            matchesQuery && matchesFilter
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali"
                )
            }
            Text(
                text = "Koleksi Lagu",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = filteredSongs.size.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = CircleShape,
            textStyle = MaterialTheme.typography.bodySmall,
            placeholder = {
                Text(
                    "Cari judul atau artis...",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Hapus", modifier = Modifier.size(16.dp))
                    }
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = filter == WorkbenchSongFilter.ALL,
                onClick = { filter = WorkbenchSongFilter.ALL },
                label = { Text("Semua", style = MaterialTheme.typography.labelSmall) }
            )
            FilterChip(
                selected = filter == WorkbenchSongFilter.EDITED,
                onClick = { filter = WorkbenchSongFilter.EDITED },
                label = { Text("Sudah Diedit", style = MaterialTheme.typography.labelSmall) }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filteredSongs, key = { "tw_${it.id}_${it.stableId}" }, contentType = { "song_item" }) { song ->
                val isSelected = selected?.stableId == song.stableId
                val isPlaying = playingMediaId == song.stableId
                val editedCount = songEditCounts[song.stableId] ?: 0

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(song) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (editedCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "$editedCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        } else if (isPlaying) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Sedang diputar",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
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
    isSidebarCollapsed: Boolean,
    onToggleSidebar: () -> Unit,
    onBack: () -> Unit,
    playbackViewModel: PlaybackViewModel,
    isCurrentSongPlaying: Boolean,
    isCurrentSongLoaded: Boolean,
    positionState: State<Long>,
    onShowMessage: (String) -> Unit,
    onCorrectionsUpdate: (Map<Long, String>) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    if (selectedSong == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isSidebarCollapsed) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalIconButton(onClick = onToggleSidebar) {
                        Icon(Icons.Rounded.MenuOpen, contentDescription = "Tampilkan Daftar")
                    }
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Pilih lagu dari daftar di sebelah kiri untuk mulai mengedit lirik",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    val editableLines = remember(lyricsLines) {
        lyricsLines.filter { it.text != "♪" }
    }
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Editor Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = onToggleSidebar,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Icon(
                    imageVector = if (isSidebarCollapsed) Icons.Rounded.MenuOpen else Icons.Rounded.ChevronLeft,
                    contentDescription = if (isSidebarCollapsed) "Tampilkan Daftar" else "Sembunyikan Daftar"
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedSong.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${selectedSong.artist} • ${editableLines.size} baris",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val clipboard = LocalClipboardManager.current
            FilledTonalButton(
                onClick = {
                    val prompt = buildString {
                        append("Translate these lyrics into Indonesian.\n")
                        append("IMPORTANT: \n")
                        append("- DO NOT change the timestamps inside brackets [ ]\n")
                        append("- DO NOT CHANGE THE MEANING OF THESE LYRICS.\n")
                        append("Reply ONLY using the format: [timestamp] Translation\n\n")
                        editableLines.forEach { line ->
                            val ts = formatTimestampCorrection(line.timestampMs)
                            append("$ts ${line.text}\n")
                        }
                    }
                    clipboard.setText(AnnotatedString(prompt))
                    onShowMessage("Prompt AI disalin ke clipboard (${editableLines.size} baris)")
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Salin AI", maxLines = 1)
            }

            var showPasteDialog by remember { mutableStateOf(false) }
            Button(
                onClick = { showPasteDialog = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tempel AI", maxLines = 1)
            }

            if (showPasteDialog) {
                PasteAiDialog(
                    selectedSong = selectedSong,
                    editableLines = editableLines,
                    userCorrections = userCorrections,
                    playbackViewModel = playbackViewModel,
                    onDismiss = { showPasteDialog = false },
                    onApplied = { newMap, count ->
                        onCorrectionsUpdate(newMap)
                        showPasteDialog = false
                        onShowMessage("$count baris terjemahan berhasil diterapkan")
                    }
                )
            }
        }

        // Compact Mini-Player Bar
        MiniAudioControlBar(
            selectedSong = selectedSong,
            editableLines = editableLines,
            isCurrentSongLoaded = isCurrentSongLoaded,
            isCurrentSongPlaying = isCurrentSongPlaying,
            positionState = positionState,
            onTogglePlay = {
                if (isCurrentSongLoaded) {
                    playbackViewModel.togglePlayback()
                } else {
                    playbackViewModel.playSongs(listOf(selectedSong), 0)
                }
            }
        )

        if (editableLines.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Lagu ini belum memiliki lirik yang dapat diedit.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    editableLines,
                    key = { index, line -> "${selectedSong.stableId}_${index}_${line.timestampMs}" },
                    contentType = { _, _ -> "lyric_line" }
                ) { index, line ->
                    val songId = selectedSong.stableId
                    val timestampMs = line.timestampMs
                    val savedText = userCorrections[timestampMs] ?: ""
                    val timestampStr = remember(timestampMs) { formatTimestampCorrection(timestampMs) }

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

                    val isEdited = currentText.isNotBlank()
                    val isLastLine = index == editableLines.lastIndex

                    val accentBarColor = MaterialTheme.colorScheme.primary
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    if (isEdited) {
                                        drawRect(
                                            color = accentBarColor,
                                            size = Size(4.dp.toPx(), size.height)
                                        )
                                    }
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Tap-to-seek timestamp chip
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                if (isCurrentSongLoaded) {
                                                    playbackViewModel.seekTo(timestampMs)
                                                    if (!isCurrentSongPlaying) {
                                                        playbackViewModel.togglePlayback()
                                                    }
                                                } else {
                                                    playbackViewModel.playSongs(listOf(selectedSong), 0)
                                                    coroutineScope.launch {
                                                        delay(180)
                                                        playbackViewModel.seekTo(timestampMs)
                                                    }
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Putar dari sini",
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = timestampStr,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }

                                    Text(
                                        text = line.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )

                                    if (isEdited) {
                                        IconButton(
                                            onClick = {
                                                currentText = ""
                                                editHolder.text = ""
                                                editHolder.lastCommitted = ""
                                                playbackViewModel.saveTranslationOverride(songId, timestampMs, "")
                                                onCorrectionsUpdate(userCorrections - timestampMs)
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.RestartAlt,
                                                contentDescription = "Reset baris",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = currentText,
                                    onValueChange = {
                                        currentText = it
                                        editHolder.text = it
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { focusState ->
                                            if (wasFocused && !focusState.isFocused) {
                                                commitIfChanged()
                                            }
                                            wasFocused = focusState.isFocused
                                        },
                                    textStyle = MaterialTheme.typography.bodySmall,
                                    placeholder = {
                                        Text(
                                            text = "Tulis terjemahan atau koreksi lirik...",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    },
                                    maxLines = 3,
                                    keyboardOptions = KeyboardOptions(
                                        imeAction = if (isLastLine) ImeAction.Done else ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = {
                                            commitIfChanged()
                                            focusManager.moveFocus(FocusDirection.Down)
                                        },
                                        onDone = {
                                            commitIfChanged()
                                            focusManager.clearFocus()
                                        }
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniAudioControlBar(
    selectedSong: Song,
    editableLines: List<LyricLine>,
    isCurrentSongLoaded: Boolean,
    isCurrentSongPlaying: Boolean,
    positionState: State<Long>,
    onTogglePlay: () -> Unit
) {
    val activeLineIndex by remember(positionState, editableLines, isCurrentSongLoaded) {
        derivedStateOf {
            if (!isCurrentSongLoaded || editableLines.isEmpty()) -1
            else {
                val pos = positionState.value
                editableLines.indexOfLast { it.timestampMs <= pos }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalIconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(34.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Icon(
                    imageVector = if (isCurrentSongPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isCurrentSongPlaying) "Jeda" else "Putar",
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = when {
                    !isCurrentSongLoaded -> "Ketuk timestamp baris mana saja untuk memutar ${selectedSong.title}"
                    activeLineIndex >= 0 -> "Aktif di baris #${activeLineIndex + 1}"
                    else -> "Memutar ${selectedSong.title}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            MiniControlTimestamp(
                isCurrentSongLoaded = isCurrentSongLoaded,
                positionState = positionState
            )
        }
    }
}

@Composable
private fun MiniControlTimestamp(
    isCurrentSongLoaded: Boolean,
    positionState: State<Long>
) {
    val posMs = if (isCurrentSongLoaded) positionState.value else 0L
    Text(
        text = formatTimestampCorrection(posMs),
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@androidx.media3.common.util.UnstableApi
@Composable
private fun PasteAiDialog(
    selectedSong: Song,
    editableLines: List<LyricLine>,
    userCorrections: Map<Long, String>,
    playbackViewModel: PlaybackViewModel,
    onDismiss: () -> Unit,
    onApplied: (Map<Long, String>, Int) -> Unit
) {
    var pasteText by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val maxFieldHeight = (screenHeightDp * 0.28f).dp.coerceIn(96.dp, 180.dp)

    val parsedPreview = remember(pasteText, editableLines) {
        parseAiPasteText(pasteText, editableLines)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tempel dari AI") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = pasteText,
                    onValueChange = { pasteText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp, max = maxFieldHeight),
                    placeholder = { Text("Klik tombol di bawah untuk tempel instan...") }
                )
                Spacer(Modifier.height(8.dp))
                if (pasteText.isNotBlank()) {
                    Text(
                        text = "${parsedPreview.size} dari ${editableLines.size} baris cocok",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (parsedPreview.isNotEmpty()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Button(
                    onClick = { clipboard.getText()?.let { pasteText = it.text } },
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
            TextButton(
                enabled = parsedPreview.isNotEmpty(),
                onClick = {
                    val newMap = userCorrections + parsedPreview
                    val entries = parsedPreview.entries.toList()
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
                    onApplied(newMap, parsedPreview.size)
                }
            ) {
                Text("Proses")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

private fun parseAiPasteText(
    text: String,
    editableLines: List<LyricLine>
): Map<Long, String> {
    if (text.isBlank() || editableLines.isEmpty()) return emptyMap()
    val batchOverrides = mutableMapOf<Long, String>()
    val tsMatches = WORKBENCH_TS_REGEX.findAll(text).toList()

    if (tsMatches.isNotEmpty()) {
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
            }
        }
    } else {
        text.split("\n").forEach { l ->
            val match = WORKBENCH_LINE_NUM_REGEX.find(l)
            if (match != null) {
                val lineNumber = match.groupValues[1].toIntOrNull() ?: return@forEach
                val targetLine = editableLines.getOrNull(lineNumber - 1) ?: return@forEach
                val txt = match.groupValues[2].trim()
                if (txt.isNotEmpty()) {
                    batchOverrides[targetLine.timestampMs] = txt
                }
            }
        }
    }
    return batchOverrides
}

private fun formatTimestampCorrection(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val millis = safeMs % 1000
    return String.format(Locale.US, "[%02d:%02d.%03d]", minutes, seconds, millis)
}
