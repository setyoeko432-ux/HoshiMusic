@file:OptIn(
    androidx.compose.animation.ExperimentalSharedTransitionApi::class,
)

package com.naomi.hoshimusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.naomi.hoshimusic.data.LibraryScanResult
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.ui.library.SongList

@Composable
internal fun SearchContent(
    searchState: SearchUiState,
    isLoading: Boolean,
    scanResult: LibraryScanResult?,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onQueryChange: (String) -> Unit,
    onScopeChange: (SearchScopeFilter) -> Unit,
    onRecordSearchHistory: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onClose: () -> Unit,
    favoriteIds: Set<String>,
    currentMediaId: String?,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onOpenActions: (Song) -> Unit,
    isVisible: Boolean = true,
) {
    val isLowDevice = LocalLowDeviceMode.current
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val resultListState = rememberLazyListState()

    LaunchedEffect(isVisible) {
        if (isVisible) {
            kotlinx.coroutines.delay(100)
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(searchState.results, searchState.scope) {
        resultListState.scrollToItem(0)
    }

    val handleClose = {
        keyboardController?.hide()
        focusManager.clearFocus()
        onClose()
    }

    BackHandler(enabled = isVisible, onBack = handleClose)

    val rootInteractionSource = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = rootInteractionSource,
                indication = null,
                onClick = {}
            )
            .windowInsetsPadding(
                WindowInsets.navigationBars.union(
                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                )
            )
            .imePadding()
    ) {
        // Material 3 Docked SearchBar terpadu (leading back + input + clear/search)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars.union(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Top)
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 2.dp,
                shadowElevation = if (isLowDevice) 0.dp else 2.dp
            ) {
                TextField(
                    value = searchState.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    leadingIcon = {
                        IconButton(onClick = handleClose) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    trailingIcon = {
                        if (searchState.query.isNotEmpty()) {
                            MotionIconButton(
                                onClick = {
                                    onQueryChange("")
                                    if (searchState.scope != SearchScopeFilter.All) {
                                        onScopeChange(SearchScopeFilter.All)
                                    }
                                },
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hapus",
                                modifier = Modifier.size(44.dp),
                                iconSize = 20.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    placeholder = {
                        Text(
                            text = "Cari lagu, artis, atau album",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (searchState.query.isNotBlank()) {
                                onRecordSearchHistory(searchState.query)
                            }
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (searchState.query.isBlank()) {
                if (searchState.recentSearches.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Pencarian Terakhir",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = onClearSearchHistory,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 32.dp)
                            ) {
                                Text(
                                    text = "Hapus semua",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(searchState.recentSearches, key = { it }, contentType = { "recent_search" }) { term ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        onQueryChange(term)
                                        onRecordSearchHistory(term)
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = term,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    shape = CircleShape,
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    border = null
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(SearchScopeFilter.entries, key = { _, filter -> filter.name }, contentType = { _, _ -> "scope_filter" }) { _, filter ->
                            val selected = searchState.scope == filter
                            FilterChip(
                                selected = selected,
                                onClick = { onScopeChange(filter) },
                                label = {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                border = null
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${searchState.results.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            val resultsShape = remember { RoundedCornerShape(24.dp) }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = resultsShape,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 16.dp)
            ) {
                when {
                    isLoading && searchState.results.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Memuat koleksi lagu...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    searchState.results.isEmpty() && scanResult is LibraryScanResult.PermissionRequired -> {
                        EmptyState(
                            icon = Icons.Rounded.MusicNote,
                            title = "Izin audio diperlukan",
                            body = "Berikan izin akses audio di tab Koleksi untuk mencari lagu."
                        )
                    }
                    searchState.results.isEmpty() && (
                        scanResult is LibraryScanResult.FolderNotConfigured ||
                            scanResult is LibraryScanResult.FolderUnreachable
                        ) -> {
                        EmptyState(
                            icon = Icons.Rounded.MusicNote,
                            title = "Folder musik belum siap",
                            body = "Pilih atau periksa folder musik di Pengaturan atau Koleksi."
                        )
                    }
                    else -> {
                        SongList(
                            songs = searchState.results,
                            favoriteIds = favoriteIds,
                            currentMediaId = currentMediaId,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            listState = resultListState,
                            onPlaySongs = { songs, index ->
                                if (searchState.query.isNotBlank()) {
                                    onRecordSearchHistory(searchState.query)
                                }
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                onPlaySongs(songs, index)
                            },
                            onToggleFavorite = onToggleFavorite,
                            onAddToQueue = onAddToQueue,
                            onOpenActions = onOpenActions,
                            emptyTitle = if (searchState.query.isBlank()) "Belum ada lagu" else "Tidak ditemukan",
                            emptyBody = if (searchState.query.isBlank()) {
                                "Tambahkan musik ke folder koleksi untuk mulai memutar."
                            } else {
                                "Coba kata kunci lain untuk hasil lebih baik."
                            }
                        )
                    }
                }
            }
        }
    }
}
