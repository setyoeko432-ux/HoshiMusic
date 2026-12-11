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
import androidx.compose.ui.graphics.vector.ImageVector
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

private enum class SettingsCategory(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    LIBRARY_LYRICS(
        title = "Perpustakaan & Lirik",
        subtitle = "Folder musik, prioritas lirik, romanisasi & terjemahan",
        icon = Icons.Rounded.LibraryMusic,
    ),
    PLAYBACK_ENGINE(
        title = "Pemutaran & Mesin Audio",
        subtitle = "Gapless, skip intro/outro, normalisasi & AAudio",
        icon = Icons.Rounded.PlayCircle,
    ),
    DSP_ACOUSTICS(
        title = "DSP & Akustik",
        subtitle = "Equalizer, preamp, BT Clarity Guard & AutoEq",
        icon = Icons.Rounded.GraphicEq,
    ),
    APPEARANCE(
        title = "Antarmuka",
        subtitle = "Tema, mode kendara & perangkat ringan",
        icon = Icons.Rounded.Palette,
    ),
    ABOUT(
        title = "Lainnya",
        subtitle = "Catatan perubahan & informasi versi aplikasi",
        icon = Icons.Rounded.Info,
    ),
}

private data class CategoryM3Colors(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
)

@Composable
private fun rememberCategoryM3Colors(category: SettingsCategory): CategoryM3Colors {
    val cs = MaterialTheme.colorScheme
    return when (category) {
        SettingsCategory.LIBRARY_LYRICS -> CategoryM3Colors(
            container = cs.primaryContainer,
            onContainer = cs.onPrimaryContainer,
            accent = cs.primary,
        )
        SettingsCategory.PLAYBACK_ENGINE -> CategoryM3Colors(
            container = cs.secondaryContainer,
            onContainer = cs.onSecondaryContainer,
            accent = cs.secondary,
        )
        SettingsCategory.DSP_ACOUSTICS -> CategoryM3Colors(
            container = cs.tertiaryContainer,
            onContainer = cs.onTertiaryContainer,
            accent = cs.tertiary,
        )
        SettingsCategory.APPEARANCE -> CategoryM3Colors(
            container = cs.primaryContainer.copy(alpha = 0.72f),
            onContainer = cs.onPrimaryContainer,
            accent = cs.primary,
        )
        SettingsCategory.ABOUT -> CategoryM3Colors(
            container = cs.surfaceContainerHighest,
            onContainer = cs.onSurfaceVariant,
            accent = cs.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SettingsContent(
    hasBluetoothPermission: Boolean,
    onRequestBluetoothPermission: () -> Unit,
    lyricPriority: LyricSourcePriority,
    onSetLyricPriority: (LyricSourcePriority) -> Unit,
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
    filterShortTracks: Boolean,
    onToggleFilterShortTracks: (Boolean) -> Unit,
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
    preampDb: Float,
    onSetPreampDb: (Float) -> Unit,
    spatialAudioEnabled: Boolean,
    onToggleSpatialAudio: (Boolean) -> Unit,
    spatialAudioPreset: Int,
    onSelectSpatialAudioPreset: (Int) -> Unit,
    peqProfiles: List<PeqProfile>,
    activePeqProfileId: String,
    onSelectPeqProfile: (String) -> Unit,
    onSavePeqProfile: (List<PeqBand>, Float, String) -> Unit,
    onDeletePeqProfile: (String) -> Unit,
    autoSkipIntroOutro: Boolean,
    onToggleAutoSkip: (Boolean) -> Unit,
    boutiqueBypassEnabled: Boolean,
    onToggleBoutiqueBypass: (Boolean) -> Unit,
    lowLatencyAudioEnabled: Boolean = false,
    onToggleLowLatencyAudio: (Boolean) -> Unit = {},
    aiTaggingEnabled: Boolean = true,
    onToggleAiTagging: (Boolean) -> Unit = {},
    lowDeviceFeatureEnabled: Boolean = false,
    onToggleLowDeviceFeature: (Boolean) -> Unit = {},
    routeProfiles: Map<String, String>,
    onClearRouteProfiles: () -> Unit,
    onActiveMainScreenChange: (MainScreen) -> Unit,
) {
    var selectedCategory by remember { mutableStateOf<SettingsCategory?>(null) }

    var showLyricPriorityDialog by remember { mutableStateOf(false) }
    var showDspPresetDialog by remember { mutableStateOf(false) }
    var showBtGuardDialog by remember { mutableStateOf(false) }
    var showDspEditorDialog by remember { mutableStateOf(false) }
    var showSpatialAudioDialog by remember { mutableStateOf(false) }
    var showPeqDialog by remember { mutableStateOf(false) }
    var showPatchNotesDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedCategory != null) {
        selectedCategory = null
    }

    val selectedDspTitle = customDspPresets.firstOrNull { it.id == dspPresetId }?.title
        ?: DspPresets.builtinById(dspPresetId)?.title ?: "Reference"
    val activePeqName = peqProfiles.firstOrNull { it.id == activePeqProfileId }?.name
    val isLowDevice = LocalLowDeviceMode.current

    val libraryBadge = remember(selectedMusicFolder, romanizationEnabled, translationMode) {
        val folderStatus = if (selectedMusicFolder.isNullOrBlank()) "Semua folder" else "Folder khusus"
        val lyricStatus = when {
            translationMode -> "Terjemahan"
            romanizationEnabled -> "Romanisasi"
            else -> "Lirik standar"
        }
        "$folderStatus • $lyricStatus"
    }
    val playbackBadge = remember(gaplessEnabled, lowLatencyAudioEnabled, boutiqueBypassEnabled) {
        val activeCount = listOf(gaplessEnabled, lowLatencyAudioEnabled, boutiqueBypassEnabled).count { it }
        if (lowLatencyAudioEnabled) "AAudio aktif • $activeCount fitur" else "$activeCount fitur aktif"
    }
    val dspBadge = remember(dspEnabled, selectedDspTitle) {
        if (dspEnabled) "Aktif • $selectedDspTitle" else "Nonaktif • $selectedDspTitle"
    }
    val appearanceBadge = remember(appTheme, lowDeviceFeatureEnabled) {
        val themeLabel = when (appTheme) {
            1 -> "Terang"
            2 -> "Gelap"
            else -> "Sistem"
        }
        if (lowDeviceFeatureEnabled) "$themeLabel • Ringan" else themeLabel
    }
    val aboutBadge = "v${BuildConfig.VERSION_NAME}"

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
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentPadding = PaddingValues(top = 14.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    SettingsCategoryCard(
                        category = SettingsCategory.LIBRARY_LYRICS,
                        statusText = libraryBadge,
                        active = !selectedMusicFolder.isNullOrBlank() || romanizationEnabled || translationMode,
                        onClick = { selectedCategory = SettingsCategory.LIBRARY_LYRICS },
                    )
                }
                item {
                    SettingsCategoryCard(
                        category = SettingsCategory.PLAYBACK_ENGINE,
                        statusText = playbackBadge,
                        active = gaplessEnabled || lowLatencyAudioEnabled || boutiqueBypassEnabled,
                        onClick = { selectedCategory = SettingsCategory.PLAYBACK_ENGINE },
                    )
                }
                item {
                    SettingsCategoryCard(
                        category = SettingsCategory.DSP_ACOUSTICS,
                        statusText = dspBadge,
                        active = dspEnabled,
                        onClick = { selectedCategory = SettingsCategory.DSP_ACOUSTICS },
                    )
                }
                item {
                    SettingsCategoryCard(
                        category = SettingsCategory.APPEARANCE,
                        statusText = appearanceBadge,
                        active = lowDeviceFeatureEnabled,
                        onClick = { selectedCategory = SettingsCategory.APPEARANCE },
                    )
                }
                item {
                    SettingsCategoryCard(
                        category = SettingsCategory.ABOUT,
                        statusText = aboutBadge,
                        active = false,
                        onClick = { selectedCategory = SettingsCategory.ABOUT },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val headerColors = rememberCategoryM3Colors(category)
                    FilledTonalIconButton(
                        onClick = { selectedCategory = null },
                        modifier = Modifier.size(40.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = headerColors.container,
                            contentColor = headerColors.onContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali ke kategori pengaturan",
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = category.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (category) {
                        SettingsCategory.LIBRARY_LYRICS -> item {
                            SettingsGroupCard(title = "Perpustakaan & Lirik") {
                SettingsClickRow(
                    icon = Icons.Rounded.FolderSpecial,
                    title = "Folder Musik Utama",
                    subtitle = selectedMusicFolder ?: "Pilih satu folder khusus untuk memindai lagu",
                    onClick = onSelectMusicFolder,
                    active = !selectedMusicFolder.isNullOrBlank()
                )
                SettingsDivider()
                SettingsClickRow(
                    icon = Icons.Rounded.Lyrics,
                    title = "Prioritas Lirik",
                    subtitle = if (lyricPriority == LyricSourcePriority.EXTERNAL_FIRST) {
                        "Utamakan file lirik (.lrc)"
                    } else {
                        "Utamakan lirik di dalam metadata"
                    },
                    onClick = { showLyricPriorityDialog = true }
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
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.AudioFile,
                    title = "Filter Durasi",
                    subtitle = "Sembunyikan file di bawah 30 detik",
                    checked = filterShortTracks,
                    onCheckedChange = onToggleFilterShortTracks
                )
            }
                        }
                        SettingsCategory.PLAYBACK_ENGINE -> item {
                            SettingsGroupCard(title = "Pemutaran & Mesin Audio") {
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
                    subtitle = "Lewati intro dan outro secara otomatis menggunakan data lirik",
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
                SettingsDivider()
                SettingsToggle(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "AI Auto-Tagging (Beta)",
                    subtitle = "Deteksi genre & BPM otomatis saat scan library (100% offline & di dalam perangkat)",
                    checked = aiTaggingEnabled,
                    onCheckedChange = onToggleAiTagging
                )
            }
                        }
                        SettingsCategory.DSP_ACOUSTICS -> item {
                            SettingsGroupCard(title = "DSP & Akustik") {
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
                SettingsSlider(
                    icon = Icons.Rounded.VolumeUp,
                    title = "Preamp (-6..+6 dB)",
                    value = preampDb.coerceIn(-6f, 6f),
                    onValueChange = onSetPreampDb,
                    valueRange = -6f..6f,
                    steps = 23,
                    valueLabel = String.format(Locale.US, "%+.1f dB", preampDb),
                    active = abs(preampDb) > 0.05f
                )
                SettingsDivider()
                SettingsClickRow(
                    icon = Icons.Rounded.BluetoothAudio,
                    title = "BT Clarity Guard",
                    subtitle = when {
                        !hasBluetoothPermission -> "Izin Bluetooth diperlukan untuk deteksi codec"
                        btGuardMode == 1 -> "Selalu aktif saat speaker BT terhubung"
                        btGuardMode == 2 -> "Mati — tanpa de-mud otomatis"
                        else -> "Auto: aktif saat codec SBC/generik"
                    },
                    onClick = {
                        if (!hasBluetoothPermission) onRequestBluetoothPermission()
                        else showBtGuardDialog = true
                    },
                    active = hasBluetoothPermission && btGuardMode != 2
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
                SettingsSwitchRow(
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
                SettingsDivider()
                SettingsClickRow(
                    icon = Icons.Rounded.Hearing,
                    title = "Koreksi Headphone (AutoEq)",
                    subtitle = activePeqName ?: "Tidak aktif — ketuk untuk pilih/impor .txt",
                    onClick = { showPeqDialog = true },
                    active = activePeqName != null
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 72.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Profil perangkat aktif: ${routeProfiles.size} tersimpan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        enabled = routeProfiles.isNotEmpty(),
                        onClick = onClearRouteProfiles,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = "Hapus",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
                        }
                        SettingsCategory.APPEARANCE -> item {
                            SettingsGroupCard(title = "Antarmuka") {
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
                        SettingsCategory.ABOUT -> item {
                            SettingsGroupCard(title = "Lainnya") {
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

    if (showLyricPriorityDialog) {
        LyricPriorityDialog(
            currentPriority = lyricPriority,
            onSelect = { onSetLyricPriority(it); showLyricPriorityDialog = false },
            onDismiss = { showLyricPriorityDialog = false }
        )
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
    if (showPeqDialog) {
        PeqProfileDialog(
            profiles = peqProfiles,
            activeId = activePeqProfileId,
            onSelect = { onSelectPeqProfile(it); showPeqDialog = false },
            onDelete = onDeletePeqProfile,
            onImport = { bands, preamp, name -> onSavePeqProfile(bands, preamp, name); showPeqDialog = false },
            onDismiss = { showPeqDialog = false }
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
    statusText: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val m3Colors = rememberCategoryM3Colors(category)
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
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                color = if (active) m3Colors.container else MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (active) m3Colors.onContainer else m3Colors.accent,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = category.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = CircleShape,
                    color = if (active) m3Colors.container else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = statusText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (active) m3Colors.onContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = if (active) m3Colors.accent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
