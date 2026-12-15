package app.nyagro

import android.app.Application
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
}
