package com.gray.player

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.gray.player.browse.ThumbFetcher
import com.gray.player.data.Store
import com.gray.player.data.VideoRepository

class App : Application(), SingletonImageLoader.Factory {
    val repository by lazy { VideoRepository(this) }
    val store by lazy { Store(this) }
    val servers by lazy { com.gray.player.network.SmbServers(this) }

    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(ThumbFetcher.Factory())
                add(ThumbFetcher.Keyer())
            }
            .crossfade(true)
            .build()
}
