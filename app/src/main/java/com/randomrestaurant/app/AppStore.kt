package com.randomrestaurant.app

import java.io.File

const val DATA_FILE = "random-restaurant.json"

/** What happened when the app looked for its file in the shared folder. */
sealed interface Connection {
    /** Changes are being saved there. [loaded] is set when the app took over the data it found. */
    data class Connected(val loaded: AppData? = null) : Connection

    /** Android wants the person's OK before the app can use the folder. */
    data object NeedsAccess : Connection

    /** A new install, and there's no usable file there. */
    data object NothingSaved : Connection

    /** This install has its own restaurants and so does the file, and they differ. */
    data class Conflict(val saved: AppData) : Connection
}

/**
 * Saves the app's data in two places:
 *
 * - A file inside the app's storage ([privateDir]). App updates keep it, but Android
 *   deletes it when the app is uninstalled.
 * - The same file in [shared] (Documents/RandomRestaurant), which survives a reinstall.
 *
 * An earlier install's file is never overwritten before it was read or the person said so:
 * the shared copy is only written once [connect] succeeded for this install.
 *
 * @param installDir storage that Android's own backup doesn't copy to a new install.
 * @param olderData the data as saved by versions before the file existed, if any.
 */
class AppStore(
    privateDir: File,
    installDir: File,
    private val shared: SharedFolder,
    private val olderData: () -> String?,
) {
    private val file = File(privateDir, DATA_FILE)
    private val connectedMarker = File(installDir, "shared-folder-connected")
    private val declinedMarker = File(installDir, "shared-folder-declined")

    /** True when there's no saved data yet. */
    private val isFreshInstall: Boolean
        get() = !file.exists() && olderData() == null

    /** True once this install saves to the shared folder. */
    val isConnected: Boolean get() = connectedMarker.exists()

    /** True when the person put off sorting out the shared folder, so the app stops asking. */
    var declined: Boolean
        get() = declinedMarker.exists()
        set(value) {
            if (value) declinedMarker.createNewFile() else declinedMarker.delete()
        }

    fun load(): AppData {
        if (file.exists()) {
            runCatching { decodeAppData(file.readText()) }.onSuccess { return it }
        }
        return olderData()?.let { runCatching { decodeAppData(it) }.getOrNull() } ?: defaultAppData
    }

    /**
     * Saves [data] in the app's storage and, once connected, the shared folder.
     * False if the shared copy failed. Call off the main thread.
     */
    fun save(data: AppData): Boolean {
        val json = encodeAppData(data)
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(json)
        temp.renameTo(file)
        return !isConnected || shared.write(DATA_FILE, json)
    }

    /**
     * Looks for the file in the shared folder and starts saving there. A new install takes
     * over what it finds. With [replace], [current] wins over whatever is there.
     * Call off the main thread.
     */
    fun connect(current: AppData, replace: Boolean = false): Connection {
        val found = shared.read(DATA_FILE)
        if (found == SharedFile.NoAccess) return Connection.NeedsAccess
        if (!replace) {
            if (isConnected && found is SharedFile.Found) return Connection.Connected()
            val saved = (found as? SharedFile.Found)?.let { runCatching { decodeAppData(it.text) }.getOrNull() }
            if (saved != null && saved != current && (isFreshInstall || saved.categories.isNotEmpty())) {
                if (!isFreshInstall && current.categories.isNotEmpty()) return Connection.Conflict(saved)
                return use(saved)
            }
            if (saved == null && isFreshInstall) return Connection.NothingSaved
        }
        if (!shared.write(DATA_FILE, encodeAppData(current))) return Connection.NeedsAccess
        markConnected()
        return Connection.Connected()
    }

    /** Takes over [saved], the data found in the shared folder. */
    fun use(saved: AppData): Connection.Connected {
        markConnected()
        save(saved)
        return Connection.Connected(saved)
    }

    private fun markConnected() {
        connectedMarker.createNewFile()
        declined = false
    }
}
