package app.nyagro

import android.app.Application
import android.content.Intent
import androidx.lifecycle.ViewModelStore

class NyagroApp : Application() {
    /**
     * The app's ViewModel lives here, not in the screen. A transfer then keeps running when the screen is closed
     * or swiped away, because the transfer notification keeps this process alive. The ViewModel is released
     * (keys wiped, Telegram closed) as soon as the screen is gone and no transfer is running.
     */
    val viewModels = ViewModelStore()

    fun releaseViewModels() {
        viewModels.clear()
    }

    override fun onCreate() {
        super.onCreate()
        installCrashReport()
    }

    /**
     * Temporary helper: if the app crashes, show where (error class names and code lines only, never the
     * error text, so no file names or personal data) on a plain screen so it can be copied and sent.
     */
    private fun installCrashReport() {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val sb = StringBuilder()
                var t: Throwable? = e
                var depth = 0
                while (t != null && depth < 5) {
                    sb.append(if (depth == 0) "" else "Caused by: ").append(t.javaClass.name).append('\n')
                    t.stackTrace.take(25).forEach { sb.append("  at ").append(it.toString()).append('\n') }
                    t = t.cause
                    depth++
                }
                val i = Intent(this, CrashReportActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra("trace", "thread=" + thread.name + "\n" + sb.toString())
                startActivity(i)
                Thread.sleep(400)
            } catch (_: Throwable) {
            }
            old?.uncaughtException(thread, e)
        }
    }
}
