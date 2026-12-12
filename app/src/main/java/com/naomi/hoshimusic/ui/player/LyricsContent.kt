@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.naomi.hoshimusic.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naomi.hoshimusic.data.LyricDisplayMode
import com.naomi.hoshimusic.data.LyricLine
import com.naomi.hoshimusic.data.LyricToken
import com.naomi.hoshimusic.data.LyricsResult
import com.naomi.hoshimusic.data.lrc.*
import com.naomi.hoshimusic.ui.Artwork
import com.naomi.hoshimusic.ui.LocalLowDeviceMode
import com.naomi.hoshimusic.ui.PlaybackUiState
import com.naomi.hoshimusic.ui.PlaybackViewModel
import com.naomi.hoshimusic.ui.rememberSmoothPosition
import kotlinx.coroutines.flow.distinctUntilChanged

private val BRACKET_TAG_REGEX = Regex("\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?]")
private val ANGLE_TAG_REGEX = Regex("<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>")
private val MULTI_SPACE_REGEX = Regex("\\s+")

@OptIn(ExperimentalFoundationApi::class)
@androidx.media3.common.util.UnstableApi
@Composable
internal fun FullscreenLyricsView(
    state: PlaybackUiState,
    positionState: State<Long>,
    onClose: () -> Unit,
    onSeek: (Long) -> Unit,
    viewModel: PlaybackViewModel,
    displayMode: LyricDisplayMode,
    onTogglePlayback: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    isCompactForLandscape: Boolean = false
) {
    val listState = rememberLazyListState()
    var lastInteractionTime by remember { mutableLongStateOf(0L) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    val smoothPositionState = rememberSmoothPosition(
        realPositionState = positionState,
        isPlaying = state.isPlaying,
        playbackSpeed = state.playbackSpeed
    )

    val density = LocalDensity.current
    val activeLineOffsetPx = remember(density) {
        with(density) { 72.dp.roundToPx() }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling && !isProgrammaticScroll) {
                    lastInteractionTime = System.currentTimeMillis()
                }
            }
    }

    val presState by viewModel.presentationState.collectAsStateWithLifecycle()

    val isStatic = remember(state.lyrics) {
        isStaticLyrics(state.lyrics)
    }

    val activeIndex by remember(presState, state.lyrics.lines, isStatic) {
        derivedStateOf {
            val lines = state.lyrics.lines
            if (lines.isEmpty() || isStatic) return@derivedStateOf -1

            when (val s = presState) {
                is LyricPresentationState.Vocal -> s.lineIndex
                is LyricPresentationState.SectionLabel -> s.lineIndex
                is LyricPresentationState.Instrumental -> {
                    val nextIdx = s.previousLineIndex + 1
                    if (nextIdx < lines.size && lines[nextIdx].annotationType == LyricAnnotationType.EXPLICIT_INSTRUMENTAL) {
                        nextIdx
                    } else {
                        s.previousLineIndex
                    }
                }
                else -> -1
            }
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && (System.currentTimeMillis() - lastInteractionTime) > 3500L) {
            isProgrammaticScroll = true
            try {
                listState.animateScrollToItem(activeIndex, -activeLineOffsetPx)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    var swipeOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedSwipeOffsetY by animateFloatAsState(swipeOffsetY, spring(stiffness = 600f), label = "lyricsDismiss")
    val isShortScreen = LocalConfiguration.current.screenHeightDp < 600
    val dismissThresholdPx = remember(density) { with(density) { 80.dp.toPx() } }
    val currentOnClose by rememberUpdatedState(onClose)

    val nestedScrollConnection = remember(listState, dismissThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && swipeOffsetY > 0f && available.y < 0f) {
                    val consumedY = maxOf(available.y, -swipeOffsetY)
                    swipeOffsetY = (swipeOffsetY + consumedY).coerceAtLeast(0f)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && !listState.canScrollBackward) {
                    swipeOffsetY = (swipeOffsetY + available.y).coerceAtLeast(0f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (swipeOffsetY > dismissThresholdPx) {
                    currentOnClose()
                    swipeOffsetY = 0f
                    return available
                } else if (swipeOffsetY > 0f) {
                    swipeOffsetY = 0f
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (!isCompactForLandscape) {
                    Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                } else {
                    Modifier
                }
            )
            .graphicsLayer { translationY = animatedSwipeOffsetY }
            .nestedScroll(nestedScrollConnection)
    ) {
        if (!isCompactForLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose
                    )
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(state.artworkUri, 42.dp, cornerRadius = 8.dp)
                Spacer(Modifier.width(14.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                ) {
                    Text(state.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(state.artist, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = if (isCompactForLandscape) 12.dp else if (isShortScreen) 24.dp else 48.dp,
                bottom = if (isCompactForLandscape) 16.dp else if (isShortScreen) 24.dp else 48.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isShortScreen || isCompactForLandscape) 20.dp else 28.dp)
        ) {
            if (state.lyrics.lines.isEmpty()) {
                item(key = "empty_lyrics", contentType = "empty") {
                    Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Lirik tidak tersedia.", color = Color.White.copy(alpha = 0.4f))
                    }
                }
            } else {
                itemsIndexed(
                    items = state.lyrics.lines,
                    key = { index, line -> "${index}_${line.timestampMs}" },
                    contentType = { _, line ->
                        if (line.annotationType == LyricAnnotationType.EXPLICIT_INSTRUMENTAL) "instrumental" else "lyric_line"
                    }
                ) { index, line ->
                    val isActive = index == activeIndex

                    val alpha by animateFloatAsState(
                        targetValue = if (isActive || isStatic) 1f else 0.30f,
                        animationSpec = tween(durationMillis = 200, easing = LinearOutSlowInEasing),
                        label = "lAlpha"
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (isActive) 1.04f else 1f,
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 600f),
                        label = "lScale"
                    )
                    val offsetY by animateFloatAsState(
                        targetValue = when {
                            isStatic -> 0f
                            isActive -> 0f
                            activeIndex < 0 -> 0f
                            index > activeIndex -> 10f
                            else -> -10f
                        },
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f),
                        label = "lOffsetY"
                    )

                    val isInstrumental = line.annotationType == LyricAnnotationType.EXPLICIT_INSTRUMENTAL ||
                            (isActive && presState is LyricPresentationState.Instrumental && index == activeIndex)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                this.alpha = alpha
                                this.scaleX = scale
                                this.scaleY = scale
                                this.translationY = offsetY
                                this.transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .then(
                                if (!isStatic) Modifier.clickable { onSeek(line.timestampMs) } else Modifier
                            ),
                        horizontalAlignment = Alignment.Start
                    ) {
                        if (isInstrumental) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = "♪",
                                    fontSize = if (isActive) 24.sp else 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isActive) Color(0xFF64B5F6) else Color.White.copy(alpha = 0.35f)
                                )
                                Spacer(Modifier.width(14.dp))
                                InstrumentalBreakDots(
                                    isActive = isActive,
                                    color = if (isActive) Color(0xFF64B5F6) else Color.White.copy(alpha = 0.35f),
                                    dotSize = if (isActive) 6.dp else 5.dp
                                )
                            }
                        } else {
                            val originalText = remember(line) { line.originalLyricText() }

                            // Secondary Line Slot (Translation or Romanization) - ON TOP
                            val rawSecondary = when (displayMode) {
                                LyricDisplayMode.TRANSLATED -> line.translation?.trim()
                                LyricDisplayMode.ROMANIZED -> line.resolvedRomanizedText()
                                else -> null
                            }
                            val secondaryText = remember(rawSecondary) { sanitizeLyricText(rawSecondary) }

                            if (isActive && displayMode == LyricDisplayMode.ROMANIZED && line.tokens.isNotEmpty() && (!secondaryText.isNullOrBlank() || line.tokens.any { it.romanized != null })) {
                                KaraokeSecondaryLyricText(
                                    line = line,
                                    smoothPositionState = smoothPositionState,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            } else if (!secondaryText.isNullOrBlank()) {
                                Text(
                                    text = secondaryText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isActive) Color(0xFF64B5F6) else Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }

                            if (isActive && line.tokens.isNotEmpty()) {
                                // Lirik utama selalu memakai teks asli (mis. JP); animasi romanisasi berjalan di teks biru sekunder.
                                KaraokeLyricLineText(
                                    line = line,
                                    smoothPositionState = smoothPositionState,
                                    displayMode = LyricDisplayMode.ORIGINAL
                                )
                            } else {
                                Text(
                                    text = originalText,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = if (isActive) 22.sp else 19.sp,
                                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold
                                    ),
                                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.35f),
                                    textAlign = TextAlign.Start,
                                    lineHeight = 28.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isCompactForLandscape) {
            SeekSection(
                viewModel = viewModel,
                isPlaying = state.isPlaying,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode,
                onSeek = onSeek,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onTogglePlayback = onTogglePlayback,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious
            )

            Spacer(Modifier.height(if (isShortScreen) 12.dp else 24.dp))
        }
    }
}

private data class KaraokeSegment(
    val startIndex: Int,
    val endIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val useLineTokenProgress: Boolean = false
)

private data class KaraokeSweepModel(
    val text: String,
    val segments: List<KaraokeSegment>
)

private fun buildKaraokeSweepModel(
    line: LyricLine,
    displayMode: LyricDisplayMode
): KaraokeSweepModel {
    if (displayMode == LyricDisplayMode.ROMANIZED) {
        if (line.tokens.any { it.romanized != null || it.isMorphemeInterior }) {
            var pendingMorphemeStartMs: Long? = null
            val sb = StringBuilder()
            val segments = ArrayList<KaraokeSegment>(line.tokens.size)
            line.tokens.forEachIndexed { index, token ->
                val piece = token.romanized ?: if (token.isMorphemeInterior) null else token.text
                if (piece == null) {
                    if (pendingMorphemeStartMs == null) {
                        pendingMorphemeStartMs = token.timestampMs
                    }
                    return@forEachIndexed
                }

                val startMs = pendingMorphemeStartMs ?: token.timestampMs
                pendingMorphemeStartMs = null
                val endMs = resolveTokenEndMs(line.tokens, index, line.vocalEndMs).coerceAtLeast(startMs + 1L)
                val startIdx = sb.length
                sb.append(piece)
                val endIdx = sb.length
                if (endIdx > startIdx) {
                    segments.add(KaraokeSegment(startIdx, endIdx, startMs, endMs))
                }
                if (index < line.tokens.lastIndex && !token.isMorphemeInterior) {
                    sb.append(' ')
                }
            }
            if (sb.isNotBlank()) {
                return KaraokeSweepModel(sb.toString(), segments)
            }
        }

        val romanized = line.resolvedRomanizedText()
        if (!romanized.isNullOrBlank()) {
            return if (line.tokens.isNotEmpty()) {
                KaraokeSweepModel(
                    text = romanized,
                    segments = listOf(KaraokeSegment(0, romanized.length, 0L, 0L, useLineTokenProgress = true))
                )
            } else {
                KaraokeSweepModel(romanized, emptyList())
            }
        }
    }

    if (line.tokens.isNotEmpty()) {
        val sb = StringBuilder()
        val segments = ArrayList<KaraokeSegment>(line.tokens.size)
        line.tokens.forEachIndexed { index, token ->
            val startMs = token.timestampMs
            val endMs = resolveTokenEndMs(line.tokens, index, line.vocalEndMs)
            val startIdx = sb.length
            sb.append(token.text)
            val endIdx = sb.length
            if (endIdx > startIdx) {
                segments.add(KaraokeSegment(startIdx, endIdx, startMs, endMs))
            }
        }
        return KaraokeSweepModel(sb.toString(), segments)
    }

    return KaraokeSweepModel(line.originalLyricText(), emptyList())
}

private fun Modifier.karaokeSweepOverlay(
    model: KaraokeSweepModel,
    line: LyricLine,
    smoothPositionState: State<Long>,
    activeColor: Color,
    textLayoutProvider: () -> TextLayoutResult?
): Modifier = drawWithContent {
    drawContent()
    val layout = textLayoutProvider() ?: return@drawWithContent
    if (model.segments.isEmpty()) return@drawWithContent

    val posMs = smoothPositionState.value
    val lineCount = layout.lineCount
    for (lineIdx in 0 until lineCount) {
        val lineStart = layout.getLineStart(lineIdx)
        val lineEnd = layout.getLineEnd(lineIdx, visibleEnd = true)
        if (lineEnd <= lineStart) continue
        val lineTop = layout.getLineTop(lineIdx)
        val lineBottom = layout.getLineBottom(lineIdx)

        for (segIdx in model.segments.indices) {
            val seg = model.segments[segIdx]
            val overlapStart = maxOf(seg.startIndex, lineStart)
            val overlapEnd = minOf(seg.endIndex, lineEnd)
            if (overlapStart >= overlapEnd) continue

            val progress = if (seg.useLineTokenProgress) {
                computeLineProgressFromTokens(line.tokens, posMs, line.vocalEndMs)
            } else {
                tokenSweepProgress(posMs, seg.startMs, seg.endMs)
            }
            if (progress <= 0f) continue

            val startX = layout.getHorizontalPosition(overlapStart, usePrimaryDirection = true)
            val endX = if (overlapEnd < lineEnd) {
                layout.getHorizontalPosition(overlapEnd, usePrimaryDirection = true)
            } else {
                layout.getLineRight(lineIdx)
            }
            val leftX = minOf(startX, endX)
            val rightX = maxOf(startX, endX)
            val segLen = (seg.endIndex - seg.startIndex).coerceAtLeast(1)
            val sweepCharPos = seg.startIndex + progress * segLen
            val localProgress = ((sweepCharPos - overlapStart) / (overlapEnd - overlapStart).toFloat()).coerceIn(0f, 1f)
            if (localProgress <= 0f) continue

            val sweepRight = if (startX <= endX) {
                leftX + (rightX - leftX) * localProgress
            } else {
                rightX - (rightX - leftX) * localProgress
            }
            val clipLeft = if (startX <= endX) leftX else sweepRight
            val clipRight = if (startX <= endX) sweepRight else rightX

            if (clipRight > clipLeft) {
                clipRect(left = clipLeft, top = lineTop, right = clipRight, bottom = lineBottom) {
                    layout.multiParagraph.paint(drawContext.canvas, color = activeColor)
                }
            }
        }
    }
}

@Composable
private fun KaraokeLyricLineText(
    line: LyricLine,
    smoothPositionState: State<Long>,
    displayMode: LyricDisplayMode
) {
    val activationAnim = remember(line.timestampMs) { Animatable(0f) }
    LaunchedEffect(line.timestampMs) {
        activationAnim.snapTo(0f)
        activationAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        )
    }

    val activeColor = Color.White
    val inactiveColor = remember { Color.White.copy(alpha = 0.45f) }
    val model = remember(line, displayMode) { buildKaraokeSweepModel(line, displayMode) }
    var textLayoutResult by remember(model) { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = model.text,
        color = if (model.segments.isEmpty()) activeColor else inactiveColor,
        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
        textAlign = TextAlign.Start,
        lineHeight = 30.sp,
        onTextLayout = { textLayoutResult = it },
        modifier = Modifier
            .graphicsLayer {
                val t = activationAnim.value
                alpha = 0.85f + 0.15f * t
                val s = 0.985f + 0.015f * t
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .karaokeSweepOverlay(
                model = model,
                line = line,
                smoothPositionState = smoothPositionState,
                activeColor = activeColor,
                textLayoutProvider = { textLayoutResult }
            )
    )
}

@Composable
private fun KaraokeSecondaryLyricText(
    line: LyricLine,
    smoothPositionState: State<Long>,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start
) {
    val secondaryActiveColor = remember { Color(0xFF64B5F6) }
    val secondaryInactiveColor = remember { Color(0xFF64B5F6).copy(alpha = 0.42f) }
    val model = remember(line) { buildKaraokeSweepModel(line, LyricDisplayMode.ROMANIZED) }
    var textLayoutResult by remember(model) { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = model.text,
        color = if (model.segments.isEmpty()) secondaryActiveColor else secondaryInactiveColor,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        textAlign = textAlign,
        onTextLayout = { textLayoutResult = it },
        modifier = modifier.karaokeSweepOverlay(
            model = model,
            line = line,
            smoothPositionState = smoothPositionState,
            activeColor = secondaryActiveColor,
            textLayoutProvider = { textLayoutResult }
        )
    )
}

@Composable
private fun KaraokePreviewText(
    line: LyricLine,
    smoothPositionState: State<Long>,
    displayMode: LyricDisplayMode
) {
    val activationAnim = remember(line.timestampMs) { Animatable(0f) }
    LaunchedEffect(line.timestampMs) {
        activationAnim.snapTo(0f)
        activationAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        )
    }

    val activeColor = Color.White
    val inactiveColor = remember { Color.White.copy(alpha = 0.5f) }
    val model = remember(line, displayMode) { buildKaraokeSweepModel(line, displayMode) }
    var textLayoutResult by remember(model) { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = model.text,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Bold,
        color = if (model.segments.isEmpty()) activeColor else inactiveColor,
        onTextLayout = { textLayoutResult = it },
        modifier = Modifier
            .graphicsLayer {
                val t = activationAnim.value
                alpha = 0.85f + 0.15f * t
                val s = 0.98f + 0.02f * t
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin.Center
            }
            .karaokeSweepOverlay(
                model = model,
                line = line,
                smoothPositionState = smoothPositionState,
                activeColor = activeColor,
                textLayoutProvider = { textLayoutResult }
            )
    )
}

@Composable
@androidx.media3.common.util.UnstableApi
internal fun LyricsPreviewSection(
    lyrics: LyricsResult,
    positionState: State<Long>,
    displayMode: LyricDisplayMode,
    isPlaying: Boolean,
    playbackSpeed: Float,
    viewModel: PlaybackViewModel,
    onCycleDisplayMode: () -> Unit = {},
    onEnterLyricsMode: () -> Unit
) {
    val presState by viewModel.presentationState.collectAsStateWithLifecycle()

    val smoothPositionState = rememberSmoothPosition(
        realPositionState = positionState,
        isPlaying = isPlaying,
        playbackSpeed = playbackSpeed
    )

    val isStatic = remember(lyrics) {
        isStaticLyrics(lyrics)
    }

    val currentLyrics by remember(presState, lyrics.lines, isStatic) {
        derivedStateOf {
            val lines = lyrics.lines
            if (lines.isEmpty() || isStatic) return@derivedStateOf emptyList()

            when (val s = presState) {
                is LyricPresentationState.Vocal -> {
                    if (s.lineIndex >= 0 && s.lineIndex < lines.size) listOf(lines[s.lineIndex])
                    else emptyList()
                }
                is LyricPresentationState.SectionLabel -> {
                    if (s.lineIndex >= 0 && s.lineIndex < lines.size) listOf(lines[s.lineIndex])
                    else emptyList()
                }
                is LyricPresentationState.Instrumental -> {
                    listOf(LyricLine(timestampMs = s.startMs, text = "♪", annotationType = LyricAnnotationType.EXPLICIT_INSTRUMENTAL))
                }
                else -> emptyList()
            }
        }
    }

    val haptic = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { },
                onDoubleClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCycleDisplayMode()
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onEnterLyricsMode()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = currentLyrics to displayMode,
            transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(400)) },
            label = "lyricSeamlessModeSwitch"
        ) { (lyr, mode) ->
            if (lyr.isNotEmpty()) {
                val line = lyr.first()
                if (line.annotationType == LyricAnnotationType.EXPLICIT_INSTRUMENTAL) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "♪",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF64B5F6)
                        )
                        Spacer(Modifier.width(12.dp))
                        InstrumentalBreakDots(
                            isActive = true,
                            color = Color(0xFF64B5F6),
                            dotSize = 5.dp
                        )
                    }
                } else {
                    val rawSecondary = when (mode) {
                        LyricDisplayMode.TRANSLATED -> line.translation?.trim()
                        else -> null
                    }
                    val secondaryText = remember(rawSecondary) { sanitizeLyricText(rawSecondary) }

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (!secondaryText.isNullOrBlank()) {
                            // Enhancement exists (Translation): show translation
                            Text(
                                text = secondaryText,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        } else {
                            if (mode == LyricDisplayMode.ROMANIZED &&
                                (!line.resolvedRomanizedText().isNullOrBlank() || line.tokens.any { it.romanized != null })
                            ) {
                                KaraokeSecondaryLyricText(
                                    line = line,
                                    smoothPositionState = smoothPositionState,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }
                            // Lirik utama tetap memakai teks asli (JP)
                            KaraokePreviewText(
                                line = line,
                                smoothPositionState = smoothPositionState,
                                displayMode = LyricDisplayMode.ORIGINAL
                            )
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(48.dp))
            }
        }
    }
}

private const val DEFAULT_TOKEN_DURATION_MS = 450L

private fun resolveTokenEndMs(
    tokens: List<LyricToken>,
    index: Int,
    lineVocalEndMs: Long
): Long {
    val startMs = tokens[index].timestampMs
    val explicitEnd = tokens[index].endMs
    if (explicitEnd > startMs) return explicitEnd
    for (nextIdx in (index + 1) until tokens.size) {
        val nextTs = tokens[nextIdx].timestampMs
        if (nextTs > startMs) return nextTs
    }
    if (lineVocalEndMs > startMs) return lineVocalEndMs
    return startMs + DEFAULT_TOKEN_DURATION_MS
}

private fun tokenSweepProgress(
    currentPositionMs: Long,
    startMs: Long,
    endMs: Long
): Float {
    if (currentPositionMs <= startMs) return 0f
    if (currentPositionMs >= endMs) return 1f
    val duration = (endMs - startMs).coerceAtLeast(1L)
    return ((currentPositionMs - startMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
}

private fun computeLineProgressFromTokens(
    tokens: List<LyricToken>,
    currentPositionMs: Long,
    lineVocalEndMs: Long
): Float {
    if (tokens.isEmpty()) return 0f
    var sumProgress = 0f
    for (i in tokens.indices) {
        val startMs = tokens[i].timestampMs
        val endMs = resolveTokenEndMs(tokens, i, lineVocalEndMs)
        sumProgress += tokenSweepProgress(currentPositionMs, startMs, endMs)
    }
    return (sumProgress / tokens.size.toFloat()).coerceIn(0f, 1f)
}

private fun AnnotatedString.Builder.appendWithSmoothSweep(
    text: String,
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    trailingSpace: Boolean = false
) {
    if (progress <= 0f) {
        withStyle(SpanStyle(color = inactiveColor)) {
            append(text)
            if (trailingSpace) append(' ')
        }
        return
    }
    if (progress >= 1f) {
        withStyle(SpanStyle(color = activeColor)) {
            append(text)
            if (trailingSpace) append(' ')
        }
        return
    }

    val len = text.length
    if (len == 0) {
        if (trailingSpace) {
            withStyle(SpanStyle(color = inactiveColor)) {
                append(' ')
            }
        }
        return
    }
    if (len == 1) {
        val blended = lerp(inactiveColor, activeColor, progress)
        withStyle(SpanStyle(color = blended)) {
            append(text)
        }
        if (trailingSpace) {
            withStyle(SpanStyle(color = inactiveColor)) {
                append(' ')
            }
        }
        return
    }

    val sweepPos = progress * len
    var activeEnd = 0
    while (activeEnd < len && (sweepPos - activeEnd) >= 1f) {
        val step = if (Character.isHighSurrogate(text[activeEnd]) && activeEnd + 1 < len) 2 else 1
        activeEnd += step
    }
    var i = 0
    if (activeEnd > 0) {
        withStyle(SpanStyle(color = activeColor)) {
            append(text, 0, activeEnd)
        }
        i = activeEnd
    }

    while (i < len) {
        val step = if (Character.isHighSurrogate(text[i]) && i + 1 < len) 2 else 1
        val charProgress = (sweepPos - i).coerceIn(0f, 1f)
        if (charProgress <= 0f) break
        val color = if (charProgress >= 1f) activeColor else lerp(inactiveColor, activeColor, charProgress)
        withStyle(SpanStyle(color = color)) {
            append(text, i, i + step)
        }
        i += step
    }

    if (i < len || trailingSpace) {
        withStyle(SpanStyle(color = inactiveColor)) {
            if (i < len) {
                append(text, i, len)
            }
            if (trailingSpace) {
                append(' ')
            }
        }
    }
}

internal fun buildLyricAnnotatedString(
    line: LyricLine,
    currentPositionMs: Long,
    activeColor: Color,
    inactiveColor: Color,
    displayMode: LyricDisplayMode
): AnnotatedString {
    if (displayMode == LyricDisplayMode.ROMANIZED) {
        // Jalur 1: karaoke akurat, timestamp diwarisi dari token asli.
        if (line.tokens.any { it.romanized != null || it.isMorphemeInterior }) {
            var pendingMorphemeStartMs: Long? = null
            val built = buildAnnotatedString {
                line.tokens.forEachIndexed { index, token ->
                    val piece = token.romanized ?: if (token.isMorphemeInterior) null else token.text
                    if (piece == null) {
                        if (pendingMorphemeStartMs == null) {
                            pendingMorphemeStartMs = token.timestampMs
                        }
                        return@forEachIndexed
                    }

                    val startMs = pendingMorphemeStartMs ?: token.timestampMs
                    pendingMorphemeStartMs = null
                    val endMs = resolveTokenEndMs(line.tokens, index, line.vocalEndMs).coerceAtLeast(startMs + 1L)
                    val progress = tokenSweepProgress(currentPositionMs, startMs, endMs)
                    val trailingSpace = index < line.tokens.lastIndex && !token.isMorphemeInterior

                    appendWithSmoothSweep(
                        text = piece,
                        progress = progress,
                        activeColor = activeColor,
                        inactiveColor = inactiveColor,
                        trailingSpace = trailingSpace
                    )
                }
            }
            if (built.isNotBlank()) return built
        }

        // Jalur 2: fallback baris utuh (LRC biasa atau format "asli|romaji").
        // Jika token timestamps tersedia, tetap jalankan sweep karaoke halus pada teks romaji.
        val romanized = line.resolvedRomanizedText()
        if (!romanized.isNullOrBlank()) {
            if (line.tokens.isNotEmpty()) {
                val lineProgress = computeLineProgressFromTokens(
                    tokens = line.tokens,
                    currentPositionMs = currentPositionMs,
                    lineVocalEndMs = line.vocalEndMs
                )
                return buildAnnotatedString {
                    appendWithSmoothSweep(
                        text = romanized,
                        progress = lineProgress,
                        activeColor = activeColor,
                        inactiveColor = inactiveColor
                    )
                }
            }
            return AnnotatedString(romanized)
        }
    }

    if (line.tokens.isNotEmpty()) {
        return buildAnnotatedString {
            line.tokens.forEachIndexed { index, token ->
                val startMs = token.timestampMs
                val endMs = resolveTokenEndMs(line.tokens, index, line.vocalEndMs)
                val progress = tokenSweepProgress(currentPositionMs, startMs, endMs)
                appendWithSmoothSweep(
                    text = token.text,
                    progress = progress,
                    activeColor = activeColor,
                    inactiveColor = inactiveColor
                )
            }
        }
    }

    return AnnotatedString(line.originalLyricText())
}

@Composable
internal fun InstrumentalBreakDots(
    isActive: Boolean,
    color: Color,
    dotSize: androidx.compose.ui.unit.Dp = 6.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "instrumentalDots")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(3) { index ->
            val alphaState = if (isActive) {
                infiniteTransition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(600, delayMillis = index * 200, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "dotAlpha"
                )
            } else {
                null
            }
            Box(
                Modifier
                    .size(dotSize)
                    .graphicsLayer { alpha = alphaState?.value ?: 0.35f }
                    .background(color, CircleShape)
            )
        }
    }
}

internal fun LyricLine.originalLyricText(): String {
    val cleanText = text.trim()
    return cleanText.substringBefore("|").trim()
}

internal fun LyricLine.resolvedRomanizedText(): String? {
    val explicitRomanized = romanizedText?.trim()
    if (!explicitRomanized.isNullOrBlank()) return explicitRomanized

    return if (text.contains("|")) {
        text.substringAfter("|").trim().takeIf { it.isNotBlank() }
    } else {
        null
    }
}

/**
 * [V16]: Membersihkan teks lirik dari tag bocor ([...], <...>) dan simbol formatting (" , ').
 */
internal fun isStaticLyrics(lyrics: LyricsResult): Boolean {
    val lines = lyrics.lines
    if (lines.isEmpty()) return false
    if (lines.any { it.tokens.isNotEmpty() }) return false
    if (lyrics.sourceName?.contains("Static", ignoreCase = true) == true) return true
    return lines.size > 1 && lines.indices.all { i -> lines[i].timestampMs == i.toLong() }
}

internal fun sanitizeLyricText(text: String?): String? {
    if (text.isNullOrBlank()) return null
    return text
        .replace(BRACKET_TAG_REGEX, "") // Strip [00:00.00]
        .replace(ANGLE_TAG_REGEX, "")   // Strip <00:00.00>
        
        .replace(MULTI_SPACE_REGEX, " ") // Clean double spaces
        .trim()
}
