package app.nyagro.crypto

/** Raised when authentication fails or input is malformed. Never carries key material. */
class CryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)
