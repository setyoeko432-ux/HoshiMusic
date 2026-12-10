@file:androidx.media3.common.util.UnstableApi

package com.naomi.hoshimusic.playback.dsp

import com.naomi.hoshimusic.data.PeqProfile
import com.naomi.hoshimusic.data.UserPreferences
import com.naomi.hoshimusic.playback.route.BtClarityBridge
import com.naomi.hoshimusic.playback.dsp.CustomDspPreset
import com.naomi.hoshimusic.playback.dsp.DspPresets
import com.naomi.hoshimusic.playback.HoshiDspProcessor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.pow

/**
 * Repository yang menggabungkan berbagai sumber data (DataStore, Bridge) 
 * menjadi satu aliran snapshot DspRuntimeConfig.
 */
class DspConfigRepository(
    private val preferences: UserPreferences
) {
    val configFlow: Flow<DspRuntimeConfig> = combine(
        preferences.dspEnabled,
        preferences.peqEnabled,
        preferences.dspPresetId,
        preferences.customDspPresets,
        preferences.btGuardMode,
        BtClarityBridge.active,
        BtClarityBridge.a2dpPresent,
        preferences.ambienceEnabled,
        preferences.preampDb,
        preferences.spatialAudioEnabled,
        preferences.spatialAudioPreset,
        preferences.activePeqProfileId,
        preferences.peqProfiles,
        DspPreviewBridge.previewPeq,
        DspPreviewBridge.previewParams
    ) { values ->
        val enabled = values[0] as Boolean
        val peqEnabled = values[1] as Boolean
        val presetId = values[2] as String
        @Suppress("UNCHECKED_CAST")
        val customs = values[3] as List<CustomDspPreset>
        val guardMode = values[4] as Int
        val btActive = values[5] as Boolean
        val a2dpPresent = values[6] as Boolean
        val ambience = values[7] as Boolean
        val manualPreampDb = values[8] as Float
        val spatialEnabled = values[9] as Boolean
        val spatialPreset = values[10] as Int
        val activePeqId = values[11] as String
        @Suppress("UNCHECKED_CAST")
        val peqProfiles = values[12] as List<PeqProfile>
        val previewPeq = values[13] as DspPreviewBridge.PreviewPeq?
        val preview = previewPeq?.takeIf { it.sourceProfileId == activePeqId }?.profile
        val previewParams = values[14] as DspPreviewBridge.PreviewParams?

        // [DEFECT 1] Aturan "jembatan hanya dipercaya kalau masih milik preset
        // yang aktif" sekarang hidup di fungsi murni `DspParamResolver`, yang
        // bisa diuji tanpa DataStore. Ini regresi yang lolos ke rilis karena
        // logikanya tadinya tersembunyi di dalam lambda `combine`.
        val params = DspParamResolver.resolve(
            presetId = presetId,
            customs = customs,
            previewParams = previewParams,
            ambienceEnabled = ambience
        )

        val effectiveBtClarity = when (guardMode) {
            1 -> a2dpPresent
            2 -> false
            else -> btActive
        }

        val effectivePeqEnabled = if (preview != null) true else peqEnabled
        val peqProfile = preview ?: peqProfiles.firstOrNull { it.id == activePeqId }
        val bands = peqProfile?.bands ?: emptyList()
        val totalPreampDb = manualPreampDb + if (effectivePeqEnabled) (peqProfile?.preamp ?: 0f) else 0f
        val linearPreamp = 10.0.pow(totalPreampDb.toDouble() / 20.0).toFloat()

        @OptIn(androidx.media3.common.util.UnstableApi::class)
        DspRuntimeConfig(
            enabled = enabled,
            adaptiveDspEnabled = enabled,
            peqEnabled = effectivePeqEnabled,
            params = params,
            btClarityEnabled = effectiveBtClarity,
            ambienceEnabled = ambience,
            // [DEFECT 2] Preamp harus dibawa ke coordinator dalam satuan dB.
            // Nilai dB inilah yang benar-benar diterapkan di native
            // (`targetPreampLinear` di DspEngine::process()); atomik
            // `preampGain` di C++ disimpan tapi TIDAK PERNAH dibaca, jadi
            // `setPreampGain()` ke native adalah jalan kosong.
            preampDb = totalPreampDb,
            preampLinear = linearPreamp,
            spatialAudioEnabled = spatialEnabled,
            spatialAudioPreset = spatialPreset,
            peqBands = bands.take(HoshiDspProcessor.DSP_PEQ_MAX),
            peqCount = bands.size.coerceAtMost(HoshiDspProcessor.DSP_PEQ_MAX),
            presetId = presetId
        )
    }.distinctUntilChanged()
}
