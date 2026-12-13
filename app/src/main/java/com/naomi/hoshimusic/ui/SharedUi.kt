package com.naomi.hoshimusic.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalLowDeviceMode = staticCompositionLocalOf { false }

@Volatile
private var cachedIsLowSpec: Boolean? = null

@Composable
internal fun rememberIsLowSpec(): Boolean {
    val context = LocalContext.current
    val isHardwareLowSpec by produceState(initialValue = cachedIsLowSpec ?: true, context) {
        val existing = cachedIsLowSpec
        if (existing != null) {
            value = existing
            return@produceState
        }
        val computed = withContext(Dispatchers.Default) {
            cachedIsLowSpec ?: run {
                val activityManager = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val low = if (activityManager != null) {
                    val memoryInfo = ActivityManager.MemoryInfo()
                    activityManager.getMemoryInfo(memoryInfo)
                    activityManager.isLowRamDevice || memoryInfo.totalMem < 4L * 1024L * 1024L * 1024L
                } else {
                    false
                }
                cachedIsLowSpec = low
                low
            }
        }
        value = computed
    }
    return LocalLowDeviceMode.current || isHardwareLowSpec
}

@Composable
fun Artwork(
    model: Any?,
    size: Dp,
    cornerRadius: Dp,
    fallbackIcon: ImageVector = Icons.Rounded.MusicNote,
    modifier: Modifier = Modifier,
    highQuality: Boolean = false,
    thumbnailModel: Any? = null,
) {
    val context = LocalContext.current

    Box(
        modifier = modifier
            .size(size)
            .clip(remember(cornerRadius) { RoundedCornerShape(cornerRadius) })
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            fallbackIcon,
            contentDescription = null,
            modifier = Modifier.size(size * 0.4f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (model != null) {
            val density = LocalDensity.current
            val sizePx = with(density) { size.roundToPx() }
            val request = remember(context, model, sizePx, highQuality, thumbnailModel) {
                ImageRequest.Builder(context)
                    .data(model)
                    .size(if (highQuality) coil.size.Size.ORIGINAL else coil.size.Size(sizePx, sizePx))
                    .precision(coil.size.Precision.INEXACT)
                    .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                    .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                    .crossfade(if (highQuality) 250 else 0)
                    .apply {
                        if (thumbnailModel != null) {
                            placeholderMemoryCacheKey(thumbnailModel.toString())
                        }
                    }
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun Artwork(
    model: Any?,
    cornerRadius: Dp,
    fallbackIcon: ImageVector = Icons.Rounded.MusicNote,
    modifier: Modifier = Modifier,
    highQuality: Boolean = false,
    thumbnailModel: Any? = null,
) {
    val context = LocalContext.current

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clip(remember(cornerRadius) { RoundedCornerShape(cornerRadius) })
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val iconSize = if (maxWidth.value.isFinite()) (maxWidth * 0.4f).coerceIn(20.dp, 64.dp) else 36.dp
        Icon(
            fallbackIcon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (model != null) {
            val density = LocalDensity.current
            val sizePx = if (maxWidth.value.isFinite()) with(density) { maxWidth.roundToPx().coerceAtLeast(1) } else null
            val request = remember(context, model, sizePx, highQuality, thumbnailModel) {
                ImageRequest.Builder(context)
                    .data(model)
                    .size(if (highQuality || sizePx == null) coil.size.Size.ORIGINAL else coil.size.Size(sizePx, sizePx))
                    .precision(coil.size.Precision.INEXACT)
                    .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                    .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                    .crossfade(if (highQuality) 250 else 0)
                    .apply {
                        if (thumbnailModel != null) {
                            placeholderMemoryCacheKey(thumbnailModel.toString())
                        }
                    }
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(80.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ErrorBanner(message: String, onRetry: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.error,
        contentColor = MaterialTheme.colorScheme.onError,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onError)
            TextButton(onClick = onRetry) { Text("COBA LAGI", color = MaterialTheme.colorScheme.onError, fontWeight = FontWeight.Black) }
        }
    }
}

@Composable
internal fun PermissionScreen(onRequestPermission: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(visible = visible, enter = fadeIn() + scaleIn(initialScale = 0.92f, animationSpec = spring())) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                    Spacer(Modifier.height(32.dp))
                    Text("Hoshi Music", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Aplikasi membutuhkan akses ke penyimpanan lokal untuk menemukan musik Anda.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        lineHeight = 24.sp,
                    )
                    Spacer(Modifier.height(32.dp))
                    Button(
                        onClick = onRequestPermission,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                    ) { Text("BERIKAN AKSES", fontWeight = FontWeight.Black) }
                }
            }
        }
    }
}

@Composable
fun rememberSmoothPosition(
    realPosition: Long,
    isPlaying: Boolean,
    playbackSpeed: Float = 1f
): State<Long> {
    val smoothPosition = remember { mutableLongStateOf(realPosition) }
    
    // Sync with real position on heartbeat and on play/pause transitions (prevents pause overshoot)
    LaunchedEffect(realPosition, isPlaying) {
        smoothPosition.longValue = realPosition
    }

    if (isPlaying) {
        LaunchedEffect(playbackSpeed) {
            var remainder = 0.0
            var lastFrameTime = withFrameMillis { it }
            while (true) {
                withFrameMillis { frameTime ->
                    val diff = (frameTime - lastFrameTime).coerceAtLeast(0L)
                    lastFrameTime = frameTime
                    val exactDelta = diff * playbackSpeed.toDouble() + remainder
                    val wholeDelta = exactDelta.toLong()
                    remainder = exactDelta - wholeDelta
                    smoothPosition.longValue += wholeDelta
                }
            }
        }
    }

    return smoothPosition
}

/**
 * Varian yang menerima [State] sumber dan membacanya di dalam coroutine,
 * bukan saat komposisi.
 *
 * Varian yang menerima nilai `realPosition: Long` memaksa pemanggil menulis
 * `positionState.value` di body composable. Position flow berdetak tiap 100 ms, jadi setiap detakan
 * membatalkan seluruh subtree yang memakainya — LazyColumn, scroll effect,
 * derivedState, pager — walau animasinya sendiri berbasis frame. Di sini
 * pembacaan dipindah ke dalam snapshotFlow sehingga hanya state posisi ini
 * yang berubah, sesuai irama frame.
 */
@Composable
fun rememberSmoothPosition(
    realPositionState: State<Long>,
    isPlaying: Boolean,
    playbackSpeed: Float = 1f
): State<Long> {
    val smoothPosition = remember { mutableLongStateOf(realPositionState.value) }

    LaunchedEffect(realPositionState, isPlaying) {
        smoothPosition.longValue = realPositionState.value
        snapshotFlow { realPositionState.value }
            .collect { newPos ->
                if (!isPlaying || kotlin.math.abs(newPos - smoothPosition.longValue) > 150L) {
                    smoothPosition.longValue = newPos
                }
            }
    }

    if (isPlaying) {
        LaunchedEffect(playbackSpeed) {
            var remainder = 0.0
            var lastFrameTime = withFrameMillis { it }
            while (true) {
                withFrameMillis { frameTime ->
                    val diff = (frameTime - lastFrameTime).coerceAtLeast(0L)
                    lastFrameTime = frameTime
                    val exactDelta = diff * playbackSpeed.toDouble() + remainder
                    val wholeDelta = exactDelta.toLong()
                    remainder = exactDelta - wholeDelta
                    smoothPosition.longValue += wholeDelta
                }
            }
        }
    }

    return smoothPosition
}

@Composable
internal fun MosaicPlaylistArtwork(
    artworks: List<String?>,
    size: androidx.compose.ui.unit.Dp,
    cornerRadius: androidx.compose.ui.unit.Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val distinct = remember(artworks) { artworks.filterNotNull().take(4) }
    val shape = remember(cornerRadius) { androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius) }
    androidx.compose.material3.Surface(
        shape = shape,
        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.size(size)
    ) {
        when {
            distinct.size >= 4 -> {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
                    androidx.compose.foundation.layout.Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
                        Artwork(distinct[0], size / 2, 0.dp, modifier = Modifier.weight(1f).fillMaxHeight())
                        Artwork(distinct[1], size / 2, 0.dp, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    androidx.compose.foundation.layout.Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
                        Artwork(distinct[2], size / 2, 0.dp, modifier = Modifier.weight(1f).fillMaxHeight())
                        Artwork(distinct[3], size / 2, 0.dp, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            distinct.isNotEmpty() -> Artwork(distinct.first(), size, cornerRadius, modifier = Modifier.fillMaxSize())
            else -> androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size((size * 0.42f).coerceIn(20.dp, 40.dp))
                )
            }
        }
    }
}
