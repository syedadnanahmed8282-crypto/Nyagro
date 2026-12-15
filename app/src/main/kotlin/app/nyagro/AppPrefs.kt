package app.nyagro

import android.content.Context

/** Non-secret flags and ids. Secrets live in [app.nyagro.security.LocalKeyVault]. */
class AppPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("nyagro_prefs", Context.MODE_PRIVATE)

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

    var blockScreenshots: Boolean
        get() = sp.getBoolean("block_screenshots", false)
        set(v) = sp.edit().putBoolean("block_screenshots", v).apply()

    var wifiOnly: Boolean
        get() = sp.getBoolean("wifi_only", false)
        set(v) = sp.edit().putBoolean("wifi_only", v).apply()

    var chargingOnly: Boolean
        get() = sp.getBoolean("charging_only", false)
        set(v) = sp.edit().putBoolean("charging_only", v).apply()

    /** Starred files, by id. Kept on this phone only. */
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
