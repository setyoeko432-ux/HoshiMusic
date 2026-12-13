@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.naomi.hoshimusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.naomi.hoshimusic.BuildConfig
import com.naomi.hoshimusic.data.*
import com.naomi.hoshimusic.playback.dsp.CustomDspPreset
import com.naomi.hoshimusic.playback.dsp.DspPresets
import com.naomi.hoshimusic.ui.navigation.MainScreen
import com.naomi.hoshimusic.ui.settings.*
import java.util.*
import kotlin.math.abs

internal enum class SettingsCategory(
    val title: String,
) {
    LIBRARY_LYRICS(title = "Perpustakaan & Lirik"),
    PLAYBACK_ENGINE(title = "Pemutaran & Mesin Audio"),
    DSP_ACOUSTICS(title = "DSP & Akustik"),
    APPEARANCE(title = "Antarmuka"),
    ABOUT(title = "Lainnya"),
}

@Composable
internal fun SettingsContent(
    hasBluetoothPermission: Boolean,
    onRequestBluetoothPermission: () -> Unit,
    gaplessEnabled: Boolean,
    onToggleGapless: (Boolean) -> Unit,
    normalizationEnabled: Boolean,
    onToggleNormalization: (Boolean) -> Unit,
    appTheme: Int,
    onSetAppTheme: (Int) -> Unit,
    romanizationEnabled: Boolean,
    onToggleRomanization: (Boolean) -> Unit,
    translationMode: Boolean,
    onToggleTranslationMode: (Boolean) -> Unit,
    selectedMusicFolder: String?,
    onSelectMusicFolder: () -> Unit,
    landscapeDualPaneEnabled: Boolean,
    onToggleLandscapeDualPane: (Boolean) -> Unit,
    dspEnabled: Boolean,
    onSetDspEnabled: (Boolean) -> Unit,
    dspPresetId: String,
    customDspPresets: List<CustomDspPreset>,
    onSelectDspPreset: (String) -> Unit,
    onSaveCustomDspPreset: (String, List<Float>) -> Unit,
    onDeleteCustomDspPreset: (String) -> Unit,
    btGuardMode: Int,
    onSelectBtGuardMode: (Int) -> Unit,
    ambienceEnabled: Boolean,
    onToggleAmbience: (Boolean) -> Unit,
    spatialAudioEnabled: Boolean,
    onToggleSpatialAudio: (Boolean) -> Unit,
    spatialAudioPreset: Int,
    onSelectSpatialAudioPreset: (Int) -> Unit,
    autoSkipIntroOutro: Boolean,
    onToggleAutoSkip: (Boolean) -> Unit,
    boutiqueBypassEnabled: Boolean,
    onToggleBoutiqueBypass: (Boolean) -> Unit,
    lowLatencyAudioEnabled: Boolean = false,
    onToggleLowLatencyAudio: (Boolean) -> Unit = {},
    lowDeviceFeatureEnabled: Boolean = false,
    onToggleLowDeviceFeature: (Boolean) -> Unit = {},
    onActiveMainScreenChange: (MainScreen) -> Unit,
    selectedCategory: SettingsCategory? = null,
    onSelectCategory: (SettingsCategory?) -> Unit = {},
) {

    var showDspPresetDialog by remember { mutableStateOf(false) }
    var showBtGuardDialog by remember { mutableStateOf(false) }
    var showDspEditorDialog by remember { mutableStateOf(false) }
    var showSpatialAudioDialog by remember { mutableStateOf(false) }
    var showPatchNotesDialog by remember { mutableStateOf(false) }

    val selectedDspTitle = customDspPresets.firstOrNull { it.id == dspPresetId }?.title
        ?: DspPresets.builtinById(dspPresetId)?.title ?: "Reference"
    val isLowDevice = LocalLowDeviceMode.current


    AnimatedContent(
        targetState = selectedCategory,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        transitionSpec = {
            if (isLowDevice) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(120))
            } else {
                val forward = targetState != null
                (slideInHorizontally(tween(220)) { width -> if (forward) width / 4 else -width / 4 } +
                    fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(180)) { width -> if (forward) -width / 4 else width / 4 } +
                        fadeOut(tween(160)))
            }
        },
        label = "SettingsCategoryTransition",
    ) { category ->
        if (category == null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(top = 14.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "cat_library", contentType = "category_card") {
                    SettingsCategoryCard(
                        category = SettingsCategory.LIBRARY_LYRICS,
                        onClick = { onSelectCategory(SettingsCategory.LIBRARY_LYRICS) },
                    )
                }
                item(key = "cat_playback", contentType = "category_card") {
                    SettingsCategoryCard(
                        category = SettingsCategory.PLAYBACK_ENGINE,
                        onClick = { onSelectCategory(SettingsCategory.PLAYBACK_ENGINE) },
                    )
                }
                item(key = "cat_dsp", contentType = "category_card") {
                    SettingsCategoryCard(
                        category = SettingsCategory.DSP_ACOUSTICS,
                        onClick = { onSelectCategory(SettingsCategory.DSP_ACOUSTICS) },
                    )
                }
                item(key = "cat_appearance", contentType = "category_card") {
                    SettingsCategoryCard(
                        category = SettingsCategory.APPEARANCE,
                        onClick = { onSelectCategory(SettingsCategory.APPEARANCE) },
                    )
                }
                item(key = "cat_about", contentType = "category_card") {
                    SettingsCategoryCard(
                        category = SettingsCategory.ABOUT,
                        onClick = { onSelectCategory(SettingsCategory.ABOUT) },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (category) {
                        SettingsCategory.LIBRARY_LYRICS -> item(key = "grp_library", contentType = "settings_group") {
                            SettingsGroupCard {
                SettingsClickRow(
                    icon = Icons.Rounded.FolderSpecial,
                    title = "Folder Musik Utama",
                    subtitle = selectedMusicFolder ?: "Pilih satu folder khusus untuk memindai lagu",
                    onClick = onSelectMusicFolder,
                    active = !selectedMusicFolder.isNullOrBlank()
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.Translate,
                    title = "Romanisasi",
                    subtitle = "Tampilkan romaji/latin di atas lirik asli (JP, CN, KR). Mengaktifkan ini akan mematikan Terjemahan.",
                    checked = romanizationEnabled,
                    onCheckedChange = onToggleRomanization
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.Translate,
                    title = "Mode Terjemahan",
                    subtitle = "Tampilkan terjemahan bahasa Indonesia dari Editor. Mengaktifkan ini akan mematikan Romanisasi.",
                    checked = translationMode,
                    onCheckedChange = onToggleTranslationMode
                )
                SettingsDivider()
                SettingsClickRow(
                    icon = Icons.Rounded.EditNote,
                    title = "Editor Lirik & AI Workbench",
                    subtitle = "Koreksi terjemahan secara manual atau gunakan bantuan AI luar (Dual-Pane)",
                    onClick = { onActiveMainScreenChange(MainScreen.TranslationWorkbench) }
                )
            }
                        }
                        SettingsCategory.PLAYBACK_ENGINE -> item(key = "grp_playback", contentType = "settings_group") {
                            SettingsGroupCard {
                SettingsToggle(
                    icon = Icons.Rounded.Tune,
                    title = "Gapless Playback",
                    subtitle = "Putar lagu tanpa jeda sunyi antar track",
                    checked = gaplessEnabled,
                    onCheckedChange = onToggleGapless
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.FastForward,
                    title = "Auto Skip Intro & Outro",
                    subtitle = "Lewati intro panjang & outro hening otomatis berdasarkan lirik tersinkron dan deteksi vokal",
                    checked = autoSkipIntroOutro,
                    onCheckedChange = onToggleAutoSkip
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.Tune,
                    title = "Normalisasi Volume",
                    subtitle = "Seimbangkan volume secara otomatis (ReplayGain)",
                    checked = normalizationEnabled,
                    onCheckedChange = onToggleNormalization
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.Bolt,
                    title = "Boutique Bypass (Eksperimental)",
                    subtitle = "Meminta routing USAGE_GAME agar beberapa OEM melewati prosesnya. Tidak menjamin efek vendor (SKTune/Dolby) ikut terlewat, dan belum terverifikasi pada semua perangkat. Matikan jika lagu non-FLAC tidak berbunyi.",
                    checked = boutiqueBypassEnabled,
                    onCheckedChange = onToggleBoutiqueBypass
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.Speed,
                    title = "Low Latency Mode (AAudio)",
                    subtitle = "Meminta PERFORMANCE_MODE_LOW_LATENCY agar buffer audio lebih kecil. Tidak dijamin didukung perangkat.",
                    checked = lowLatencyAudioEnabled,
                    onCheckedChange = onToggleLowLatencyAudio
                )
            }
                        }
                        SettingsCategory.DSP_ACOUSTICS -> item(key = "grp_dsp", contentType = "settings_group") {
                            SettingsGroupCard {
                SettingsToggle(
                    icon = Icons.Rounded.GraphicEq,
                    title = "DSP Engine",
                    subtitle = "Mastering adaptif: EQ, bass, stage & loudness",
                    checked = dspEnabled,
                    onCheckedChange = onSetDspEnabled
                )
                SettingsDivider()
                SettingsClickRow(
                    icon = Icons.Rounded.Equalizer,
                    title = "Preset DSP",
                    subtitle = selectedDspTitle,
                    onClick = { showDspPresetDialog = true },
                    active = dspEnabled
                )
                DspPresetChipBar(
                    selectedPresetId = dspPresetId,
                    customPresets = customDspPresets,
                    enabled = dspEnabled,
                    onSelectPreset = onSelectDspPreset,
                    onOpenPresetDialog = { showDspPresetDialog = true }
                )
                SettingsDivider()
                SettingsClickRow(
                    icon = Icons.Rounded.BluetoothAudio,
                    title = "BT Clarity Guard",
                    subtitle = when {
                        btGuardMode == 1 -> "Selalu aktif saat perangkat BT terhubung"
                        btGuardMode == 2 -> "Mati — tanpa de-mud otomatis"
                        !hasBluetoothPermission -> "Izin Bluetooth diperlukan untuk deteksi codec (Mode Auto)"
                        else -> "Auto: aktif saat speaker BT / codec SBC"
                    },
                    onClick = {
                        if (!hasBluetoothPermission && btGuardMode == 0) onRequestBluetoothPermission()
                        else showBtGuardDialog = true
                    },
                    active = btGuardMode == 1 || (hasBluetoothPermission && btGuardMode == 0)
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.SpatialAudio,
                    title = "Ambience Mode",
                    subtitle = "Ruang dengar virtual (FDN reflections) — disarankan untuk earphone",
                    checked = ambienceEnabled,
                    onCheckedChange = onToggleAmbience
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.Headset,
                    title = "Spatial Audio",
                    subtitle = if (!spatialAudioEnabled) {
                        "Nonaktif — ketuk switch untuk mengaktifkan"
                    } else {
                        when (spatialAudioPreset) {
                            1 -> "Aktif • Mode Lebar (Stage)"
                            2 -> "Aktif • Mode Studio (Close)"
                            else -> "Aktif • Mode Standar (Binaural)"
                        }
                    },
                    checked = spatialAudioEnabled,
                    onCheckedChange = onToggleSpatialAudio
                )
                if (spatialAudioEnabled) {
                    SettingsDivider()
                    SettingsClickRow(
                        icon = Icons.Rounded.Tune,
                        title = "Mode Spatial Audio",
                        subtitle = when (spatialAudioPreset) {
                            1 -> "Mode Lebar (Stage)"
                            2 -> "Mode Studio (Close)"
                            else -> "Mode Standar (Binaural)"
                        },
                        onClick = { showSpatialAudioDialog = true },
                        active = true
                    )
                }
            }
                        }
                        SettingsCategory.APPEARANCE -> item(key = "grp_appearance", contentType = "settings_group") {
                            SettingsGroupCard {
                SettingsClickRow(
                    icon = Icons.Rounded.Palette,
                    title = "Tema Aplikasi",
                    subtitle = when (appTheme) {
                        1 -> "Terang"
                        2 -> "Gelap"
                        else -> "Ikuti Sistem"
                    },
                    onClick = { onSetAppTheme((appTheme + 1) % 3) }
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.DirectionsCar,
                    title = "Mode Kendara (Forced Landscape)",
                    subtitle = "Kunci layar ke mendatar & fokus pada pemutar saja",
                    checked = landscapeDualPaneEnabled,
                    onCheckedChange = onToggleLandscapeDualPane
                )
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.Speed,
                    title = "Low Device Feature",
                    subtitle = "Kurangi beberapa animasi, efek render visual (blur/bayangan), dan beban UI agar geser & navigasi tetap mulus di perangkat spesifikasi rendah tanpa memengaruhi pemutaran atau kegunaan.",
                    checked = lowDeviceFeatureEnabled,
                    onCheckedChange = onToggleLowDeviceFeature
                )
            }
                        }
                        SettingsCategory.ABOUT -> item(key = "grp_about", contentType = "settings_group") {
                            SettingsGroupCard {
                SettingsClickRow(
                    icon = Icons.Rounded.HistoryEdu,
                    title = "Catatan Perubahan (Patch Notes)",
                    subtitle = "Lihat riwayat pembaruan aplikasi",
                    onClick = { showPatchNotesDialog = true }
                )
                SettingsDivider()
                SettingsClickRow(
                    icon = Icons.Rounded.Info,
                    title = "Versi Aplikasi",
                    subtitle = "${BuildConfig.VERSION_NAME} (Autonomous Audio Engine Build)",
                    onClick = {}
                )
            }
                        }
                    }
                }
            }
        }
    }

    if (showDspPresetDialog) {
        DspPresetDialog(
            selectedId = dspPresetId,
            customs = customDspPresets,
            onSelect = { onSelectDspPreset(it); showDspPresetDialog = false },
            onDelete = onDeleteCustomDspPreset,
            onCreateCustom = { showDspEditorDialog = true },
            onDismiss = { showDspPresetDialog = false }
        )
    }
    if (showBtGuardDialog) {
        BtGuardModeDialog(
            currentMode = btGuardMode,
            onSelect = { onSelectBtGuardMode(it); showBtGuardDialog = false },
            onDismiss = { showBtGuardDialog = false }
        )
    }
    if (showSpatialAudioDialog) {
        SpatialAudioDialog(
            isEnabled = spatialAudioEnabled,
            currentPreset = spatialAudioPreset,
            onSelect = { onSelectSpatialAudioPreset(it); onToggleSpatialAudio(true); showSpatialAudioDialog = false },
            onDisable = { onToggleSpatialAudio(false); showSpatialAudioDialog = false },
            onDismiss = { showSpatialAudioDialog = false },
            onEnableSpatial = { if (!spatialAudioEnabled) onToggleSpatialAudio(true) }
        )
    }
    if (showDspEditorDialog) {
        DspCustomPresetEditorDialog(
            onSave = { title, params ->
                onSaveCustomDspPreset(title, params)
                showDspEditorDialog = false
                showDspPresetDialog = false
            },
            onDismiss = { showDspEditorDialog = false }
        )
    }
    if (showPatchNotesDialog) {
        PatchNotesDialog(onDismiss = { showPatchNotesDialog = false })
    }
}
@Composable
private fun SettingsCategoryCard(
    category: SettingsCategory,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = category.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
