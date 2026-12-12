package com.naomi.hoshimusic.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.theme.rememberHeroPalette
import com.naomi.hoshimusic.util.QualityResolver

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RhythmHeroCard(
    song: Song,
    onPlayClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = rememberHeroPalette(artworkUri = song.artworkUri)
    val yearAdded = remember(song.dateAddedMs) {
        QualityResolver.formatYearAdded(song.dateAddedMs / 1000L)
    }
    val quality = remember(song) {
        QualityResolver.resolve(song)
    }

    val configuration = LocalConfiguration.current
    val screenHeightDp = configuration.screenHeightDp
    val screenWidthDp = configuration.screenWidthDp
    val minHeroHeight = when {
        screenHeightDp < 600 -> 220.dp
        screenWidthDp < 360 -> 250.dp
        else -> 290.dp
    }

    val heroShape = remember { RoundedCornerShape(28.dp) }
    val backgroundColor = MaterialTheme.colorScheme.background

    // Smooth fade to background for a seamless look
    val bottomGradient = remember(backgroundColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to Color.Transparent,
                0.40f to Color.Transparent,
                0.76f to backgroundColor.copy(alpha = 0.62f),
                1.00f to backgroundColor
            )
        )
    }

    val context = LocalContext.current
    val heroArtworkRequest = remember(context, song.artworkUri) {
        ImageRequest.Builder(context)
            .data(song.artworkUri)
            .size(640)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .build()
    }

    Card(
        shape = heroShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeroHeight)
        ) {
            // 1) Artwork - matches card bounds even when fontScale expands content
            AsyncImage(
                model = heroArtworkRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )

            // 2) Bottom gradient overlay
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(bottomGradient)
            )

            // 3) Foreground content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, end = 20.dp, top = 48.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = Color.White.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(16.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onPlayClick,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.accentColor,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 42.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Mainkan",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Metadata Badges
                    SongMetadataBadges(
                        yearAdded = yearAdded,
                        quality = quality
                    )
                }
            }
        }
    }
}
