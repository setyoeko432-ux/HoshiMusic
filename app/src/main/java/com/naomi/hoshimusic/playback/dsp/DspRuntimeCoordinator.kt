package com.naomi.hoshimusic.playback.dsp

import androidx.media3.common.util.UnstableApi
import com.naomi.hoshimusic.playback.HoshiDspProcessor
import com.naomi.hoshimusic.util.DiagLog
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Koordinator runtime DSP yang bertanggung jawab untuk menerapkan konfigurasi
 * ke HoshiDspProcessor secara atomik.
 *
 * Pipeline Order (kritis):
 * 1. config.params → Preset DSP (denoise, normalize, clip prevention — pemrosesan audio utama)
 * 2. setEnabled/setAdaptiveDspEnabled → Aktifkan DSP engine
 * 3. BT Clarity → Pembersihan sinyal Bluetooth
 * 4. Ambience → Reverb modifier (diterapkan setelah preset agar memodifikasi output preset)
 * 5. Preamp → Gain linear (diterapkan di native C++ layer)
 */
@UnstableApi
class DspRuntimeCoordinator(
    private val scope: CoroutineScope,
    private val configRepository: DspConfigRepository,
    private val isPlatformSpatializerActive: () -> Boolean = { false }
) {
    private var processor: HoshiDspProcessor? = null
    private var configJob: Job? = null

    private val _currentConfig = MutableStateFlow(DspRuntimeConfig())
    val currentConfig = _currentConfig.asStateFlow()

    fun attachProcessor(dspProcessor: HoshiDspProcessor) {
        processor = dspProcessor
        startObserving()
    }

    fun detachProcessor() {
        configJob?.cancel()
        configJob = null
        processor = null
    }

    private fun startObserving() {
        configJob?.cancel()
        configJob = scope.launch(Dispatchers.Main) {
            configRepository.configFlow.collect { config ->
                _currentConfig.value = config
                applyConfig(config)
            }
        }
    }

    private fun applyConfig(config: DspRuntimeConfig) {
        val dsp = processor ?: return

        // [Issue 1&5]: Audio Pipeline Order: Raw -> DSP Clean -> EQ Shaping -> Output
        // Pushing configuration atomik to native engine.

        // 0. Disable adaptive DSP before setParams() when turning off so
        // intermediate state does not stay enabled.
        if (!config.adaptiveDspEnabled) {
            dsp.setAdaptiveDspEnabled(false)
            dsp.setEnabled(false)
        }

        // 1. EQ Shaping & Filters (Cleaning)
        // Pass unscaled base params so desiredConfig.params is never mutated;
        // HoshiDspProcessor applies spatial width/crossfeed scaling dynamically
        // only when custom crossfeed is active (not when Platform Spatializer handles it).
        val useCustomCrossfeed = config.spatialAudioEnabled && !isPlatformSpatializerActive()
        dsp.setSpatialAudio(useCustomCrossfeed, config.spatialAudioPreset)
        dsp.setParams(config.params)

        // 2. Modifiers
        dsp.setBtClarity(config.btClarityEnabled)
        dsp.setAmbience(config.ambienceEnabled)
        dsp.setPreampGain(config.preampLinear)

        // 3. Parametric EQ (Connected)
        dsp.applyPeqSnapshot(config.peqEnabled, config.preampDb, config.peqBands)

        // 4. Master Enable
        dsp.setAdaptiveDspEnabled(config.adaptiveDspEnabled)
        dsp.setEnabled(config.enabled)

        DiagLog.i(
            "HoshiDsp",
            "applyConfig preset=${config.presetId} " +
                "enabled=${config.enabled} adsp=${config.adaptiveDspEnabled} " +
                "peq=${config.peqCount} preamp=${config.preampDb}dB " +
                "p0/bass=${config.params.getOrElse(0) { 1f }} " +
                "p2/air=${config.params.getOrElse(2) { 1f }} " +
                "p5/transient=${config.params.getOrElse(5) { 1f }} " +
                "all=${config.params.joinToString(",") { String.format(Locale.US, "%.2f", it) }}"
        )
    }
}
