@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.naomi.hoshimusic.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.Artwork

@Composable
internal fun QueueListContent(
    entries: List<Pair<Int, Song>>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onMoveItem: ((Int, Int) -> Unit)? = null,
    onRemoveItem: ((Int) -> Unit)? = null,
) {
    val currentEntry = remember(entries, currentIndex) {
        entries.firstOrNull { it.first == currentIndex }
    }
    val upcomingEntries = remember(entries, currentIndex) {
        entries.filter { it.first > currentIndex }
    }
    val canRemove = onRemoveItem != null && entries.size > 1

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp)
    ) {
        if (currentEntry != null) {
            item(key = "header_now_playing", contentType = "section_header") {
                Text(
                    text = "SEDANG DIPUTAR",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 10.dp)
                )
            }
            item(key = "now_playing_${currentEntry.second.stableId}", contentType = "now_playing_card") {
                CurrentQueueCard(
                    song = currentEntry.second,
                    onClick = { onSelect(currentEntry.first) }
                )
            }
        }

        if (upcomingEntries.isNotEmpty()) {
            item(key = "header_up_next", contentType = "section_header") {
                Text(
                    text = "BERIKUTNYA",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp)
                )
            }
            items(
                items = upcomingEntries,
                key = { (index, song) -> "$index-${song.stableId}" },
                contentType = { "queue_song" }
            ) { (index, song) ->
                QueueRow(
                    song = song,
                    queueIndex = index,
                    minMoveIndex = currentIndex + 1,
                    maxMoveIndex = (entries.lastOrNull()?.first ?: index).coerceAtLeast(currentIndex + 1),
                    onSelect = { onSelect(index) },
                    onMoveItem = onMoveItem,
                    onRemove = if (canRemove) ({ onRemoveItem?.invoke(index) }) else null,
                )
            }
        } else if (currentEntry != null) {
            item(key = "empty_up_next", contentType = "empty_state") {
                Text(
                    text = "Tidak ada lagu berikutnya dalam antrean.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
                )
            }
        }
    }
}

@Composable
internal fun QueueSheet(
    entries: List<Pair<Int, Song>>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val minHeight = minOf(320.dp, screenHeight * 0.45f)
    val maxHeight = (screenHeight * 0.78f).coerceAtLeast(minHeight)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight, max = maxHeight)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            BottomSheetDefaults.DragHandle()
        }
        QueueListContent(
            entries = entries,
            currentIndex = currentIndex,
            onSelect = onSelect,
            onMoveItem = onMoveItem,
            onRemoveItem = onRemoveItem,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

@Composable
private fun CurrentQueueCard(
    song: Song,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(song.artworkUri, 48.dp, 12.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(12.dp))
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "Sedang diputar",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun QueueRow(
    song: Song,
    queueIndex: Int = 0,
    minMoveIndex: Int = 0,
    maxMoveIndex: Int = 0,
    onSelect: () -> Unit,
    onMoveItem: ((Int, Int) -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val rowHeightPx = with(LocalDensity.current) { 68.dp.toPx() }
    var dragOffsetY by remember(queueIndex, song.stableId) { mutableFloatStateOf(0f) }
    var activeIndex by remember(queueIndex, song.stableId) { mutableIntStateOf(queueIndex) }
    val isDragging = dragOffsetY != 0f
    val subtitle = remember(song.artist, song.durationMs) {
        if (song.durationMs > 0L) "${song.artist} • ${formatQueueDuration(song.durationMs)}"
        else song.artist
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer { translationY = dragOffsetY }
            .clickable(onClick = onSelect)
            .padding(
                start = if (onMoveItem != null) 10.dp else 24.dp,
                end = if (onRemove != null) 8.dp else 24.dp,
                top = 10.dp,
                bottom = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onMoveItem != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .pointerInput(queueIndex, minMoveIndex, maxMoveIndex) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                activeIndex = queueIndex
                                dragOffsetY = 0f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetY += dragAmount
                                if (dragOffsetY >= rowHeightPx && activeIndex < maxMoveIndex) {
                                    val next = activeIndex + 1
                                    onMoveItem(activeIndex, next)
                                    activeIndex = next
                                    dragOffsetY -= rowHeightPx
                                } else if (dragOffsetY <= -rowHeightPx && activeIndex > minMoveIndex) {
                                    val prev = activeIndex - 1
                                    onMoveItem(activeIndex, prev)
                                    activeIndex = prev
                                    dragOffsetY += rowHeightPx
                                }
                            },
                            onDragEnd = { dragOffsetY = 0f },
                            onDragCancel = { dragOffsetY = 0f }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragIndicator,
                    contentDescription = "Ubah urutan",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
        }

        Artwork(song.artworkUri, 48.dp, 12.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Hapus dari antrean",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun formatQueueDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
