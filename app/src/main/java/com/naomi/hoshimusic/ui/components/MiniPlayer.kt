@file:androidx.media3.common.util.UnstableApi

package com.naomi.hoshimusic.ui.components

import android.os.Build
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.naomi.hoshimusic.ui.Artwork
import com.naomi.hoshimusic.ui.LocalLowDeviceMode
import com.naomi.hoshimusic.ui.PlaybackViewModel
import com.naomi.hoshimusic.ui.motion.AppMotion
import com.naomi.hoshimusic.ui.rememberIsLowSpec
import com.naomi.hoshimusic.ui.rememberSmoothPosition
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun FastBlurMiniPlayer(
    viewModel: PlaybackViewModel,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onOpenPlayer: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val mini by viewModel.miniPlayerState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThreshold = remember(density) { with(density) { 64.dp.toPx() } }
    val openThreshold = remember(density) { with(density) { 54.dp.toPx() } }

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(
        animatedVisibilityScope.transition.currentState,
        animatedVisibilityScope.transition.targetState
    ) {
        if (
            animatedVisibilityScope.transition.currentState == EnterExitState.Visible ||
            animatedVisibilityScope.transition.targetState == EnterExitState.Visible
        ) {
            dragX = 0f
            dragY = 0f
        }
    }

    val animatedX by animateFloatAsState(targetValue = dragX, spring(dampingRatio = 0.78f, stiffness = 450f), label = "x")
    val animatedY by animateFloatAsState(targetValue = dragY, spring(dampingRatio = 0.78f, stiffness = 450f), label = "y")

    var isExpanded by rememberSaveable { mutableStateOf(false) }

    val animatedHeightState = animateDpAsState(
        targetValue = if (isExpanded) 100.dp else 64.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
        label = "miniPlayerHeight"
    )

    val isNarrowScreen = LocalConfiguration.current.screenWidthDp < 360
    val targetArtworkSize = when {
        isExpanded && isNarrowScreen -> 56.dp
        isExpanded -> 72.dp
        else -> 46.dp
    }
    val artworkSizeState = animateDpAsState(
        targetValue = targetArtworkSize,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
        label = "artworkSize"
    )
    val cardShape = remember(isExpanded) { RoundedCornerShape(if (isExpanded) 24.dp else 18.dp) }
    val animatedMinHeightModifier = remember(animatedHeightState) {
        Modifier.layout { measurable, constraints ->
            val minH = animatedHeightState.value.roundToPx()
            val placeable = measurable.measure(
                constraints.copy(minHeight = maxOf(constraints.minHeight, minH))
            )
            layout(placeable.width, placeable.height) {
                placeable.placeRelative(0, 0)
            }
        }
    }

    val isLowSpec = rememberIsLowSpec()
    val isLowDevice = LocalLowDeviceMode.current || isLowSpec

    val playerBoundsTransform = AppMotion.rememberPlayerBoundsTransform()
    val containerSharedBoundsModifier = with(sharedTransitionScope) {
        Modifier.sharedBounds(
            rememberSharedContentState(key = "active-player-container"),
            animatedVisibilityScope = animatedVisibilityScope,
            boundsTransform = playerBoundsTransform,
            zIndexInOverlay = 1f
        ).let { mod ->
            if (!isLowDevice) {
                mod.graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            } else {
                mod
            }
        }
    }

    Surface(
        shape = cardShape,
        color = Color.Black,
        shadowElevation = if (isLowDevice) 0.dp else 10.dp,
        border = BorderStroke(
            width = if (isLowDevice) 0.5.dp else 1.dp,
            color = Color.White.copy(alpha = if (isLowDevice) 0.14f else 0.08f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(animatedMinHeightModifier)
            .offset {
                IntOffset(
                    animatedX.roundToInt(),
                    animatedY.coerceAtMost(0f).roundToInt()
                )
            }
            .then(containerSharedBoundsModifier)
            .graphicsLayer {
                val currentX = animatedX
                val currentY = animatedY.coerceAtMost(0f)

                val pullProgress = (abs(currentY) / (openThreshold * 1.5f)).coerceIn(0f, 1f)
                scaleX = 1f + (pullProgress * 0.04f)
                scaleY = 1f + (pullProgress * 0.04f)

                alpha = (1f - (abs(currentX) / (swipeThreshold * 1.8f))).coerceIn(0.5f, 1f)
            }
            .let { mod ->
                val currentOnOpenPlayer by rememberUpdatedState(onOpenPlayer)
                val currentOnDismiss by rememberUpdatedState(onDismiss)
                val currentHaptic by rememberUpdatedState(haptic)
                val currentOpenThreshold by rememberUpdatedState(openThreshold)
                val dismissThreshold = remember(density) { with(density) { 48.dp.toPx() } }
                val currentDismissThreshold by rememberUpdatedState(dismissThreshold)
                mod.pointerInput(Unit) {
                    var lockedAxis = 0 // 0 = none, 1 = horizontal, 2 = vertical up, 3 = downward ignored
                    var accumX = 0f
                    var accumY = 0f
                    detectDragGestures(
                        onDragStart = {
                                            lockedAxis = 0
                            accumX = 0f
                            accumY = 0f
                            dragX = 0f
                            dragY = 0f
                        },
                        onDrag = { change, dragAmount ->
                            when (lockedAxis) {
                                0 -> {
                                    accumX += dragAmount.x
                                    accumY += dragAmount.y
                                    val touchSlop = viewConfiguration.touchSlop
                                    if (abs(accumX) > touchSlop || abs(accumY) > touchSlop) {
                                        if (abs(accumX) >= abs(accumY)) {
                                            lockedAxis = 1
                                            dragX = accumX
                                            change.consume()
                                        } else if (accumY < 0f) {
                                            lockedAxis = 2
                                            dragY = accumY.coerceAtMost(0f)
                                            change.consume()
                                        } else {
                                            lockedAxis = 3
                                        }
                                    }
                                }
                                1 -> {
                                    change.consume()
                                    dragX += dragAmount.x
                                }
                                2 -> {
                                    change.consume()
                                    dragY = (dragY + dragAmount.y).coerceAtMost(0f)
                                }
                            }
                        },
                        onDragCancel = {
                            lockedAxis = 0
                            accumX = 0f
                            accumY = 0f
                            dragX = 0f
                            dragY = 0f
                        },
                        onDragEnd = {
                            if (lockedAxis == 2 && dragY < -currentOpenThreshold) {
                                currentHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnOpenPlayer()
                                dragX = 0f
                                dragY = 0f
                            } else if (lockedAxis == 1 && abs(dragX) > currentDismissThreshold) {
                                currentHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnDismiss()
                                dragX = 0f
                                dragY = 0f
                            } else {
                                dragX = 0f
                                dragY = 0f
                            }
                            lockedAxis = 0
                            accumX = 0f
                            accumY = 0f
                        }
                    )
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { },
                onDoubleClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    isExpanded = !isExpanded
                }
            )
    ) {
    Box(modifier = Modifier.fillMaxWidth().then(animatedMinHeightModifier)) {
        val scrimBrush = remember {
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.85f)))
        }

        val context = LocalContext.current
        val supportsRenderBlur = Build.VERSION.SDK_INT >= 31 && !isLowSpec
        val blurSourcePx = if (supportsRenderBlur) 128 else 24

        // API 31+ : sumber tajam, blur nyata via RenderEffect. Resep sama dengan
        //           NowPlayingScreen, hanya radiusnya lebih kecil.
        // API 26-30 / low-spec: Modifier.blur dilewati, blur diambil dari upscaling 24x24.
        val backgroundRequest = remember(context, mini.artworkUri, blurSourcePx, supportsRenderBlur, isLowDevice) {
            ImageRequest.Builder(context)
                .data(mini.artworkUri)
                .size(blurSourcePx)
                .precision(coil.size.Precision.INEXACT)
                .memoryCacheKey("miniblur-$blurSourcePx-${mini.artworkUri}")
                .allowHardware(true)
                .crossfade(if (supportsRenderBlur || isLowDevice) 0 else 220)
                .build()
        }

        AsyncImage(
            model = backgroundRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (supportsRenderBlur)
                        Modifier.blur(24.dp, BlurredEdgeTreatment.Unbounded)
                    else Modifier
                )
                .drawWithCache {
                    onDrawWithContent {
                        drawContent()
                        drawRect(scrimBrush)
                    }
                }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(animatedMinHeightModifier)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val artworkModifier = with(sharedTransitionScope) {
                Modifier
                    .layout { measurable, _ ->
                        val px = artworkSizeState.value.roundToPx()
                        val placeable = measurable.measure(Constraints.fixed(px, px))
                        layout(px, px) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .sharedElement(
                        rememberSharedContentState(key = "active-player-hero-artwork"),
                        animatedVisibilityScope = animatedVisibilityScope,
                        boundsTransform = playerBoundsTransform,
                        zIndexInOverlay = 2f
                    )
            }

            Artwork(
                model = mini.artworkUri,
                size = targetArtworkSize,
                cornerRadius = 12.dp,
                modifier = artworkModifier
            )

                Spacer(Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = mini.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = mini.artist,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.70f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = fadeIn(tween(300)) + expandVertically(tween(300), expandFrom = Alignment.Top),
                        exit = fadeOut(tween(200)) + shrinkVertically(tween(200), shrinkTowards = Alignment.Top)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onSkipPrevious, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            IconButton(onClick = onTogglePlayback, modifier = Modifier.size(32.dp)) {
                                Icon(if (mini.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            IconButton(onClick = onSkipNext, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }

                            Spacer(Modifier.width(8.dp))
                            CompactMiniSlider(
                                viewModel = viewModel,
                                onSeek = onSeek,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (!isExpanded) {
                IsolatedMiniProgress(
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxWidth().height(2.dp).align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Composable
internal fun CompactMiniSlider(
    viewModel: PlaybackViewModel,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val durationFlow = remember(viewModel) { viewModel.uiState.map { it.durationMs }.distinctUntilChanged() }
    val durationMs by durationFlow.collectAsStateWithLifecycle(0L)
    val rawPositionState = viewModel.positionMsFlow.collectAsStateWithLifecycle()
    val isPlayingFlow = remember(viewModel) { viewModel.uiState.map { it.isPlaying }.distinctUntilChanged() }
    val isPlaying by isPlayingFlow.collectAsStateWithLifecycle(false)
    val speedFlow = remember(viewModel) { viewModel.uiState.map { it.playbackSpeed }.distinctUntilChanged() }
    val speed by speedFlow.collectAsStateWithLifecycle(1f)

    val smoothPositionState = rememberSmoothPosition(rawPositionState, isPlaying, speed)
    val throttledPositionMs by remember(smoothPositionState) {
        derivedStateOf { (smoothPositionState.value / 200L) * 200L }
    }

    var draggedPosition by remember { mutableFloatStateOf(-1f) }
    val visiblePosition = if (draggedPosition >= 0f) draggedPosition.toLong() else throttledPositionMs
    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()

    Slider(
        value = visiblePosition.toFloat().coerceIn(0f, safeDuration),
        modifier = modifier,
        onValueChange = { draggedPosition = it },
        onValueChangeFinished = {
            if (draggedPosition >= 0f) onSeek(draggedPosition.toLong())
            draggedPosition = -1f
        },
        valueRange = 0f..safeDuration,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color.White,
            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
        )
    )
}

@Composable
internal fun IsolatedMiniProgress(
    viewModel: PlaybackViewModel,
    modifier: Modifier = Modifier
) {
    val durationFlow = remember(viewModel) { viewModel.uiState.map { it.durationMs }.distinctUntilChanged() }
    val duration by durationFlow.collectAsStateWithLifecycle(0L)
    val rawPosition = viewModel.positionMsFlow.collectAsStateWithLifecycle()
    val isPlayingFlow = remember(viewModel) { viewModel.uiState.map { it.isPlaying }.distinctUntilChanged() }
    val isPlaying by isPlayingFlow.collectAsStateWithLifecycle(false)
    val speedFlow = remember(viewModel) { viewModel.uiState.map { it.playbackSpeed }.distinctUntilChanged() }
    val speed by speedFlow.collectAsStateWithLifecycle(1f)

    val smoothPositionState = rememberSmoothPosition(rawPosition, isPlaying, speed)

    Spacer(
        modifier = modifier.drawWithCache {
            val barColor = Color.White.copy(alpha = 0.9f)
            onDrawBehind {
                val progress = if (duration > 0L) {
                    (smoothPositionState.value.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                } else 0f
                drawRect(
                    color = barColor,
                    topLeft = Offset.Zero,
                    size = Size(size.width * progress, size.height)
                )
            }
        }
    )
}
