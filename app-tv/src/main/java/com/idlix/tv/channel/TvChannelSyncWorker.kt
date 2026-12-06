package com.idlix.tv.channel

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.idlix.data.local.WatchHistoryStore
import com.idlix.data.repository.IdlixRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

class TvChannelSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val unfinished = WatchHistoryStore.getInstance(applicationContext).getUnfinishedItems()
            TvChannelManager.syncWatchNext(applicationContext, unfinished)

            val repository = IdlixRepository()
            coroutineScope {
                val trendingDef = async { repository.getTrendingMovies() }
                val moviesDef = async { repository.getPopularMovies() }
                val seriesDef = async { repository.getPopularSeries() }

                val trending = trendingDef.await()
                val movies = moviesDef.await()
                val series = seriesDef.await()

                TvChannelManager.publishCatalogChannels(
                    context = applicationContext,
                    trending = trending,
                    popularMovies = movies,
                    popularSeries = series
                )
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Channel sync attempt $runAttemptCount failed: ${e.message}")
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "TvChannelSyncWorker"
        private const val IMMEDIATE_WORK_NAME = "idlix_tv_channel_immediate_sync"
        private const val PERIODIC_WORK_NAME = "idlix_tv_channel_periodic_sync"

        fun enqueueImmediateSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<TvChannelSyncWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(IMMEDIATE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<TvChannelSyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
