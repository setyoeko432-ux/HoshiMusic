@file:androidx.media3.common.util.UnstableApi

package com.naomi.hoshimusic.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.naomi.hoshimusic.ui.AnimatedPlayPauseIcon
import com.naomi.hoshimusic.ui.PlaybackViewModel
import com.naomi.hoshimusic.ui.rememberSmoothPosition
import com.naomi.hoshimusic.util.formatDuration
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
internal fun SeekSection(
    viewModel: PlaybackViewModel,
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
) {
    val durationFlow = remember(viewModel) { viewModel.uiState.map { it.durationMs }.distinctUntilChanged() }
    val durationMs by durationFlow.collectAsStateWithLifecycle(0L)
    val rawPosition = viewModel.positionMsFlow.collectAsStateWithLifecycle()
    val playbackSpeedFlow = remember(viewModel) { viewModel.uiState.map { it.playbackSpeed }.distinctUntilChanged() }
    val playbackSpeed by playbackSpeedFlow.collectAsStateWithLifecycle(1f)
    
    val smoothPositionState = rememberSmoothPosition(rawPosition, isPlaying, playbackSpeed)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val horizontalPadding = if (maxWidth < 340.dp) 12.dp else 24.dp
        val innerWidth = maxWidth - horizontalPadding * 2
        val isCompactControls = innerWidth < 290.dp
        val isTightControls = innerWidth < 240.dp

        val buttonModifier = when {
            isTightControls -> Modifier.size(36.dp)
            isCompactControls -> Modifier.size(42.dp)
            else -> Modifier
        }
        val skipIconSize = when {
            isTightControls -> 26.dp
            isCompactControls -> 30.dp
            else -> 34.dp
        }
        val playButtonSize = when {
            isTightControls -> 52.dp
            isCompactControls -> 60.dp
            else -> 72.dp
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = horizontalPadding)) {
            SeekSliderAndDuration(
                smoothPositionState = smoothPositionState,
                durationMs = durationMs,
                onSeek = onSeek
            )
            Spacer(Modifier.height(if (isCompactControls) 12.dp else 20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleShuffle, modifier = buttonModifier) {
                    Icon(Icons.Rounded.Shuffle, null, tint = if (shuffleEnabled) Color.White else Color.White.copy(alpha = 0.3f))
                }
                IconButton(onClick = onSkipPrevious, modifier = buttonModifier) {
                    Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(skipIconSize))
                }
                PressPlayButton(isPlaying, onTogglePlayback, accentColor = Color.White, sizeOverride = playButtonSize)
                IconButton(onClick = onSkipNext, modifier = buttonModifier) {
                    Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(skipIconSize))
                }
                IconButton(onClick = onCycleRepeat, modifier = buttonModifier) {
                    Icon(if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, null, tint = if (repeatMode != Player.REPEAT_MODE_OFF) Color.White else Color.White.copy(alpha = 0.3f))
                }
            }
        }
    }
}

@Composable
private fun SeekSliderAndDuration(
    smoothPositionState: State<Long>,
    durationMs: Long,
    onSeek: (Long) -> Unit
) {
    val draggedPositionState = remember { mutableFloatStateOf(-1f) }
    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
    val formattedDuration = remember(durationMs) { formatDuration(durationMs) }

    SeekSliderOnly(
        smoothPositionState = smoothPositionState,
        draggedPositionState = draggedPositionState,
        safeDuration = safeDuration,
        onValueChange = { draggedPositionState.floatValue = it },
        onValueChangeFinished = {
            val finalPos = draggedPositionState.floatValue
            if (finalPos >= 0f) onSeek(finalPos.toLong())
            draggedPositionState.floatValue = -1f
        }
    )

    Row(Modifier.fillMaxWidth()) {
        SeekPositionLabel(
            smoothPositionState = smoothPositionState,
            draggedPositionState = draggedPositionState
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = formattedDuration,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.7f),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun SeekPositionLabel(
    smoothPositionState: State<Long>,
    draggedPositionState: State<Float>
) {
    val displayedSecond by remember(smoothPositionState, draggedPositionState) {
        derivedStateOf {
            val dragged = draggedPositionState.value
            val ms = if (dragged >= 0f) dragged.toLong() else smoothPositionState.value
            ms / 1000L
        }
    }
    Text(
        text = formatDuration(displayedSecond * 1000L),
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.7f),
        maxLines = 1,
        softWrap = false
    )
}

@Composable
private fun SeekSliderOnly(
    smoothPositionState: State<Long>,
    draggedPositionState: State<Float>,
    safeDuration: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    val throttledPositionMs by remember(smoothPositionState) {
        derivedStateOf { (smoothPositionState.value / 200L) * 200L }
    }
    val dragged = draggedPositionState.value
    val sliderValue = (if (dragged >= 0f) dragged else throttledPositionMs.toFloat())
        .coerceIn(0f, safeDuration)
    Slider(
        value = sliderValue,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = 0f..safeDuration,
        modifier = Modifier.fillMaxWidth(),
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.2f))
    )
}

@Composable
internal fun PressPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false,
    accentColor: Color = Color.White,
    sizeOverride: Dp? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.84f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "playButtonPress")
    val size = sizeOverride ?: if (compact) 40.dp else 72.dp
    val iconSize = if (sizeOverride != null) (sizeOverride * 0.53f) else if (compact) 24.dp else 38.dp
    Surface(shape = CircleShape, color = accentColor, contentColor = Color.Black, modifier = Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = interaction, indication = null, onClick = onClick)) {
        Box(contentAlignment = Alignment.Center) { AnimatedPlayPauseIcon(isPlaying, iconSize, Color.Black) }
    }
}
