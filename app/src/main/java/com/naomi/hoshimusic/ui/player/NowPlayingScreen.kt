package com.naomi.hoshimusic.ui.player

import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Velocity
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.naomi.hoshimusic.data.LyricDisplayMode
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.LocalLowDeviceMode
import com.naomi.hoshimusic.ui.PlaybackViewModel
import com.naomi.hoshimusic.ui.TechnicalInfoSheet
import com.naomi.hoshimusic.ui.motion.AppMotion
import com.naomi.hoshimusic.ui.rememberIsLowSpec

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@androidx.media3.common.util.UnstableApi
@Composable
internal fun NowPlayingScreen(
    viewModel: PlaybackViewModel,
    currentSong: Song?,
    allSongs: List<Song>,
    isFavorite: Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onSeekToQueueItem: (Int) -> Unit,
    onSaveQueue: (String, List<String>) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetOutputVolume: (Float) -> Unit,
    landscapeDualPaneEnabled: Boolean,
    displayMode: LyricDisplayMode,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var isLyricsMode by rememberSaveable { mutableStateOf(value = false) }
    BackHandler(enabled = isLyricsMode) { isLyricsMode = false }
    BackHandler(enabled = !isLyricsMode) { onBack() }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.refreshActiveEnhancements()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val positionState = viewModel.positionMsFlow.collectAsStateWithLifecycle()

    var activeSheet by rememberSaveable { mutableStateOf<PlayerSheet?>(null) }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val shouldUseDualPane = isLandscape && landscapeDualPaneEnabled

    LaunchedEffect(isLandscape, activeSheet) {
        if (isLandscape && activeSheet == PlayerSheet.Queue) {
            activeSheet = null
        }
    }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val queueNestedScrollThresholdPx = remember(density) { with(density) { 16.dp.toPx() } }
    val queueDragThresholdPx = remember(density) { with(density) { 6.dp.toPx() } }
    val dismissThresholdPx = remember(density) { with(density) { 72.dp.toPx() } }

    var dragDownY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(
        animatedVisibilityScope.transition.currentState,
        animatedVisibilityScope.transition.targetState
    ) {
        if (
            animatedVisibilityScope.transition.currentState == EnterExitState.Visible ||
            animatedVisibilityScope.transition.targetState == EnterExitState.Visible
        ) {
            dragDownY = 0f
        }
    }
    val animatedDragDownY by animateFloatAsState(
        targetValue = dragDownY,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 450f),
        label = "nowPlayingDragDownY"
    )

    val currentOnBack by rememberUpdatedState(onBack)
    val currentHaptic by rememberUpdatedState(haptic)

    val nestedScrollConnection = remember(queueNestedScrollThresholdPx, dismissThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (
                    source == NestedScrollSource.UserInput &&
                    dragDownY > 0f &&
                    available.y < 0f &&
                    !isLyricsMode &&
                    activeSheet == null
                ) {
                    val consumedY = maxOf(available.y, -dragDownY)
                    dragDownY = (dragDownY + consumedY).coerceAtLeast(0f)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && !isLyricsMode && activeSheet == null) {
                    if (available.y > 0f) {
                        dragDownY = (dragDownY + available.y).coerceAtLeast(0f)
                        return Offset(0f, available.y)
                    }
                    if (available.y < -queueNestedScrollThresholdPx && dragDownY <= 0f) {
                        activeSheet = PlayerSheet.Queue
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragDownY > 0f && !isLyricsMode && activeSheet == null) {
                    if (dragDownY > dismissThresholdPx || available.y > 900f) {
                        currentHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnBack()
                        return available
                    } else {
                        dragDownY = 0f
                    }
                }
                return Velocity.Zero
            }
        }
    }

    val queueEntries = remember(state.queueSongs) {
        state.queueSongs.mapIndexed { index, song -> index to song }
    }

    val playerBoundsTransform = AppMotion.rememberPlayerBoundsTransform()
    val containerModifier = with(sharedTransitionScope) {
        Modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedDragDownY.roundToInt().coerceAtLeast(0)) }
            .sharedBounds(
                rememberSharedContentState(key = "active-player-container"),
                animatedVisibilityScope = animatedVisibilityScope,
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop),
                boundsTransform = playerBoundsTransform,
                zIndexInOverlay = 1f
            )
            .nestedScroll(nestedScrollConnection)
    }

    Box(
        modifier = containerModifier
            .pointerInput(isLyricsMode, queueDragThresholdPx, dismissThresholdPx) {
                if (!isLyricsMode) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            if (activeSheet == null) dragDownY = 0f
                        },
                        onDragCancel = {
                            dragDownY = 0f
                        },
                        onDragEnd = {
                            if (activeSheet == null && dragDownY > dismissThresholdPx) {
                                currentHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnBack()
                            } else {
                                dragDownY = 0f
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (activeSheet == null) {
                                if (dragAmount > 0f || dragDownY > 0f) {
                                    dragDownY = (dragDownY + dragAmount).coerceAtLeast(0f)
                                    change.consume()
                                } else if (dragAmount < -queueDragThresholdPx) {
                                    activeSheet = PlayerSheet.Queue
                                    change.consume()
                                }
                            }
                        }
                    )
                }
            }
    ) {
        val scrimBrush = remember {
            Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.55f),
                    Color.Black.copy(alpha = 0.85f)
                )
            )
        }

        val context = LocalContext.current
        val isLowDevice = LocalLowDeviceMode.current
        val isLowSpec = rememberIsLowSpec()
        val supportsRenderBlur = Build.VERSION.SDK_INT >= 31 && !isLowSpec
        val blurSourcePx = if (supportsRenderBlur) 160 else 24

        val artworkRequest = remember(context, state.artworkUri, blurSourcePx, supportsRenderBlur, isLowDevice) {
            ImageRequest.Builder(context)
                .data(state.artworkUri)
                // Background akan di-blur 36.dp; ukuran 160px jauh lebih ringan di GPU/RenderThread
                .size(blurSourcePx)
                .precision(coil.size.Precision.INEXACT)
                .allowHardware(true)
                .crossfade(if (supportsRenderBlur || isLowDevice) 0 else 400)
                .build()
        }

        val sheetDim = animateFloatAsState(
            targetValue = if (activeSheet != null && activeSheet != PlayerSheet.Info) 0.25f else 0f, // Info sheet already uses ModalBottomSheet scrim
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            label = "sheetDim"
        )

        val surfaceContainerHigh = MaterialTheme.colorScheme.surfaceContainerHigh
        val fallbackGradient = remember(surfaceContainerHigh) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.Black,
                    surfaceContainerHigh
                )
            )
        }

        // [A8] Solid gradient background to prevent transparency flashes during transitions
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(fallbackGradient)
        )

        AsyncImage(
            model = artworkRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (supportsRenderBlur)
                        Modifier.blur(36.dp, BlurredEdgeTreatment.Unbounded)
                    else Modifier
                )
                .drawWithCache {
                    onDrawWithContent {
                        drawContent()
                        drawRect(brush = scrimBrush)
                    }
                }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = sheetDim.value }
                .background(Color.Black)
        )

        if (shouldUseDualPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            ) {
                Box(modifier = Modifier.weight(0.4f).fillMaxHeight()) {
                    AnimatedContent(
                        targetState = isLyricsMode,
                        transitionSpec = {
                            if (isLowDevice) {
                                fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                            } else if (targetState) {
                                (slideInVertically(spring(stiffness = 500f)) { it / 3 } + fadeIn(tween(350))) togetherWith fadeOut(tween(250))
                            } else {
                                fadeIn(tween(350)) togetherWith (slideOutVertically(spring(stiffness = 500f)) { it / 3 } + fadeOut(tween(250)))
                            }
                        },
                        label = "playerModeTransition"
                    ) { lyricsActive ->
                        if (lyricsActive) {
                            FullscreenLyricsView(
                                state = state,
                                positionState = positionState,
                                onClose = { isLyricsMode = false },
                                onSeek = onSeek,
                                viewModel = viewModel,
                                displayMode = displayMode,
                                onTogglePlayback = onTogglePlayback,
                                onSkipNext = onSkipNext,
                                onSkipPrevious = onSkipPrevious,
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeat = onCycleRepeat
                            )
                        } else {
                            DefaultAlbumView(
                                state = state,
                                currentSong = currentSong,
                                isFavorite = isFavorite,
                                positionState = positionState,
                                onBack = onBack,
                                onToggleFavorite = onToggleFavorite,
                                onOpenInfo = { activeSheet = PlayerSheet.Info },
                                onEnterLyricsMode = { isLyricsMode = true },
                                displayMode = displayMode,
                                onCycleDisplayMode = { viewModel.cycleLyricDisplayMode() },
                                onSeek = onSeek,
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeat = onCycleRepeat,
                                onTogglePlayback = onTogglePlayback,
                                onSkipNext = onSkipNext,
                                onSkipPrevious = onSkipPrevious,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                                viewModel = viewModel
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.weight(0.6f).fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    QueueListContent(
                        entries = queueEntries,
                        currentIndex = state.currentQueueIndex,
                        onSelect = onSeekToQueueItem,
                        onMoveItem = onMoveQueueItem,
                        onRemoveItem = onRemoveQueueItem,
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(
                                WindowInsets.systemBars.only(
                                    WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End
                                )
                            )
                    )
                }
            }
        } else {
            AnimatedContent(
                targetState = isLyricsMode,
                transitionSpec = {
                    if (isLowDevice) {
                        fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                    } else if (targetState) {
                        (slideInVertically(spring(stiffness = 500f)) { it / 3 } + fadeIn(tween(350))) togetherWith fadeOut(tween(250))
                    } else {
                        fadeIn(tween(350)) togetherWith (slideOutVertically(spring(stiffness = 500f)) { it / 3 } + fadeOut(tween(250)))
                    }
                },
                label = "playerModeTransition"
            ) { lyricsActive ->
                if (lyricsActive) {
                    FullscreenLyricsView(
                        state = state,
                        positionState = positionState,
                        onClose = { isLyricsMode = false },
                        onSeek = onSeek,
                        viewModel = viewModel,
                        displayMode = displayMode,
                        onTogglePlayback = onTogglePlayback,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat
                    )
                } else {
                    DefaultAlbumView(
                        state = state,
                        currentSong = currentSong,
                        isFavorite = isFavorite,
                        positionState = positionState,
                        onBack = onBack,
                        onToggleFavorite = onToggleFavorite,
                        onOpenInfo = { activeSheet = PlayerSheet.Info },
                        onEnterLyricsMode = { isLyricsMode = true },
                        displayMode = displayMode,
                        onCycleDisplayMode = { viewModel.cycleLyricDisplayMode() },
                        onSeek = onSeek,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onTogglePlayback = onTogglePlayback,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    if (activeSheet != null && (!isLandscape || activeSheet != PlayerSheet.Queue)) {
        val screenHeight = configuration.screenHeightDp.dp
        val isInfoSheet = activeSheet == PlayerSheet.Info
        val isMaterialSheet = isInfoSheet || activeSheet == PlayerSheet.Queue
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = isInfoSheet)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            sheetState = sheetState,
            containerColor = Color.Transparent,
            dragHandle = null,
            scrimColor = if (isMaterialSheet) Color.Black.copy(alpha = 0.45f) else Color.Transparent,
            tonalElevation = 0.dp
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.88f),
                color = if (isMaterialSheet) MaterialTheme.colorScheme.surfaceContainerLow else Color.Black.copy(alpha = 0.45f),
                contentColor = if (isMaterialSheet) MaterialTheme.colorScheme.onSurface else Color.White,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .displayCutoutPadding()
                        .navigationBarsPadding()
                ) {
                    when (activeSheet) {
                        PlayerSheet.Queue -> QueueSheet(
                            entries = queueEntries,
                            currentIndex = state.currentQueueIndex,
                            onSelect = onSeekToQueueItem,
                            onMoveItem = onMoveQueueItem,
                            onRemoveItem = onRemoveQueueItem
                        )
                        PlayerSheet.Speed -> SpeedSheet(state.playbackSpeed, onSetPlaybackSpeed)
                        PlayerSheet.Info -> {
                            val song = currentSong
                            if (song != null) {
                                val telemetryState = viewModel.dspTelemetryFlow.collectAsStateWithLifecycle()
                                TechnicalInfoSheet(
                                    song = song,
                                    signalPath = state.signalPath,
                                    routeType = state.audioRoute.type,
                                    dspTelemetryState = telemetryState,
                                    onClose = { activeSheet = null }
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Tidak ada lagu yang sedang diputar.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        null -> {}
                    }
                }
            }
        }
    }
}
