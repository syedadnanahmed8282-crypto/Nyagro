package app.nyagro.transfer

import app.nyagro.telegram.ErrorText
import app.nyagro.telegram.TdException
import kotlinx.coroutines.delay
import java.security.SecureRandom
import kotlin.math.min

private val jitter = SecureRandom()

/** Obeys Telegram's "retry after N seconds" and retries brief network trouble with growing pauses. */
suspend fun <T> withTdRetry(block: suspend () -> T): T {
    var attempt = 0
    while (true) {
        try {
            return block()
        } catch (e: TdException) {
            attempt++
            val wait = ErrorText.retryAfterSeconds(e.message ?: "")
            val transient = e.code == 408 || e.code == 500 || e.code == 502 || e.code == 503 || e.code == 504
            if (wait != null && attempt <= 8) {
                delay((wait + 1) * 1000L)
            } else if (transient && attempt <= 5) {
                delay(min(30_000L, 1000L shl attempt) + jitter.nextInt(500))
            } else {
                throw e
            }
        }
    }
}
