@file:androidx.media3.common.util.UnstableApi

package com.naomi.hoshimusic.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naomi.hoshimusic.data.*
import com.naomi.hoshimusic.playback.dsp.CustomDspPreset
import com.naomi.hoshimusic.playback.dsp.DspPresets
import com.naomi.hoshimusic.ui.PlaybackViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private data class CarSettingsSlice(
    val dspEnabled: Boolean = false,
    val dspPresetId: String = "reference",
    val customDspPresets: List<CustomDspPreset> = emptyList(),
    val btGuardMode: Int = 0,
    val ambienceEnabled: Boolean = false,
    val spatialAudioEnabled: Boolean = false,
    val spatialAudioPreset: Int = 0,
    val outputVolume: Float = 1f
)

@Composable
internal fun CarSettingsPage(
    viewModel: PlaybackViewModel,
    applySystemBarsPadding: Boolean = false
) {
    val sliceFlow = remember(viewModel) {
        viewModel.uiState.map {
            CarSettingsSlice(
                dspEnabled = it.dspEnabled,
                dspPresetId = it.dspPresetId,
                customDspPresets = it.customDspPresets,
                btGuardMode = it.btGuardMode,
                ambienceEnabled = it.ambienceEnabled,
                spatialAudioEnabled = it.spatialAudioEnabled,
                spatialAudioPreset = it.spatialAudioPreset,
                outputVolume = it.outputVolume
            )
        }.distinctUntilChanged()
    }
    val state by sliceFlow.collectAsStateWithLifecycle(initialValue = CarSettingsSlice())
    var showPresetDialog by remember { mutableStateOf(false) }
    var showSpatialAudioDialog by remember { mutableStateOf(false) }

    val presetTitle = state.customDspPresets.firstOrNull { it.id == state.dspPresetId }?.title
        ?: DspPresets.builtinById(state.dspPresetId)?.title
        ?: "Reference"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (applySystemBarsPadding) {
                    Modifier.statusBarsPadding().navigationBarsPadding()
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 24.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        item(key = "dsp_switch", contentType = "switch") { CarSettingsSwitchRow(Icons.Rounded.GraphicEq, "DSP Engine", state.dspEnabled) { viewModel.setDspEnabled(it) } }
        item(key = "div_1", contentType = "divider") { CarSettingsDivider() }
        item(key = "dsp_preset", contentType = "action") { CarSettingsActionRow(Icons.Rounded.Equalizer, "Preset DSP", presetTitle) { showPresetDialog = true } }
        item(key = "div_2", contentType = "divider") { CarSettingsDivider() }

        // BT Clarity Guard
        item(key = "bt_guard", contentType = "bt_guard") {
            val guardLabel = when (state.btGuardMode) {
                1 -> "Selalu Aktif"
                2 -> "Mati"
                else -> "Auto"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .clickable { viewModel.setBtGuardMode((state.btGuardMode + 1) % 3) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.BluetoothAudio, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("BT Clarity Guard", color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("De-mud otomatis • $guardLabel", color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(12.dp))
                Text(guardLabel, color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        item(key = "div_3", contentType = "divider") { CarSettingsDivider() }

        // Ambience Mode
        item(key = "ambience", contentType = "switch") { CarSettingsSwitchRow(Icons.Rounded.SpatialAudio, "Ambience Mode", state.ambienceEnabled) { viewModel.setAmbienceEnabled(it) } }
        item(key = "div_4", contentType = "divider") { CarSettingsDivider() }

        // Spatial Audio
        item(key = "spatial_audio", contentType = "action") {
            val spatialLabel = if (!state.spatialAudioEnabled) {
                "Mati"
            } else {
                when (state.spatialAudioPreset) {
                    1 -> "Stage"
                    2 -> "Close"
                    else -> "Standard"
                }
            }
            CarSettingsActionRow(Icons.Rounded.Headset, "Spatial Audio", spatialLabel) { showSpatialAudioDialog = true }
        }
        item(key = "div_6", contentType = "divider") { CarSettingsDivider() }

        // Volume master
        item(key = "volume", contentType = "slider") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .padding(vertical = 4.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(16.dp))
                Text(
                    "Volume",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(min = 56.dp)
                )
                Spacer(Modifier.width(12.dp))
                Slider(
                    value = state.outputVolume.coerceIn(0f, 1f),
                    onValueChange = { viewModel.setOutputVolume(it) },
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    )
                )
            }
        }
    }

    if (showPresetDialog) {
        CarPresetPickerDialog(
            selectedId = state.dspPresetId,
            customs = state.customDspPresets,
            onSelect = { viewModel.setDspPreset(it); showPresetDialog = false },
            onDismiss = { showPresetDialog = false }
        )
    }
    if (showSpatialAudioDialog) {
        CarSpatialAudioDialog(
            enabled = state.spatialAudioEnabled,
            currentPreset = state.spatialAudioPreset,
            onSelect = {
                viewModel.setSpatialAudioEnabled(true)
                viewModel.setSpatialAudioPreset(it)
                showSpatialAudioDialog = false
            },
            onDisable = {
                viewModel.setSpatialAudioEnabled(false)
                showSpatialAudioDialog = false
            },
            onDismiss = { showSpatialAudioDialog = false }
        )
    }
}

@Composable
fun CarSettingsDivider() {
    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
}

@Composable
fun CarSettingsSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(
            title,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun CarSettingsActionRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(
            title,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 140.dp)
        )
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
    }
}

@Composable
fun CarPresetPickerDialog(
    selectedId: String,
    customs: List<CustomDspPreset>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF151515),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Preset DSP", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn {
                items(DspPresets.BUILTINS, key = { it.id }, contentType = { "preset" }) { p ->
                    PresetPickRow(p.title, selectedId == p.id) { onSelect(p.id) }
                }
                if (customs.isNotEmpty()) {
                    item(key = "custom_spacer", contentType = "spacer") { Spacer(Modifier.height(8.dp)) }
                    item(key = "custom_header", contentType = "header") { Text("KUSTOM", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.5f)) }
                    items(customs, key = { it.id }, contentType = { "custom_preset" }) { c ->
                        PresetPickRow(c.title, selectedId == c.id) { onSelect(c.id) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup", color = Color.White) } }
    )
}

@Composable
fun CarSpatialAudioDialog(
    enabled: Boolean,
    currentPreset: Int,
    onSelect: (Int) -> Unit,
    onDisable: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF151515),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Spatial Audio", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn {
                item(key = "spatial_off", contentType = "preset") { PresetPickRow("Mati (Nonaktif)", !enabled) { onDisable() } }
                item(key = "spatial_std", contentType = "preset") { PresetPickRow("Mode Standar (Binaural)", enabled && currentPreset == 0) { onSelect(0) } }
                item(key = "spatial_stage", contentType = "preset") { PresetPickRow("Mode Lebar (Stage)", enabled && currentPreset == 1) { onSelect(1) } }
                item(key = "spatial_close", contentType = "preset") { PresetPickRow("Mode Studio (Close)", enabled && currentPreset == 2) { onSelect(2) } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup", color = Color.White) } }
    )
}

@Composable
fun PresetPickRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(10.dp))
        Text(title, color = Color.White, style = MaterialTheme.typography.bodyLarge)
    }
}
