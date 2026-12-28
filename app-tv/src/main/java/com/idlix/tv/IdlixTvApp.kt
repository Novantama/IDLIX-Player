package com.idlix.tv

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.idlix.data.api.ApiClient
import com.idlix.data.local.PlayerAppearanceStore
import com.idlix.data.local.WatchHistoryStore
import com.idlix.tv.channel.TvChannelManager
import com.idlix.tv.channel.TvChannelSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

internal fun isMainProcessName(processName: String?, packageName: String): Boolean {
    return processName.isNullOrBlank() || processName == packageName
}

class IdlixTvApp : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appContext = this
        ApiClient.init(this, "IdlixTV-Client/1.0 (Android TV)")

        if (!isMainProcessName(resolveCurrentProcessName(), packageName)) {
            return
        }

        PlayerAppearanceStore.init(this)

        try {
            TvChannelSyncWorker.schedulePeriodicSync(this)
        } catch (t: Throwable) {
            Log.w("IdlixTvApp", "Failed to schedule periodic channel sync", t)
        }
        observeWatchHistoryForWatchNext()
    }

    private fun resolveCurrentProcessName(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return Application.getProcessName()
        }
        try {
            val cmdline = File("/proc/self/cmdline").readText()
                .replace("\u0000", "")
                .trim()
            if (cmdline.isNotBlank()) return cmdline
        } catch (_: Throwable) {
        }
        return try {
            val pid = Process.myPid()
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        } catch (_: Throwable) {
            null
        }
    }

    private fun observeWatchHistoryForWatchNext() {
        val historyStore = WatchHistoryStore.getInstance(this)
        appScope.launch {
            var lastIds: List<String>? = null
            var lastSyncTimeMs = 0L
            historyStore.historyFlow.collect { items ->
                val unfinished = items.filter { it.isUnfinished }
                val currentIds = unfinished.map { it.contentId }
                val now = System.currentTimeMillis()
                val structureChanged = currentIds != lastIds
                if (structureChanged || (now - lastSyncTimeMs) >= 15_000L) {
                    lastIds = currentIds
                    lastSyncTimeMs = now
                    TvChannelManager.syncWatchNext(this@IdlixTvApp, unfinished)
                }
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(ApiClient.okHttpClient)
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .decoderDispatcher(Dispatchers.IO)
            .fetcherDispatcher(Dispatchers.IO)
            .transformationDispatcher(Dispatchers.IO)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(150L * 1024 * 1024) // 150 MB
                    .build()
            }
            .crossfade(false)
            .build()
    }

    companion object {
        lateinit var appContext: Application
            private set
    }
}
