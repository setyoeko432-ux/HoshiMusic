package com.naomi.hoshimusic.ui.playback

import com.naomi.hoshimusic.data.*
import com.naomi.hoshimusic.playback.route.BtClarityBridge
import com.naomi.hoshimusic.playback.dsp.CustomDspPreset
import com.naomi.hoshimusic.playback.dsp.DspPreviewBridge
import com.naomi.hoshimusic.playback.dsp.DspPresets
import com.naomi.hoshimusic.ui.PlaybackUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class PreferenceCoordinator(
    private val scope: CoroutineScope,
    private val preferences: UserPreferences,
    private val mutableUiState: MutableStateFlow<PlaybackUiState>,
    private val onReloadEnhancements: (String) -> Unit,
    private val onApplyOutputVolume: () -> Unit,
    private val onSyncState: () -> Unit,
    private val onRecallPresetForRoute: (Map<String, String>) -> Unit
) {
    private var lastActiveToggleMode: LyricDisplayMode = LyricDisplayMode.ROMANIZED

    fun setupObservers() {
        scope.launch {
            combine(
                preferences.lyricSourcePriority,
                preferences.gaplessEnabled,
                preferences.normalizationEnabled,
                preferences.dynamicColorEnabled,
                preferences.appTheme,
                preferences.romanizationEnabled,
                preferences.landscapeDualPaneEnabled,
                preferences.dspEnabled,
                preferences.peqEnabled,
                preferences.dspPresetId,
                preferences.customDspPresets,
                BtClarityBridge.active,
                preferences.btGuardMode,
                preferences.ambienceEnabled,
                preferences.preampDb,
                preferences.spatialAudioEnabled,
                preferences.spatialAudioPreset,
                preferences.peqProfiles,
                preferences.activePeqProfileId,
                preferences.routeProfiles,
                preferences.translationMode,
                preferences.autoSkipIntroOutro,
                preferences.boutiqueBypassEnabled,
                preferences.lowLatencyAudio,
                preferences.lowDeviceFeatureEnabled
            ) { values ->
                values.copyOf() // Ensure we have a snapshot
            }
            .distinctUntilChanged { old, new -> old.contentDeepEquals(new) }
            .collect { v ->
                val lPrio = v[0] as LyricSourcePriority
                val gapless = v[1] as Boolean
                val norm = v[2] as Boolean
                val dynColor = v[3] as Boolean
                val theme = v[4] as Int
                val rom = v[5] as Boolean
                val dual = v[6] as Boolean
                val dspE = v[7] as Boolean
                val peqE = v[8] as Boolean
                val dspP = v[9] as String
                @Suppress("UNCHECKED_CAST")
                val dspC = v[10] as List<CustomDspPreset>
                val btA = v[11] as Boolean
                val btM = v[12] as Int
                val amb = v[13] as Boolean
                val pre = v[14] as Float
                val spatialEnabled = v[15] as Boolean
                val spatialPreset = v[16] as Int
                @Suppress("UNCHECKED_CAST")
                val peqs = v[17] as List<PeqProfile>
                val peqA = v[18] as String
                @Suppress("UNCHECKED_CAST")
                val routes = v[19] as Map<String, String>
                val trans = v[20] as Boolean
                val skip = v[21] as Boolean
                val boutique = v[22] as Boolean
                val lowLatency = v[23] as Boolean
                val lowDeviceFeature = v[24] as Boolean

                val oldState = mutableUiState.value
                val normalizationChanged = oldState.normalizationEnabled != norm
                val lyricsInputChanged = oldState.romanizationEnabled != rom ||
                        oldState.lyricPriority != lPrio ||
                        oldState.translationMode != trans

                if (rom) {
                    lastActiveToggleMode = LyricDisplayMode.ROMANIZED
                } else if (trans) {
                    lastActiveToggleMode = LyricDisplayMode.TRANSLATED
                }

                val resolvedMode = when {
                    trans -> LyricDisplayMode.TRANSLATED
                    rom -> LyricDisplayMode.ROMANIZED
                    else -> LyricDisplayMode.ORIGINAL
                }

                mutableUiState.update {
                    it.copy(
                        lyricPriority = lPrio,
                        gaplessEnabled = gapless,
                        normalizationEnabled = norm,
                        dynamicColorEnabled = dynColor,
                        appTheme = theme,
                        romanizationEnabled = rom,
                        landscapeDualPaneEnabled = dual,
                        dspEnabled = dspE,
                        peqEnabled = peqE,
                        dspPresetId = dspP,
                        customDspPresets = dspC,
                        btClarityActive = btA,
                        btGuardMode = btM,
                        ambienceEnabled = amb,
                        preampDb = pre,
                        spatialAudioEnabled = spatialEnabled,
                        spatialAudioPreset = spatialPreset,
                        peqProfiles = peqs,
                        activePeqProfileId = peqA,
                        routeProfiles = routes,
                        translationMode = trans,
                        displayMode = resolvedMode,
                        autoSkipIntroOutro = skip,
                        boutiqueBypassEnabled = boutique,
                        lowLatencyAudioEnabled = lowLatency,
                        lowDeviceFeatureEnabled = lowDeviceFeature
                    )
                }
                
                if (lyricsInputChanged) {
                    // LyricsRepository.load() menerima `romanize` dan `priority`, dan keduanya
                    // ikut jadi cache key, sehingga hasil lama tidak valid lagi. Reload ini murah
                    // kalau versi tersebut pernah dibuat.
                    oldState.mediaId?.let { onReloadEnhancements(it) }
                }

                if (normalizationChanged) {
                    onApplyOutputVolume()
                }
                onRecallPresetForRoute(routes)
                onSyncState()
            }
        }
    }

    fun setLyricPriority(p: LyricSourcePriority) = scope.launch { preferences.setLyricSourcePriority(p) }
    fun setGaplessEnabled(e: Boolean) = scope.launch { preferences.setGaplessEnabled(e) }
    fun setNormalizationEnabled(e: Boolean) = scope.launch { preferences.setNormalizationEnabled(e); onApplyOutputVolume() }
    fun setDynamicColorEnabled(e: Boolean) = scope.launch { preferences.setDynamicColorEnabled(e) }
    fun setAppTheme(t: Int) = scope.launch { preferences.setAppTheme(t) }
    fun setRomanizationEnabled(e: Boolean) = scope.launch { 
        if (e) {
            lastActiveToggleMode = LyricDisplayMode.ROMANIZED
            mutableUiState.update { it.copy(romanizationEnabled = true, translationMode = false, displayMode = LyricDisplayMode.ROMANIZED) }
            preferences.setLyricDisplayModes(romanizationEnabled = true, translationMode = false)
        } else {
            mutableUiState.update { it.copy(romanizationEnabled = false, displayMode = if (it.translationMode) LyricDisplayMode.TRANSLATED else LyricDisplayMode.ORIGINAL) }
            preferences.setRomanizationEnabled(false)
        }
    }
    fun setTranslationMode(e: Boolean) = scope.launch { 
        if (e) {
            lastActiveToggleMode = LyricDisplayMode.TRANSLATED
            mutableUiState.update { it.copy(translationMode = true, romanizationEnabled = false, displayMode = LyricDisplayMode.TRANSLATED) }
            preferences.setLyricDisplayModes(romanizationEnabled = false, translationMode = true)
        } else {
            mutableUiState.update { it.copy(translationMode = false, displayMode = if (it.romanizationEnabled) LyricDisplayMode.ROMANIZED else LyricDisplayMode.ORIGINAL) }
            preferences.setTranslationMode(false)
        }
    }
    fun cycleLyricDisplayMode() = scope.launch {
        val state = mutableUiState.value
        val currentMode = state.displayMode
        val lines = state.lyrics.lines

        val hasTranslation = lines.any { !it.translation.isNullOrBlank() }
        val hasRomanization = lines.any { 
            !it.romanizedText.isNullOrBlank() || it.tokens.any { t -> t.romanized != null } || it.text.contains("|")
        }

        val availableModes = buildList {
            add(LyricDisplayMode.ORIGINAL)
            if (hasRomanization) add(LyricDisplayMode.ROMANIZED)
            if (hasTranslation) add(LyricDisplayMode.TRANSLATED)
        }
        val currentIdx = availableModes.indexOf(currentMode)
        val nextMode = if (currentIdx >= 0) {
            availableModes[(currentIdx + 1) % availableModes.size]
        } else {
            availableModes.first()
        }

        when (nextMode) {
            LyricDisplayMode.ORIGINAL -> {
                mutableUiState.update {
                    it.copy(romanizationEnabled = false, translationMode = false, displayMode = LyricDisplayMode.ORIGINAL)
                }
                preferences.setLyricDisplayModes(romanizationEnabled = false, translationMode = false)
            }
            LyricDisplayMode.ROMANIZED -> {
                lastActiveToggleMode = LyricDisplayMode.ROMANIZED
                mutableUiState.update {
                    it.copy(romanizationEnabled = true, translationMode = false, displayMode = LyricDisplayMode.ROMANIZED)
                }
                preferences.setLyricDisplayModes(romanizationEnabled = true, translationMode = false)
            }
            LyricDisplayMode.TRANSLATED -> {
                lastActiveToggleMode = LyricDisplayMode.TRANSLATED
                mutableUiState.update {
                    it.copy(romanizationEnabled = false, translationMode = true, displayMode = LyricDisplayMode.TRANSLATED)
                }
                preferences.setLyricDisplayModes(romanizationEnabled = false, translationMode = true)
            }
        }
    }
    fun setAutoSkipIntroOutro(e: Boolean) = scope.launch { preferences.setAutoSkipIntroOutro(e) }
    fun setBoutiqueBypassEnabled(e: Boolean) = scope.launch { preferences.setBoutiqueBypassEnabled(e) }
    fun setLowLatencyAudioEnabled(e: Boolean) = scope.launch { preferences.setLowLatencyAudio(e) }
    fun setLandscapeDualPaneEnabled(e: Boolean) = scope.launch { preferences.setLandscapeDualPaneEnabled(e) }
    fun setLowDeviceFeatureEnabled(e: Boolean) = scope.launch { preferences.setLowDeviceFeatureEnabled(e) }
    fun setDspEnabled(e: Boolean) = scope.launch { preferences.setDspEnabled(e) }
    fun setPeqEnabled(e: Boolean) = scope.launch { preferences.setPeqEnabled(e) }
    
    private suspend fun activateDspPreset(id: String, routeKey: () -> String?) {
        preferences.setDspPresetId(id)
        routeKey()?.let { preferences.setRouteProfileBinding(it, id) }

        // Zero-latency: resolve params and push immediately via bridge.
        //
        // [DEFECT 1] `customDspPresets.first()` menyuspend pada I/O DataStore.
        // Kalau coroutine ini dibatalkan di tengah (sheet ditutup), preset
        // SUDAH commit di baris pertama tapi array tidak pernah terpush.
        // Bridge kini menyimpan `sourcePresetId`, jadi skenario itu aman:
        // tanpa array, `DspConfigRepository` jatuh ke `resolveParams(presetId)`
        // dan menghasilkan nilai yang sama persis.
        val customs = preferences.customDspPresets.first()
        val params = DspPresets.resolveParams(id, customs).toFloatArray()
        DspPreviewBridge.setPreviewParams(id, params)
    }

    fun setDspPreset(id: String, routeKey: () -> String?) = scope.launch {
        activateDspPreset(id, routeKey)
    }
    
    fun setBtGuardMode(m: Int) = scope.launch { preferences.setBtGuardMode(m) }
    fun setAmbienceEnabled(e: Boolean) = scope.launch { preferences.setAmbienceEnabled(e) }
    fun setPreampDb(d: Float) = scope.launch { preferences.setPreampDb(d) }
    fun setSpatialAudioEnabled(e: Boolean) = scope.launch { preferences.setSpatialAudioEnabled(e) }
    fun setSpatialAudioPreset(p: Int) = scope.launch { preferences.setSpatialAudioPreset(p) }
    fun setActivePeqProfile(id: String) = scope.launch {
        preferences.setActivePeqProfile(id)
        preferences.setPeqEnabled(id.isNotBlank())
    }
    
    fun savePeqProfile(id: String?, bands: List<PeqBand>, preamp: Float, name: String) = scope.launch {
        val targetId = id ?: "peq_${System.currentTimeMillis()}"
        preferences.savePeqProfile(PeqProfile(targetId, name, bands, preamp))
        preferences.setActivePeqProfile(targetId) // Automatically activate the new/edited profile
        preferences.setPeqEnabled(true)
    }
    
    fun deletePeqProfile(id: String) = scope.launch { preferences.deletePeqProfile(id) }
    fun clearRouteProfiles() = scope.launch { preferences.clearRouteProfiles() }
    
    fun saveCustomDspPreset(title: String, params: List<Float>, routeKey: () -> String? = { null }) = scope.launch {
        val id = "custom_${System.currentTimeMillis()}"
        preferences.saveCustomDspPreset(CustomDspPreset(id, title, params))
        activateDspPreset(id, routeKey)
    }
    
    fun deleteCustomDspPreset(id: String) = scope.launch { preferences.deleteCustomDspPreset(id) }
}
