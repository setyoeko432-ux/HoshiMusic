@file:androidx.media3.common.util.UnstableApi

package com.naomi.hoshimusic

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naomi.hoshimusic.data.LocalPlaylist
import com.naomi.hoshimusic.data.PeqBand
import com.naomi.hoshimusic.data.PeqProfile
import com.naomi.hoshimusic.ui.HoshiMusicApp
import com.naomi.hoshimusic.ui.LibraryViewModel
import com.naomi.hoshimusic.ui.PlaybackViewModel
import com.naomi.hoshimusic.ui.theme.HoshiMusicTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    private val libraryViewModel by viewModels<LibraryViewModel> {
        LibraryViewModel.Factory(application)
    }
    private val playbackViewModel by viewModels<PlaybackViewModel> {
        PlaybackViewModel.Factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeConfig by remember(playbackViewModel) {
                playbackViewModel.uiState
                    .map { RootThemeConfig(it.appTheme) }
                    .distinctUntilChanged()
            }.collectAsStateWithLifecycle(
                initialValue = playbackViewModel.uiState.value.let {
                    RootThemeConfig(it.appTheme)
                }
            )

            HoshiMusicTheme(
                darkTheme = when (themeConfig.appTheme) {
                    1 -> false
                    2 -> true
                    else -> androidx.compose.foundation.isSystemInDarkTheme()
                },
            ) {
                val appPlaybackConfig by remember(playbackViewModel) {
                    playbackViewModel.uiState
                        .map {
                            RootAppPlaybackConfig(
                                translationMode = it.translationMode,
                                btGuardMode = it.btGuardMode,
                                ambienceEnabled = it.ambienceEnabled,
                                preampDb = it.preampDb,
                                spatialAudioEnabled = it.spatialAudioEnabled,
                                spatialAudioPreset = it.spatialAudioPreset,
                                peqProfiles = it.peqProfiles,
                                activePeqProfileId = it.activePeqProfileId,
                                routeProfiles = it.routeProfiles,
                            )
                        }
                        .distinctUntilChanged()
                }.collectAsStateWithLifecycle(
                    initialValue = playbackViewModel.uiState.value.let {
                        RootAppPlaybackConfig(
                            translationMode = it.translationMode,
                            btGuardMode = it.btGuardMode,
                            ambienceEnabled = it.ambienceEnabled,
                            preampDb = it.preampDb,
                            spatialAudioEnabled = it.spatialAudioEnabled,
                            spatialAudioPreset = it.spatialAudioPreset,
                            peqProfiles = it.peqProfiles,
                            activePeqProfileId = it.activePeqProfileId,
                            routeProfiles = it.routeProfiles,
                        )
                    }
                )

                var hasAudioPermission by remember { mutableStateOf(hasAudioPermission()) }
                var hasBluetoothPermission by remember { mutableStateOf(hasBluetoothConnectPermission()) }
                var pendingExport by remember { mutableStateOf<LocalPlaylist?>(null) }
                var pendingBackgroundPlaylistId by remember { mutableStateOf<String?>(null) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) { results ->
                    hasAudioPermission = hasAudioPermission()
                    // If BT was part of the request, update its state too
                    if (results.containsKey(Manifest.permission.BLUETOOTH_CONNECT)) {
                        hasBluetoothPermission = hasBluetoothConnectPermission()
                    }
                }
                val importPlaylistLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) { uri -> uri?.let(libraryViewModel::importM3u) }
                val pickPlaylistBackgroundLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    val playlistId = pendingBackgroundPlaylistId
                    if (uri != null && playlistId != null) {
                        libraryViewModel.updatePlaylistBackground(playlistId, uri)
                    }
                    pendingBackgroundPlaylistId = null
                }
                val exportPlaylistLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
                ) { uri ->
                    val playlist = pendingExport
                    if (uri != null && playlist != null) libraryViewModel.exportM3u(uri, playlist)
                    pendingExport = null
                }
                val musicFolderLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree(),
                ) { uri ->
                    uri?.let {
                        contentResolver.takePersistableUriPermission(
                            it,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                        libraryViewModel.onSelectMusicFolder(it.toString())
                    }
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) hasAudioPermission = hasAudioPermission()
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(hasAudioPermission) {
                    if (hasAudioPermission) libraryViewModel.refresh()
                }

                val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
                val searchState by libraryViewModel.searchUiState.collectAsStateWithLifecycle()
                LaunchedEffect(libraryState.songs) { playbackViewModel.updateLibrary(libraryState.songs) }

                val onRequestPermission = remember(permissionLauncher) {
                    { permissionLauncher.launch(requiredPermissions()) }
                }
                val onRequestBluetoothPermission = remember(permissionLauncher) {
                    { permissionLauncher.launch(bluetoothPermissions()) }
                }
                val onImportPlaylist = remember(importPlaylistLauncher) {
                    { importPlaylistLauncher.launch(M3U_MIME_TYPES) }
                }
                val onChangePlaylistBackground = remember(pickPlaylistBackgroundLauncher) {
                    { playlistId: String ->
                        pendingBackgroundPlaylistId = playlistId
                        pickPlaylistBackgroundLauncher.launch(arrayOf("image/*"))
                    }
                }
                val onResetPlaylistBackground = remember(libraryViewModel) {
                    { playlistId: String ->
                        libraryViewModel.updatePlaylistBackground(playlistId, null)
                    }
                }
                val onExportPlaylist = remember(exportPlaylistLauncher) {
                    { playlist: LocalPlaylist ->
                        pendingExport = playlist
                        val safeName = playlist.name.replace(INVALID_FILENAME_REGEX, "_")
                        exportPlaylistLauncher.launch("$safeName.m3u8")
                    }
                }
                val onSelectMusicFolder = remember(musicFolderLauncher) {
                    { musicFolderLauncher.launch(null) }
                }
                val onSavePeqProfile = remember(playbackViewModel) {
                    { b: List<PeqBand>, p: Float, n: String ->
                        playbackViewModel.savePeqProfile(null, b, p, n)
                        Unit
                    }
                }

                HoshiMusicApp(
                    hasAudioPermission = hasAudioPermission,
                    hasBluetoothPermission = hasBluetoothPermission,
                    libraryState = libraryState,
                    searchState = searchState,
                    playbackViewModel = playbackViewModel,
                    onRequestPermission = onRequestPermission,
                    onRequestBluetoothPermission = onRequestBluetoothPermission,
                    onRefresh = libraryViewModel::refresh,
                    onQueryChange = libraryViewModel::updateQuery,
                    onSearchScopeChange = libraryViewModel::updateSearchScope,
                    onRecordSearchHistory = libraryViewModel::recordSearchHistory,
                    onClearSearchHistory = libraryViewModel::clearSearchHistory,
                    onToggleFavorite = libraryViewModel::toggleFavorite,
                    onToggleHiddenFolder = libraryViewModel::toggleHiddenFolder,
                    onCreatePlaylist = libraryViewModel::createPlaylist,
                    onDeletePlaylist = libraryViewModel::deletePlaylist,
                    onAddSongToPlaylist = libraryViewModel::addSongToPlaylist,
                    onAddSongsToPlaylist = libraryViewModel::addSongsToPlaylist,
                    onRenamePlaylist = libraryViewModel::renamePlaylist,
                    onChangePlaylistBackground = onChangePlaylistBackground,
                    onResetPlaylistBackground = onResetPlaylistBackground,
                    onRemoveSongFromPlaylist = libraryViewModel::removeSongFromPlaylist,
                    onImportPlaylist = onImportPlaylist,
                    onExportPlaylist = onExportPlaylist,
                    onSaveQueue = libraryViewModel::saveQueue,
                    onDeleteSavedQueue = libraryViewModel::deleteSavedQueue,
                    onNoticeShown = libraryViewModel::clearNotice,
                    onSetLyricPriority = playbackViewModel::setLyricPriority,
                    onSetGaplessEnabled = playbackViewModel::setGaplessEnabled,
                    onSetNormalizationEnabled = playbackViewModel::setNormalizationEnabled,
                    onSetAppTheme = playbackViewModel::setAppTheme,
                    onSetRomanizationEnabled = playbackViewModel::setRomanizationEnabled,
                    onSetTranslationMode = playbackViewModel::setTranslationMode,
                    translationMode = appPlaybackConfig.translationMode,
                    onSelectMusicFolder = onSelectMusicFolder,
                    onSetFilterShortTracks = libraryViewModel::setFilterShortTracks,
                    onPlaySongs = playbackViewModel::playSongs,
                    onPlayNext = playbackViewModel::playNext,
                    onAddToQueue = playbackViewModel::addToQueue,
                    onMoveQueueItem = playbackViewModel::moveQueueItem,
                    onRemoveQueueItem = playbackViewModel::removeQueueItem,
                    onSeekToQueueItem = playbackViewModel::seekToQueueItem,
                    onTogglePlayback = playbackViewModel::togglePlayback,
                    onSkipNext = playbackViewModel::skipNext,
                    onSkipPrevious = playbackViewModel::skipPrevious,
                    onSeek = playbackViewModel::seekTo,
                    onToggleShuffle = playbackViewModel::toggleShuffle,
                    onCycleRepeat = playbackViewModel::cycleRepeatMode,
                    onSetPlaybackSpeed = playbackViewModel::setPlaybackSpeed,
                    onSetOutputVolume = playbackViewModel::setOutputVolume,
                    onSetDspEnabled = playbackViewModel::setDspEnabled,
                    onSelectDspPreset = playbackViewModel::setDspPreset,
                    onSaveCustomDspPreset = playbackViewModel::saveCustomDspPreset,
                    onDeleteCustomDspPreset = playbackViewModel::deleteCustomDspPreset,
                    btGuardMode = appPlaybackConfig.btGuardMode,
                    onSelectBtGuardMode = playbackViewModel::setBtGuardMode,
                    ambienceEnabled = appPlaybackConfig.ambienceEnabled,
                    onToggleAmbience = playbackViewModel::setAmbienceEnabled,
                    preampDb = appPlaybackConfig.preampDb,
                    onSetPreampDb = playbackViewModel::setPreampDb,
                    spatialAudioEnabled = appPlaybackConfig.spatialAudioEnabled,
                    onToggleSpatialAudio = playbackViewModel::setSpatialAudioEnabled,
                    spatialAudioPreset = appPlaybackConfig.spatialAudioPreset,
                    onSelectSpatialAudioPreset = playbackViewModel::setSpatialAudioPreset,
                    peqProfiles = appPlaybackConfig.peqProfiles,
                    activePeqProfileId = appPlaybackConfig.activePeqProfileId,
                    onSelectPeqProfile = playbackViewModel::setActivePeqProfile,
                    onSavePeqProfile = onSavePeqProfile,
                    onDeletePeqProfile = playbackViewModel::deletePeqProfile,
                    routeProfiles = appPlaybackConfig.routeProfiles,
                    onClearRouteProfiles = playbackViewModel::clearRouteProfiles,
                )
            }
        }
    }

    private fun hasAudioPermission(): Boolean {
        val storagePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, storagePermission) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun requiredPermissions(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.READ_MEDIA_AUDIO)
            add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }.toTypedArray()

    private fun bluetoothPermissions(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }.toTypedArray()

    private companion object {
        val INVALID_FILENAME_REGEX = Regex("[\\\\/:*?\"<>|]")
        val M3U_MIME_TYPES = arrayOf(
            "audio/x-mpegurl",
            "audio/mpegurl",
            "application/vnd.apple.mpegurl",
            "text/plain",
        )
    }
}

@Immutable
private data class RootThemeConfig(
    val appTheme: Int,
)

@Immutable
private data class RootAppPlaybackConfig(
    val translationMode: Boolean,
    val btGuardMode: Int,
    val ambienceEnabled: Boolean,
    val preampDb: Float,
    val spatialAudioEnabled: Boolean,
    val spatialAudioPreset: Int,
    val peqProfiles: List<PeqProfile>,
    val activePeqProfileId: String,
    val routeProfiles: Map<String, String>,
)
