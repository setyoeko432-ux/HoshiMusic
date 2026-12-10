@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.animation.ExperimentalSharedTransitionApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package com.naomi.hoshimusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.naomi.hoshimusic.data.LibraryScanResult
import com.naomi.hoshimusic.data.LocalPlaylist
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.library.*

@Composable
internal fun LibraryContent(
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onSelectMusicFolder: () -> Unit,
    libraryState: LibraryUiState,
    onRefresh: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    songListState: androidx.compose.foundation.lazy.LazyListState,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onOpenActions: (Song) -> Unit,
    onToggleHiddenFolder: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
    onImportPlaylist: () -> Unit,
    onOpenPlaylist: (LocalPlaylist) -> Unit,
    onExportPlaylist: (LocalPlaylist) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onDeleteSavedQueue: (String) -> Unit,
    onAddSongsToPlaylist: (String, List<String>) -> Unit = { _, _ -> },
    onRenamePlaylist: (String, String) -> Unit = { _, _ -> },
    onRemoveSongFromPlaylist: (String, String) -> Unit,
    playbackMediaId: String?,
    externalPlaylistId: String? = null,
    onConsumeExternalPlaylist: () -> Unit = {},
) {
    var selectedFilter by rememberSaveable { mutableStateOf(LibraryFilter.Songs) }
    var detailPlaylistId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(externalPlaylistId) {
        if (externalPlaylistId != null) {
            selectedFilter = LibraryFilter.Playlists
            detailPlaylistId = externalPlaylistId
            onConsumeExternalPlaylist()
        }
    }
    val detailPlaylist = remember(detailPlaylistId, libraryState.playlists) {
        libraryState.playlists.find { it.id == detailPlaylistId }
    }

    val refreshState = rememberPullToRefreshState()

    BackHandler(enabled = detailPlaylistId != null) { detailPlaylistId = null }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LibraryFilter.entries.forEach { filter ->
                    val isSelected = selectedFilter == filter
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedFilter = filter
                            detailPlaylistId = null
                        },
                        label = {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        shape = if (isSelected) CircleShape else RoundedCornerShape(16.dp),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = libraryState.isLoading,
                onRefresh = onRefresh,
                state = refreshState,
                modifier = Modifier.weight(1f)
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = detailPlaylist != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.92f),
                    exit = scaleOut(targetScale = 0.92f)
                ) {
                    detailPlaylist?.let { playlist ->
                        PlaylistDetail(
                            playlist = playlist,
                            songs = libraryState.songs,
                            favoriteIds = libraryState.favoriteIds,
                            currentMediaId = playbackMediaId,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onBack = { detailPlaylistId = null },
                            onPlaySongs = onPlaySongs,
                            onToggleFavorite = onToggleFavorite,
                            onAddToQueue = onAddToQueue,
                            onAddSongs = { songIds -> onAddSongsToPlaylist(playlist.id, songIds) },
                            onRename = { newName -> onRenamePlaylist(playlist.id, newName) },
                            onRemoveSong = { songId -> onRemoveSongFromPlaylist(playlist.id, songId) }
                        )
                    }
                }

                if (detailPlaylist == null) {
                    val scanResult = libraryState.scanResult

                    when {
                        scanResult is LibraryScanResult.PermissionRequired -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(24.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.size(88.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.FolderOff,
                                                null,
                                                modifier = Modifier.size(44.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    Text(
                                        "Izin Akses Musik Diperlukan",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Izin diperlukan untuk memindai seluruh perangkat.",
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(24.dp))
                                    Button(onClick = onRequestPermission, shape = CircleShape) {
                                        Text("Berikan Izin")
                                    }
                                }
                            }
                        }
                        libraryState.songs.isEmpty() && !libraryState.isLoading -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(24.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.size(88.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.FolderOff,
                                                null,
                                                modifier = Modifier.size(44.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    Text(
                                        "Koleksi Kosong",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        if (libraryState.selectedMusicFolder == null) "Pilih folder musik di pengaturan atau berikan izin akses musik untuk mulai."
                                        else "Tidak ditemukan file audio di folder ini.",
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(24.dp))
                                    if (libraryState.selectedMusicFolder == null) {
                                        @OptIn(ExperimentalLayoutApi::class)
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(onClick = onSelectMusicFolder, shape = CircleShape) {
                                                Text("Pilih Folder")
                                            }
                                            Button(onClick = onRequestPermission, shape = CircleShape) {
                                                Text("Scan Seluruh HP")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Column(Modifier.fillMaxSize()) {
                                if (libraryState.hasSongsHiddenByFilter && selectedFilter == LibraryFilter.Songs) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "File audio ditemukan, tetapi disembunyikan oleh Filter Durasi.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }

                                val heroSongs = when (selectedFilter) {
                                    LibraryFilter.Songs -> libraryState.filteredSongs
                                    LibraryFilter.Favorites -> libraryState.favoriteSongs
                                    else -> emptyList()
                                }
                                if (heroSongs.isNotEmpty()) {
                                    LibraryHeroActionCard(
                                        title = if (selectedFilter == LibraryFilter.Favorites) "Lagu Favorit" else "Semua Lagu",
                                        countLabel = "${heroSongs.size} lagu",
                                        onPlayAll = { onPlaySongs(heroSongs, 0) },
                                        onShuffle = { onPlaySongs(heroSongs.shuffled(), 0) }
                                    )
                                }

                                when (selectedFilter) {
                                    LibraryFilter.Songs -> {
                                        SongList(
                                            songs = libraryState.filteredSongs,
                                            favoriteIds = libraryState.favoriteIds,
                                            currentMediaId = playbackMediaId,
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            listState = songListState,
                                            onPlaySongs = onPlaySongs,
                                            onToggleFavorite = onToggleFavorite,
                                            onAddToQueue = onAddToQueue,
                                            onOpenActions = onOpenActions,
                                            emptyTitle = "Tidak Ada Lagu",
                                            emptyBody = "Tidak ditemukan file musik yang cocok dengan filter atau pencarian."
                                        )
                                    }
                                    LibraryFilter.Albums -> {
                                        GroupGrid(
                                            groups = libraryState.albumGroups,
                                            icon = Icons.Rounded.Album,
                                            onPlayGroup = { onPlaySongs(it.songs, 0) }
                                        )
                                    }
                                    LibraryFilter.Artists -> {
                                        GroupList(
                                            groups = libraryState.artistGroups,
                                            icon = Icons.Rounded.Person,
                                            emptyTitle = "Tidak ada artis",
                                            onPlayGroup = { onPlaySongs(it.songs, 0) }
                                        )
                                    }
                                    LibraryFilter.Playlists -> {
                                        PlaylistHub(
                                            playlists = libraryState.playlists,
                                            savedQueues = libraryState.savedQueues,
                                            favoriteIds = libraryState.favoriteIds,
                                            songs = libraryState.songs,
                                            onCreatePlaylist = onCreatePlaylist,
                                            onImportPlaylist = onImportPlaylist,
                                            onOpenPlaylist = { onOpenPlaylist(it); detailPlaylistId = it.id },
                                            onPlaySongs = onPlaySongs,
                                            onExportPlaylist = onExportPlaylist,
                                            onDeletePlaylist = onDeletePlaylist,
                                            onDeleteSavedQueue = onDeleteSavedQueue
                                        )
                                    }
                                    LibraryFilter.Genres -> {
                                        GroupGrid(
                                            groups = libraryState.genreGroups,
                                            icon = Icons.Rounded.GraphicEq,
                                            onPlayGroup = { onPlaySongs(it.songs, 0) }
                                        )
                                    }
                                    LibraryFilter.Folders -> {
                                        FolderScreen(
                                            groups = libraryState.folderGroups,
                                            hiddenFolders = libraryState.hiddenFolders,
                                            onPlayGroup = { onPlaySongs(it.songs, 0) },
                                            onToggleHiddenFolder = onToggleHiddenFolder
                                        )
                                    }
                                    LibraryFilter.Favorites -> {
                                        SongList(
                                            songs = libraryState.favoriteSongs,
                                            favoriteIds = libraryState.favoriteIds,
                                            currentMediaId = playbackMediaId,
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            onPlaySongs = onPlaySongs,
                                            onToggleFavorite = onToggleFavorite,
                                            onAddToQueue = onAddToQueue,
                                            onOpenActions = onOpenActions,
                                            emptyTitle = "Belum ada favorit",
                                            emptyBody = "Geser lagu ke kanan untuk menambahkan."
                                        )
                                    }
                                    LibraryFilter.Activity -> {
                                        StatsScreen(
                                            songs = libraryState.songs,
                                            stats = libraryState.playStats,
                                            onPlaySongs = onPlaySongs
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryHeroActionCard(
    title: String,
    countLabel: String,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onPlayAll,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Putar", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            FilledTonalButton(
                onClick = onShuffle,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Acak", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}
