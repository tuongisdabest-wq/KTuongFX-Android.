package com.ktuongfx.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.ktuongfx.app.data.Net
import com.ktuongfx.app.data.Session
import com.ktuongfx.app.data.Store

class KTuongApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        CrashReport.install(this)
        Store.init(this)
        Net.init(this)
        Session.init(this)
    }

    /** Cache ảnh lớn + bỏ qua header no-cache của Worker để cuộn lại không phải tải lại ảnh. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("img"))
                .maxSizeBytes(200L * 1024 * 1024)
                .build()
        }
        .respectCacheHeaders(false)
        .crossfade(300)
        .build()
}
