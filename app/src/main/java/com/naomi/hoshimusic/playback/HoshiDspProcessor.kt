package com.naomi.hoshimusic.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.naomi.hoshimusic.data.PeqBand
import com.naomi.hoshimusic.playback.dsp.DspDiagnostics
import com.naomi.hoshimusic.playback.dsp.DspNativeEngine
import com.naomi.hoshimusic.playback.dsp.DspPresets
import com.naomi.hoshimusic.playback.dsp.DspTelemetry
import com.naomi.hoshimusic.playback.dsp.DspTelemetryBridge
import com.naomi.hoshimusic.playback.dsp.PcmFormatConverter
import com.naomi.hoshimusic.playback.dsp.VocalTelemetryState
import com.naomi.hoshimusic.util.DiagLog
import java.nio.ByteBuffer

/**
 * Adapter antara kontrak `AudioProcessor` media3 dan mesin DSP native.
 *
 * ## Aturan kontrak yang dipegang kelas ini
 *
 * Semua aturan diambil dari sumber media3 1.11.1 (media3-common sources jar),
 * bukan dari ingatan. Rujukan file ada di tiap bagian.
 *
 * 1. `onConfigure` WAJIB mengembalikan `AudioFormat.NOT_SET` kalau kita tidak
 *    benar-benar bisa memproses. `BaseAudioProcessor.configure()` (final)
 *    mengembalikan `isActive() ? pendingOutputAudioFormat : NOT_SET`, dan
 *    `AudioProcessingPipeline.configure()` punya
 *    `checkState(!nextFormat.equals(NOT_SET))` untuk processor yang aktif.
 *    Processor yang melaporkan aktif lalu gagal menghasilkan output berarti
 *    `isOperational()` true tapi tidak ada yang mengalir: kondisi undead yang
 *    tidak memunculkan exception apa pun.
 *
 * 2. `isActive()` harus persis mengikuti hasil negosiasi format. Method ini
 *    beranotasi `@CallSuper` dan membaca
 *    `pendingOutputAudioFormat != NOT_SET`. Menambah syarat sendiri membuat
 *    status ini bisa berbeda dari format yang sudah dinegosiasikan.
 *
 * 3. `queueInput()` SELALU harus menghasilkan output. Dokumentasi interface:
 *    "Calling queueInput() again invalidates any pending output." Kalau
 *    `queueInput` keluar tanpa `replaceOutputBuffer`, output yang tertunda
 *    hilang dan pipeline tidak pernah maju.
 *
 * 4. Tidak boleh mengubah format keluar. `AudioProcessorChain` hanya menerima
 *    PCM 16-bit (google/ExoPlayer#10516); meminta float membuat
 *    `DefaultAudioSink` menolak dengan `UnhandledAudioFormatException`.
 *
 * 5. `isActive()` tidak boleh berayun saat pemutaran berjalan; status hanya
 *    berubah lewat `configure()` dan `reset()` yang dipanggil media3.
 *
 * ### Kenapa versi sebelumnya membeku
 *
 * `onConfigure` versi lama selalu `return inputAudioFormat`, bahkan ketika
 * `engine.init()` gagal atau `currentHandle == 0L`. Itu melanggar aturan 1:
 * processor tetap join ke `activeAudioProcessors` sehingga `isOperational()`
 * jadi true, sementara predikat lain (`shouldProcess()`) bernilai false
 * sehingga input tidak pernah diproses. Akibatnya `queueInput` keluar tanpa
 * output, pipeline berhenti, dan renderer berhenti memberi buffer.
 *
 * Gejalanya persis yang tercatat di hoshi_diag.log: frame macet di satu
 * buffer, lalu 3x rebuild, lalu playback berhenti.
 */
@UnstableApi
class HoshiDspProcessor : BaseAudioProcessor() {

    companion object {
        const val DSP_PARAM_COUNT = 15

        /** Maks band PEQ, sinkron dengan `PEQ_SLOTS` di mesin C++. */
        const val DSP_PEQ_MAX = DspPresets.PEQ_MAX_BANDS

        private const val TAG = "HoshiDsp"

        /** PCM 16-bit stereo: 2 kanal x 2 byte per frame. */
        private const val BYTES_PER_16BIT_FRAME = 4

        /** Float stereo: 2 kanal x 4 byte per frame. */
        private const val BYTES_PER_FLOAT_FRAME = 8

        /** True kalau `libhoshi_dsp.so` berhasil dimuat. */
        val libraryLoaded: Boolean
            get() {
                DspNativeEngine.ensureLibraryLoaded()
                return DspNativeEngine.libraryLoaded
            }
    }

    private val engine = DspNativeEngine(TAG)
    private val converter = PcmFormatConverter()
    private val diagnostics = DspDiagnostics(TAG)

    init {
        DspNativeEngine.ensureLibraryLoaded()
    }

    // ------------------------------------------------------------ konfigurasi

    private data class DspConfig(
        var adaptiveDspEnabled: Boolean = false,
        var peqEnabled: Boolean = false,
        var enabled: Boolean = false,
        var params: FloatArray? = null,
        var btClarity: Boolean = false,
        var ambience: Boolean = false,
        var preampGain: Float = 1f,
        var spatialAudioEnabled: Boolean = false,
        var spatialAudioPreset: Int = 0,
        var peqCount: Int = 0,
        var peqPreampDb: Float = 0f,
        var peqTypes: IntArray? = null,
        var peqFc: FloatArray? = null,
        var peqGain: FloatArray? = null,
        var peqQ: FloatArray? = null,
        var peqRevision: Int = 0
    )

    private val desiredConfig = DspConfig()

    @Volatile
    private var peqRevision = 0

    @Volatile
    private var inputEncoding = C.ENCODING_INVALID

    @Volatile
    private var inputSampleRate = 0

    @Volatile
    var configureCount: Int = 0
        private set

    @Volatile
    private var lastConfiguredFormat: String = "(belum pernah dikonfigurasi)"

    @Volatile
    private var formatPathUsed: String = "(belum ada input)"

    @Volatile
    private var fallbackFrameCounter = 0L

    @Volatile
    private var hardwareSupported = false

    @Volatile
    var boutiqueBypassActive: Boolean = false

    @Volatile
    private var telemetrySnapshot: DspTelemetry = DspTelemetry()
        private set

    val isHardwareSupported: Boolean get() = hardwareSupported

    data class LiveMetricsSnapshot(
        val timestampMs: Long = System.currentTimeMillis(),
        val sampleRate: Int = 0,
        val channels: Int = 2,
        val totalFrames: Long = 0L,
        val inPeakDb: Float = -120f,
        val inRmsDb: Float = -120f,
        val outPeakDb: Float = -120f,
        val outRmsDb: Float = -120f,
        val clipCount: Long = 0L,
        val nanInfCount: Long = 0L,
        val pcmDiffFrames: Long = 0L,
        val avgProcessingUs: Double = 0.0,
        val maxProcessingUs: Double = 0.0,
        val activePresetId: String = "reference",
        val isActuallyProcessing: Boolean = false
    )

    @Volatile
    var liveMonitoringEnabled: Boolean = false

    @Volatile
    var activePresetId: String = "reference"

    private val liveFramesCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveClipCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveNanInfCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveDiffCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveInPeakBits = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveInSumSqBits = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveOutPeakBits = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveOutSumSqBits = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveProcTimeSumNs = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveProcTimeMaxNs = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveProcCallsCounter = java.util.concurrent.atomic.AtomicLong(0L)

    private fun updateAtomicMaxFloat(atomic: java.util.concurrent.atomic.AtomicLong, value: Float) {
        var current = atomic.get()
        while (value > Float.fromBits(current.toInt())) {
            if (atomic.compareAndSet(current, value.toRawBits().toLong() and 0xFFFFFFFFL)) break
            current = atomic.get()
        }
    }

    private fun updateAtomicMaxLong(atomic: java.util.concurrent.atomic.AtomicLong, value: Long) {
        var current = atomic.get()
        while (value > current) {
            if (atomic.compareAndSet(current, value)) break
            current = atomic.get()
        }
    }

    private fun addAtomicDouble(atomic: java.util.concurrent.atomic.AtomicLong, value: Double) {
        var current = atomic.get()
        while (true) {
            val currentVal = Double.fromBits(current)
            val newVal = currentVal + value
            if (atomic.compareAndSet(current, newVal.toRawBits())) break
            current = atomic.get()
        }
    }

    fun getLiveMetricsSnapshot(): LiveMetricsSnapshot {
        val frames = liveFramesCounter.get()
        val totalSamples = if (frames > 0) frames * 2 else 1
        val inPeak = Float.fromBits(liveInPeakBits.get().toInt())
        val inSumSq = Double.fromBits(liveInSumSqBits.get())
        val outPeak = Float.fromBits(liveOutPeakBits.get().toInt())
        val outSumSq = Double.fromBits(liveOutSumSqBits.get())

        val inRms = if (frames > 0) kotlin.math.sqrt(inSumSq / totalSamples).toFloat() else 0f
        val outRms = if (frames > 0) kotlin.math.sqrt(outSumSq / totalSamples).toFloat() else 0f

        val inPeakDb = if (inPeak > 1e-6f) 20f * kotlin.math.log10(inPeak) else -120f
        val inRmsDb = if (inRms > 1e-6f) 20f * kotlin.math.log10(inRms) else -120f
        val outPeakDb = if (outPeak > 1e-6f) 20f * kotlin.math.log10(outPeak) else -120f
        val outRmsDb = if (outRms > 1e-6f) 20f * kotlin.math.log10(outRms) else -120f

        val procSum = liveProcTimeSumNs.get()
        val procMax = liveProcTimeMaxNs.get()
        val procCalls = liveProcCallsCounter.get()
        val avgUs = if (procCalls > 0) (procSum.toDouble() / 1000.0) / procCalls else 0.0
        val maxUs = procMax / 1000.0

        return LiveMetricsSnapshot(
            timestampMs = System.currentTimeMillis(),
            sampleRate = inputSampleRate,
            channels = 2,
            totalFrames = frames,
            inPeakDb = inPeakDb,
            inRmsDb = inRmsDb,
            outPeakDb = outPeakDb,
            outRmsDb = outRmsDb,
            clipCount = liveClipCounter.get(),
            nanInfCount = liveNanInfCounter.get(),
            pcmDiffFrames = liveDiffCounter.get(),
            avgProcessingUs = avgUs,
            maxProcessingUs = maxUs,
            activePresetId = activePresetId,
            isActuallyProcessing = isActuallyProcessing
        )
    }

    fun resetLiveMetrics() {
        liveFramesCounter.set(0L)
        liveClipCounter.set(0L)
        liveNanInfCounter.set(0L)
        liveDiffCounter.set(0L)
        liveInPeakBits.set(0L)
        liveInSumSqBits.set(0L)
        liveOutPeakBits.set(0L)
        liveOutSumSqBits.set(0L)
        liveProcTimeSumNs.set(0L)
        liveProcTimeMaxNs.set(0L)
        liveProcCallsCounter.set(0L)
    }

    /**
     * True HANYA kalau mesin native benar-benar memproses audio.
     *
     * Drives `AudioPathStatus.DSP_ACTIVE` di `MusicPlaybackService`. Sengaja
     * konservatif: library termuat, ada handle, dan pengguna menyalakan
     * sesuatu.
     */
    val isActuallyProcessing: Boolean
        get() = !boutiqueBypassActive &&
            DspNativeEngine.libraryLoaded &&
            engine.isUsable &&
            hardwareSupported &&
            isActive() &&
            dspUserEnabled

    /**
     * SATU-SATUNYA predikat "apakah DSP mengubah suara".
     *
     * Versi lama punya dua predikat yang tidak sinkron: `isActive()` memakai
     * `super.isActive() && libraryLoaded`, sedangkan `shouldProcess()` memakai
     * `libraryLoaded && engine.isUsable && hardwareSupported && (...)`.
     * Keduanya bisa berbeda, dan itu sumber kebuntuan. Sekarang hanya ada
     * satu, dan hanya dipakai di dalam `queueInput`, tidak pernah menyentuh
     * status aktif yang dibaca pipeline.
     */
    @Volatile
    private var dspUserEnabled: Boolean = false

    val hasActiveDspFeature: Boolean get() = dspUserEnabled

    private fun updateDspUserEnabledLocked() {
        dspUserEnabled = desiredConfig.enabled ||
            desiredConfig.adaptiveDspEnabled ||
            desiredConfig.peqEnabled ||
            desiredConfig.btClarity ||
            desiredConfig.ambience ||
            desiredConfig.spatialAudioEnabled ||
            kotlin.math.abs(desiredConfig.preampGain - 1.0f) > 0.001f
    }

    // ------------------------------------------------- kontrak AudioProcessor

    /**
     * Aturan 2: biarkan `BaseAudioProcessor` menentukan, apa adanya.
     *
     * Status ini persis "apakah kita sudah punya format keluaran yang
     * dinegosiasikan", dan itu satu-satunya definisi yang dipakai
     * `AudioProcessingPipeline` untuk memasukkan processor ke rantai.
     */
    override fun isActive(): Boolean = super.isActive()

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        configureCount++
        inputEncoding = inputAudioFormat.encoding
        inputSampleRate = inputAudioFormat.sampleRate
        formatPathUsed = "16bit(loop-per-sample)"
        lastConfiguredFormat =
            "sr=${inputAudioFormat.sampleRate} ch=${inputAudioFormat.channelCount} " +
                "enc=${inputAudioFormat.encoding}"

        DiagLog.i(
            TAG,
            "AUDIT configure#$configureCount format=$lastConfiguredFormat " +
                "libLoaded=${DspNativeEngine.libraryLoaded}"
        )

        // Aturan 4: hanya PCM 16-bit. Untuk format lain, jangan masuk rantai
        // sama sekali; lebih baik audio apa adanya daripada audio yang diam.
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            hardwareSupported = false
            DiagLog.w(TAG, "configure: enc=${inputAudioFormat.encoding} bukan 16-bit, dilewati")
            return AudioFormat.NOT_SET
        }

        if (inputAudioFormat.channelCount != 2) {
            hardwareSupported = false
            DiagLog.w(TAG, "configure: ch=${inputAudioFormat.channelCount} bukan stereo, dilewati")
            return AudioFormat.NOT_SET
        }

        if (!DspNativeEngine.libraryLoaded) {
            hardwareSupported = false
            DiagLog.w(TAG, "configure: library native tidak termuat, dilewati")
            return AudioFormat.NOT_SET
        }

        // Aturan 1: kalau mesin tidak hidup, janganlapau aktif.
        engine.ensureCreated()
        if (engine.currentHandle == 0L) {
            hardwareSupported = false
            DiagLog.e(TAG, "configure: native handle gagal dibuat, dilewati")
            return AudioFormat.NOT_SET
        }

        if (!engine.init(inputAudioFormat.sampleRate)) {
            hardwareSupported = false
            DiagLog.e(
                TAG,
                "configure: nativeInit(${inputAudioFormat.sampleRate}) gagal, dilewati"
            )
            return AudioFormat.NOT_SET
        }

        hardwareSupported = true
        DiagLog.i(TAG, "configure: native DSP aktif pada ${inputAudioFormat.sampleRate}Hz")
        pushAllStateToNative()
        return inputAudioFormat
    }

    /**
     * Jalur audio utama. Berjalan di audio thread media3.
     *
     * Aturan 3: fungsi ini selalu menghasilkan output kalau dipanggil dengan
     * input yang punya byte. Tidak ada cabang yang keluar tanpa
     * `replaceOutputBuffer` + `flip()`, dan seluruh input selalu dikonsumsi.
     */
    override fun queueInput(inputBuffer: ByteBuffer) {
        // `AudioProcessingPipeline.getOutput()` memompa dengan EMPTY_BUFFER
        // untuk menanyakan apakah processor bisa menghasilkan sesuatu. Itu
        // bukan input sungguhan, jadi tidak boleh menyentuh output buffer.
        //
        // CATATAN: jangan pernah logging di sini. Jalur ini berjalan di audio
        // thread pada frekuensi buffer, dan DiagLog menyatakan larangan itu
        // secara eksplisit.
        if (inputBuffer.remaining() == 0) return

        if (boutiqueBypassActive) {
            if (converter.carryBytes > 0) {
                val frames = converter.framesAvailable(inputBuffer.remaining(), true)
                if (frames > 0) {
                    passthrough(inputBuffer, frames)
                    diagnostics.onBufferProcessed(frames.toLong())
                } else {
                    converter.stashCarry(inputBuffer)
                    replaceOutputBuffer(0).flip()
                }
            } else {
                val passthroughFrames = (inputBuffer.remaining() / BYTES_PER_16BIT_FRAME).toLong().coerceAtLeast(1L)
                passthrough(inputBuffer)
                diagnostics.onBufferProcessed(passthroughFrames)
            }
            return
        }

        if (!engine.isInitialized) {
            if (engine.init(inputSampleRate)) {
                pushAllStateToNative()
            }
        }

        val frames = converter.framesAvailable(inputBuffer.remaining(), true)
        if (frames <= 0) {
            if (!dspUserEnabled && converter.carryBytes == 0) {
                passthrough(inputBuffer)
                diagnostics.onBufferProcessed(1L)
            } else {
                converter.stashCarry(inputBuffer)
                replaceOutputBuffer(0).flip()
            }
            return
        }

        if (dspUserEnabled && engine.isUsable) {
            processWithDsp(inputBuffer, frames)
        } else {
            passthrough(inputBuffer, frames)
        }

        diagnostics.onBufferProcessed(frames.toLong())
    }

    /**
     * Konversi 16-bit ke float, mesin native, konversi float ke 16-bit.
     *
     * Jumlah byte keluar selalu sama dengan jumlah byte masuk (frames x 2 kanal
     * x 2 byte), jadi latency-neutral dan tidak ada sample yang tertinggal.
     */
    private fun processWithDsp(inputBuffer: ByteBuffer, frames: Int) {
        val floatBytes = frames * BYTES_PER_FLOAT_FRAME
        converter.ensureDirectBuffer(floatBytes)
        val work = converter.directBuffer

        val t0 = System.nanoTime()
        converter.toFloat(inputBuffer, frames, true)
        val t1 = System.nanoTime()

        if (liveMonitoringEnabled) {
            accumulateLiveInMetrics(work, frames)
        }

        engine.process(work, 0, floatBytes)
        val t2 = System.nanoTime()

        if (liveMonitoringEnabled) {
            accumulateLiveOutMetrics(work, frames, (t2 - t1))
        }

        val output = replaceOutputBuffer(frames * BYTES_PER_16BIT_FRAME)
        converter.encode16Bit(work, output, frames)
        output.flip()
        val t3 = System.nanoTime()

        diagnostics.recordTiming(t1 - t0, t2 - t1, t3 - t2, frames.toLong())
    }

    private fun accumulateLiveInMetrics(work: ByteBuffer, frames: Int) {
        val floatCount = frames * 2
        var maxPeak = 0f
        var sumSq = 0.0
        val oldPos = work.position()
        work.position(0)
        for (i in 0 until floatCount) {
            val f = work.getFloat(i * 4)
            val absF = kotlin.math.abs(f)
            if (absF > maxPeak) maxPeak = absF
            sumSq += (f * f).toDouble()
        }
        work.position(oldPos)

        updateAtomicMaxFloat(liveInPeakBits, maxPeak)
        addAtomicDouble(liveInSumSqBits, sumSq)
    }

    private fun accumulateLiveOutMetrics(work: ByteBuffer, frames: Int, procTimeNs: Long) {
        val floatCount = frames * 2
        var maxPeak = 0f
        var sumSq = 0.0
        var clips = 0L
        var nanInfs = 0L

        val oldPos = work.position()
        work.position(0)
        for (i in 0 until floatCount) {
            val f = work.getFloat(i * 4)
            if (f.isNaN() || f.isInfinite()) nanInfs++
            val absF = kotlin.math.abs(f)
            if (absF >= 0.999f) clips++
            if (absF > maxPeak) maxPeak = absF
            sumSq += (f * f).toDouble()
        }
        work.position(oldPos)

        liveFramesCounter.addAndGet(frames.toLong())
        liveClipCounter.addAndGet(clips)
        liveNanInfCounter.addAndGet(nanInfs)
        liveDiffCounter.addAndGet(frames.toLong())
        updateAtomicMaxFloat(liveOutPeakBits, maxPeak)
        addAtomicDouble(liveOutSumSqBits, sumSq)
        liveProcTimeSumNs.addAndGet(procTimeNs)
        liveProcCallsCounter.incrementAndGet()
        updateAtomicMaxLong(liveProcTimeMaxNs, procTimeNs)
    }

    /**
     * DSP mati: teruskan byte apa adanya.
     *
     * Ini jalur yang sah, bukan error, dan tetap memakai `replaceOutputBuffer`
     * supaya bentuk rantai tidak berubah di tengah pemutaran. Memakai
     * `bulk put`, bukan loop per-sample: bit-exact (tidak ada kuantisasi
     * ulang lewat float) sekaligus jalur tercepat.
     */
    private fun passthrough(inputBuffer: ByteBuffer, frames: Int = 0) {
        if (converter.carryBytes > 0 && frames > 0) {
            val floatBytes = frames * BYTES_PER_FLOAT_FRAME
            converter.ensureDirectBuffer(floatBytes)
            val work = converter.directBuffer
            converter.toFloat(inputBuffer, frames, true)
            val output = replaceOutputBuffer(frames * BYTES_PER_16BIT_FRAME)
            converter.encode16Bit(work, output, frames)
            output.flip()
            return
        }
        val remaining = inputBuffer.remaining()
        val output = replaceOutputBuffer(remaining)
        output.put(inputBuffer)
        output.flip()
    }

    override fun onFlush() {
        // `BaseAudioProcessor.flush()` adalah `final` dan sudah membersihkan
        // outputBuffer serta format-nya sendiri SEBELUM hook ini dipanggil,
        // jadi tidak ada `super.onFlush()` yang perlu dipanggil di sini.
        engine.flush()
        converter.reset()
    }

    override fun onReset() {
        // Sama seperti onFlush: `reset()` juga `final` dan sudah membersihkan
        // format-nya sendiri sebelum hook ini dipanggil.
        engine.reset()
        converter.reset()
        diagnostics.resetFreezeState()
    }

    // ------------------------------------------------------------ diagnosis

    fun auditSnapshot(framesProcessed: Long, actuallyProcessing: Boolean): String =
        "configureCount=$configureCount frames=$framesProcessed " +
            "processing=$actuallyProcessing libLoaded=${DspNativeEngine.libraryLoaded} " +
            "nativeInit=${engine.isInitialized} hwSupported=$hardwareSupported " +
            "sr=$inputSampleRate enc=$inputEncoding " +
            "is16bitPath=$formatPathUsed " +
            "frozen=${diagnostics.isFrozen} " +
            "format=$lastConfiguredFormat ${diagnostics.timingReport(inputSampleRate)}"

    fun checkFreeze(
        nowNs: Long,
        freezeThresholdNs: Long = DspDiagnostics.DEFAULT_FREEZE_THRESHOLD_NS
    ): Boolean = diagnostics.checkFrozen(nowNs, freezeThresholdNs)

    fun resetFreezeState() = diagnostics.resetFreezeState()

    /**
     * Snapshot telemetry dari mesin native.
     *
     * Dipanggil dari coroutine heartbeat, bukan audio thread, supaya JNI
     * tidak menambah beban di jalur render.
     */
    fun updateTelemetry(): DspTelemetry? {
        val snapshot = engine.telemetry()
        if (snapshot != null) {
            val frames = snapshot.totalFramesProcessed + fallbackFrameCounter
            val combined = snapshot.copy(
                totalFramesProcessed = frames,
                requestedPeqRevision = peqRevision,
                nativeInitialized = true
            )
            telemetrySnapshot = combined
            DspTelemetryBridge.update(
                combined,
                VocalTelemetryState(
                    vocalEnergy = snapshot.vocalEnergy,
                    isValid = isActuallyProcessing,
                    isProcessingAudio = isActuallyProcessing,
                    frameProgress = frames,
                    updatedAtMs = android.os.SystemClock.elapsedRealtime()
                )
            )
            return combined
        }

        val soft = DspTelemetry(
            totalFramesProcessed = fallbackFrameCounter,
            sampleRate = inputSampleRate,
            nativeInitialized = false,
            dominantBand = "SOFTWARE BYPASS"
        )
        telemetrySnapshot = soft
        DspTelemetryBridge.update(
            soft,
            VocalTelemetryState(
                vocalEnergy = 0f,
                isValid = false,
                isProcessingAudio = false,
                frameProgress = fallbackFrameCounter,
                updatedAtMs = android.os.SystemClock.elapsedRealtime()
            )
        )
        return soft
    }

    val telemetry: DspTelemetry get() = telemetrySnapshot

    // ------------------------------------------------------------- setters

    private fun applySpatialScaling(
        base: FloatArray,
        spatialEnabled: Boolean,
        spatialPreset: Int,
        ambienceEnabled: Boolean
    ): FloatArray {
        val effective = base.copyOf()
        if (spatialEnabled) {
            val rawWidthAdj = when (spatialPreset) {
                1 -> 1.40f
                2 -> 0.60f
                else -> 1.00f
            }
            // DspParamResolver already scales IDX_WIDTH by 1.25f when ambience is enabled;
            // avoid double-boosting width when Wide Stage 3D is combined with Ambience.
            val widthAdj = if (ambienceEnabled && rawWidthAdj > 1.0f) {
                (rawWidthAdj / 1.25f).coerceAtLeast(1.0f)
            } else {
                rawWidthAdj
            }
            val crossfeedAdj = when (spatialPreset) {
                1 -> 0.30f
                2 -> 1.20f
                else -> 1.00f
            }
            val baseWidth = effective[DspPresets.IDX_WIDTH].let { if (it <= 0.001f) 1.0f else it }
            val baseCrossfeed = effective[DspPresets.IDX_CROSSFEED].let { if (it <= 0.001f) 1.0f else it }
            effective[DspPresets.IDX_WIDTH] = (baseWidth * widthAdj).coerceIn(0f, 2.0f)
            effective[DspPresets.IDX_CROSSFEED] = (baseCrossfeed * crossfeedAdj).coerceIn(0f, 1.5f)
        }
        return effective
    }

    private fun buildEffectiveParamsLocked(): FloatArray? {
        val base = desiredConfig.params ?: return null
        return applySpatialScaling(
            base = base,
            spatialEnabled = desiredConfig.spatialAudioEnabled,
            spatialPreset = desiredConfig.spatialAudioPreset,
            ambienceEnabled = desiredConfig.ambience
        )
    }

    private fun pushAllStateToNative() {
        val snapshot = synchronized(desiredConfig) {
            desiredConfig.copy(
                params = buildEffectiveParamsLocked(),
                peqTypes = desiredConfig.peqTypes?.copyOf(),
                peqFc = desiredConfig.peqFc?.copyOf(),
                peqGain = desiredConfig.peqGain?.copyOf(),
                peqQ = desiredConfig.peqQ?.copyOf()
            )
        }
        engine.setAdaptiveEnabled(snapshot.adaptiveDspEnabled)
        engine.setEnabled(snapshot.enabled)
        snapshot.params?.let { engine.setParams(it) }
        engine.setBtClarity(snapshot.btClarity)
        engine.setAmbience(snapshot.ambience)
        engine.setPreampGain(snapshot.preampGain)
        // Restore spatial audio mode after sink re-configure (or reset to 0 when disabled).
        engine.setSpatialAudioMode(if (snapshot.spatialAudioEnabled) snapshot.spatialAudioPreset else 0)
        val types = snapshot.peqTypes
        val fc = snapshot.peqFc
        val gain = snapshot.peqGain
        val q = snapshot.peqQ
        if (types != null && fc != null && gain != null && q != null) {
            engine.applyPeqSnapshot(
                snapshot.peqEnabled,
                snapshot.peqPreampDb,
                snapshot.peqCount,
                types,
                fc,
                gain,
                q,
                snapshot.peqRevision
            )
        }
    }

    fun setSystemVolume(volume: Float) = engine.setSystemVolume(volume)

    fun setSpatialAudioMode(mode: Int) = engine.setSpatialAudioMode(mode)
    fun setCrossfeedPreset(preset: Int) = engine.setSpatialAudioMode(preset)

    fun setEnabled(enabled: Boolean) {
        synchronized(desiredConfig) {
            if (desiredConfig.enabled == enabled &&
                desiredConfig.adaptiveDspEnabled == enabled
            ) return
            desiredConfig.enabled = enabled
            desiredConfig.adaptiveDspEnabled = enabled
            updateDspUserEnabledLocked()
        }
        engine.setEnabled(enabled)
        engine.setAdaptiveEnabled(enabled)
    }

    fun setAdaptiveDspEnabled(enabled: Boolean) {
        synchronized(desiredConfig) {
            if (desiredConfig.adaptiveDspEnabled == enabled &&
                desiredConfig.enabled == enabled
            ) return
            desiredConfig.adaptiveDspEnabled = enabled
            desiredConfig.enabled = enabled
            updateDspUserEnabledLocked()
        }
        engine.setEnabled(enabled)
        engine.setAdaptiveEnabled(enabled)
    }

    fun setPeqEnabled(enabled: Boolean) {
        synchronized(desiredConfig) {
            desiredConfig.peqEnabled = enabled
            updateDspUserEnabledLocked()
        }
    }

    fun setParams(params: FloatArray) {
        val fixed = FloatArray(DSP_PARAM_COUNT) { i -> params.getOrElse(i) { 1f } }
        val effective = synchronized(desiredConfig) {
            desiredConfig.params = fixed.copyOf()
            buildEffectiveParamsLocked() ?: fixed
        }
        engine.setParams(effective)
    }

    fun setBtClarity(enabled: Boolean) {
        synchronized(desiredConfig) {
            desiredConfig.btClarity = enabled
            updateDspUserEnabledLocked()
        }
        engine.setBtClarity(enabled)
    }

    fun setAmbience(enabled: Boolean) {
        val effectiveParams = synchronized(desiredConfig) {
            if (desiredConfig.ambience == enabled) return
            desiredConfig.ambience = enabled
            updateDspUserEnabledLocked()
            if (desiredConfig.spatialAudioEnabled) buildEffectiveParamsLocked() else null
        }
        effectiveParams?.let { engine.setParams(it) }
        engine.setAmbience(enabled)
    }

    fun setPreampGain(linear: Float) {
        synchronized(desiredConfig) {
            desiredConfig.preampGain = linear
            updateDspUserEnabledLocked()
        }
        engine.setPreampGain(linear)
    }

    fun setSpatialAudio(enabled: Boolean, preset: Int) {
        val effectiveParams: FloatArray?
        synchronized(desiredConfig) {
            if (desiredConfig.spatialAudioEnabled == enabled &&
                desiredConfig.spatialAudioPreset == preset
            ) return
            desiredConfig.spatialAudioEnabled = enabled
            desiredConfig.spatialAudioPreset = preset
            updateDspUserEnabledLocked()
            effectiveParams = buildEffectiveParamsLocked()
        }

        engine.setSpatialAudioMode(if (enabled) preset else 0)
        effectiveParams?.let { engine.setParams(it) }
    }

    /** Terapkan konfigurasi PEQ secara atomik (triple-buffer di sisi native). */
    fun applyPeqSnapshot(enabled: Boolean, preampDb: Float, bands: List<PeqBand>) {
        val count = bands.size.coerceAtMost(DSP_PEQ_MAX)
        val types = IntArray(DSP_PEQ_MAX)
        val fc = FloatArray(DSP_PEQ_MAX)
        val gain = FloatArray(DSP_PEQ_MAX)
        val q = FloatArray(DSP_PEQ_MAX)

        bands.forEachIndexed { i, b ->
            if (i < DSP_PEQ_MAX) {
                types[i] = b.type
                fc[i] = b.fc.coerceIn(DspPresets.PEQ_MIN_FREQUENCY_HZ, DspPresets.PEQ_MAX_FREQUENCY_HZ)
                gain[i] = b.gain.coerceIn(-15f, 15f)
                q[i] = b.q.coerceIn(0.1f, 10f)
            }
        }

        val revision: Int
        synchronized(desiredConfig) {
            revision = ++peqRevision
            desiredConfig.peqEnabled = enabled
            desiredConfig.peqCount = count
            desiredConfig.peqPreampDb = preampDb
            desiredConfig.peqTypes = types.copyOf()
            desiredConfig.peqFc = fc.copyOf()
            desiredConfig.peqGain = gain.copyOf()
            desiredConfig.peqQ = q.copyOf()
            desiredConfig.peqRevision = revision
            updateDspUserEnabledLocked()
            // [DEFECT 2] `desiredConfig.preampGain` SENGAJA TIDAK ditulis di sini.
            //
            // Field itu milik `setPreampGain()` dan dibaca predikat
            // `dspUserEnabled`. Semula baris ini menimpanya dengan
            // pow(10, preampDb/20) — dan karena coordinator mengirim hardcoded
            // `0f`, setiap apply config menimpanya kembali dengan 1.0f. Akibatnya
            // preamp +6 dB milik pengguna hilang, dan saat master DSP mati +
            // tidak ada band PEQ, predikat itu ikut bernilai false sehingga
            // audio jatuh ke passthrough total.
            //
            // Preamp tetap diterapkan, tapi lewat jalur yang benar: `preampDb`
            // diteruskan ke native di bawah dan dipakai sebagai
            // `targetPreampLinear` di DspEngine::process().
        }
        engine.applyPeqSnapshot(enabled, preampDb, count, types, fc, gain, q, revision)
    }

    fun release() {
        engine.release()
        converter.reset()
    }
}
