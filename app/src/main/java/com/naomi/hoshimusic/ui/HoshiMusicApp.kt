@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.animation.ExperimentalSharedTransitionApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)
@file:androidx.media3.common.util.UnstableApi

package com.naomi.hoshimusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naomi.hoshimusic.data.*
import com.naomi.hoshimusic.playback.AudioSignalPathState
import com.naomi.hoshimusic.ui.components.FastBlurMiniPlayer
import com.naomi.hoshimusic.ui.library.*
import com.naomi.hoshimusic.ui.settings.TranslationWorkbenchScreen
import com.naomi.hoshimusic.ui.motion.AppMotion
import com.naomi.hoshimusic.ui.navigation.HoshiNavigationBar
import com.naomi.hoshimusic.ui.navigation.HoshiNavigationRail
import com.naomi.hoshimusic.ui.navigation.MainScreen
import com.naomi.hoshimusic.ui.navigation.TopCircleButton
import com.naomi.hoshimusic.ui.navigation.TopSearchPillButton
import com.naomi.hoshimusic.ui.player.ForcedLandscapeScreen
import com.naomi.hoshimusic.ui.player.NowPlayingScreen
import com.naomi.hoshimusic.ui.util.LockScreenOrientation
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@androidx.media3.common.util.UnstableApi
@Composable
internal fun HoshiMusicApp(
    hasAudioPermission: Boolean,
    hasBluetoothPermission: Boolean,
    libraryState: LibraryUiState,
    searchState: SearchUiState = SearchUiState(),
    playbackViewModel: PlaybackViewModel,
    onRequestPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchScopeChange: (SearchScopeFilter) -> Unit = {},
    onRecordSearchHistory: (String) -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    onToggleFavorite: (String) -> Unit,
    onToggleHiddenFolder: (String) -> Unit,
    onCreatePlaylist: (String, List<String>) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddSongToPlaylist: (String, String) -> Unit,
    onAddSongsToPlaylist: (String, List<String>) -> Unit = { _, _ -> },
    onRenamePlaylist: (String, String) -> Unit = { _, _ -> },
    onChangePlaylistBackground: (String) -> Unit = {},
    onResetPlaylistBackground: (String) -> Unit = {},
    onRemoveSongFromPlaylist: (String, String) -> Unit,
    onImportPlaylist: () -> Unit,
    onExportPlaylist: (LocalPlaylist) -> Unit,
    onSaveQueue: (String, List<String>) -> Unit,
    onDeleteSavedQueue: (String) -> Unit,
    onNoticeShown: () -> Unit,
    onSetGaplessEnabled: (Boolean) -> Unit,
    onSetNormalizationEnabled: (Boolean) -> Unit,
    onSetAppTheme: (Int) -> Unit,
    onSetRomanizationEnabled: (Boolean) -> Unit,
    onSetTranslationMode: (Boolean) -> Unit,
    translationMode: Boolean,
    onSelectMusicFolder: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onSeekToQueueItem: (Int) -> Unit,
    onTogglePlayback: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetOutputVolume: (Float) -> Unit,
    onSetDspEnabled: (Boolean) -> Unit,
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
) {
    val shellPlaybackFlow = remember(playbackViewModel) {
        playbackViewModel.uiState.map { s ->
            s.copy(
                title = "",
                artist = "",
                artworkUri = null,
                isPlaying = false,
                durationMs = 0L,
                shuffleEnabled = false,
                repeatMode = 0,
                playbackSpeed = 1f,
                outputVolume = 1f,
                lyrics = com.naomi.hoshimusic.data.LyricsResult(),
                queueSongs = emptyList(),
                queueMediaIds = emptyList(),
                currentQueueIndex = 0,
                signalPath = AudioSignalPathState()
            )
        }.distinctUntilChanged()
    }
    val playbackState by shellPlaybackFlow.collectAsStateWithLifecycle(
        initialValue = playbackViewModel.uiState.value.copy(
            title = "",
            artist = "",
            artworkUri = null,
            isPlaying = false,
            durationMs = 0L,
            shuffleEnabled = false,
            repeatMode = 0,
            playbackSpeed = 1f,
            outputVolume = 1f,
            lyrics = com.naomi.hoshimusic.data.LyricsResult(),
            queueSongs = emptyList(),
            queueMediaIds = emptyList(),
            currentQueueIndex = 0,
            signalPath = AudioSignalPathState()
        )
    )
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var activeMainScreen by rememberSaveable { mutableStateOf(MainScreen.Home) }
    var activePlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var playlistReturnScreen by rememberSaveable { mutableStateOf<MainScreen?>(null) }
    val songListState = rememberLazyListState()
    val homeListState = rememberLazyListState()
    val playlistDetailListState = rememberLazyListState()
    var isMiniPlayerDismissed by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val onShowMiniPlayer = { isMiniPlayerDismissed = false }

    // Reset dismissal when track changes
    LaunchedEffect(playbackState.mediaId) {
        onShowMiniPlayer()
    }

    val currentSong = remember(playbackState.mediaId, libraryState.songs) {
        libraryState.songs.find { it.stableId == playbackState.mediaId }
    }

    CompositionLocalProvider(LocalLowDeviceMode provides playbackState.lowDeviceFeatureEnabled) {
        if (playbackState.landscapeDualPaneEnabled) {
            LockScreenOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
            val fullPlaybackState by playbackViewModel.uiState.collectAsStateWithLifecycle()
            val queueEntries = remember(fullPlaybackState.queueSongs) {
                fullPlaybackState.queueSongs.mapIndexed { index, song -> index to song }
            }
            ForcedLandscapeScreen(
                viewModel = playbackViewModel,
                currentSong = currentSong,
                isFavorite = currentSong?.stableId in libraryState.favoriteIds,
                queueEntries = queueEntries,
                onExitLandscape = { playbackViewModel.setLandscapeDualPaneEnabled(false) },
                onTogglePlayback = onTogglePlayback,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                onSeek = onSeek,
                onToggleFavorite = { currentSong?.let { onToggleFavorite(it.stableId) } },
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                displayMode = playbackState.displayMode
            )
        } else {
            val isLowDevice = LocalLowDeviceMode.current
            SharedTransitionLayout {
                AnimatedContent(
                    targetState = showPlayer,
                    transitionSpec = {
                        if (isLowDevice) {
                            fadeIn(tween(AppMotion.DURATION_FADE_LOW)) togetherWith
                                fadeOut(tween(AppMotion.DURATION_FADE_LOW))
                        } else {
                            fadeIn(tween(durationMillis = 200, easing = AppMotion.EASING)) togetherWith
                                fadeOut(tween(durationMillis = 160, easing = AppMotion.EASING))
                        }
                    },
                    label = "playerTransition"
                ) { isPlayerOpen ->
                    if (isPlayerOpen) {
                        val animatedVisibilityScope = this@AnimatedContent
                        NowPlayingScreen(
                            viewModel = playbackViewModel,
                            currentSong = currentSong,
                            allSongs = libraryState.songs,
                            isFavorite = currentSong?.stableId in libraryState.favoriteIds,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onBack = { showPlayer = false },
                            onToggleFavorite = { currentSong?.let { onToggleFavorite(it.stableId) } },
                            onTogglePlayback = onTogglePlayback,
                            onSkipNext = onSkipNext,
                            onSkipPrevious = onSkipPrevious,
                            onSeek = onSeek,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onMoveQueueItem = onMoveQueueItem,
                            onRemoveQueueItem = onRemoveQueueItem,
                            onSeekToQueueItem = onSeekToQueueItem,
                            onSaveQueue = onSaveQueue,
                            onSetPlaybackSpeed = onSetPlaybackSpeed,
                            onSetOutputVolume = onSetOutputVolume,
                            landscapeDualPaneEnabled = playbackState.landscapeDualPaneEnabled,
                            displayMode = playbackState.displayMode
                        )
                    } else {
                        val animatedVisibilityScope = this@AnimatedContent
                        LibraryHome(
                            hasAudioPermission = hasAudioPermission,
                            onRequestPermission = onRequestPermission,
                            libraryState = libraryState,
                            searchState = searchState,
                            playbackState = playbackState,
                            playbackViewModel = playbackViewModel,
                            hasBluetoothPermission = hasBluetoothPermission,
                            onRequestBluetoothPermission = onRequestBluetoothPermission,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = animatedVisibilityScope,
                            activeMainScreen = activeMainScreen,
                            onActiveMainScreenChange = { activeMainScreen = it },
                            homeListState = homeListState,
                            playlistDetailListState = playlistDetailListState,
                            activePlaylistId = activePlaylistId,
                            onOpenPlaylist = { playlistId ->
                                if (activePlaylistId != playlistId) {
                                    coroutineScope.launch { playlistDetailListState.scrollToItem(0) }
                                }
                                activePlaylistId = playlistId
                            },
                            onClosePlaylist = {
                                activePlaylistId = null
                            },
                            songListState = songListState,
                            isMiniPlayerDismissed = isMiniPlayerDismissed,
                            onDismissMiniPlayer = { isMiniPlayerDismissed = true },
                            onOpenPlayer = { showPlayer = true },
                            onRefresh = onRefresh,
                            onQueryChange = onQueryChange,
                            onSearchScopeChange = onSearchScopeChange,
                            onRecordSearchHistory = onRecordSearchHistory,
                            onClearSearchHistory = onClearSearchHistory,
                            onToggleFavorite = onToggleFavorite,
                            onToggleHiddenFolder = onToggleHiddenFolder,
                            onCreatePlaylist = onCreatePlaylist,
                            onDeletePlaylist = onDeletePlaylist,
                            onAddSongToPlaylist = onAddSongToPlaylist,
                            onAddSongsToPlaylist = onAddSongsToPlaylist,
                            onRenamePlaylist = onRenamePlaylist,
                            onChangePlaylistBackground = onChangePlaylistBackground,
                            onResetPlaylistBackground = onResetPlaylistBackground,
                            onRemoveSongFromPlaylist = onRemoveSongFromPlaylist,
                            onImportPlaylist = onImportPlaylist,
                            onExportPlaylist = onExportPlaylist,
                            onDeleteSavedQueue = onDeleteSavedQueue,
                            onSetGaplessEnabled = onSetGaplessEnabled,
                            onSetNormalizationEnabled = onSetNormalizationEnabled,
                            onSetAppTheme = onSetAppTheme,
                            onSetRomanizationEnabled = onSetRomanizationEnabled,
                            onSetTranslationMode = onSetTranslationMode,
                            translationMode = translationMode,
                            onSelectMusicFolder = onSelectMusicFolder,
                            onPlaySongs = { songs, index ->
                                val selectedId = songs.getOrNull(index)?.stableId
                                val livePlayback = playbackViewModel.uiState.value
                                val sameQueueContext = livePlayback.queueMediaIds.size == songs.size &&
                                    livePlayback.currentQueueIndex == index &&
                                    songs.indices.all { i -> livePlayback.queueMediaIds[i] == songs[i].stableId }
                                if (selectedId != null && selectedId == livePlayback.mediaId && sameQueueContext) {
                                    onShowMiniPlayer()
                                    showPlayer = true // [V18]: Smart Action - Open full player on same-song tap
                                } else {
                                    onShowMiniPlayer()
                                    onPlaySongs(songs, index)
                                }
                            },
                            onPlayNext = { song ->
                                onShowMiniPlayer()
                                onPlayNext(song)
                            },
                            onAddToQueue = onAddToQueue,
                            onTogglePlayback = onTogglePlayback,
                            onSkipNext = onSkipNext,
                            onSkipPrevious = onSkipPrevious,
                            onSeek = onSeek,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onSetPlaybackSpeed = onSetPlaybackSpeed,
                            onSetOutputVolume = onSetOutputVolume,
                            onSetDspEnabled = onSetDspEnabled,
                            onSelectDspPreset = onSelectDspPreset,
                            onSaveCustomDspPreset = onSaveCustomDspPreset,
                            onDeleteCustomDspPreset = onDeleteCustomDspPreset,
                            btGuardMode = btGuardMode,
                            onSelectBtGuardMode = onSelectBtGuardMode,
                            ambienceEnabled = ambienceEnabled,
                            onToggleAmbience = onToggleAmbience,
                            spatialAudioEnabled = spatialAudioEnabled,
                            onToggleSpatialAudio = onToggleSpatialAudio,
                            spatialAudioPreset = spatialAudioPreset,
                            onSelectSpatialAudioPreset = onSelectSpatialAudioPreset,
                            onToggleLandscapeDualPane = { playbackViewModel.setLandscapeDualPaneEnabled(it) }
                        )
                    }
                }
            }
        }

        if (libraryState.notice != null) {
            AlertDialog(
                onDismissRequest = onNoticeShown,
                title = { Text("Informasi") },
                text = { Text(libraryState.notice) },
                confirmButton = { TextButton(onClick = onNoticeShown) { Text("OK") } }
            )
        }
    }
}

private val BottomNavigationScreens = listOf(
    MainScreen.Home,
    MainScreen.Library,
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun LibraryHome(
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    libraryState: LibraryUiState,
    searchState: SearchUiState,
    playbackState: PlaybackUiState,
    playbackViewModel: PlaybackViewModel,
    hasBluetoothPermission: Boolean,
    onRequestBluetoothPermission: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    activeMainScreen: MainScreen,
    onActiveMainScreenChange: (MainScreen) -> Unit,
    activePlaylistId: String?,
    onOpenPlaylist: (String) -> Unit,
    onClosePlaylist: () -> Unit,
    songListState: androidx.compose.foundation.lazy.LazyListState,
    homeListState: androidx.compose.foundation.lazy.LazyListState,
    playlistDetailListState: androidx.compose.foundation.lazy.LazyListState,
    isMiniPlayerDismissed: Boolean,
    onDismissMiniPlayer: () -> Unit,
    onOpenPlayer: () -> Unit,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchScopeChange: (SearchScopeFilter) -> Unit = {},
    onRecordSearchHistory: (String) -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    onToggleFavorite: (String) -> Unit,
    onToggleHiddenFolder: (String) -> Unit,
    onCreatePlaylist: (String, List<String>) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddSongToPlaylist: (String, String) -> Unit,
    onAddSongsToPlaylist: (String, List<String>) -> Unit = { _, _ -> },
    onRenamePlaylist: (String, String) -> Unit = { _, _ -> },
    onChangePlaylistBackground: (String) -> Unit = {},
    onResetPlaylistBackground: (String) -> Unit = {},
    onRemoveSongFromPlaylist: (String, String) -> Unit,
    onImportPlaylist: () -> Unit,
    onExportPlaylist: (LocalPlaylist) -> Unit,
    onDeleteSavedQueue: (String) -> Unit,
    onSetGaplessEnabled: (Boolean) -> Unit,
    onSetNormalizationEnabled: (Boolean) -> Unit,
    onSetAppTheme: (Int) -> Unit,
    onSetRomanizationEnabled: (Boolean) -> Unit,
    onSetTranslationMode: (Boolean) -> Unit,
    translationMode: Boolean,
    onSelectMusicFolder: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onTogglePlayback: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetOutputVolume: (Float) -> Unit,
    onSetDspEnabled: (Boolean) -> Unit,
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
    onToggleLandscapeDualPane: (Boolean) -> Unit,
) {
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var previousTabBeforeSettings by rememberSaveable { mutableStateOf(MainScreen.Home) }
    var selectedSettingsCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }

    LaunchedEffect(activeMainScreen) {
        if (activeMainScreen != MainScreen.Settings && activeMainScreen != MainScreen.TranslationWorkbench) {
            selectedSettingsCategory = null
        }
    }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var seededPlaylistSong by remember { mutableStateOf<Song?>(null) }

    val closeSearch = {
        showSearch = false
    }

    LaunchedEffect(showSearch) {
        if (!showSearch && (searchState.query.isNotEmpty() || searchState.scope != SearchScopeFilter.All)) {
            kotlinx.coroutines.delay(220)
            if (searchState.query.isNotEmpty()) onQueryChange("")
            if (searchState.scope != SearchScopeFilter.All) onSearchScopeChange(SearchScopeFilter.All)
        }
    }

    // [V31]: Improved Back Navigation logic to prevent accidental app exit.
    // SearchContent owns its own BackHandler inside AnimatedVisibility so it takes precedence over nested screens.
    // If not on Home tab, go back to previous logical screen.
    BackHandler(enabled = !showSearch && activeMainScreen != MainScreen.Home) {
        when (activeMainScreen) {
            MainScreen.TranslationWorkbench -> onActiveMainScreenChange(MainScreen.Settings)
            MainScreen.Settings -> {
                if (selectedSettingsCategory != null) {
                    selectedSettingsCategory = null
                } else {
                    onActiveMainScreenChange(previousTabBeforeSettings)
                }
            }
            else -> onActiveMainScreenChange(MainScreen.Home)
        }
    }

    val activeDetailPlaylist = remember(activePlaylistId, libraryState.playlists) {
        activePlaylistId?.let { id -> libraryState.playlists.find { it.id == id } }
    }
    var renderedDetailPlaylist by remember { mutableStateOf<LocalPlaylist?>(null) }
    if (activeDetailPlaylist != null) {
        renderedDetailPlaylist = activeDetailPlaylist
    }
    val hideBars = activeMainScreen == MainScreen.TranslationWorkbench
    val isMiniPlayerVisible = playbackState.mediaId != null && !isMiniPlayerDismissed
    val isLowDevice = LocalLowDeviceMode.current

    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
    Box(modifier = Modifier.fillMaxSize()) {
        val useNavRail = screenWidthDp >= 600.dp && !playbackState.landscapeDualPaneEnabled && !hideBars
        Scaffold(
            topBar = {
                if (!hideBars) {
                    HoshiTopAppBar(
                        activeScreen = activeMainScreen,
                        onSearchClick = { showSearch = true },
                        onSettingsClick = {
                            if (activeMainScreen == MainScreen.Home || activeMainScreen == MainScreen.Library) {
                                previousTabBeforeSettings = activeMainScreen
                            }
                            onActiveMainScreenChange(MainScreen.Settings)
                        },
                        onBackClick = {
                            when (activeMainScreen) {
                                MainScreen.TranslationWorkbench -> onActiveMainScreenChange(MainScreen.Settings)
                                MainScreen.Settings -> {
                                    if (selectedSettingsCategory != null) {
                                        selectedSettingsCategory = null
                                    } else {
                                        onActiveMainScreenChange(previousTabBeforeSettings)
                                    }
                                }
                                else -> onActiveMainScreenChange(MainScreen.Home)
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (!playbackState.landscapeDualPaneEnabled && !hideBars && !useNavRail) {
                    HoshiNavigationBar(
                        screens = BottomNavigationScreens,
                        activeScreen = activeMainScreen,
                        onSelectScreen = onActiveMainScreenChange
                    )
                }
            }
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (useNavRail) {
                    HoshiNavigationRail(
                        screens = BottomNavigationScreens,
                        activeScreen = activeMainScreen,
                        onSelectScreen = onActiveMainScreenChange
                    )
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
            androidx.compose.animation.AnimatedContent(
                targetState = activeMainScreen,
                transitionSpec = {
                    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    if (isLowDevice) {
                        slideInHorizontally(
                            animationSpec = tween(
                                durationMillis = AppMotion.DURATION_SCREEN_LOW,
                                easing = AppMotion.EASING
                            )
                        ) { direction * it / 8 } togetherWith slideOutHorizontally(
                            animationSpec = tween(
                                durationMillis = AppMotion.DURATION_SCREEN_LOW,
                                easing = AppMotion.EASING
                            )
                        ) { -direction * it / 8 }
                    } else {
                        (slideInHorizontally(
                            animationSpec = tween(
                                durationMillis = AppMotion.DURATION_SCREEN,
                                easing = AppMotion.EASING
                            )
                        ) { direction * it / 8 } + fadeIn(
                            animationSpec = tween(AppMotion.DURATION_FADE)
                        )) togetherWith (slideOutHorizontally(
                            animationSpec = tween(
                                durationMillis = AppMotion.DURATION_SCREEN,
                                easing = AppMotion.EASING
                            )
                        ) { -direction * it / 8 } + fadeOut(
                            animationSpec = tween(AppMotion.DURATION_FADE)
                        ))
                    }
                },
                label = "mainScreenTransition"
            ) { screen ->
                val animatedVisibilityScope = this@AnimatedContent
                when (screen) {
                    MainScreen.Home -> {
                        HomeContent(
                            libraryState = libraryState,
                            listState = homeListState,
                            onSearchClick = { showSearch = true },
                            onPlaySongs = onPlaySongs,
                            onOpenPlaylist = onOpenPlaylist,
                            onToggleFavorite = onToggleFavorite,
                            onOpenLibrary = { onActiveMainScreenChange(MainScreen.Library) },
                            bottomContentPadding = if (isMiniPlayerVisible) 120.dp else 32.dp
                        )
                    }
                    MainScreen.Library -> {
                        LibraryContent(
                            hasAudioPermission = hasAudioPermission,
                            onRequestPermission = onRequestPermission,
                            onSelectMusicFolder = onSelectMusicFolder,
                            libraryState = libraryState,
                            onRefresh = onRefresh,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            songListState = songListState,
                            playlistDetailListState = playlistDetailListState,
                            onPlaySongs = onPlaySongs,
                            onToggleFavorite = onToggleFavorite,
                            onAddToQueue = onAddToQueue,
                            onOpenActions = { actionSong = it },
                            onToggleHiddenFolder = onToggleHiddenFolder,
                            onCreatePlaylist = { seededPlaylistSong = null; showCreatePlaylist = true },
                            onImportPlaylist = onImportPlaylist,
                            onOpenPlaylist = { onOpenPlaylist(it.id) },
                            onExportPlaylist = onExportPlaylist,
                            onDeletePlaylist = onDeletePlaylist,
                            onDeleteSavedQueue = onDeleteSavedQueue,
                            onAddSongsToPlaylist = onAddSongsToPlaylist,
                            onRenamePlaylist = onRenamePlaylist,
                            onChangePlaylistBackground = onChangePlaylistBackground,
                            onResetPlaylistBackground = onResetPlaylistBackground,
                            onRemoveSongFromPlaylist = onRemoveSongFromPlaylist,
                            playbackMediaId = playbackState.mediaId,
                            activePlaylistId = null,
                            onClosePlaylist = onClosePlaylist
                        )
                    }
                    MainScreen.Settings -> {
                        SettingsContent(
                            hasBluetoothPermission = hasBluetoothPermission,
                            onRequestBluetoothPermission = onRequestBluetoothPermission,
                            gaplessEnabled = playbackState.gaplessEnabled,
                            onToggleGapless = onSetGaplessEnabled,
                            normalizationEnabled = playbackState.normalizationEnabled,
                            onToggleNormalization = onSetNormalizationEnabled,
                            appTheme = playbackState.appTheme,
                            onSetAppTheme = onSetAppTheme,
                            romanizationEnabled = playbackState.romanizationEnabled,
                            onToggleRomanization = onSetRomanizationEnabled,
                            translationMode = translationMode,
                            onToggleTranslationMode = onSetTranslationMode,
                            selectedMusicFolder = libraryState.selectedMusicFolder,
                            onSelectMusicFolder = onSelectMusicFolder,
                            landscapeDualPaneEnabled = playbackState.landscapeDualPaneEnabled,
                            onToggleLandscapeDualPane = onToggleLandscapeDualPane,
                            lowDeviceFeatureEnabled = playbackState.lowDeviceFeatureEnabled,
                            onToggleLowDeviceFeature = playbackViewModel::setLowDeviceFeatureEnabled,
                            dspEnabled = playbackState.dspEnabled,
                            onSetDspEnabled = onSetDspEnabled,
                            dspPresetId = playbackState.dspPresetId,
                            customDspPresets = playbackState.customDspPresets,
                            onSelectDspPreset = onSelectDspPreset,
                            onSaveCustomDspPreset = onSaveCustomDspPreset,
                            onDeleteCustomDspPreset = onDeleteCustomDspPreset,
                            btGuardMode = btGuardMode,
                            onSelectBtGuardMode = onSelectBtGuardMode,
                            ambienceEnabled = ambienceEnabled,
                            onToggleAmbience = onToggleAmbience,
                            spatialAudioEnabled = spatialAudioEnabled,
                            onToggleSpatialAudio = onToggleSpatialAudio,
                            spatialAudioPreset = spatialAudioPreset,
                            onSelectSpatialAudioPreset = onSelectSpatialAudioPreset,
                            autoSkipIntroOutro = playbackState.autoSkipIntroOutro,
                            onToggleAutoSkip = { playbackViewModel.setAutoSkipIntroOutro(it) },
                            boutiqueBypassEnabled = playbackState.boutiqueBypassEnabled,
                            onToggleBoutiqueBypass = { playbackViewModel.setBoutiqueBypassEnabled(it) },
                            lowLatencyAudioEnabled = playbackState.lowLatencyAudioEnabled,
                            onToggleLowLatencyAudio = { playbackViewModel.setLowLatencyAudioEnabled(it) },
                            onActiveMainScreenChange = onActiveMainScreenChange,
                            selectedCategory = selectedSettingsCategory,
                            onSelectCategory = { selectedSettingsCategory = it }
                        )
                    }
                    MainScreen.TranslationWorkbench -> {
                        TranslationWorkbenchScreen(
                            libraryState = libraryState,
                            playbackViewModel = playbackViewModel,
                            onBack = { onActiveMainScreenChange(MainScreen.Settings) }
                        )
                    }
                }
            }

            BackHandler(enabled = activeDetailPlaylist != null) { onClosePlaylist() }

            androidx.compose.animation.AnimatedVisibility(
                visible = activeDetailPlaylist != null,
                enter = if (isLowDevice) {
                    slideInHorizontally(tween(AppMotion.DURATION_SCREEN_LOW, easing = AppMotion.EASING)) { it / 8 }
                } else {
                    fadeIn(tween(AppMotion.DURATION_FADE)) +
                        slideInHorizontally(tween(AppMotion.DURATION_SCREEN, easing = AppMotion.EASING)) { it / 6 } +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(AppMotion.DURATION_SCREEN, easing = AppMotion.EASING))
                },
                exit = if (isLowDevice) {
                    slideOutHorizontally(tween(AppMotion.DURATION_SCREEN_LOW, easing = AppMotion.EASING)) { it / 8 }
                } else {
                    fadeOut(tween(AppMotion.DURATION_FADE)) +
                        slideOutHorizontally(tween(AppMotion.DURATION_SCREEN, easing = AppMotion.EASING)) { it / 6 } +
                        scaleOut(targetScale = 0.96f, animationSpec = tween(AppMotion.DURATION_SCREEN, easing = AppMotion.EASING))
                }
            ) {
                renderedDetailPlaylist?.let { playlist ->
                    PlaylistDetail(
                        playlist = playlist,
                        songs = libraryState.songs,
                        favoriteIds = libraryState.favoriteIds,
                        currentMediaId = playbackState.mediaId,
                        listState = playlistDetailListState,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = this@AnimatedVisibility,
                        onBack = onClosePlaylist,
                        onPlaySongs = onPlaySongs,
                        onToggleFavorite = onToggleFavorite,
                        onAddToQueue = onAddToQueue,
                        onAddSongs = { songIds -> onAddSongsToPlaylist(playlist.id, songIds) },
                        onRename = { newName -> onRenamePlaylist(playlist.id, newName) },
                        onChangeBackground = { onChangePlaylistBackground(playlist.id) },
                        onResetBackground = if (!playlist.backgroundUri.isNullOrBlank()) {
                            { onResetPlaylistBackground(playlist.id) }
                        } else null,
                        onExport = { onExportPlaylist(playlist) },
                        onRemoveSong = { songId -> onRemoveSongFromPlaylist(playlist.id, songId) }
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isMiniPlayerVisible,
                enter = if (isLowDevice) {
                    slideInVertically(
                        animationSpec = tween(durationMillis = AppMotion.DURATION_FADE_LOW, easing = AppMotion.EASING),
                        initialOffsetY = { it }
                    )
                } else {
                    slideInVertically(initialOffsetY = { it / 2 }) + fadeIn()
                },
                exit = if (isLowDevice) {
                    slideOutVertically(
                        animationSpec = tween(durationMillis = AppMotion.DURATION_FADE_LOW, easing = AppMotion.EASING),
                        targetOffsetY = { it }
                    )
                } else {
                    slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 600.dp)
            ) {
                Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    FastBlurMiniPlayer(
                        viewModel = playbackViewModel,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onOpenPlayer = onOpenPlayer,
                        onTogglePlayback = onTogglePlayback,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        onSeek = onSeek,
                        onDismiss = onDismissMiniPlayer
                    )
                }
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = showSearch,
            enter = if (isLowDevice) {
                slideInVertically(tween(AppMotion.DURATION_SCREEN_LOW, easing = AppMotion.EASING)) { -it / 12 }
            } else {
                fadeIn(tween(AppMotion.DURATION_FADE)) + slideInVertically(tween(AppMotion.DURATION_SCREEN, easing = AppMotion.EASING)) { -it / 20 }
            },
            exit = if (isLowDevice) {
                slideOutVertically(tween(AppMotion.DURATION_SCREEN_LOW, easing = AppMotion.EASING)) { -it / 12 }
            } else {
                fadeOut(tween(AppMotion.DURATION_FADE)) + slideOutVertically(tween(AppMotion.DURATION_SCREEN, easing = AppMotion.EASING)) { -it / 20 }
            }
        ) {
            SearchContent(
                searchState = searchState,
                isLoading = libraryState.isLoading,
                scanResult = libraryState.scanResult,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = this@AnimatedVisibility,
                onQueryChange = onQueryChange,
                onScopeChange = onSearchScopeChange,
                onRecordSearchHistory = onRecordSearchHistory,
                onClearSearchHistory = onClearSearchHistory,
                onClose = closeSearch,
                favoriteIds = libraryState.favoriteIds,
                currentMediaId = playbackState.mediaId,
                onPlaySongs = onPlaySongs,
                onToggleFavorite = onToggleFavorite,
                onAddToQueue = onAddToQueue,
                onOpenActions = { actionSong = it },
                isVisible = showSearch
            )
        }
    }
    }

    actionSong?.let { song ->
        SongActionsSheet(
            song = song,
            isFavorite = song.stableId in libraryState.favoriteIds,
            playlists = libraryState.playlists,
            onDismiss = { actionSong = null },
            onPlayNext = { onPlayNext(song) },
            onAddQueue = { onAddToQueue(song) },
            onToggleFavorite = { onToggleFavorite(song.stableId) },
            onAddToPlaylist = { playlistId -> onAddSongToPlaylist(playlistId, song.stableId) },
            onRequestNewPlaylist = { seededPlaylistSong = song; showCreatePlaylist = true }
        )
    }

    if (showCreatePlaylist) {
        CreatePlaylistDialog(
            seededSong = seededPlaylistSong,
            onDismiss = { showCreatePlaylist = false },
            onCreate = onCreatePlaylist
        )
    }
}

@Composable
private fun HoshiTopAppBar(
    activeScreen: MainScreen,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onBackClick: () -> Unit,
) {
    val isLowDevice = LocalLowDeviceMode.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars.union(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                )
                .heightIn(min = 68.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            androidx.compose.animation.AnimatedContent(
                targetState = activeScreen,
                transitionSpec = {
                    val duration = if (isLowDevice) AppMotion.DURATION_FADE_LOW else AppMotion.DURATION_FADE
                    fadeIn(animationSpec = tween(duration)) togetherWith
                        fadeOut(animationSpec = tween(duration))
                },
                label = "topAppBarContentTransition"
            ) { screen ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (screen) {
                        MainScreen.Home -> {
                            Spacer(Modifier.weight(1f))
                            TopSearchPillButton(onClick = onSearchClick)
                            Spacer(Modifier.width(8.dp))
                            TopCircleButton(Icons.Rounded.Settings, "Pengaturan", onSettingsClick)
                        }
                        MainScreen.Library -> {
                            Text(
                                text = "Koleksi",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 4.dp).weight(1f)
                            )
                            TopSearchPillButton(onClick = onSearchClick)
                            Spacer(Modifier.width(8.dp))
                            TopCircleButton(Icons.Rounded.Settings, "Pengaturan", onSettingsClick)
                        }
                        MainScreen.Settings,
                        MainScreen.TranslationWorkbench -> {
                            TopCircleButton(
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali",
                                onClick = onBackClick
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when (screen) {
                                    MainScreen.Settings -> "Pengaturan"
                                    MainScreen.TranslationWorkbench -> "Workbench Editor"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
