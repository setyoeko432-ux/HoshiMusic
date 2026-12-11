package com.naomi.hoshimusic.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.naomi.hoshimusic.data.LibraryScanResult
import com.naomi.hoshimusic.data.LocalPlaylist
import com.naomi.hoshimusic.data.MusicRepository
import com.naomi.hoshimusic.data.PlayStat
import com.naomi.hoshimusic.data.PlaylistFileRepository
import com.naomi.hoshimusic.data.SavedQueue
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.data.UserPreferences
import com.naomi.hoshimusic.domain.MusicGroup
import com.naomi.hoshimusic.domain.MusicGrouping
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.webkit.MimeTypeMap
import java.io.File
import java.text.Normalizer

@Immutable
private data class LibraryStatus(
    val query: String,
    val isLoading: Boolean,
    val scanResult: LibraryScanResult?,
    val errorMessage: String?,
    val notice: String?,
)

private data class PersistedLibrary(
    val favoriteIds: Set<String>,
    val hiddenFolders: Set<String>,
    val playlists: List<LocalPlaylist>,
    val savedQueues: List<SavedQueue>,
    val filterShortTracks: Boolean,
    val musicFolderUri: String?,
    val totalListeningTimeMs: Long,
)

internal class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MusicRepository(application.applicationContext)
    private val preferences = UserPreferences(application.applicationContext)
    private val playlistFiles = PlaylistFileRepository(application.applicationContext)
    private val songs = MutableStateFlow<List<Song>>(emptyList())
    private val query = MutableStateFlow("")
    private val searchScope = MutableStateFlow(SearchScopeFilter.All)
    private val recentSearches = MutableStateFlow<List<String>>(emptyList())
    private val isLoading = MutableStateFlow(false)
    private val scanResult = MutableStateFlow<LibraryScanResult?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val notice = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            repository.allSongs.collect { songs.value = it }
        }
    }

    private val status = combine(isLoading, scanResult, errorMessage, notice) {
            loading, scan, error, activeNotice ->
        LibraryStatus("", loading, scan, error, activeNotice)
    }

    private val persisted = combine(
        preferences.favoriteSongIds,
        preferences.hiddenFolders,
        preferences.playlists,
        preferences.savedQueues,
        preferences.filterShortTracks,
        preferences.musicFolderUri,
        preferences.totalListeningTimeMs
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        PersistedLibrary(
            favoriteIds = args[0] as Set<String>,
            hiddenFolders = args[1] as Set<String>,
            playlists = args[2] as List<LocalPlaylist>,
            savedQueues = args[3] as List<SavedQueue>,
            filterShortTracks = args[4] as Boolean,
            musicFolderUri = args[5] as String?,
            totalListeningTimeMs = args[6] as Long
        )
    }

    private data class DerivedLibraryLists(
        val carouselSongs: List<Song> = emptyList(),
        val recentlyAdded: List<Song> = emptyList(),
        val albumGroups: List<MusicGroup> = emptyList(),
        val artistGroups: List<MusicGroup> = emptyList(),
        val genreGroups: List<MusicGroup> = emptyList(),
        val songsById: Map<String, Song> = emptyMap(),
    )

    // PERF: statistik hanya bergantung pada daftar lagu. Dipisah dari combine utama
    // agar peta O(n) ini TIDAK dihitung ulang pada setiap ketikan query pencarian.
    private val playStats = songs.map { list ->
        list.associate { it.stableId to PlayStat(it.playCount, it.lastPlayedAtMs) }
    }.flowOn(Dispatchers.Default)

    // PERF: pengelompokan album/artis/genre/carousel hanya bergantung pada daftar lagu
    // dan diproses di Dispatchers.Default agar Main thread tidak terblokir saat komposisi.
    private val derivedCatalog = songs.map { list ->
        if (list.isEmpty()) {
            DerivedLibraryLists()
        } else {
            DerivedLibraryLists(
                carouselSongs = list.groupBy { it.album.ifBlank { it.title } }
                    .map { it.value.first() }
                    .take(10),
                recentlyAdded = list.sortedByDescending { it.dateAddedMs }.take(10),
                albumGroups = MusicGrouping.albumGroups(list),
                artistGroups = MusicGrouping.artistGroups(list),
                genreGroups = MusicGrouping.genreGroups(list),
                songsById = list.associateBy { it.stableId }
            )
        }
    }.flowOn(Dispatchers.Default)

    private data class DerivedLibraryContent(
        val songs: List<Song>,
        val visibleSongs: List<Song>,
        val hasHiddenByFilter: Boolean,
        val saved: PersistedLibrary,
        val statsMap: Map<String, PlayStat>,
        val catalog: DerivedLibraryLists,
        val recentlyPlayed: List<Song>,
        val frequentlyPlayed: List<Song>,
        val folderGroups: List<MusicGroup>,
        val favoriteSongs: List<Song>,
    )

    // PERF: semua derivasi yang tidak bergantung pada query pencarian atau notice
    // diproses di hulu agar ketikan search / toast notice tidak menghitung ulang grup/favorit/riwayat.
    private val derivedLibrary = combine(songs, persisted, playStats, derivedCatalog) {
            allSongs, saved, statsMap, catalog ->
        var visibleSongs = allSongs.filterNot { it.folder in saved.hiddenFolders }

        val totalBeforeFilter = visibleSongs.size
        if (saved.filterShortTracks) {
            visibleSongs = visibleSongs.filter { it.durationMs >= 30_000L }
        }
        val hasHiddenByFilter = totalBeforeFilter > visibleSongs.size

        val recentlyPlayed = statsMap.entries
            .filter { it.value.lastPlayedAtMs > 0 }
            .sortedByDescending { it.value.lastPlayedAtMs }
            .take(10)
            .mapNotNull { catalog.songsById[it.key] }

        val frequentlyPlayed = statsMap.entries
            .filter { it.value.playCount > 0 }
            .sortedByDescending { it.value.playCount }
            .take(5)
            .mapNotNull { catalog.songsById[it.key] }

        val folderGroups = MusicGrouping.folderGroups(
            if (saved.hiddenFolders.isEmpty()) allSongs
            else allSongs.filter { it.folder !in saved.hiddenFolders }
        )

        val favoriteSongs = if (saved.favoriteIds.isEmpty()) {
            emptyList()
        } else {
            allSongs.filter { it.stableId in saved.favoriteIds }
        }

        DerivedLibraryContent(
            songs = allSongs,
            visibleSongs = visibleSongs,
            hasHiddenByFilter = hasHiddenByFilter,
            saved = saved,
            statsMap = statsMap,
            catalog = catalog,
            recentlyPlayed = recentlyPlayed,
            frequentlyPlayed = frequentlyPlayed,
            folderGroups = folderGroups,
            favoriteSongs = favoriteSongs,
        )
    }.flowOn(Dispatchers.Default)

    val uiState = combine(derivedLibrary, status) { content, activeStatus ->
        LibraryUiState(
            songs = content.songs,
            filteredSongs = content.visibleSongs,
            favoriteIds = content.saved.favoriteIds,
            hiddenFolders = content.saved.hiddenFolders,
            playlists = content.saved.playlists,
            savedQueues = content.saved.savedQueues,
            playStats = content.statsMap,
            songsById = content.catalog.songsById,
            recentlyPlayed = content.recentlyPlayed,
            frequentlyPlayed = content.frequentlyPlayed,
            carouselSongs = content.catalog.carouselSongs,
            recentlyAdded = content.catalog.recentlyAdded,
            albumGroups = content.catalog.albumGroups,
            artistGroups = content.catalog.artistGroups,
            genreGroups = content.catalog.genreGroups,
            folderGroups = content.folderGroups,
            favoriteSongs = content.favoriteSongs,
            totalListeningTimeMs = content.saved.totalListeningTimeMs,
            filterShortTracks = content.saved.filterShortTracks,
            selectedMusicFolder = content.saved.musicFolderUri,
            query = activeStatus.query,
            isLoading = activeStatus.isLoading,
            scanResult = activeStatus.scanResult,
            hasSongsHiddenByFilter = content.hasHiddenByFilter,
            errorMessage = activeStatus.errorMessage,
            notice = activeStatus.notice,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LibraryUiState(),
    )

    @OptIn(FlowPreview::class)
    private val debouncedSearchQuery = query
        .debounce { raw -> if (raw.isBlank()) 0L else 140L }
        .distinctUntilChanged()

    val searchUiState = combine(
        query,
        debouncedSearchQuery,
        searchScope,
        derivedLibrary.map { it.visibleSongs }.distinctUntilChanged(),
        recentSearches,
    ) { rawQuery, debouncedQuery, scope, visibleSongs, history ->
        val tokens = tokenizeSearchQuery(debouncedQuery)
        val results = if (tokens.isEmpty()) {
            visibleSongs
        } else {
            visibleSongs.filter { song -> matchesSearchTokens(song, tokens, scope) }
        }
        SearchUiState(
            query = rawQuery,
            scope = scope,
            results = results,
            recentSearches = history,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SearchUiState(),
    )

    fun refresh() {
        if (isLoading.value) return
        viewModelScope.launch {
            isLoading.value = true
            errorMessage.value = null
            val result = runCatching { repository.loadSongs() }
                .getOrElse { error ->
                    LibraryScanResult.Error(error.message ?: "Koleksi musik tidak dapat dibaca.")
                }
            
            scanResult.value = result
            
            if (result is LibraryScanResult.Success) {
                repository.scheduleLoudnessScan()
            } else if (result is LibraryScanResult.Error) {
                errorMessage.value = result.message
            }
            
            isLoading.value = false
        }
    }

    fun updateQuery(value: String) {
        query.value = value
        if (value.isEmpty() && searchScope.value != SearchScopeFilter.All) {
            searchScope.value = SearchScopeFilter.All
        }
    }

    fun updateSearchScope(scope: SearchScopeFilter) {
        searchScope.value = scope
    }

    fun recordSearchHistory(term: String) {
        val cleaned = term.trim()
        if (cleaned.isBlank()) return
        recentSearches.value = (listOf(cleaned) + recentSearches.value.filterNot {
            it.equals(cleaned, ignoreCase = true)
        }).take(6)
    }

    fun clearSearchHistory() {
        recentSearches.value = emptyList()
    }
    fun toggleFavorite(songId: String) { viewModelScope.launch { preferences.toggleFavorite(songId) } }

    fun setFilterShortTracks(enabled: Boolean) {
        viewModelScope.launch { preferences.setFilterShortTracks(enabled) }
    }

    fun onSelectMusicFolder(uri: String?) {
        viewModelScope.launch { 
            preferences.setMusicFolderUri(uri)
            refresh()
        }
    }

    fun toggleHiddenFolder(folder: String) {
        viewModelScope.launch {
            val wasHidden = folder in preferences.hiddenFolders.first()
            preferences.toggleHiddenFolder(folder)
            notice.value = if (wasHidden) {
                "Folder ditampilkan kembali."
            } else {
                "Folder disembunyikan dari koleksi."
            }
        }
    }

    fun createPlaylist(name: String, songIds: List<String> = emptyList()) {
        viewModelScope.launch {
            preferences.createPlaylist(name, songIds)
            notice.value = "Playlist dibuat."
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            preferences.deletePlaylist(playlistId)
            notice.value = "Playlist dihapus."
        }
    }

    fun addSongToPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            preferences.addSongToPlaylist(playlistId, songId)
            notice.value = "Lagu ditambahkan ke playlist."
        }
    }

    fun addSongsToPlaylist(playlistId: String, songIds: List<String>) {
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            preferences.addSongsToPlaylist(playlistId, songIds)
            notice.value = "${songIds.size} lagu ditambahkan ke playlist."
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            preferences.renamePlaylist(playlistId, newName)
            notice.value = "Nama playlist diperbarui."
        }
    }

    fun updatePlaylistBackground(playlistId: String, uri: Uri?) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val storedUri = withContext(Dispatchers.IO) {
                val bgDir = File(app.filesDir, "playlist_backgrounds").apply { mkdirs() }
                bgDir.listFiles()?.filter { it.name.startsWith("${playlistId}_") }?.forEach { it.delete() }
                if (uri == null) return@withContext null
                val mime = app.contentResolver.getType(uri)
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "img"
                val dest = File(bgDir, "${playlistId}_${System.currentTimeMillis()}.$ext")
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (dest.exists() && dest.length() > 0L) Uri.fromFile(dest).toString() else {
                        dest.delete()
                        null
                    }
                }.getOrNull()
            }
            if (uri != null && storedUri == null) {
                notice.value = "Gagal memuat gambar background."
                return@launch
            }
            preferences.updatePlaylistBackground(playlistId, storedUri)
            notice.value = if (storedUri != null) "Background playlist diperbarui." else "Background playlist direset."
        }
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            preferences.removeSongFromPlaylist(playlistId, songId)
            notice.value = "Lagu dikeluarkan dari playlist."
        }
    }

    fun saveQueue(name: String, songIds: List<String>) {
        viewModelScope.launch {
            preferences.saveNamedQueue(name, songIds)
            notice.value = "Antrean disimpan."
        }
    }

    fun deleteSavedQueue(queueId: String) {
        viewModelScope.launch {
            preferences.deleteSavedQueue(queueId)
            notice.value = "Antrean tersimpan dihapus."
        }
    }

    fun importM3u(uri: Uri) {
        viewModelScope.launch {
            runCatching { playlistFiles.importPlaylist(uri, songs.value) }
                .onSuccess { imported ->
                    if (imported.songIds.isEmpty()) {
                        notice.value = "Tidak ada lagu lokal yang cocok dengan playlist."
                    } else {
                        preferences.createPlaylist(imported.name, imported.songIds)
                        notice.value = buildString {
                            append("${imported.songIds.size} lagu diimpor")
                            if (imported.unmatchedEntries > 0) append(" • ${imported.unmatchedEntries} tidak ditemukan")
                        }
                    }
                }
                .onFailure { error -> notice.value = error.message ?: "Playlist tidak dapat diimpor." }
        }
    }

    fun exportM3u(uri: Uri, playlist: LocalPlaylist) {
        viewModelScope.launch {
            runCatching { playlistFiles.exportPlaylist(uri, playlist, songs.value) }
                .onSuccess { count -> notice.value = "$count lagu diekspor ke M3U8." }
                .onFailure { error -> notice.value = error.message ?: "Playlist tidak dapat diekspor." }
        }
    }

    fun clearNotice() { notice.value = null }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(LibraryViewModel::class.java)) {
                return LibraryViewModel(application) as T
            }
            throw IllegalArgumentException("ViewModel tidak dikenal: ${modelClass.name}")
        }
    }
}

private val SEARCH_WHITESPACE_REGEX = Regex("\\s+")
private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
private val PLACEHOLDER_METADATA = setOf(
    "tanpa judul",
    "artis tidak diketahui",
    "album tidak diketahui",
    "genre tidak diketahui",
    "penyimpanan utama",
)

private fun normalizeSearchText(raw: String): String {
    if (raw.isBlank()) return ""
    val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
    return DIACRITICS_REGEX.replace(decomposed, "").lowercase()
}

private fun sanitizeSearchField(raw: String): String {
    val norm = normalizeSearchText(raw)
    return if (norm in PLACEHOLDER_METADATA) "" else norm
}

private fun tokenizeSearchQuery(rawQuery: String): List<String> {
    val norm = normalizeSearchText(rawQuery)
    if (norm.isBlank()) return emptyList()
    return norm.split(SEARCH_WHITESPACE_REGEX).filter { it.isNotEmpty() }
}

private fun matchesSearchTokens(song: Song, tokens: List<String>, scope: SearchScopeFilter): Boolean {
    val fields = when (scope) {
        SearchScopeFilter.All -> listOf(
            sanitizeSearchField(song.title),
            normalizeSearchText(song.romanizedTitle.orEmpty()),
            normalizeSearchText(song.displayName),
            sanitizeSearchField(song.artist),
            normalizeSearchText(song.romanizedArtist.orEmpty()),
            sanitizeSearchField(song.albumArtist),
            sanitizeSearchField(song.album),
            sanitizeSearchField(song.genre),
            sanitizeSearchField(song.folder),
        )
        SearchScopeFilter.Title -> listOf(
            sanitizeSearchField(song.title),
            normalizeSearchText(song.romanizedTitle.orEmpty()),
            normalizeSearchText(song.displayName),
        )
        SearchScopeFilter.Artist -> listOf(
            sanitizeSearchField(song.artist),
            normalizeSearchText(song.romanizedArtist.orEmpty()),
            sanitizeSearchField(song.albumArtist),
        )
        SearchScopeFilter.Album -> listOf(
            sanitizeSearchField(song.album),
        )
    }
    return tokens.all { token -> fields.any { field -> field.isNotEmpty() && field.contains(token) } }
}
