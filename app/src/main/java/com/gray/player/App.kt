package com.gray.player

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.imageLoader
import coil3.request.crossfade
import com.gray.player.browse.ThumbFetcher
import com.gray.player.data.Store
import com.gray.player.data.Updater
import com.gray.player.data.VideoRepository
import com.gray.player.network.SmbServers
import com.gray.player.player.OnlineSubtitles
import kotlinx.coroutines.Dispatchers

class App : Application(), SingletonImageLoader.Factory {
    val store by lazy { Store(this) }
    val repository by lazy { VideoRepository(this, onRead = store::adopt) }
    val servers by lazy { SmbServers(this) }
    val updater by lazy { Updater(this) }
    val subtitles by lazy { OnlineSubtitles(this) }

    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
    }

    /** After the hidden folders are off again: their file list goes with the next scan, and their pictures here. */
    fun forgetHidden() {
        repository.refresh()
        imageLoader.memoryCache?.clear()
        Thread { imageLoader.diskCache?.clear() }.start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(ThumbFetcher.Factory())
                add(ThumbFetcher.Keyer())
            }
            .crossfade(true)
            // A fast fling asks for dozens of thumbnails; a few at a time leaves the CPU to scrolling, and skipped ones never start.
            .fetcherCoroutineContext(Dispatchers.IO.limitedParallelism(4))
            .build()
}
