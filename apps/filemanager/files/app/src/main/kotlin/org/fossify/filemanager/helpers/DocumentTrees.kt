package org.fossify.filemanager.helpers

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.buildChildDocumentsUriUsingTree
import android.provider.DocumentsContract.buildDocumentUriUsingTree
import android.provider.DocumentsContract.getDocumentId
import android.provider.DocumentsContract.getTreeDocumentId
import org.fossify.commons.extensions.getMimeType
import java.io.FileNotFoundException

/**
 * Files kept by other apps (Nextcloud, Termux…), reached with the Storage Access Framework. Android lets
 * the apps see only the folders that were picked by the user, the grants are the list of the resources.
 */
private const val LOCAL_FILES_AUTHORITY = "com.android.externalstorage.documents"
private const val TERMUX_AUTHORITY = "com.termux.documents"
private const val TERMUX_HOME = "/data/data/com.termux/files/home"
private const val PLAIN_MIME_TYPE = "application/octet-stream"

/** the files of the device itself and the technical providers of the system */
private const val SYSTEM_PREFIX = "com.android."

data class DocumentApp(val authority: String, val name: String, val icon: Drawable?)

data class DocumentItem(
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val size: Long,
    val modified: Long,
    val flags: Int,
) {
    val isDirectory get() = mimeType == Document.MIME_TYPE_DIR
    val canCreate get() = hasFlag(Document.FLAG_DIR_SUPPORTS_CREATE)
    val canWrite get() = hasFlag(Document.FLAG_SUPPORTS_WRITE)
    val canRename get() = hasFlag(Document.FLAG_SUPPORTS_RENAME)
    val canDelete get() = hasFlag(Document.FLAG_SUPPORTS_DELETE)

    /** Google Docs and similar files have no content of their own */
    val isVirtual get() = hasFlag(Document.FLAG_VIRTUAL_DOCUMENT)

    /** the providers often do not know the type, the extension tells more */
    val openMimeType get() = if (mimeType == PLAIN_MIME_TYPE) name.getMimeType().ifEmpty { mimeType } else mimeType

    private fun hasFlag(flag: Int) = flags and flag != 0
}

fun Uri.isLocalFilesTree() = authority == LOCAL_FILES_AUTHORITY

fun Context.getDocumentTrees(): List<Uri> {
    return contentResolver.persistedUriPermissions
        .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) && !it.uri.isLocalFilesTree() }
        .sortedBy { it.persistedTime }
        .map { it.uri }
}

fun Context.getDocumentApps(): List<DocumentApp> {
    return packageManager.queryIntentContentProviders(Intent(DocumentsContract.PROVIDER_INTERFACE), 0)
        .mapNotNull { it.providerInfo }
        .filter { it.packageName != packageName && !it.packageName.startsWith(SYSTEM_PREFIX) }
        .map { DocumentApp(it.authority.substringBefore(';'), it.applicationInfo.loadLabel(packageManager).toString(), it.loadIcon(packageManager)) }
        .distinctBy { it.authority }
        .sortedBy { it.name.lowercase() }
}

fun Context.getDocumentApp(authority: String?): DocumentApp? {
    val provider = packageManager.resolveContentProvider(authority ?: return null, 0) ?: return null
    return DocumentApp(authority, provider.applicationInfo.loadLabel(packageManager).toString(), provider.loadIcon(packageManager))
}

/** Where the system picker starts, known only for the apps with fixed ids of their folders. */
fun getInitialTreeUri(authority: String?): Uri? {
    return if (authority == TERMUX_AUTHORITY) DocumentsContract.buildRootUri(authority, TERMUX_HOME) else null
}

fun getTreeRootUri(tree: Uri): Uri = buildDocumentUriUsingTree(tree, getTreeDocumentId(tree))

private val documentColumns = arrayOf(
    Document.COLUMN_DOCUMENT_ID,
    Document.COLUMN_DISPLAY_NAME,
    Document.COLUMN_MIME_TYPE,
    Document.COLUMN_SIZE,
    Document.COLUMN_LAST_MODIFIED,
    Document.COLUMN_FLAGS,
)

fun Context.getDocumentItem(uri: Uri): DocumentItem {
    return contentResolver.query(uri, documentColumns, null, null, null)?.use {
        if (it.moveToFirst()) it.toDocumentItem(uri) else null
    } ?: throw FileNotFoundException(uri.lastPathSegment)
}

/** The cursor of a remote folder can be still loading, that is why it is not closed here. */
fun Context.queryDocumentChildren(folder: Uri): Cursor {
    val uri = buildChildDocumentsUriUsingTree(folder, getDocumentId(folder))
    return contentResolver.query(uri, documentColumns, null, null, null) ?: throw FileNotFoundException(folder.lastPathSegment)
}

fun Cursor.getDocumentItems(folder: Uri): List<DocumentItem> {
    val items = ArrayList<DocumentItem>()
    moveToPosition(-1)
    while (moveToNext()) {
        items.add(toDocumentItem(folder))
    }
    return items.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
}

private fun Cursor.toDocumentItem(tree: Uri): DocumentItem {
    // the providers are allowed to skip the columns they do not know
    fun string(name: String) = getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }?.let { getString(it) }
    fun long(name: String) = getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }?.let { getLong(it) } ?: 0L
    val id = string(Document.COLUMN_DOCUMENT_ID) ?: getDocumentId(tree)
    return DocumentItem(
        uri = buildDocumentUriUsingTree(tree, id),
        name = string(Document.COLUMN_DISPLAY_NAME) ?: id.substringAfterLast('/'),
        mimeType = string(Document.COLUMN_MIME_TYPE) ?: PLAIN_MIME_TYPE,
        size = long(Document.COLUMN_SIZE),
        modified = long(Document.COLUMN_LAST_MODIFIED),
        flags = long(Document.COLUMN_FLAGS).toInt(),
    )
}
