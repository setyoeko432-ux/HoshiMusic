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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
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
    playlistDetailListState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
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
    onChangePlaylistBackground: (String) -> Unit = {},
    onResetPlaylistBackground: (String) -> Unit = {},
    onRemoveSongFromPlaylist: (String, String) -> Unit,
    playbackMediaId: String?,
    activePlaylistId: String? = null,
    onClosePlaylist: () -> Unit = {},
) {
    val detailPlaylist = remember(activePlaylistId, libraryState.playlists) {
        libraryState.playlists.find { it.id == activePlaylistId }
    }

    val refreshState = rememberPullToRefreshState()

    BackHandler(enabled = detailPlaylist != null) { onClosePlaylist() }

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = libraryState.isLoading,
            onRefresh = onRefresh,
            state = refreshState,
            modifier = Modifier.fillMaxSize()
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
                        listState = playlistDetailListState,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onBack = onClosePlaylist,
                        onPlaySongs = onPlaySongs,
                        onToggleFavorite = onToggleFavorite,
                        onAddToQueue = onAddToQueue,
                        onAddSongs = { songIds -> onAddSongsToPlaylist(playlist.id, songIds) },
                        onRename = { newName -> onRenamePlaylist(playlist.id, newName) },
                        onChangeBackground = { onChangePlaylistBackground(playlist.id) },
                        onResetBackground = if (!playlist.backgroundUri.isNullOrBlank()) {
                            { onResetPlaylistBackground(playlist.id) }
                        } else null,
                        onExport = { onExportPlaylist(playlist) },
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
                                        Icon(Icons.Rounded.FolderOff, null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(Modifier.height(16.dp))
                                Text("Izin Akses Audio Diperlukan", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Text("HoshiMusic membutuhkan izin untuk memindai file lagu dari penyimpanan perangkat.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(20.dp))
                                Button(onClick = onRequestPermission, shape = RoundedCornerShape(16.dp)) {
                                    Text("Berikan Izin Audio", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    scanResult is LibraryScanResult.FolderNotConfigured || (scanResult is LibraryScanResult.Empty && libraryState.selectedMusicFolder == null) -> {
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
                                        Icon(Icons.Rounded.FolderOff, null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(Modifier.height(16.dp))
                                Text("Pilih Folder Musik Utama", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Text("Tentukan folder tempat koleksi lagu Anda disimpan agar pustaka tetap bersih dari audio sistem.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(20.dp))
                                Button(onClick = onSelectMusicFolder, shape = RoundedCornerShape(16.dp)) {
                                    Text("Pilih Folder Musik", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    scanResult is LibraryScanResult.FolderUnreachable -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(24.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.size(88.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.FolderOff, null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                                Spacer(Modifier.height(16.dp))
                                Text("Folder Tidak Dapat Diakses", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Text("Izin folder musik telah hilang atau folder dipindahkan. Pilih ulang folder musik Anda.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(20.dp))
                                Button(onClick = onSelectMusicFolder, shape = RoundedCornerShape(16.dp)) {
                                    Text("Pilih Ulang Folder", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    else -> {
                        Column(Modifier.fillMaxSize()) {
                            if (libraryState.hasSongsHiddenByFilter) {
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
                    }
                }
            }
        }
    }
}
