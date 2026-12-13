package com.naomi.hoshimusic.ui.library

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.Artwork
import com.naomi.hoshimusic.ui.LocalLowDeviceMode
import com.naomi.hoshimusic.ui.MotionIconButton
import com.naomi.hoshimusic.ui.motion.AppMotion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
internal fun SongRow(
    song: Song,
    isFavorite: Boolean,
    isPlaying: Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSwipeQueue: () -> Unit,
    onAction: () -> Unit,
    actionIcon: ImageVector = Icons.Rounded.MoreVert,
    actionDescription: String = "Tindakan lagu",
    showFavoriteButton: Boolean = true,
) {
    val dragOffset = remember(song.stableId) { Animatable(0f) }
    val swipeDirection by remember(song.stableId) {
        derivedStateOf {
            when {
                dragOffset.value > 1f -> 1
                dragOffset.value < -1f -> -1
                else -> 0
            }
        }
    }
    val density = LocalDensity.current
    val threshold = remember(density) { with(density) { 84.dp.toPx() } }
    val maximum = remember(density) { with(density) { 132.dp.toPx() } }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnToggleFavorite by rememberUpdatedState(onToggleFavorite)
    val currentOnSwipeQueue by rememberUpdatedState(onSwipeQueue)
    val currentIsLowDevice by rememberUpdatedState(LocalLowDeviceMode.current)

    val rowShape = remember { RoundedCornerShape(18.dp) }
    val rowColor = if (isPlaying) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.background
    }
    val techSummary = remember(song) { song.getTechnicalSummary() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .then(
                if (swipeDirection != 0) {
                    Modifier
                        .clip(rowShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                } else {
                    Modifier
                }
            )
    ) {
        if (swipeDirection != 0) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (swipeDirection > 0) Arrangement.Start else Arrangement.End,
            ) {
                Icon(
                    if (swipeDirection > 0) Icons.Rounded.Favorite else Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = null,
                    tint = if (swipeDirection > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (swipeDirection > 0) "Favorit" else "Ke antrean",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (swipeDirection > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = dragOffset.value }
                .clip(rowShape)
                .background(rowColor)
                .pointerInput(song.stableId) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlop = viewConfiguration.touchSlop
                        var totalDx = 0f
                        var totalDy = 0f
                        var currentX = 0f
                        var lockedHorizontal = false
                        var completed = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                completed = lockedHorizontal
                                break
                            }
                            if (change.isConsumed) {
                                break
                            }
                            val delta = change.positionChange()
                            if (!lockedHorizontal) {
                                totalDx += delta.x
                                totalDy += delta.y
                                if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx)) {
                                    break
                                }
                                if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                                    lockedHorizontal = true
                                    change.consume()
                                    currentX = (totalDx - sign(totalDx) * touchSlop).coerceIn(-maximum, maximum)
                                    scope.launch { dragOffset.snapTo(currentX) }
                                }
                            } else {
                                change.consume()
                                currentX = (currentX + delta.x).coerceIn(-maximum, maximum)
                                scope.launch { dragOffset.snapTo(currentX) }
                            }
                        }

                        if (lockedHorizontal) {
                            if (completed) {
                                when {
                                    currentX >= threshold -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentOnToggleFavorite()
                                    }
                                    currentX <= -threshold -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentOnSwipeQueue()
                                    }
                                }
                            }
                            scope.launch {
                                if (currentIsLowDevice) {
                                    dragOffset.animateTo(0f, tween(durationMillis = AppMotion.DURATION_FADE_LOW))
                                } else {
                                    dragOffset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 1000f))
                                }
                            }
                        }
                    }
                }
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPress()
                    },
                )
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(song.artworkUri, 52.dp, 15.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = song.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPlaying) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .size(13.dp)
                            )
                        }
                    }
                }
                if (!song.romanizedTitle.isNullOrBlank()) {
                    Text(
                        text = song.romanizedTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val artistText = if (song.romanizedArtist.isNullOrBlank()) song.artist else "${song.artist} (${song.romanizedArtist})"
                    Text(
                        text = if (techSummary.isNotBlank()) "$artistText • $techSummary" else artistText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (showFavoriteButton) {
                MotionIconButton(
                    onClick = onToggleFavorite,
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isFavorite) "Hapus favorit" else "Tambah favorit",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(46.dp),
                    iconSize = 22.dp,
                )
            }
            MotionIconButton(
                onClick = onAction,
                imageVector = actionIcon,
                contentDescription = actionDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(46.dp),
                iconSize = 22.dp,
            )
        }
    }
}
