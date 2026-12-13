package com.naomi.hoshimusic.ui.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.naomi.hoshimusic.data.MediaMapper
import com.naomi.hoshimusic.data.Song
import com.naomi.hoshimusic.playback.AudioPathStatus
import com.naomi.hoshimusic.playback.AudioSignalPathState
import com.naomi.hoshimusic.playback.SourceAudioFormat
import com.naomi.hoshimusic.ui.PlaybackUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class PlaybackStateSync(
    private val mutableUiState: MutableStateFlow<PlaybackUiState>,
    private val positionMsFlow: MutableStateFlow<Long>
) {
    private var transitionStartedAtMs = 0L

    fun syncState(controller: MediaController?, knownSongs: Map<String, Song>, masterVolume: Float, refreshQueue: Boolean = false) {
        val active = controller ?: run {
            mutableUiState.update { it.copy(isConnected = false) }
            return
        }
        
        val item = active.currentMediaItem
        val duration = active.duration.takeUnless { it == C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L
        positionMsFlow.value = active.currentPosition.coerceAtLeast(0L)
        
        val previous = mutableUiState.value
        
        // [A11] Sticky Metadata Logic:
        // When transitioning between songs (e.g., calling setMediaItems), Media3 briefly reports 
        // a null currentMediaItem. We bridge this gap by retaining the previous metadata if 
        // the player is busy and not intentionally IDLE.
        val currentMediaId = item?.mediaId
        val song = currentMediaId?.let { knownSongs[it] }
        
        val nowMs = System.currentTimeMillis()
        val canBridge = currentMediaId == null &&
                active.playbackState == Player.STATE_BUFFERING &&
                active.mediaItemCount > 0

        if (currentMediaId != null) {
            transitionStartedAtMs = 0L
        } else if (canBridge && transitionStartedAtMs == 0L) {
            transitionStartedAtMs = nowMs
        }

        val isTransitioning = canBridge &&
                transitionStartedAtMs != 0L &&
                (nowMs - transitionStartedAtMs) < STICKY_HOLD_MS

        val nextMediaId = currentMediaId ?: if (isTransitioning) previous.mediaId else null
        val sameTrackAsBefore = nextMediaId != null && nextMediaId == previous.mediaId

        // Urutan prioritas: database lokal -> metadata Media3 -> nilai sebelumnya.
        // `previous` HARUS jadi pilihan terakhir, bukan sebelum Media3, kalau tidak
        // judul bisa terkunci permanen pada nilai placeholder.
        val resolvedTitle = song?.title
            ?: item?.mediaMetadata?.title?.toString()
            ?: if (sameTrackAsBefore || isTransitioning) previous.title else "Belum ada lagu"

        val resolvedArtist = song?.artist
            ?: item?.mediaMetadata?.artist?.toString()
            ?: if (sameTrackAsBefore || isTransitioning) previous.artist else "Pilih lagu dari koleksi"

        // [V25]: Swap priority - Enriched runtime metadata (high-res) wins over static DB entry.
        val resolvedArtwork = item?.mediaMetadata?.artworkUri
            ?: song?.artworkUri
            ?: if (sameTrackAsBefore || isTransitioning) previous.artworkUri else null

        val extras = item?.mediaMetadata?.extras
        val extraSampleRate = if (extras != null && extras.containsKey("hoshi.sample_rate")) extras.getInt("hoshi.sample_rate") else 0
        val extraBitDepth = if (extras != null && extras.containsKey("hoshi.bit_depth")) extras.getInt("hoshi.bit_depth") else 0
        val extraMime = extras?.getString("hoshi.codec") ?: extras?.getString("hoshi.format") ?: "unknown"
        val sourceFormat = SourceAudioFormat(
            mime = song?.mimeType?.takeIf { it.isNotBlank() } ?: extraMime,
            sampleRate = song?.sampleRate ?: extraSampleRate,
            bitDepth = song?.bitDepth ?: extraBitDepth,
            channels = song?.channels ?: 0
        )

        val currentStatus = previous.audioPathStatus
        val sinkCap = previous.audioRoute.sinkCapability
        val bitPerfect = false

        val signalPath = AudioSignalPathState(
            source = sourceFormat,
            sink = sinkCap,
            status = currentStatus,
            actualSampleRate = null,
            actualBitDepth = null,
            isBitPerfect = bitPerfect,
            btClarityActive = previous.btClarityActive &&
                currentStatus != AudioPathStatus.DSP_BYPASS &&
                currentStatus != AudioPathStatus.DSP_ERROR
        )

        val shouldRefreshQueue = (refreshQueue || previous.queueMediaIds.isEmpty() || previous.queueSongs.isEmpty()) && !isTransitioning
        val nextQueueMediaIds: List<String>
        val nextQueueSongs: List<Song>
        if (shouldRefreshQueue) {
            val count = active.mediaItemCount
            val ids = ArrayList<String>(count)
            val songs = ArrayList<Song>(count)
            for (idx in 0 until count) {
                val mItem = active.getMediaItemAt(idx)
                ids.add(mItem.mediaId)
                songs.add(knownSongs[mItem.mediaId] ?: MediaMapper.fromMediaItem(mItem))
            }
            nextQueueMediaIds = ids
            nextQueueSongs = songs
        } else {
            nextQueueMediaIds = previous.queueMediaIds
            nextQueueSongs = previous.queueSongs
        }

        val next = previous.copy(
            isConnected = true, 
            mediaId = nextMediaId,
            title = resolvedTitle,
            artist = resolvedArtist,
            artworkUri = resolvedArtwork,
            isPlaying = active.isPlaying, 
            durationMs = if (duration > 0) duration else if (isTransitioning) previous.durationMs else 0L,
            shuffleEnabled = active.shuffleModeEnabled, 
            repeatMode = active.repeatMode,
            queueMediaIds = nextQueueMediaIds,
            queueSongs = nextQueueSongs,
            currentQueueIndex = active.currentMediaItemIndex, 
            playbackSpeed = active.playbackParameters.speed, 
            outputVolume = masterVolume,
            signalPath = signalPath
        )

        if (next != previous) {
            mutableUiState.value = next
        }
    }

    private companion object {
        const val STICKY_HOLD_MS = 400L
    }
}
