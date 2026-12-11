package com.naomi.hoshimusic

import android.app.Application
import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import coil.ImageLoader
import coil.ImageLoaderFactory
import android.os.Build
import coil.decode.DataSource
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options
import com.naomi.hoshimusic.data.EmbeddedArtworkLoader
import com.naomi.hoshimusic.util.DiagLog

class HoshiMusicApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        // WAJIB paling awal: logd diblokir oleh sebagian OEM untuk UID app
        // pihak ketiga, sehingga android.util.Log tidak bisa dipakai sebagai
        // sumber diagnosis. Lihat DiagLog untuk cara membacanya.
        DiagLog.init(this)
    }

    override fun newImageLoader(): ImageLoader {
        val artworkLoader = EmbeddedArtworkLoader(this)
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(128L * 1024 * 1024)
                    .build()
            }
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(AudioArtworkFetcher.Factory(this@HoshiMusicApplication, artworkLoader))
            }
            .build()
    }
}

class AudioArtworkFetcher(
    private val data: Uri,
    private val context: Context,
    private val loader: EmbeddedArtworkLoader
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val bitmap = loader.loadArtwork(data) ?: return null
        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = false,
            dataSource = DataSource.DISK
        )
    }

    class Factory(
        private val context: Context,
        private val loader: EmbeddedArtworkLoader
    ) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val mimeType = context.contentResolver.getType(data)
            val isAudio = mimeType?.startsWith("audio/") == true ||
                data.path?.let { path ->
                    AUDIO_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) }
                } == true

            return if (isAudio) AudioArtworkFetcher(data, context, loader) else null
        }

        private companion object {
            val AUDIO_EXTENSIONS = listOf(
                ".mp3", ".flac", ".wav", ".m4a", ".aac", ".ogg", ".opus", ".alac", ".wma", ".dsf", ".dff"
            )
        }
    }
}
