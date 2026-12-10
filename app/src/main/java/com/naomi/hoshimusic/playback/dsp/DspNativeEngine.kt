package com.naomi.hoshimusic.playback.dsp

import com.naomi.hoshimusic.util.DiagLog
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Jembatan JNI ke mesin C++ `hoshi_dsp`.
 *
 * Tanggung jawab kelas ini HANYA: memegang native handle, memanggil fungsi
 * native, dan menjaga agar handle tidak pernah dipakai setelah dilepas.
 * Tidak tahu apa itu media3, tidak tahu apa itu AudioFormat, tidak tahu
 * apa itu buffer PCM.
 *
 * Pemisahan ini disengaja. Semua kegagalan yang pernah kita telusuri
 * (handle yang bocor, native yang tidak pernah di-init ulang setelah
 * reset, exception yang tidak tertangkap) berakar pada siklus hidup
 * handle, dan siklus hidup paling mudah ditelaah kalau terpisah dari
 * lapisan Media3.
 *
 * Threading: [currentHandle] dibaca tanpa lock supaya audio thread tidak
 * pernah memblokir. State lain hanya ditulis dari thread konfigurasi.
 */
class DspNativeEngine(private val tag: String) {

    @Volatile
    private var handle: Long = 0L

    @PublishedApi
    internal val handleAtomic = AtomicLong(0L)

    @PublishedApi
    internal val activeNativeCalls = AtomicInteger(0)

    @Volatile
    var isInitialized: Boolean = false
        private set

    @Volatile
    var isReleased: Boolean = false
        private set

    @Volatile
    var sampleRate: Int = 0
        private set

    /** Handle saat ini, atau 0. Aman dipanggil dari audio thread. */
    val currentHandle: Long get() = handleAtomic.get()

    val isUsable: Boolean
        get() = handleAtomic.get() != 0L && isInitialized && !isReleased

    /**
     * Buat handle native kalau belum ada.
     *
     * Dipanggil dari `onConfigure` supaya telemetry bisa melaporkan
     * "initialized" bahkan saat negosiasi format masih berjalan.
     */
    @Synchronized
    fun ensureCreated(): Long {
        if (isReleased) return 0L
        if (handle == 0L) {
            handle = nativeCreate()
            handleAtomic.set(handle)
        }
        return handle
    }

    /**
     * Inisialisasi mesin pada [rate] Hz.
     *
     * Aman dipanggil berulang: `DspEngine::init()` di C++ sudah
     * idempoten untuk sample rate yang sama.
     */
    fun init(rate: Int): Boolean {
        if (rate < 8000 || rate > 768000) {
            DiagLog.e(tag, "sample rate di luar rentang native: $rate")
            return false
        }
        activeNativeCalls.incrementAndGet()
        return try {
            val h = handleAtomic.get()
            if (h == 0L || isReleased) return false
            if (!safeCall { nativeInit(h, rate) }) return false
            sampleRate = rate
            isInitialized = true
            true
        } finally {
            activeNativeCalls.decrementAndGet()
        }
    }

    /**
     * Proses [lengthBytes] byte float stereo mulai dari [offsetBytes] di dalam
     * [buffer]. Panggil dari audio thread.
     *
     * Offset SENGAJA eksplisit dan TIDAK diturunkan dari `buffer.position()`.
     *
     * `PcmFormatConverter.toFloat()` meninggalkan `directBuffer` di posisi
     * TULIS, yaitu di UJUNG data yang baru ditulis (position == frames * 8).
     * Versi sebelumnya meneruskan `buffer.position()` sebagai offset, sehingga
     * native memproses wilayah SETELAH data (nol / sisa buffer lama) sementara
     * sample yang sebenarnya tidak disentuh sama sekali. Hasilnya: semua
     * preset terdengar identik, padahal semua indikator (handle, setParams,
     * telemetri, frame counter) tampak sehat.
     *
     * `GetDirectBufferAddress()` selalu mengembalikan alamat DASAR buffer dan
     * mengabaikan `position()`, jadi pemanggil harus menyebut offset-nya
     * sendiri; untuk `directBuffer` milik converter, nilainya selalu 0.
     */
    fun process(buffer: ByteBuffer, offsetBytes: Int, lengthBytes: Int) {
        if (lengthBytes < 8) return
        activeNativeCalls.incrementAndGet()
        try {
            val h = handleAtomic.get()
            if (h == 0L || !isInitialized || isReleased) return
            // Sengaja tanpa safeNativeCall: handle sudah divalidasi di atas,
            // dan try/catch per buffer menambah biaya di jalur audio.
            nativeProcess(h, buffer, lengthBytes, offsetBytes)
        } finally {
            activeNativeCalls.decrementAndGet()
        }
    }

    fun flush(): Boolean {
        activeNativeCalls.incrementAndGet()
        return try {
            val h = handleAtomic.get()
            if (h == 0L || !isInitialized || isReleased) return false
            safeCall { nativeFlush(h) }
        } finally {
            activeNativeCalls.decrementAndGet()
        }
    }

    /**
     * Reset mesin DAN turunkan status inisialisasi.
     *
     * Media3 tidak selalu menjalankan negosiasi format ulang setelah
     * reset. Versi lama membiarkan `isInitialized` tetap true, sehingga
     * mesin yang sudah di-flush tidak pernah di-init ulang dan playback
     * diam-diam jatuh ke jalur software — DSP mati tanpa error apa pun.
     *
     * Ini juga titik yang aman untuk menghapus handle yang tertunda:
     * `reset()` dipanggil dari audio thread (hook `onReset`), jadi tidak
     * mungkin ada panggilan `process()` yang sedang berjalan.
     */
    fun reset(): Boolean {
        activeNativeCalls.incrementAndGet()
        return try {
            val h = handleAtomic.get()
            val ok = if (h != 0L && isInitialized && !isReleased) safeCall { nativeReset(h) } else false
            isInitialized = false
            ok
        } finally {
            activeNativeCalls.decrementAndGet()
        }
    }

    /**
     * Lepas handle dengan aman tanpa memory leak maupun use-after-free.
     */
    @Synchronized
    fun release() {
        isReleased = true
        isInitialized = false
        handle = 0L
        val h = handleAtomic.getAndSet(0L)
        if (h != 0L) {
            while (activeNativeCalls.get() > 0) {
                Thread.yield()
            }
            runCatching { nativeRelease(h) }
        }
    }

    // ------------------------------------------------------- setter native

    fun setAdaptiveEnabled(on: Boolean) = withHandle("setAdaptiveEnabled") { nativeSetAdaptiveDspEnabled(it, on) }
    fun setEnabled(on: Boolean) = withHandle("setEnabled") { nativeSetEnabled(it, on) }
    fun setParams(params: FloatArray) = withHandle("setParams") { nativeSetParams(it, params) }
    fun setBtClarity(on: Boolean) = withHandle("setBtClarity") { nativeSetBtClarity(it, on) }
    fun setAmbience(on: Boolean) = withHandle("setAmbience") { nativeSetAmbience(it, on) }
    fun setPreampGain(gain: Float) = withHandle("setPreampGain") { nativeSetPreampGain(it, gain) }
    fun setSpatialAudioMode(mode: Int) = withHandle("setSpatialAudioMode") { nativeSetSpatialAudioMode(it, mode) }
    fun setSystemVolume(volume: Float) = withHandle("setSystemVolume") { nativeSetSystemVolume(it, volume) }

    fun applyPeqSnapshot(
        enabled: Boolean,
        preampDb: Float,
        count: Int,
        types: IntArray,
        fc: FloatArray,
        gain: FloatArray,
        q: FloatArray,
        revision: Int
    ) = withHandle("applyPeqSnapshot") {
        nativeApplyPeqSnapshot(it, enabled, preampDb, count, types, fc, gain, q, revision)
    }

    /** Snapshot telemetry, atau null kalau mesin belum hidup. */
    fun telemetry(): DspTelemetry? {
        activeNativeCalls.incrementAndGet()
        return try {
            val h = handleAtomic.get()
            if (h == 0L || isReleased) return null
            nativeGetTelemetrySnapshot(h)
        } catch (e: UnsatisfiedLinkError) {
            null
        } finally {
            activeNativeCalls.decrementAndGet()
        }
    }

    // -------------------------------------------------------------- internal

    private inline fun withHandle(label: String, block: (Long) -> Unit): Boolean {
        activeNativeCalls.incrementAndGet()
        try {
            val h = handleAtomic.get()
            if (h == 0L || isReleased) {
            // [DEFECT 3] Dulu kondisi ini `return false` tanpa jejak apa pun.
            //
            // `isInitialized` hanya jadi true di dalam
            // `HoshiDspProcessor.onConfigure` -> `engine.init(sr)` yang dipanggil
            // media3 di audio thread, sedangkan coordinator menerapkan config
            // dari `serviceScope` (Dispatchers.Main) begitu processor di-attach
            // di `onCreate()`. Jadi setiap config yang jatuh di jendela itu
            // hilang tanpa error — dan tidak ada cara membuktikannya dari luar.
            //
            // Onset yang paling nyata: `onReset()` -> `engine.reset()`
            // mengembalikan `isInitialized` ke false, sementara service
            // memanggil `initializePlayer(forceRecreate = true)` pada
            // perubahan rute dan saat `boutiqueBypassEnabled` toggled, dengan
            // `detachProcessor()` tidak pernah dipanggil di jalur reuse.
            //
            // Config yang hilang biasanya dipulihkan oleh
            // `pushAllStateToNative()` di akhir `onConfigure`, tapi hanya untuk
            // state yang ada di `desiredConfig` pada saat itu. Penandaan
            // ini membuat sisanya terlihat di DiagLog.
            droppedSetters += 1
            DiagLog.w(
                tag,
                "setter '$label' DILEWATI: handle=${if (h != 0L) "ada" else "0"} " +
                    "initialized=$isInitialized released=$isReleased " +
                    "(total dilewati=$droppedSetters) — configure belum selesai"
            )
                return false
            }
            return safeCall { block(h) }
        } finally {
            activeNativeCalls.decrementAndGet()
        }
    }

    /** Berapa banyak setter yang hilang karena mesin belum di-init. */
    @Volatile
    var droppedSetters: Int = 0
        private set

    /** Bungkus panggilan native; `UnsatisfiedLinkError` mematikan library. */
    private inline fun safeCall(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (e: UnsatisfiedLinkError) {
        DspNativeLib.libraryLoaded = false
        DiagLog.e(tag, "JNI tidak tersedia", e)
        false
    }

    // ------------------------------------------------------------- native JNI
    //
    // Nama simbol JNI diturunkan dari package + class, jadi SETELAH kelas ini
    // dipindah ke `com.naomi.hoshimusic.playback.dsp`, nama fungsi di
    // hoshi_dsp_core.cpp harus ikut diubah dari
    //   Java_com_naomi_hoshimusic_playback_HoshiDspProcessor_native*
    // menjadi
    //   Java_com_naomi_hoshimusic_playback_dsp_DspNativeEngine_native*
    //
    // Semua adalah instance method (bukan @JvmStatic) supaya parameter
    // kedua di sisi C++ tetap `jobject`, sama seperti sebelumnya.

    private external fun nativeCreate(): Long
    private external fun nativeInit(handle: Long, sampleRate: Int)
    private external fun nativeProcess(handle: Long, buffer: ByteBuffer, length: Int, offset: Int)
    private external fun nativeFlush(handle: Long)
    private external fun nativeReset(handle: Long)
    private external fun nativeRelease(handle: Long)
    private external fun nativeSetSystemVolume(handle: Long, volume: Float)
    private external fun nativeGetTelemetrySnapshot(handle: Long): DspTelemetry?
    private external fun nativeApplyPeqSnapshot(
        handle: Long, enabled: Boolean, preampDb: Float, count: Int,
        types: IntArray, fc: FloatArray, gain: FloatArray, q: FloatArray, revision: Int
    )
    private external fun nativeSetAdaptiveDspEnabled(handle: Long, enabled: Boolean)
    private external fun nativeSetEnabled(handle: Long, enabled: Boolean)
    private external fun nativeSetParams(handle: Long, params: FloatArray)
    private external fun nativeSetBtClarity(handle: Long, enabled: Boolean)
    private external fun nativeSetAmbience(handle: Long, enabled: Boolean)
    private external fun nativeSetPreampGain(handle: Long, gain: Float)
    private external fun nativeSetSpatialAudioMode(handle: Long, mode: Int)

    companion object {
        /**
         * Muat library native sekali saja.
         *
         * Dipisah dari instance karena `System.loadLibrary` harus selesai
         * sebelum instance pertama dipakai, sementara handle baru dibuat
         * jauh kemudian saat negosiasi format.
         */
        @Synchronized
        fun ensureLibraryLoaded() {
            if (libraryLoadAttempted) return
            libraryLoadAttempted = true
            try {
                System.loadLibrary("hoshi_dsp")
                DspNativeLib.libraryLoaded = true
                DiagLog.i("HoshiDsp", "library native hoshi_dsp berhasil dimuat")
            } catch (e: UnsatisfiedLinkError) {
                DspNativeLib.libraryLoaded = false
                DiagLog.e("HoshiDsp", "gagal memuat library native hoshi_dsp", e)
            } catch (e: Exception) {
                DspNativeLib.libraryLoaded = false
                DiagLog.e("HoshiDsp", "gagal memuat library native hoshi_dsp", e)
            }
        }

        /** True kalau `libhoshi_dsp.so` berhasil dimuat. */
        val libraryLoaded: Boolean get() = DspNativeLib.libraryLoaded

        @Volatile
        private var libraryLoadAttempted = false
    }
}

/**
 * Holder status library native.
 *
 * Dipisah supaya bisa ditulis dari [DspNativeEngine.safeCall] tanpa
 * membuat `libraryLoaded` jadi `lateinit` yang hanya bisa di-set sekali.
 */
internal object DspNativeLib {
    @Volatile
    @JvmStatic
    var libraryLoaded: Boolean = false
}
