package com.idlix.tv.channel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.tvprovider.media.tv.TvContractCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles Android TV system broadcasts for channel initialization and
 * user-initiated removal of preview/watch-next programs from the launcher.
 */
class TvChannelReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appCtx = context.applicationContext

        when (action) {
            TvContractCompat.ACTION_INITIALIZE_PROGRAMS -> {
                Log.d(TAG, "Received ACTION_INITIALIZE_PROGRAMS")
                TvChannelSyncWorker.enqueueImmediateSync(appCtx)
                TvChannelSyncWorker.schedulePeriodicSync(appCtx)
            }

            TvContractCompat.ACTION_WATCH_NEXT_PROGRAM_BROWSABLE_DISABLED -> {
                val programId = intent.getLongExtra(TvContractCompat.EXTRA_WATCH_NEXT_PROGRAM_ID, -1L)
                if (programId > 0L) {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            TvChannelManager.removeWatchNextProgramBySystemId(appCtx, programId)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            TvContractCompat.ACTION_PREVIEW_PROGRAM_BROWSABLE_DISABLED -> {
                val programId = intent.getLongExtra(TvContractCompat.EXTRA_PREVIEW_PROGRAM_ID, -1L)
                Log.d(TAG, "Preview program $programId disabled by launcher")
            }
        }
    }

    companion object {
        private const val TAG = "TvChannelReceiver"
    }
}
