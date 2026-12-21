package app.nyagro

import android.content.Context

/** Non-secret flags and ids. Secrets live in [app.nyagro.security.LocalKeyVault]. */
class AppPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("nyagro_prefs", Context.MODE_PRIVATE)

    /** "", "pin" or "password". Empty until the person sets a vault lock. */
    var vaultType: String
        get() = sp.getString("vault_type", "") ?: ""
        set(v) = sp.edit().putString("vault_type", v).apply()
    var vaultSalt: String
        get() = sp.getString("vault_salt", "") ?: ""
        set(v) = sp.edit().putString("vault_salt", v).apply()
    var vaultHash: String
        get() = sp.getString("vault_hash", "") ?: ""
        set(v) = sp.edit().putString("vault_hash", v).apply()
    var vaultFails: Int
        get() = sp.getInt("vault_fails", 0)
        set(v) = sp.edit().putInt("vault_fails", v).apply()
    var vaultLockUntil: Long
        get() = sp.getLong("vault_lock_until", 0L)
        set(v) = sp.edit().putLong("vault_lock_until", v).apply()

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboarding_done", false)
        set(v) = sp.edit().putBoolean("onboarding_done", v).apply()

    var recoveryConfirmed: Boolean
        get() = sp.getBoolean("recovery_confirmed", false)
        set(v) = sp.edit().putBoolean("recovery_confirmed", v).apply()

    var permissionAsked: Boolean
        get() = sp.getBoolean("permission_asked", false)
        set(v) = sp.edit().putBoolean("permission_asked", v).apply()

    var storageChatId: Long
        get() = sp.getLong("storage_chat_id", 0L)
        set(v) = sp.edit().putLong("storage_chat_id", v).apply()

    var storageHeaderMessageId: Long
        get() = sp.getLong("storage_header_message_id", 0L)
        set(v) = sp.edit().putLong("storage_header_message_id", v).apply()

    var storageHeaderPinned: Boolean
        get() = sp.getBoolean("storage_header_pinned", false)
        set(v) = sp.edit().putBoolean("storage_header_pinned", v).apply()

    var storageQuietDone: Boolean
        get() = sp.getBoolean("storage_quiet_done", false)
        set(v) = sp.edit().putBoolean("storage_quiet_done", v).apply()

    var lockEnabled: Boolean
        get() = sp.getBoolean("lock_enabled", false)
        set(v) = sp.edit().putBoolean("lock_enabled", v).apply()

    /** The app PIN: only a salted slow hash. Empty until the person sets one. */
    var appPinSalt: String
        get() = sp.getString("app_pin_salt", "") ?: ""
        set(v) = sp.edit().putString("app_pin_salt", v).apply()
    var appPinHash: String
        get() = sp.getString("app_pin_hash", "") ?: ""
        set(v) = sp.edit().putString("app_pin_hash", v).apply()
    var appPinFails: Int
        get() = sp.getInt("app_pin_fails", 0)
        set(v) = sp.edit().putInt("app_pin_fails", v).apply()
    var appPinLockUntil: Long
        get() = sp.getLong("app_pin_lock_until", 0L)
        set(v) = sp.edit().putLong("app_pin_lock_until", v).apply()

    /** How long the app may stay in the background before it asks for the PIN again. */
    var autoLockMs: Long
        get() = sp.getLong("auto_lock_ms", 60_000L)
        set(v) = sp.edit().putLong("auto_lock_ms", v).apply()
    var biometricUnlock: Boolean
        get() = sp.getBoolean("biometric_unlock", false)
        set(v) = sp.edit().putBoolean("biometric_unlock", v).apply()

    var blockScreenshots: Boolean
        get() = sp.getBoolean("block_screenshots", false)
        set(v) = sp.edit().putBoolean("block_screenshots", v).apply()

    var wifiOnly: Boolean
        get() = sp.getBoolean("wifi_only", false)
        set(v) = sp.edit().putBoolean("wifi_only", v).apply()

    /** Folder sync checks the synced folders about every 30 minutes, even when the app is closed. */
    var syncBackground: Boolean
        get() = sp.getBoolean("sync_background", true)
        set(v) = sp.edit().putBoolean("sync_background", v).apply()

    var chargingOnly: Boolean
        get() = sp.getBoolean("charging_only", false)
        set(v) = sp.edit().putBoolean("charging_only", v).apply()

    /** Starred files, by id. Kept on this phone only. */
    var saveTarget: String
        get() = sp.getString("saveTarget", "internal") ?: "internal"
        set(v) = sp.edit().putString("saveTarget", v).apply()

    var language: String
        get() = sp.getString("language", "en") ?: "en"
        set(v) = sp.edit().putString("language", v).apply()

    var hiddenFiles: Set<String>
        get() = sp.getStringSet("hiddenFiles", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("hiddenFiles", v).apply()

    var hiddenPeople: Set<String>
        get() = sp.getStringSet("hiddenPeople", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("hiddenPeople", v).apply()

    var vaultBiometric: Boolean
        get() = sp.getBoolean("vaultBiometric", false)
        set(v) = sp.edit().putBoolean("vaultBiometric", v).apply()

    var starred: Set<String>
        get() = sp.getStringSet("starred", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("starred", v).apply()

    /** Files in the cloud trash: "id<TAB>original folder<TAB>deleted at". Kept on this phone only. */
    var trashMeta: Set<String>
        get() = sp.getStringSet("trash_meta", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("trash_meta", v).apply()

    /** Folders the person made that hold no file yet. They live on this phone only. */
    var emptyFolders: Set<String>
        get() = sp.getStringSet("empty_folders", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("empty_folders", v).apply()
}
