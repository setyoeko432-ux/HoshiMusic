package com.naomi.hoshimusic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.playback.AudioPathStatus
import com.naomi.hoshimusic.playback.AudioSignalPathState
import com.naomi.hoshimusic.playback.dsp.DspTelemetry
import com.naomi.hoshimusic.playback.route.RouteType

@Composable
internal fun TechnicalInfoSheet(
    song: Song,
    signalPath: AudioSignalPathState,
    routeType: RouteType,
    dspTelemetryState: State<DspTelemetry?>,
    onClose: () -> Unit = {}
) {
    var showDiagnostics by remember { mutableStateOf(false) }

    val resolvedSampleRate = song.sampleRate?.takeIf { it > 0 } ?: signalPath.source.sampleRate
    val resolvedBitDepth = song.bitDepth?.takeIf { it > 0 } ?: signalPath.source.bitDepth
    val resolvedMime = song.mimeType.ifBlank { signalPath.source.mime }
    val resolvedChannels = song.channels?.takeIf { it > 0 } ?: signalPath.source.channels

    // Read only initialization & sampleRate here so per-frame totalFramesProcessed updates
    // do not recompose the entire sheet while diagnostics are collapsed.
    val dspInitialized by remember(dspTelemetryState) {
        derivedStateOf { dspTelemetryState.value?.nativeInitialized == true }
    }
    val dspSampleRate by remember(dspTelemetryState) {
        derivedStateOf { dspTelemetryState.value?.sampleRate ?: 0 }
    }

    val dspActiveAndReady = signalPath.status == AudioPathStatus.DSP_ACTIVE && dspInitialized
    val actualSampleRate = when {
        signalPath.actualSampleRate != null -> signalPath.actualSampleRate
        dspActiveAndReady -> dspSampleRate.takeIf { it > 0 }
        signalPath.status == AudioPathStatus.DSP_BYPASS && !signalPath.sink.isDownsamplingRequired ->
            resolvedSampleRate.takeIf { it > 0 }
        else -> null
    }
    val actualBitDepth = when {
        signalPath.actualBitDepth != null -> signalPath.actualBitDepth
        dspActiveAndReady -> 16
        signalPath.status == AudioPathStatus.DSP_BYPASS && !signalPath.sink.isDownsamplingRequired ->
            resolvedBitDepth.takeIf { it > 0 }
        else -> null
    }
    val actualFormatLabel = remember(actualBitDepth, actualSampleRate) {
        TechnicalInfoFormatters.formatResolution(
            bitDepth = actualBitDepth ?: 0,
            sampleRate = actualSampleRate ?: 0
        )
    }

    val scrollState = rememberScrollState()

    Column(modifier = Modifier.fillMaxWidth()) {
        // Non-overlapping drag handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp, 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jalur Sinyal Audio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Status antarmuka hardware dan pemrosesan DSP",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                FilledTonalIconButton(
                    onClick = onClose,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                }
            }

            AudioPathSummaryCard(
                path = signalPath,
                routeType = routeType,
                sourceMime = song.codec?.takeIf { it.isNotBlank() } ?: song.container?.takeIf { it.isNotBlank() } ?: resolvedMime,
                sourceBitDepth = resolvedBitDepth,
                sourceSampleRate = resolvedSampleRate,
                actualFormatLabel = actualFormatLabel
            )

            MasterSignalRoutingPipeline(
                song = song,
                path = signalPath,
                routeType = routeType,
                dspInitialized = dspInitialized,
                dspSampleRate = dspSampleRate,
                dspTelemetryState = dspTelemetryState,
                resolvedBitDepth = resolvedBitDepth,
                resolvedSampleRate = resolvedSampleRate,
                resolvedMime = resolvedMime,
                resolvedChannels = resolvedChannels,
                actualFormatLabel = actualFormatLabel,
                showDiagnostics = showDiagnostics
            )

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                FilledTonalButton(
                    onClick = { showDiagnostics = !showDiagnostics },
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Text(
                        text = if (showDiagnostics) "Sembunyikan diagnostik" else "Tampilkan diagnostik",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = if (showDiagnostics) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioPathSummaryCard(
    path: AudioSignalPathState,
    routeType: RouteType,
    sourceMime: String,
    sourceBitDepth: Int,
    sourceSampleRate: Int,
    actualFormatLabel: String
) {
    val statusLabel = when (path.status) {
        AudioPathStatus.DSP_ACTIVE -> "DSP Aktif"
        AudioPathStatus.DSP_ATTACHED -> "DSP Sedang Dimulai"
        AudioPathStatus.DSP_BYPASS -> "DSP Dilewati"
        AudioPathStatus.DSP_ERROR -> "DSP Tidak Tersedia"
        AudioPathStatus.UNKNOWN_FORMAT -> "Format Dideteksi"
    }

    val isDspActive = path.status == AudioPathStatus.DSP_ACTIVE
    val isDspError = path.status == AudioPathStatus.DSP_ERROR
    val pillContainer = when {
        isDspActive -> MaterialTheme.colorScheme.primaryContainer
        isDspError -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val pillContent = when {
        isDspActive -> MaterialTheme.colorScheme.onPrimaryContainer
        isDspError -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val dotColor = when {
        isDspActive -> MaterialTheme.colorScheme.primary
        isDspError -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val deviceName = remember(path.sink.deviceName, routeType) {
        TechnicalInfoFormatters.cleanDeviceName(path.sink.deviceName, routeType)
    }
    val routeLabel = remember(routeType) {
        TechnicalInfoFormatters.formatRouteType(routeType)
    }
    val sourceRes = remember(sourceBitDepth, sourceSampleRate) {
        TechnicalInfoFormatters.formatResolution(sourceBitDepth, sourceSampleRate)
    }
    val sourceCodecLabel = remember(sourceMime) {
        if (sourceMime.contains('/')) TechnicalInfoFormatters.formatMime(sourceMime) else sourceMime.uppercase()
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = pillContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = pillContent
                        )
                    }
                }
                Text(
                    text = routeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = deviceName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sumber",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$sourceCodecLabel • $sourceRes",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "menuju",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "Output Aktual",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = actualFormatLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MasterSignalRoutingPipeline(
    song: Song,
    path: AudioSignalPathState,
    routeType: RouteType,
    dspInitialized: Boolean,
    dspSampleRate: Int,
    dspTelemetryState: State<DspTelemetry?>,
    resolvedBitDepth: Int,
    resolvedSampleRate: Int,
    resolvedMime: String,
    resolvedChannels: Int,
    actualFormatLabel: String,
    showDiagnostics: Boolean
) {
    val isDspActive = path.status == AudioPathStatus.DSP_ACTIVE

    val bitrateLabel = remember(song.bitrate, song.durationMs, song.fileSize) {
        val bitrate = song.bitrate?.takeIf { it > 0 } ?: if (song.durationMs > 1000 && song.fileSize > 0) {
            ((song.fileSize * 8L) / (song.durationMs / 1000L)).toInt()
        } else 0
        TechnicalInfoFormatters.formatBitrate(bitrate)
    }
    val formatLabel = remember(song.codec, song.container, resolvedMime) {
        song.codec?.takeIf { it.isNotBlank() }?.uppercase()
            ?: song.container?.takeIf { it.isNotBlank() }?.uppercase()
            ?: TechnicalInfoFormatters.formatMime(resolvedMime)
    }
    val sourceResolutionLabel = remember(resolvedBitDepth, resolvedSampleRate) {
        TechnicalInfoFormatters.formatResolution(resolvedBitDepth, resolvedSampleRate)
    }
    val dspSampleRateLabel = remember(dspSampleRate) {
        TechnicalInfoFormatters.formatKhz(dspSampleRate)
    }
    val sinkDeviceName = remember(path.sink.deviceName, routeType) {
        TechnicalInfoFormatters.cleanDeviceName(path.sink.deviceName, routeType)
    }
    val sinkRouteLabel = remember(routeType) {
        TechnicalInfoFormatters.formatRouteType(routeType)
    }
    val sinkMaxRes = remember(path.sink.maxBitDepth, path.sink.maxSampleRate) {
        TechnicalInfoFormatters.formatResolution(path.sink.maxBitDepth, path.sink.maxSampleRate)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 1. SUMBER AUDIO
        PipelineStageCard(
            icon = Icons.Rounded.AudioFile,
            kicker = "Sumber Audio",
            title = song.displayName.ifBlank { song.title },
            isActive = true,
            isLast = false
        ) {
            ParserDetailRow("Format", formatLabel)
            ParserDetailRow("Resolusi", sourceResolutionLabel)
            ParserDetailRow("Bitrate", bitrateLabel)

            AnimatedVisibility(
                visible = showDiagnostics,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ParserDetailRow("MIME Type", resolvedMime.ifBlank { "Tidak diketahui" })
                    ParserDetailRow("Saluran", when { resolvedChannels == 1 -> "Mono (1 ch)"; resolvedChannels > 1 -> "$resolvedChannels ch"; else -> "Tidak diketahui" })
                    ParserDetailRow("Verifikasi", if (song.isFormatVerified) "Terverifikasi" else "Belum terverifikasi")
                }
            }
        }

        // 2. PEMROSESAN (DSP)
        PipelineStageCard(
            icon = Icons.Rounded.GraphicEq,
            kicker = "Pemrosesan",
            title = when (path.status) {
                AudioPathStatus.DSP_ACTIVE -> "DSP Hoshi • Aktif"
                AudioPathStatus.DSP_BYPASS -> "DSP Hoshi • Dilewati"
                AudioPathStatus.DSP_ATTACHED -> "DSP Hoshi • Sedang dimulai"
                AudioPathStatus.DSP_ERROR -> "DSP Hoshi • Gagal"
                AudioPathStatus.UNKNOWN_FORMAT -> "DSP Hoshi • Tidak tersedia"
            },
            isActive = isDspActive,
            isLast = false
        ) {
            if (isDspActive && dspInitialized) {
                ParserDetailRow("Sample rate", dspSampleRateLabel)
            } else if (path.status == AudioPathStatus.DSP_ATTACHED) {
                Text(
                    text = "Menunggu konfirmasi engine...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (path.status == AudioPathStatus.DSP_BYPASS) {
                Text(
                    text = "Sinyal diteruskan tanpa pemrosesan DSP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (path.btClarityActive) {
                ParserDetailRow("BT Clarity", "Aktif")
            }

            AnimatedVisibility(
                visible = showDiagnostics && isDspActive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                DspDiagnosticsDetails(dspTelemetryState = dspTelemetryState)
            }
        }

        // 3. KELUARAN
        PipelineStageCard(
            icon = Icons.Rounded.SurroundSound,
            kicker = "Keluaran",
            title = sinkDeviceName,
            isActive = true,
            isLast = true
        ) {
            ParserDetailRow("Koneksi", sinkRouteLabel)
            ParserDetailRow("Kemampuan maks", sinkMaxRes)
            ParserDetailRow("Output aktual", actualFormatLabel)

            val noConversion = path.status == AudioPathStatus.DSP_BYPASS &&
                routeType != RouteType.BLUETOOTH &&
                !path.sink.isDownsamplingRequired &&
                resolvedSampleRate > 0 &&
                resolvedSampleRate <= path.sink.maxSampleRate &&
                resolvedBitDepth > 0 &&
                resolvedBitDepth <= path.sink.maxBitDepth

            val (badgeIcon, badgeLabel, isPositive) = when {
                path.isBitPerfect -> Triple(Icons.Rounded.Verified, "Bit-perfect terverifikasi", true)
                noConversion -> Triple(Icons.Rounded.CheckCircle, "Tanpa konversi format", true)
                else -> Triple(Icons.Rounded.Info, "Status bit-perfect belum terverifikasi", false)
            }

            Spacer(Modifier.height(4.dp))
            Surface(
                shape = CircleShape,
                color = if (isPositive) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = if (isPositive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isPositive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = showDiagnostics,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Spacer(Modifier.height(4.dp))
                    ParserDetailRow("Sink Codec", path.sink.codec.ifBlank { "Tidak diketahui" })
                    ParserDetailRow("Downsampling", if (path.sink.isDownsamplingRequired) "Ya" else "Tidak")
                }
            }
        }
    }
}

@Composable
private fun DspDiagnosticsDetails(dspTelemetryState: State<DspTelemetry?>) {
    val tel = dspTelemetryState.value ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ParserDetailRow("Engine Init", if (tel.nativeInitialized) "Sukses" else "Menunggu")
        ParserDetailRow("Total Frames", tel.totalFramesProcessed.toString())
    }
}

@Composable
private fun PipelineStageCard(
    icon: ImageVector,
    kicker: String,
    title: String,
    isActive: Boolean,
    isLast: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    val railColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!isLast) {
                    Modifier.drawBehind {
                        val centerX = 16.dp.toPx()
                        val startY = 36.dp.toPx()
                        val endY = size.height - 4.dp.toPx()
                        if (endY > startY) {
                            drawLine(
                                color = railColor,
                                start = Offset(centerX, startY),
                                end = Offset(centerX, endY),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = kicker,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                content()
            }
        }
    }
}

@Composable
private fun ParserDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.44f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.56f)
        )
    }
}
