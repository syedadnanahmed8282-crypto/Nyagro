package app.nyagro.sync

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nyagro.AppViewModel
import app.nyagro.NyagroApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Wakes up about every 30 minutes, even when the app is closed, brings Telegram up without any screen and lets
 * Folder sync check the synced folders. The app's own ViewModel does the work, so keys and Telegram are used and
 * released exactly as when the app is open. Nothing here holds keys or data.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? NyagroApp ?: return Result.success()
        val vm = withContext(Dispatchers.Main) {
            ViewModelProvider(app.viewModels, ViewModelProvider.AndroidViewModelFactory.getInstance(app))[AppViewModel::class.java]
        }
        try {
            vm.backgroundSync(MAX_MS)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The next round tries again. A failure here must not make the system retry in a tight loop.
        } finally {
            withContext(Dispatchers.Main) { vm.backgroundDone() }
        }
        return Result.success()
    }

    private companion object {
        /** The system stops background jobs after about ten minutes. */
        const val MAX_MS = 9L * 60 * 1000
    }
}

object SyncScheduler {
    private const val NAME = "nyagro-folder-sync"

    /**
     * Schedules the periodic check, or cancels it when [enabled] is false. [replace] applies new conditions at once;
     * otherwise an existing schedule is kept so its timer is not reset every time the app opens.
     */
    fun update(context: Context, enabled: Boolean, wifiOnly: Boolean, chargingOnly: Boolean, replace: Boolean) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(chargingOnly)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES).setConstraints(constraints).build()
        wm.enqueueUniquePeriodicWork(
            NAME,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
