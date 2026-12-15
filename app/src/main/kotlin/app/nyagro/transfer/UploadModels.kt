package app.nyagro.transfer

enum class UploadStatus { Queued, Encrypting, Uploading, Done, Failed }

data class UploadItem(
    val id: String,
    val name: String,
    val totalBytes: Long,
    val doneBytes: Long,
    val status: UploadStatus,
    val note: String? = null,
    val download: Boolean = false,
    val paused: Boolean = false,
)

/** A finished file, as shown in the list. Built from the sealed manifest, so names exist only on this phone. */
data class FileItem(
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val createdAtMillis: Long,
    val parts: Int,
    val folder: String = "",
    val hasThumb: Boolean = false,
)

/** Notes are stored as ordinary encrypted files with this type, so they sync and restore like everything else. */
const val NOTE_MIME = "text/x-nyagro-note"

/** Files in this folder are hidden everywhere until the vault is unlocked with the phone's screen lock. */
const val VAULT_FOLDER = ".vault"

/** Deleted files wait here for 30 days. The folder name starts with a dot, so it never shows as a normal folder. */
const val TRASH_FOLDER = ".trash"
const val TRASH_DAYS = 30

/** Where a trashed file came from and when it was deleted. Kept on this phone only. */
data class TrashInfo(val originalFolder: String, val deletedAt: Long)

fun FileItem.inTrash(): Boolean = folder == TRASH_FOLDER

fun FileItem.inVault(): Boolean = folder == VAULT_FOLDER || folder.startsWith("$VAULT_FOLDER/")
