package app.nyagro.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import app.nyagro.MainActivity
import app.nyagro.R

/**
 * Only keeps the app process alive, with a visible notification, while a transfer runs. The transfer itself
 * runs in the app as before, so this service holds no keys and touches no data.
 */
class TransferService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: "Working"
        val percent = intent?.getIntExtra(EXTRA_PERCENT, -1) ?: -1
        val notification = build(this, text, percent)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL_ID = "transfers"
        private const val NOTIFICATION_ID = 41
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_PERCENT = "percent"

        fun show(context: Context, text: String, percent: Int) {
            try {
                context.startForegroundService(
                    Intent(context, TransferService::class.java)
                        .putExtra(EXTRA_TEXT, text)
                        .putExtra(EXTRA_PERCENT, percent),
                )
            } catch (_: Exception) {
                // The system may refuse to start a service while the app is in the background. The transfer still runs.
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, TransferService::class.java))
            } catch (_: Exception) {
            }
        }

        private fun build(context: Context, text: String, percent: Int): Notification {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "File transfers", NotificationManager.IMPORTANCE_LOW),
            )
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val builder = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_transfer)
                .setContentTitle("Nyagro is transferring files")
                .setContentText(if (percent >= 0) "$text · $percent%" else text)
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
            if (percent >= 0) builder.setProgress(100, percent, false)
            return builder.build()
        }
    }
}
