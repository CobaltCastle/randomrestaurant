package com.randomrestaurant.app

/** A shared folder in memory. */
class FakeFolder(val files: MutableMap<String, String> = mutableMapOf()) : SharedFolder {
    var accessible = true

    override fun read(name: String): SharedFile {
        val text = files[name] ?: return SharedFile.Missing
        return if (accessible) SharedFile.Found(text) else SharedFile.NoAccess
    }

    override fun write(name: String, text: String): Boolean {
        // Like Android: without access, only files that aren't there yet can be made.
        if (!accessible && name in files) return false
        files[name] = text
        return true
    }
}
