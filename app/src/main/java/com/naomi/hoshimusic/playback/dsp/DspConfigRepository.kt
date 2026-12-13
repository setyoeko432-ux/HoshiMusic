@file:androidx.media3.common.util.UnstableApi

package com.naomi.hoshimusic.playback.dsp

import com.naomi.hoshimusic.data.UserPreferences
import com.naomi.hoshimusic.playback.route.BtClarityBridge
import com.naomi.hoshimusic.playback.route.BtClarityPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

class DspConfigRepository(
    private val preferences: UserPreferences
) {
    val configFlow: Flow<DspRuntimeConfig> = combine(
        preferences.dspEnabled,
        preferences.dspPresetId,
        preferences.customDspPresets,
        preferences.btGuardMode,
        BtClarityBridge.active,
        BtClarityBridge.a2dpPresent,
        preferences.ambienceEnabled,
        preferences.spatialAudioEnabled,
        preferences.spatialAudioPreset,
        DspPreviewBridge.previewParams
    ) { values ->
        val enabled = values[0] as Boolean
        val presetId = values[1] as String
        @Suppress("UNCHECKED_CAST")
        val customs = values[2] as List<CustomDspPreset>
        val guardMode = values[3] as Int
        val btActive = values[4] as Boolean
        val a2dpPresent = values[5] as Boolean
        val ambience = values[6] as Boolean
        val spatialEnabled = values[7] as Boolean
        val spatialPreset = values[8] as Int
        val previewParams = values[9] as DspPreviewBridge.PreviewParams?

        val params = DspParamResolver.resolve(
            presetId = presetId,
            customs = customs,
            previewParams = previewParams,
            ambienceEnabled = ambience
        )

        val effectiveBtClarity = BtClarityPolicy.resolveEffective(
            guardMode = guardMode,
            autoActive = btActive,
            btPresent = a2dpPresent
        )

        DspRuntimeConfig(
            enabled = enabled,
            adaptiveDspEnabled = enabled,
            peqEnabled = false,
            params = params,
            btClarityEnabled = effectiveBtClarity,
            ambienceEnabled = ambience,
            preampDb = 0f,
            preampLinear = 1f,
            spatialAudioEnabled = spatialEnabled,
            spatialAudioPreset = spatialPreset,
            peqBands = emptyList(),
            peqCount = 0,
            presetId = presetId
        )
    }.distinctUntilChanged()
}
