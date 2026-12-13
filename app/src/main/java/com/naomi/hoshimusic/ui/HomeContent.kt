package com.naomi.hoshimusic.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.naomi.hoshimusic.data.LocalPlaylist
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.components.RhythmHeroCard
import com.naomi.hoshimusic.ui.habits.ListeningHabitsSection
import com.naomi.hoshimusic.ui.motion.AppMotion
import com.naomi.hoshimusic.util.formatDuration
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeContent(
    libraryState: LibraryUiState,
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    onSearchClick: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenLibrary: (() -> Unit)? = null,
    bottomContentPadding: Dp = 32.dp,
) {
    val songsById = libraryState.songsById
    val recentlyPlayed = libraryState.recentlyPlayed
    val frequentlyPlayed = libraryState.frequentlyPlayed
    val baseCarouselSongs = libraryState.carouselSongs
    var carouselSongs by remember(baseCarouselSongs) {
        mutableStateOf(baseCarouselSongs)
    }
    val pickNextRandomCarousel: (List<Song>) -> List<Song> = { current ->
        val allSongs = libraryState.songs
        if (allSongs.size <= 1) {
            current
        } else {
            val currentIds = current.mapTo(HashSet()) { it.stableId }
            val byAlbum = allSongs.groupBy { it.album.ifBlank { it.title } }
                .values
                .map { group ->
                    val fresh = group.filter { it.stableId !in currentIds }
                    (if (fresh.isNotEmpty()) fresh else group).random()
                }
                .shuffled()
            val freshCandidates = byAlbum.filter { it.stableId !in currentIds }
            val nextBatch = if (freshCandidates.size >= 3 || allSongs.size <= current.size) {
                if (freshCandidates.isNotEmpty()) freshCandidates.take(10) else allSongs.shuffled().take(10)
            } else {
                (freshCandidates + allSongs.filter { it.stableId !in freshCandidates.mapTo(HashSet()) { s -> s.stableId } }.shuffled())
                    .take(10)
            }
            nextBatch.ifEmpty { current }
        }
    }
    val recentlyAdded = libraryState.recentlyAdded
    var seeAllSection by remember { mutableStateOf<String?>(null) }
    val allRecentlyAdded = remember(libraryState.songs) {
        libraryState.songs.sortedByDescending { it.dateAddedMs }
    }
    val allRecentlyPlayed = remember(libraryState.songs) {
        libraryState.songs.filter { it.lastPlayedAtMs > 0L }.sortedByDescending { it.lastPlayedAtMs }
    }
    val allFrequentlyPlayed = remember(libraryState.songs) {
        libraryState.songs.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
    }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val carouselPageSize = remember(screenWidthDp) {
        if (screenWidthDp >= 600) PageSize.Fixed(400.dp) else PageSize.Fill
    }
    val pagerState = rememberPagerState(pageCount = { carouselSongs.size })
    val isLowDevice = LocalLowDeviceMode.current

    LaunchedEffect(pagerState, carouselSongs, isLowDevice) {
        if (carouselSongs.size > 1) {
            while (true) {
                kotlinx.coroutines.delay(4500L)
                if (!pagerState.isScrollInProgress) {
                    val isAtEnd = pagerState.currentPage >= carouselSongs.lastIndex
                    if (isAtEnd) {
                        val nextRandom = pickNextRandomCarousel(carouselSongs)
                        carouselSongs = nextRandom
                        pagerState.scrollToPage(0)
                    } else {
                        val nextPage = pagerState.currentPage + 1
                        if (isLowDevice) {
                            pagerState.scrollToPage(nextPage)
                        } else {
                            pagerState.animateScrollToPage(nextPage)
                        }
                    }
                }
            }
        }
    }
    val recentlyAddedListState = rememberLazyListState()
    val recentlyPlayedListState = rememberLazyListState()
    val songCardWidth = when {
        screenWidthDp >= 600 -> 152.dp
        screenWidthDp < 360 -> 120.dp
        else -> 132.dp
    }
    val playlistCardWidth = if (libraryState.playlists.size <= 1) {
        (screenWidthDp.dp - 40.dp).coerceAtLeast(260.dp)
    } else {
        (screenWidthDp.dp - 64.dp).coerceIn(280.dp, 380.dp)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        // 1) HERO CAROUSEL (selalu di indeks 0 agar scroll anchor tidak tergeser saat lagu selesai dimuat)
        item(key = "hero_carousel", contentType = "hero_carousel") {
            if (carouselSongs.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pagerState,
                        pageSize = carouselPageSize,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        pageSpacing = 12.dp,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val song = carouselSongs[page]
                        RhythmHeroCard(
                            song = song,
                            onPlayClick = { onPlaySongs(listOf(song), 0) },
                            onClick = { onPlaySongs(listOf(song), 0) }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    HeroCarouselDots(
                        pageCount = carouselSongs.size,
                        currentPageProvider = { pagerState.currentPage }
                    )
                }
            }
        }

        // 2) BARU DITAMBAHKAN (newest songs by dateAddedMs)
        item(key = "recently_added", contentType = "section_row") {
            HomeSectionHeader(
                title = "Baru Ditambahkan",
                count = allRecentlyAdded.size.takeIf { it > 0 },
                onSeeAll = if (allRecentlyAdded.isNotEmpty()) ({ seeAllSection = "Baru Ditambahkan" }) else null
            ) {
                if (recentlyAdded.isNotEmpty()) {
                    LazyRow(
                        state = recentlyAddedListState,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recentlyAdded, key = { "ra_${it.id}_${it.stableId}" }, contentType = { "song_card" }) { song ->
                            RecentlyPlayedCard(
                                song = song,
                                cardWidth = songCardWidth,
                                onClick = { onPlaySongs(listOf(song), 0) }
                            )
                        }
                    }
                } else {
                    HomeSectionEmptyHint(text = "Belum ada lagu yang ditambahkan")
                }
            }
        }

        // 3) RECENTLY PLAYED
        item(key = "recently_played", contentType = "section_row") {
            HomeSectionHeader(
                title = "Baru Saja Diputar",
                count = allRecentlyPlayed.size.takeIf { it > 0 },
                onSeeAll = if (allRecentlyPlayed.isNotEmpty()) ({ seeAllSection = "Baru Saja Diputar" }) else null
            ) {
                if (recentlyPlayed.isNotEmpty()) {
                    LazyRow(
                        state = recentlyPlayedListState,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recentlyPlayed, key = { "rp_${it.id}_${it.stableId}" }, contentType = { "song_card" }) { song ->
                            RecentlyPlayedCard(
                                song = song,
                                cardWidth = songCardWidth,
                                onClick = { onPlaySongs(listOf(song), 0) }
                            )
                        }
                    }
                } else {
                    HomeSectionEmptyHint(text = "Putar lagu untuk melihat riwayat")
                }
            }
        }

        // 4) FREQUENTLY PLAYED (Opsi A: Quick Picks Horizontal Grid)
        item(key = "frequently_played", contentType = "section_list") {
            HomeSectionHeader(
                title = "Sering Diputar",
                count = allFrequentlyPlayed.size.takeIf { it > 0 },
                onSeeAll = if (allFrequentlyPlayed.isNotEmpty()) ({ seeAllSection = "Sering Diputar" }) else null,
                actionLabel = "Lihat semua"
            ) {
                if (frequentlyPlayed.isNotEmpty()) {
                    val columns = remember(frequentlyPlayed) { frequentlyPlayed.chunked(3) }
                    val columnWidth = (screenWidthDp - 56).coerceIn(264, 312).dp
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(columns.size, key = { idx -> "qp_col_$idx" }, contentType = { "quick_picks_column" }) { colIndex ->
                            val colSongs = columns[colIndex]
                            Column(
                                modifier = Modifier.width(columnWidth),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                colSongs.forEachIndexed { rowIndex, song ->
                                    val songIndex = colIndex * 3 + rowIndex
                                    FrequentlyPlayedRow(
                                        song = song,
                                        isFavorite = song.stableId in libraryState.favoriteIds,
                                        onClick = { onPlaySongs(frequentlyPlayed, songIndex) },
                                        onToggleFavorite = { onToggleFavorite(song.stableId) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    HomeSectionEmptyHint(text = "Belum ada lagu yang sering diputar")
                }
            }
        }

        // 5) YOUR PLAYLISTS
        item(key = "your_playlists", contentType = "section_row") {
            HomeSectionHeader(
                title = "Playlist Kamu",
                count = libraryState.playlists.size.takeIf { it > 0 },
                onSeeAll = onOpenLibrary
            ) {
                if (libraryState.playlists.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(libraryState.playlists, key = { it.id }, contentType = { "playlist_card" }) { playlist ->
                            PlaylistCard(
                                playlist = playlist,
                                songsById = songsById,
                                cardWidth = playlistCardWidth,
                                onClick = { onOpenPlaylist(playlist.id) },
                                onPlaySongs = onPlaySongs
                            )
                        }
                    }
                } else {
                    HomeSectionEmptyHint(text = "Buat playlist di tab Koleksi")
                }
            }
        }

        // 6) KEBIASAAN MENDENGAR (di bawah row Playlist)
        item(key = "listening_habits", contentType = "listening_habits") {
            ListeningHabitsSection(
                habitsByRange = libraryState.listeningHabits
            )
        }
    }

    val sheetSongs = when (seeAllSection) {
        "Baru Ditambahkan" -> allRecentlyAdded
        "Baru Saja Diputar" -> allRecentlyPlayed
        "Sering Diputar" -> allFrequentlyPlayed
        else -> emptyList()
    }
    if (seeAllSection != null && sheetSongs.isNotEmpty()) {
        HomeSeeAllSheet(
            title = seeAllSection!!,
            songs = sheetSongs,
            showPlayCount = seeAllSection == "Sering Diputar",
            favoriteIds = libraryState.favoriteIds,
            onDismiss = { seeAllSection = null },
            onPlaySongs = onPlaySongs,
            onToggleFavorite = onToggleFavorite
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeSeeAllSheet(
    title: String,
    songs: List<Song>,
    showPlayCount: Boolean,
    favoriteIds: Set<String>,
    onDismiss: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onPlaySongs(songs, 0); onDismiss() },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Putar", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(
                    onClick = { onPlaySongs(songs.shuffled(), 0); onDismiss() },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Acak", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(songs.size, key = { idx -> "seeall_${songs[idx].id}_${songs[idx].stableId}" }, contentType = { "see_all_song" }) { index ->
                    val song = songs[index]
                    Surface(
                        onClick = { onPlaySongs(songs, index); onDismiss() },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(song.artworkUri, 46.dp, 12.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = song.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (showPlayCount) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${song.playCount}x",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = formatDuration(song.durationMs),
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                            }
                            IconButton(onClick = { onToggleFavorite(song.stableId) }) {
                                val isFav = song.stableId in favoriteIds
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "Favorit",
                                    tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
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
private fun HeroCarouselDots(
    pageCount: Int,
    currentPageProvider: () -> Int,
) {
    val isLowDevice = LocalLowDeviceMode.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    val currentPage = currentPageProvider()
    val dotStates = remember(pageCount) { arrayOfNulls<State<Float>>(pageCount) }
    for (index in 0 until pageCount) {
        val isCurrent = currentPage == index
        dotStates[index] = if (isLowDevice) {
            remember(isCurrent) { mutableFloatStateOf(if (isCurrent) 1f else 0f) }
        } else {
            animateFloatAsState(
                targetValue = if (isCurrent) 1f else 0f,
                animationSpec = tween(durationMillis = AppMotion.DURATION_FADE_LOW),
                label = "heroDotProgress_$index"
            )
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
    ) {
        val dotHeight = 6.dp.toPx()
        val inactiveWidth = 6.dp.toPx()
        val activeWidth = 16.dp.toPx()
        val spacing = 8.dp.toPx()
        val cornerRadius = dotHeight / 2f

        var totalWidth = spacing * (pageCount - 1).coerceAtLeast(0)
        for (i in 0 until pageCount) {
            val p = dotStates[i]?.value ?: 0f
            totalWidth += inactiveWidth + (activeWidth - inactiveWidth) * p
        }
        var x = (size.width - totalWidth) / 2f

        for (i in 0 until pageCount) {
            val p = dotStates[i]?.value ?: 0f
            val w = inactiveWidth + (activeWidth - inactiveWidth) * p
            val isCurrent = currentPage == i
            drawRoundRect(
                color = if (isCurrent) primaryColor else inactiveColor,
                topLeft = Offset(x, 0f),
                size = Size(w, dotHeight),
                cornerRadius = CornerRadius(cornerRadius, cornerRadius)
            )
            x += w + spacing
        }
    }
}

// ============================================================================
// SECTION HEADER — M3 Expressive bold title + tonal count pill + pill action
// ============================================================================
@Composable
private fun HomeSectionHeader(
    title: String,
    count: Int? = null,
    onSeeAll: (() -> Unit)?,
    actionLabel: String = "Lihat semua",
    content: @Composable () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (count != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (onSeeAll != null) {
                FilledTonalButton(
                    onClick = onSeeAll,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text(
                        text = "Lihat semua",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

// ============================================================================
// RECENTLY PLAYED CARD — 20.dp expressive tonal card, 14.dp cover, title + artist
// ============================================================================
@Composable
private fun RecentlyPlayedCard(
    song: Song,
    cardWidth: Dp = 132.dp,
    onClick: () -> Unit,
) {
    val artworkSize = (cardWidth - 20.dp).coerceAtLeast(84.dp)
    val cardShape = remember { RoundedCornerShape(20.dp) }
    Surface(
        onClick = onClick,
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.width(cardWidth)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Artwork(song.artworkUri, artworkSize, 14.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = song.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ============================================================================
// FREQUENTLY PLAYED ROW — 20.dp tonal card, 48.dp artwork, heart, duration
// ============================================================================
@Composable
private fun FrequentlyPlayedRow(
    song: Song,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(song.artworkUri, 48.dp, 14.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isFavorite) "Hapus dari favorit" else "Tambah ke favorit",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.padding(start = 2.dp, end = 4.dp)
            ) {
                Text(
                    text = "${song.playCount}x",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

// ============================================================================
// PLAYLIST CARD — 20.dp tonal card, surfaceContainerLow + primaryContainer accent
// ============================================================================
@Composable
private fun PlaylistCard(
    playlist: LocalPlaylist,
    songsById: Map<String, Song>,
    cardWidth: Dp = 320.dp,
    onClick: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
) {
    val resolvedSongs = remember(playlist.songIds, songsById) {
        playlist.songIds.mapNotNull(songsById::get)
    }
    val artworks = remember(resolvedSongs) { resolvedSongs.map { it.artworkUri?.toString() } }
    val totalDurationMs = remember(resolvedSongs) { resolvedSongs.sumOf { it.durationMs } }
    val previewSongs = remember(resolvedSongs) { resolvedSongs.take(3) }
    val bannerModel = remember(playlist.backgroundUri, artworks) {
        playlist.backgroundUri?.takeIf { it.isNotBlank() } ?: artworks.firstOrNull { !it.isNullOrBlank() }
    }
    val cardColor = MaterialTheme.colorScheme.surfaceContainer
    val context = LocalContext.current
    val density = LocalDensity.current
    val bannerWidthPx = remember(density, cardWidth) { with(density) { cardWidth.roundToPx().coerceAtLeast(1) } }
    val bannerHeightPx = remember(bannerWidthPx) { (bannerWidthPx * 9 / 16).coerceAtLeast(1) }
    val bannerRequest = remember(context, bannerModel, bannerWidthPx, bannerHeightPx) {
        bannerModel?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(bannerWidthPx, bannerHeightPx)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
    }
    val bannerGradient = remember(cardColor) {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.40f to Color.Transparent,
            0.85f to cardColor.copy(alpha = 0.82f),
            1.0f to cardColor
        )
    }
    val cardShape = remember { RoundedCornerShape(24.dp) }
    val subtitleText = remember(resolvedSongs.size, totalDurationMs, playlist.songIds.size) {
        if (totalDurationMs > 0L) {
            "${resolvedSongs.size} lagu • ${formatDuration(totalDurationMs)}"
        } else {
            "${playlist.songIds.size} lagu"
        }
    }

    Card(
        onClick = onClick,
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = cardColor),
        modifier = Modifier.width(cardWidth)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                if (bannerRequest != null) {
                    AsyncImage(
                        model = bannerRequest,
                        contentDescription = playlist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    MosaicPlaylistArtwork(
                        artworks = artworks,
                        size = cardWidth,
                        cornerRadius = 0.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bannerGradient)
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (resolvedSongs.isNotEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        FilledIconButton(
                            onClick = { onPlaySongs(resolvedSongs, 0) },
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Putar ${playlist.name}",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            if (previewSongs.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    previewSongs.forEachIndexed { index, song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlaySongs(resolvedSongs, index) }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (song.artworkUri != null) {
                                val thumbPx = remember(density) { with(density) { 36.dp.roundToPx().coerceAtLeast(1) } }
                                val thumbRequest = remember(context, song.artworkUri, thumbPx) {
                                    ImageRequest.Builder(context)
                                        .data(song.artworkUri)
                                        .size(thumbPx, thumbPx)
                                        .precision(Precision.INEXACT)
                                        .crossfade(false)
                                        .build()
                                }
                                val thumbShape = remember { RoundedCornerShape(8.dp) }
                                AsyncImage(
                                    model = thumbRequest,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(thumbShape)
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${song.artist} • ${formatDuration(song.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (resolvedSongs.isEmpty()) "Buka playlist"
                    else "Ketuk untuk lihat semua ${resolvedSongs.size} lagu",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// ============================================================================
// SECTION EMPTY HINT — tonal pill when a section has no data yet
// ============================================================================
@Composable
private fun HomeSectionEmptyHint(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}
