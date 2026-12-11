package app.nyagro.telegram

/** Turns TDLib error codes and messages into short text for people. */
object ErrorText {
    private val retryAfter = Regex("""(?:RETRY AFTER|FLOOD_WAIT_)\s*(\d+)""")

    fun friendly(code: Int, message: String): String {
        val m = message.uppercase()
        retryAfter.find(m)?.let { return "Too many attempts. Try again in ${waitText(it.groupValues[1].toInt())}." }
        return when {
            "PHONE_NUMBER_INVALID" in m -> "This phone number is not valid for the selected country."
            "PHONE_NUMBER_BANNED" in m -> "Telegram has blocked this phone number."
            "PHONE_NUMBER_FLOOD" in m -> "Too many login attempts for this number. Try again later."
            "PHONE_CODE_INVALID" in m || "CODE_INVALID" in m -> "That code is wrong. Check it and try again."
            "PHONE_CODE_EXPIRED" in m || "CODE_EXPIRED" in m -> "That code has expired. Go back and request a new one."
            "PASSWORD_HASH_INVALID" in m || "PASSWORD_INVALID" in m -> "That password is wrong."
            "API_ID_INVALID" in m -> "The Telegram API key in this build is not valid."
            "API_ID_PUBLISHED_FLOOD" in m -> "The Telegram API key in this build is limited. Use your own key."
            "NETWORK" in m || "CONNECTION" in m || code == 500 -> "Network problem. Check your connection and try again."
            message.isBlank() -> "Something went wrong (code $code)."
            else -> message
        }
    }

    /** Seconds Telegram asked us to wait, or null when the error is not a rate limit. */
    fun retryAfterSeconds(message: String): Int? =
        retryAfter.find(message.uppercase())?.groupValues?.get(1)?.toIntOrNull()

    fun waitText(seconds: Int): String = when {
        seconds < 90 -> plural(seconds.coerceAtLeast(1), "second")
        seconds < 5400 -> plural((seconds + 59) / 60, "minute")
        else -> plural((seconds + 3599) / 3600, "hour")
    }

    private fun plural(n: Int, unit: String) = if (n == 1) "1 $unit" else "$n ${unit}s"
}
