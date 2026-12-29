package com.randomrestaurant.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

/** What came back from reading a file in the shared folder. */
sealed interface SharedFile {
    data class Found(val text: String) : SharedFile
    data object Missing : SharedFile

    /** There may be a file, but Android won't let the app open it yet. */
    data object NoAccess : SharedFile
}

/** A folder that outlives the app, holding small text files. */
interface SharedFolder {
    fun read(name: String): SharedFile

    /** Creates or replaces a file. False if it couldn't be written. */
    fun write(name: String, text: String): Boolean
}

/**
 * Documents/RandomRestaurant on the phone's shared storage.
 *
 * Android 11 and newer let an app create files here and open the ones it made, without
 * asking. Once the app is uninstalled those files stop counting as its own, so after a
 * reinstall the person has to approve the folder once ([useFolder]). Android 10 and older
 * use the storage permission instead.
 */
class DocumentsFolder(private val context: Context) : SharedFolder {
    @Suppress("DEPRECATION")
    private val dir = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), FOLDER,
    )

    override fun read(name: String): SharedFile =
        approvedFolder()?.let { readApproved(it, name) } ?: readDirectly(name)

    override fun write(name: String, text: String): Boolean =
        approvedFolder()?.let { writeApproved(it, name, text) } == true || writeDirectly(name, text)

    // ---- By file path ----

    private fun readDirectly(name: String): SharedFile {
        if (needsPermission && !hasPermission()) return SharedFile.NoAccess
        val file = File(dir, name)
        return runCatching { SharedFile.Found(file.readText()) }
            .getOrElse { if (file.exists()) SharedFile.NoAccess else SharedFile.Missing }
    }

    private fun writeDirectly(name: String, text: String): Boolean = runCatching {
        dir.mkdirs()
        File(dir, name).writeText(text)
    }.isSuccess

    private fun hasPermission(): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    // ---- Through the folder the person approved ----

    /** The approved folder, if there is one. Android forgets the approval on uninstall. */
    private fun approvedFolder(): Uri? = context.contentResolver.persistedUriPermissions
        .firstOrNull { it.isReadPermission && it.isWritePermission && isOurFolder(it.uri) }?.uri

    private fun fileIn(folder: Uri, name: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(folder, "$FOLDER_ID/$name")

    private fun exists(document: Uri): Boolean = runCatching {
        context.contentResolver
            .query(document, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { it.moveToFirst() }
    }.getOrNull() == true

    /** Null when the folder itself is gone. */
    private fun readApproved(folder: Uri, name: String): SharedFile? {
        val file = fileIn(folder, name)
        if (!exists(file)) {
            val folderExists = exists(DocumentsContract.buildDocumentUriUsingTree(folder, FOLDER_ID))
            return if (folderExists) SharedFile.Missing else null
        }
        return runCatching {
            context.contentResolver.openInputStream(file)!!.use { SharedFile.Found(it.readBytes().decodeToString()) }
        }.getOrDefault(SharedFile.NoAccess)
    }

    private fun writeApproved(folder: Uri, name: String, text: String): Boolean = runCatching {
        val resolver = context.contentResolver
        val file = fileIn(folder, name).takeIf(::exists) ?: DocumentsContract.createDocument(
            resolver, DocumentsContract.buildDocumentUriUsingTree(folder, FOLDER_ID), "application/json", name,
        )!!
        resolver.openOutputStream(file, "wt")!!.use { it.write(text.toByteArray()) }
    }.isSuccess

    /** Keeps access to a folder from the "open folder" picker. False if it isn't this folder. */
    fun useFolder(uri: Uri): Boolean = isOurFolder(uri) && runCatching {
        context.contentResolver.takePersistableUriPermission(uri, READ_WRITE)
    }.isSuccess

    companion object {
        const val FOLDER = "RandomRestaurant"
        const val PERMISSION = Manifest.permission.WRITE_EXTERNAL_STORAGE
        private const val AUTHORITY = "com.android.externalstorage.documents"
        private const val FOLDER_ID = "primary:Documents/$FOLDER"
        private const val READ_WRITE =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** True where access comes from the storage permission, not from approving the folder. */
        val needsPermission: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.R

        /** Where file and folder pickers should open. */
        val pickerStart: Uri = DocumentsContract.buildDocumentUri(AUTHORITY, FOLDER_ID)

        private fun isOurFolder(uri: Uri): Boolean = uri.authority == AUTHORITY &&
            runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().equals(FOLDER_ID, ignoreCase = true)
    }
}
