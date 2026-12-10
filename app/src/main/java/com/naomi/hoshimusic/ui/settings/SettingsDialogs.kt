package com.naomi.hoshimusic.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naomi.hoshimusic.data.*
import com.naomi.hoshimusic.playback.dsp.CustomDspPreset
import com.naomi.hoshimusic.playback.dsp.DspPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun SpatialAudioDialog(
    currentPreset: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    onEnableSpatial: (() -> Unit)? = null,
) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, titleContentColor = MaterialTheme.colorScheme.onSurface, textContentColor = MaterialTheme.colorScheme.onSurface, title = { Text("Spatial Audio (Earphone)", fontWeight = FontWeight.Bold) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SpatialOption(title = "Mode Standar (Binaural)", description = "Penyelarasan fase alami untuk imaging tengah yang akurat.", selected = currentPreset == 0, onClick = { onEnableSpatial?.invoke(); onSelect(0) })
                Spacer(Modifier.height(12.dp))
                SpatialOption(title = "Mode Lebar (Stage)", description = "Ekspansi stereo maksimal — panggung suara luar kepala.", selected = currentPreset == 1, onClick = { onEnableSpatial?.invoke(); onSelect(1) })
                Spacer(Modifier.height(12.dp))
                SpatialOption(title = "Mode Studio (Close)", description = "Karakter ruang studio yang intim dan terkontrol.", selected = currentPreset == 2, onClick = { onEnableSpatial?.invoke(); onSelect(2) })
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Batal") } })
}

@Composable
private fun SpatialOption(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton), shape = MaterialTheme.shapes.medium, color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary, unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun PeqProfileDialog(
    profiles: List<PeqProfile>,
    activeId: String,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onImport: (List<PeqBand>, Float, String) -> Unit,
    onDismiss: () -> Unit,
    peqEnabled: Boolean? = null,
    onTogglePeq: ((Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importError by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openInputStream(uri)
                    val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }
                    val result = text?.let(DspPresets::parseAutoEq)
                    val bands = result?.first.orEmpty()
                    val preamp = result?.second ?: 0f
                    if (bands.isEmpty()) null else Triple(bands, preamp, queryDisplayName(context, uri))
                }.getOrNull()
            }
            when {
                outcome == null -> importError = "File tidak dapat dibaca / tidak ada band PEQ valid."
                else -> onImport(outcome.first, outcome.second, outcome.third)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text("Koreksi Headphone (AutoEq)", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn {
                if (peqEnabled != null && onTogglePeq != null) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Aktifkan Koreksi (PEQ)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                            Switch(checked = peqEnabled, onCheckedChange = onTogglePeq)
                        }
                    }
                }
                if (profiles.isEmpty()) {
                    item {
                        Text("Belum ada profil. Impor hasil AutoEq (.txt) untuk headphone Anda.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                    }
                } else {
                    item {
                        DspPresetRow(
                            title = "Nonaktif",
                            subtitle = "Matikan koreksi headphone",
                            selected = activeId.isBlank() || peqEnabled == false,
                            onClick = { onSelect("") }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                items(profiles, key = { it.id }) { profile ->
                    DspPresetRow(
                        title = profile.name,
                        subtitle = "${profile.bands.size} band PEQ",
                        selected = activeId == profile.id && peqEnabled != false,
                        onClick = { onSelect(profile.id) },
                        onDelete = { onDelete(profile.id) }
                    )
                    Spacer(Modifier.height(8.dp))
                }
                item {
                    importError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                    }
                    TextButton(onClick = { importLauncher.launch(arrayOf("text/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Impor file .txt")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

private fun queryDisplayName(context: android.content.Context, uri: android.net.Uri): String = runCatching {
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
    }
}.getOrNull()?.removeSuffix(".txt")?.ifBlank { null } ?: "Profil PEQ"

@Composable
internal fun BtGuardModeDialog(currentMode: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, titleContentColor = MaterialTheme.colorScheme.onSurface, textContentColor = MaterialTheme.colorScheme.onSurface, title = { Text("BT Clarity Guard", fontWeight = FontWeight.Bold) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                BtGuardOption(title = "Auto (Disarankan)", description = "Aktif otomatis saat codec SBC/generik terdeteksi.", selected = currentMode == 0, onClick = { onSelect(0) })
                Spacer(Modifier.height(12.dp))
                BtGuardOption(title = "Selalu Aktif saat BT", description = "De-mud aktif untuk semua perangkat bluetooth.", selected = currentMode == 1, onClick = { onSelect(1) })
                Spacer(Modifier.height(12.dp))
                BtGuardOption(title = "Mati", description = "Tanpa pembersihan otomatis.", selected = currentMode == 2, onClick = { onSelect(2) })
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Batal") } })
}

@Composable
private fun BtGuardOption(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton), shape = MaterialTheme.shapes.medium, color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary, unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun LyricPriorityDialog(currentPriority: LyricSourcePriority, onSelect: (LyricSourcePriority) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, titleContentColor = MaterialTheme.colorScheme.onSurface, textContentColor = MaterialTheme.colorScheme.onSurface, title = { Text("Prioritas Sumber Lirik", fontWeight = FontWeight.Bold) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                LyricPriorityOption(title = "File LRC Eksternal Pertama", description = "Mencari file .lrc di folder lagu.", selected = currentPriority == LyricSourcePriority.EXTERNAL_FIRST, onClick = { onSelect(LyricSourcePriority.EXTERNAL_FIRST) })
                Spacer(Modifier.height(12.dp))
                LyricPriorityOption(title = "Metadata Internal Pertama", description = "Menggunakan lirik yang tertanam di file.", selected = currentPriority == LyricSourcePriority.METADATA_FIRST, onClick = { onSelect(LyricSourcePriority.METADATA_FIRST) })
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Batal") } })
}

@Composable
private fun LyricPriorityOption(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton), shape = MaterialTheme.shapes.medium, color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary, unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun DspPresetDialog(
    selectedId: String,
    customs: List<CustomDspPreset>,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onCreateCustom: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, titleContentColor = MaterialTheme.colorScheme.onSurface, textContentColor = MaterialTheme.colorScheme.onSurface, title = { Text("Preset DSP", fontWeight = FontWeight.Bold) }, text = {
        LazyColumn {
            item {
                Text("Bawaan", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
            }
            items(DspPresets.BUILTINS, key = { it.id }) { preset ->
                DspPresetRow(title = preset.title, subtitle = preset.subtitle, selected = selectedId == preset.id, onClick = { onSelect(preset.id) })
                Spacer(Modifier.height(8.dp))
            }
            if (customs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text("Kustom", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                items(customs, key = { it.id }) { preset ->
                    DspPresetRow(title = preset.title, subtitle = "Preset buatan sendiri", selected = selectedId == preset.id, onClick = { onSelect(preset.id) }, onDelete = { onDelete(preset.id) })
                    Spacer(Modifier.height(8.dp))
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onCreateCustom, modifier = Modifier.fillMaxWidth()) { Text("+ Buat Preset Kustom") }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } })
}

@Composable
internal fun DspPresetRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit, onDelete: (() -> Unit)? = null) {
    Surface(modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton), shape = MaterialTheme.shapes.medium, color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary, unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus preset", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
internal fun DspCustomPresetEditorDialog(onSave: (String, List<Float>) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var bass by remember { mutableStateOf(1f) }
    var vocal by remember { mutableStateOf(1f) }
    var treble by remember { mutableStateOf(1f) }
    var warmth by remember { mutableStateOf(1f) }
    var width by remember { mutableStateOf(1f) }
    var punchAttack by remember { mutableStateOf(1f) }
    var body by remember { mutableStateOf(1f) }
    var saturate by remember { mutableStateOf(1f) }

    AlertDialog(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, titleContentColor = MaterialTheme.colorScheme.onSurface, textContentColor = MaterialTheme.colorScheme.onSurface, title = { Text("Buat Preset Kustom", fontWeight = FontWeight.Bold) }, text = {
        LazyColumn {
            item {
                OutlinedTextField(value = name, onValueChange = { if (it.length <= 24) name = it }, label = { Text("Nama Preset") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
            }
            item { DspSliderRow("Bass", bass) { bass = it } }
            item { DspSliderRow("Vokal", vocal) { vocal = it } }
            item { DspSliderRow("Treble", treble) { treble = it } }
            item { DspSliderRow("Warmth", warmth) { warmth = it } }
            item { DspSliderRow("Lebar Suara", width) { width = it } }
            item { DspSliderRow("Punch", punchAttack) { punchAttack = it } }
            item { DspSliderRow("Body (Sustain)", body) { body = it } }
            item { DspSliderRow("Saturasi", saturate) { saturate = it } }
        }
    },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val params = listOf(
                    bass, vocal, treble, warmth,
                    treble * 0.8f + 0.2f,
                    1f, width,
                    if (treble > 1f) 0.6f + 0.6f * treble else 1f,
                    1f, 1f, 1f, 1f,
                    punchAttack, body, saturate
                )
                onSave(name.trim(), params)
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } })
}

@Composable
internal fun PatchNotesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text("Catatan Perubahan (Patch Notes)", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn {
                item {
                    PatchVersionSection(
                        version = "1.5.0",
                        notes = listOf(
                            "Pemutaran Bluetooth Lebih Stabil: Memperbaiki bug lagu yang tiba-tiba mempercepat sendiri lalu putus atau macet sesaat saat memakai headset/speaker Bluetooth.",
                            "Tampilan Baru Material 3 Expressive: Desain Beranda, Koleksi, Pencarian, dan Pengaturan diperbarui dengan kartu bertingkat, sudut membulat modern, dan warna bilah atas–bawah yang kini seragam dengan tema Warm Amber khas HoshiMusic.",
                            "Mode Perangkat Ringan (Low Device Feature): Toggle baru di Pengaturan → Antarmuka untuk memangkas animasi berat, bayangan, dan efek blur demi navigasi yang jauh lebih mulus di HP spesifikasi ringan—tanpa mengurangi kualitas suara atau fitur.",
                            "Geser (Swipe) Lebih Responsif & Bebas Nyangkut: Perbaikan gestur geser pada MiniPlayer, daftar lagu, halaman lirik, dan Now Playing agar tidak bentrok saat menggulir daftar.",
                            "Beranda & Playlist Lebih Hidup: Bagian \"Sering Diputar\" kini hadir dalam tampilan Quick Picks geser horizontal, kartu Playlist menampilkan kolase sampul 2×2 + tombol putar cepat, serta tambahan Koleksi Pintar (Lagu Favorit & Baru Ditambahkan), ubah nama playlist, dan tambah banyak lagu sekaligus."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.4.8",
                        notes = listOf(
                            "Preset DSP Lebih Berkarakter & Bertenaga: Tuning ulang seluruh preset bawaan (Bass Boost, Crystal Air, Bright, Vocal Clarity, V-Shaped) agar perbedaan antar preset terasa jauh lebih jelas dan memukau.",
                            "Spatial Audio Lebih Alami: Efek audio spasial kini lebih stabil dan tidak lagi menumpuk berlebihan saat dinyalakan atau dimatikan secara berulang.",
                            "Kualitas Konversi Audio Lebih Bersih: Pemrosesan sinyal digital dioptimalkan untuk menghilangkan distorsi halus dan memberikan detail vokal yang lebih jernih."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.4.7",
                        notes = listOf(
                            "Pemrosesan Audio Lebih Stabil: Peningkatan stabilitas sistem pemutaran audio agar bebas dari gangguan saat berpindah lagu.",
                            "Analisis Karakter Lagu: Pemindaian otomatis untuk mengenali genre, BPM (tempo), dan nada dasar setiap lagu secara offline.",
                            "Gestur Lirik Serbaguna: Ketuk dua kali pada lirik untuk berganti tampilan antara bahasa asli, romanisasi (romaji), atau terjemahan.",
                            "Mode Audio Latensi Rendah: Pilihan latensi audio lebih rendah untuk respon audio yang lebih instan.",
                            "Tampilan Lirik & Pemutar Lebih Halus: Pergerakan sorotan lirik vokal dan posisi pemutar menjadi jauh lebih mulus."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.4.6",
                        notes = listOf(
                            "Urutan Efek DSP Lebih Akurat: Pemrosesan efek kini diterapkan dengan urutan tepat sehingga karakter preset bekerja maksimal.",
                            "Spatial Audio 3 Tahap: Pilihan mode panggung suara baru (Standard, Stage, dan Close) untuk akustik stereo yang lebih luas.",
                            "Mode Ambience Lebih Terasa: Simulasi ruang dengar akustik yang memberikan kedalaman audio saat mendengarkan lewat earphone.",
                            "Mode Kendara Lebih Fokus: Tampilan khusus Mode Mobil yang memprioritaskan pemutar audio dan pengaturan volume saat berkendara.",
                            "Pembacaan Info & Lirik Lebih Cepat: Pemindaian metadata dan pemuatan lirik internal/eksternal kini berjalan jauh lebih cepat.",
                            "Mode Boutique Bypass: Jalur audio prioritas tinggi untuk melewati efek pemrosesan bawaan beberapa produsen HP."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.4.5",
                        notes = listOf(
                            "Penyeragaman Label Kualitas Audio: Label Hi-Res dan Lossless kini tampil seragam dan akurat di seluruh kartu lagu dan layar pemutar.",
                            "Navigasi Kembali Lebih Stabil: Penyempurnaan alur tombol kembali agar tidak keluar dari aplikasi secara tidak sengaja."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.4.4",
                        notes = listOf(
                            "Pengaturan Boutique Bypass: Opsi untuk melewati pemrosesan efek suara bawaan ponsel agar suara lebih murni.",
                            "Format MP3 & OGG Lebih Stabil: Penyesuaian pemutaran format non-FLAC agar bebas jeda sunyi.",
                            "Dukungan Lirik Teks Biasa: Pemuatan lirik polos tanpa penanda waktu (timestamp) dengan tata letak rapi.",
                            "Penyegaran Layar Pencarian: Tampilan bilah pencarian baru berbentuk pill yang modern dan responsif.",
                            "Perbaikan Stabilitas: Memperbaiki masalah crash saat menggulir daftar lagu berukuran besar."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.4.3",
                        notes = listOf(
                            "Dukungan Format Audio Luas: Pemutaran lancar untuk berbagai kualitas audio dari 16-bit hingga 32-bit Float Hi-Res.",
                            "Sinkronisasi Lirik Presisi: Sorotan lirik lagu kini lebih menempel erat dengan vokal penyanyi secara alami.",
                            "Sampul Album Instan: Optimasi pemuatan gambar sampul album agar langsung tampil tanpa jeda layar hitam."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.4.2",
                        notes = listOf(
                            "Efisiensi Daya & CPU: Peningkatan efisiensi pemrosesan audio agar pemutaran lagu lebih hemat baterai dan responsif di sistem Android terbaru."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.4.0 - 1.4.1",
                        notes = listOf(
                            "Stabilitas Pemutaran Audio: Memperbaiki masalah lagu mendadak berhenti atau terputus pada beberapa tipe HP.",
                            "Perpindahan Preset Mulus: Perpindahan antar preset equalizer kini berlangsung halus tanpa muncul suara 'klik'."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.3.x Series",
                        notes = listOf(
                            "Equalizer 16-Band Profesional: Fitur AutoEq 16-band (20 Hz–16 kHz) dengan tampilan fader ala perangkat audio flagship.",
                            "Dukungan Perangkat Xiaomi & HyperOS: Optimalisasi kompatibilitas sistem pemutaran untuk perangkat Xiaomi/HyperOS.",
                            "Romanisasi Lirik Otomatis: Konversi otomatis lirik bahasa Jepang, Korea, dan Mandarin ke teks romaji/latin."
                        )
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    PatchVersionSection(
                        version = "1.2.x Series",
                        notes = listOf(
                            "Editor Terjemahan Lirik AI: Fitur AI Workbench untuk membantu mengedit dan mengoreksi terjemahan lirik.",
                            "Tampilan Terjemahan Bergaya Furigana: Penataan teks terjemahan dan romaji yang tampil rapi di atas lirik asli."
                        )
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
private fun PatchVersionSection(version: String, notes: List<String>) {
    Column {
        Text(
            text = "Versi $version",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(4.dp))
        notes.forEach { note ->
            Text(
                text = "• $note",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)
            )
        }
    }
}
