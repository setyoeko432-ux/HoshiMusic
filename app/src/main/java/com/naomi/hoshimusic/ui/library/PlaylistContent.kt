package com.naomi.hoshimusic.ui.library

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.naomi.hoshimusic.data.LocalPlaylist
import com.naomi.hoshimusic.data.SavedQueue
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.EmptyState
import com.naomi.hoshimusic.ui.MosaicPlaylistArtwork
import com.naomi.hoshimusic.util.formatDuration
import com.naomi.hoshimusic.ui.MotionIconButton

@Composable
internal fun PlaylistHub(
    playlists: List<LocalPlaylist>,
    savedQueues: List<SavedQueue>,
    favoriteIds: Set<String> = emptySet(),
    songs: List<Song>,
    onCreatePlaylist: () -> Unit,
    onImportPlaylist: () -> Unit,
    onOpenPlaylist: (LocalPlaylist) -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onExportPlaylist: (LocalPlaylist) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onDeleteSavedQueue: (String) -> Unit,
) {
    val songsById = remember(songs) { songs.associateBy(Song::stableId) }
    val favoriteSongs = remember(songs, favoriteIds) { songs.filter { it.stableId in favoriteIds } }
    val recentAddedSongs = remember(songs) { songs.sortedByDescending { it.dateAddedMs }.take(25) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "playlist_actions", contentType = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onCreatePlaylist,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Buat", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onImportPlaylist,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(6.dp))
                    Text("Impor M3U", color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Koleksi Pintar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmartPlaylistCard(
                    title = "Lagu Favorit",
                    subtitle = "${favoriteSongs.size} lagu",
                    icon = Icons.Rounded.Favorite,
                    artworks = favoriteSongs.map { it.artworkUri?.toString() },
                    enabled = favoriteSongs.isNotEmpty(),
                    onClick = { if (favoriteSongs.isNotEmpty()) onPlaySongs(favoriteSongs, 0) },
                    modifier = Modifier.weight(1f)
                )
                SmartPlaylistCard(
                    title = "Baru Ditambahkan",
                    subtitle = "${recentAddedSongs.size} lagu",
                    icon = Icons.Rounded.Schedule,
                    artworks = recentAddedSongs.map { it.artworkUri?.toString() },
                    enabled = recentAddedSongs.isNotEmpty(),
                    onClick = { if (recentAddedSongs.isNotEmpty()) onPlaySongs(recentAddedSongs, 0) },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text("Playlist", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
        if (playlists.isEmpty()) {
            item(key = "playlist_empty", contentType = "empty") {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Text("Belum ada playlist. Buat satu atau impor M3U/M3U8.", Modifier.padding(18.dp), color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        items(playlists, key = LocalPlaylist::id, contentType = { "playlist" }) { playlist ->
            val resolved = remember(playlist.songIds, songsById) { playlist.songIds.mapNotNull(songsById::get) }
            val totalDurationMs = remember(resolved) { resolved.sumOf { it.durationMs } }
            val artworks = remember(resolved) { resolved.map { it.artworkUri?.toString() } }
            PlaylistHubCard(
                artworks = artworks,
                title = playlist.name,
                subtitle = if (totalDurationMs > 0L) "${resolved.size} lagu • ${formatDuration(totalDurationMs)}" else "${resolved.size} lagu",
                onClick = { onOpenPlaylist(playlist) },
                onPlay = { if (resolved.isNotEmpty()) onPlaySongs(resolved, 0) },
                onExport = { onExportPlaylist(playlist) },
                onDelete = { onDeletePlaylist(playlist.id) },
            )
        }
        if (savedQueues.isNotEmpty()) {
            item(key = "saved_queues_header", contentType = "header") {
                Spacer(Modifier.height(14.dp))
                Text("Antrean tersimpan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
            items(savedQueues, key = SavedQueue::id, contentType = { "queue" }) { queue ->
                val resolved = remember(queue.songIds, songsById) { queue.songIds.mapNotNull(songsById::get) }
                CollectionRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    title = queue.name,
                    subtitle = "${resolved.size} lagu • ketuk untuk memuat",
                    onClick = { if (resolved.isNotEmpty()) onPlaySongs(resolved, 0) },
                    onPlay = { if (resolved.isNotEmpty()) onPlaySongs(resolved, 0) },
                    onDelete = { onDeleteSavedQueue(queue.id) },
                )
            }
        }
    }
}

@Composable
private fun SmartPlaylistCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    artworks: List<String?>,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (artworks.any { it != null }) {
                MosaicPlaylistArtwork(artworks = artworks, size = 44.dp, cornerRadius = 12.dp)
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PlaylistHubCard(
    artworks: List<String?>,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MosaicPlaylistArtwork(artworks = artworks, size = 56.dp, cornerRadius = 14.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = onPlay,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Putar", modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(4.dp))
            MotionIconButton(onExport, Icons.Rounded.FileUpload, "Ekspor M3U", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            MotionIconButton(onDelete, Icons.Rounded.Delete, "Hapus", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CollectionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onExport: (() -> Unit)? = null,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
            }
            MotionIconButton({ onPlay() }, Icons.Rounded.PlayArrow, "Putar", tint = MaterialTheme.colorScheme.onSurface)
            if (onExport != null) MotionIconButton({ onExport() }, Icons.Rounded.UploadFile, "Ekspor M3U8", tint = MaterialTheme.colorScheme.onSurface)
            MotionIconButton({ onDelete() }, Icons.Rounded.Delete, "Hapus", tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun PlaylistDetail(
    playlist: LocalPlaylist,
    songs: List<Song>,
    favoriteIds: Set<String>,
    currentMediaId: String?,
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddSongs: (List<String>) -> Unit = {},
    onRename: (String) -> Unit = {},
    onChangeBackground: () -> Unit = {},
    onResetBackground: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    onRemoveSong: (String) -> Unit,
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var showAddSongsSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val byId = remember(songs) { songs.associateBy(Song::stableId) }
    val resolved = remember(playlist.songIds, byId) { playlist.songIds.mapNotNull(byId::get) }
    val totalDurationMs = remember(resolved) { resolved.sumOf { it.durationMs } }
    val artworks = remember(resolved) { resolved.map { it.artworkUri?.toString() } }
    val headerImageModel = remember(playlist.backgroundUri, artworks) {
        playlist.backgroundUri?.takeIf { it.isNotBlank() } ?: artworks.firstOrNull { !it.isNullOrBlank() }
    }
    val backgroundColor = MaterialTheme.colorScheme.background

    Column(Modifier.fillMaxSize().background(backgroundColor)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .heightIn(min = 210.dp)
        ) {
            if (headerImageModel != null) {
                val context = LocalContext.current
                val headerRequest = remember(context, headerImageModel) {
                    ImageRequest.Builder(context)
                        .data(headerImageModel)
                        .size(800, 450)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = headerRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    backgroundColor
                                )
                            )
                        )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to backgroundColor.copy(alpha = 0.25f),
                            0.45f to Color.Transparent,
                            0.82f to backgroundColor.copy(alpha = 0.78f),
                            1.0f to backgroundColor
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onBack,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                }

                Box {
                    FilledTonalIconButton(
                        onClick = { showOverflowMenu = true },
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "Menu playlist")
                    }

                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        DropdownMenuItem(
                            text = { Text("Ganti Background") },
                            leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onChangeBackground()
                            }
                        )
                        if (onResetBackground != null) {
                            DropdownMenuItem(
                                text = { Text("Reset Background") },
                                leadingIcon = { Icon(Icons.Rounded.HideImage, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onResetBackground()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Tambah Lagu") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                showAddSongsSheet = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Putar Acak") },
                            leadingIcon = { Icon(Icons.Rounded.Shuffle, contentDescription = null) },
                            enabled = resolved.isNotEmpty(),
                            onClick = {
                                showOverflowMenu = false
                                if (resolved.isNotEmpty()) onPlaySongs(resolved.shuffled(), 0)
                            }
                        )
                        if (onExport != null) {
                            DropdownMenuItem(
                                text = { Text("Ekspor M3U") },
                                leadingIcon = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onExport()
                                }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = { showRenameDialog = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Ubah nama playlist",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${resolved.size}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Lagu",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column {
                    Text(
                        text = formatPlaylistDurationShort(totalDurationMs),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Durasi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FilledIconButton(
                onClick = { if (resolved.isNotEmpty()) onPlaySongs(resolved, 0) },
                enabled = resolved.isNotEmpty(),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.size(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Putar playlist",
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )

        if (resolved.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyState(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        "Playlist kosong",
                        "Tambahkan lagu melalui menu titik tiga atau menu lagu."
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp)
            ) {
                itemsIndexed(
                    resolved,
                    key = { index, it -> "pl_${index}_${it.id}_${it.stableId}" },
                    contentType = { _, _ -> "song" }
                ) { index, song ->
                    SongRow(
                        song = song,
                        isFavorite = song.stableId in favoriteIds,
                        isPlaying = song.stableId == currentMediaId,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = { onPlaySongs(resolved, index) },
                        onLongPress = { onRemoveSong(song.stableId) },
                        onToggleFavorite = { onToggleFavorite(song.stableId) },
                        onSwipeQueue = { onAddToQueue(song) },
                        onAction = { onRemoveSong(song.stableId) },
                        actionIcon = Icons.Rounded.Delete,
                        actionDescription = "Hapus dari playlist",
                    )
                }
            }
        }
    }
    if (showRenameDialog) {
        RenamePlaylistDialog(
            initialName = playlist.name,
            onDismiss = { showRenameDialog = false },
            onRename = onRename
        )
    }
    if (showAddSongsSheet) {
        AddSongsToPlaylistSheet(
            playlistName = playlist.name,
            allSongs = songs,
            existingSongIds = playlist.songIds.toSet(),
            onDismiss = { showAddSongsSheet = false },
            onAddSelected = onAddSongs
        )
    }
}

private fun formatPlaylistDurationShort(durationMs: Long): String {
    if (durationMs <= 0L) return "0m"
    val totalMinutes = (durationMs / 60_000L).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}j ${minutes}m"
        hours > 0 -> "${hours}j"
        totalMinutes > 0 -> "${totalMinutes}m"
        else -> "< 1m"
    }
}
