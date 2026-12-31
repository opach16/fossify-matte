package org.fossify.filemanager.activities

import org.fossify.filemanager.helpers.setupMatteGlass
import android.content.ActivityNotFoundException
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.view.Menu
import androidx.activity.result.contract.ActivityResultContracts
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.FilePickerDialog
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.createDirectorySync
import org.fossify.commons.extensions.formatDate
import org.fossify.commons.extensions.formatSize
import org.fossify.commons.extensions.getColoredDrawableWithColor
import org.fossify.commons.extensions.getDoesFilePathExist
import org.fossify.commons.extensions.getFileOutputStreamSync
import org.fossify.commons.extensions.getFilenameFromPath
import org.fossify.commons.extensions.getMimeType
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getTimeFormat
import org.fossify.commons.extensions.internalStoragePath
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.filemanager.R
import org.fossify.filemanager.adapters.ResourceRow
import org.fossify.filemanager.adapters.ResourcesAdapter
import org.fossify.filemanager.adapters.ResourcesListener
import org.fossify.filemanager.databinding.ActivityResourcesBinding
import org.fossify.filemanager.dialogs.DocumentNameDialog
import org.fossify.filemanager.extensions.config
import org.fossify.filemanager.helpers.DocumentItem
import org.fossify.filemanager.helpers.getDocumentApp
import org.fossify.filemanager.helpers.getDocumentApps
import org.fossify.filemanager.helpers.getDocumentItem
import org.fossify.filemanager.helpers.getDocumentItems
import org.fossify.filemanager.helpers.getDocumentTrees
import org.fossify.filemanager.helpers.getInitialTreeUri
import org.fossify.filemanager.helpers.getTreeRootUri
import org.fossify.filemanager.helpers.isLocalFilesTree
import org.fossify.filemanager.helpers.queryDocumentChildren
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** The files of other apps: first the list of the resources, then the folders of the opened one. */
class ResourcesActivity : SimpleActivity(), ResourcesListener {
    companion object {
        private const val ACCESS_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }

    private val binding by viewBinding(ActivityResourcesBinding::inflate)
    private val folders = ArrayList<DocumentItem>()

    /** kept open while a remote folder is loading, it tells about the changes */
    private var cursor: Cursor? = null
    private var loadId = 0
    private var adapter: ResourcesAdapter? = null

    private val treePicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        when {
            uri == null -> return@registerForActivityResult
            uri.isLocalFilesTree() -> toast(R.string.matte_resource_local)
            else -> try {
                contentResolver.takePersistableUriPermission(uri, ACCESS_FLAGS)
            } catch (_: SecurityException) {
                takeReadPermission(uri)
            }
        }
        refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        binding.apply {
            setupEdgeToEdge()
            setupMatteGlass(this@ResourcesActivity)
            setupMaterialScrollListener(resourcesList, resourcesAppbar)
            resourcesFab.setOnClickListener { createDocument() }
            resourcesPlaceholder.setTextColor(getProperTextColor())
            resourcesToolbar.setOnMenuItemClickListener {
                when (it.itemId) {
                    R.id.resources_upload -> uploadFile()
                    R.id.resources_refresh -> refresh()
                    else -> return@setOnMenuItemClickListener false
                }
                true
            }
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.resourcesAppbar, NavigationIcon.Arrow)
        updateTextColors(binding.root)
    }

    override fun onDestroy() {
        super.onDestroy()
        loadId++
        closeCursor()
    }

    override fun onBackPressedCompat(): Boolean {
        if (folders.isEmpty()) {
            return false
        }
        folders.removeAt(folders.lastIndex)
        refresh()
        return true
    }

    private fun takeReadPermission(uri: Uri) = try {
        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } catch (e: SecurityException) {
        showErrorToast(e)
    }

    private fun refresh() {
        val folder = folders.lastOrNull()
        val id = ++loadId
        closeCursor()
        binding.apply {
            resourcesToolbar.title = folder?.name ?: getString(R.string.matte_resources)
            resourcesToolbar.menu.findItem(R.id.resources_upload).isVisible = folder?.canCreate == true
            resourcesFab.beVisibleIf(folder?.canCreate == true)
            progressIndicator.show()
        }
        ensureBackgroundThread {
            if (folder == null) loadResources(id) else loadFolder(folder, id)
        }
    }

    private fun loadResources(id: Int) {
        val trees = getDocumentTrees()
        val rows = trees.mapTo(ArrayList()) { tree ->
            val app = getDocumentApp(tree.authority)
            // the app can be uninstalled or logged out, the resource stays on the list to be removed
            val root = try {
                getDocumentItem(getTreeRootUri(tree))
            } catch (_: Exception) {
                null
            }
            ResourceRow(
                key = tree.toString(),
                section = getString(R.string.matte_resources),
                title = app?.name ?: tree.authority.orEmpty(),
                details = root?.name ?: getString(R.string.matte_resource_unavailable),
                icon = app?.icon,
                isSelectable = true,
            ) {
                if (root == null) toast(R.string.matte_resource_unavailable) else openFolder(root)
            }
        }

        val addSection = getString(R.string.matte_resource_add)
        getDocumentApps().filter { app -> trees.none { it.authority == app.authority } }.mapTo(rows) { app ->
            ResourceRow(app.authority, addSection, app.name, getString(R.string.matte_resource_app), icon = app.icon) {
                addResource(app.authority, app.name)
            }
        }
        val plus = resources.getColoredDrawableWithColor(R.drawable.ic_plus_vector, getProperPrimaryColor())
        rows.add(ResourceRow("", addSection, getString(R.string.matte_resource_other), getString(R.string.matte_resource_other_details), icon = plus) {
            addResource(null, null)
        })
        showRows(rows, id, false)
    }

    private fun addResource(authority: String?, name: String?) {
        val initialUri = getInitialTreeUri(authority)
        if (name != null && initialUri == null) {
            toast(getString(R.string.matte_resource_hint, name))
        }
        try {
            isAskingPermissions = true
            treePicker.launch(initialUri)
        } catch (_: ActivityNotFoundException) {
            toast(org.fossify.commons.R.string.no_app_found)
        }
    }

    private fun openFolder(folder: DocumentItem) {
        folders.add(folder)
        refresh()
    }

    private fun loadFolder(folder: DocumentItem, id: Int) {
        try {
            val newCursor = queryDocumentChildren(folder.uri)
            val isLoading = newCursor.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) == true
            val error = newCursor.extras?.getString(DocumentsContract.EXTRA_ERROR)
            val rows = newCursor.getDocumentItems(folder.uri).map { getRow(it, folder.name) }
            if (!isLoading) {
                newCursor.close()
            }
            runOnUiThread {
                if (id != loadId) {
                    newCursor.close()
                    return@runOnUiThread
                }
                if (error != null) {
                    toast(error)
                }
                if (isLoading) {
                    cursor = newCursor
                    newCursor.registerContentObserver(object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            if (id == loadId) refresh()
                        }
                    })
                }
            }
            showRows(rows, id, isLoading)
        } catch (e: Exception) {
            showRows(emptyList(), id, false)
            showErrorToast(e)
        }
    }

    private fun getRow(document: DocumentItem, section: String) = ResourceRow(
        key = document.uri.toString(),
        section = section,
        title = document.name,
        details = if (document.isDirectory) getString(R.string.folder) else document.size.formatSize(),
        date = if (document.modified > 0) document.modified.formatDate(this, config.dateFormat, getTimeFormat()) else "",
        document = document,
        isSelectable = true,
    ) {
        if (document.isDirectory) openFolder(document) else openDocument(document)
    }

    private fun showRows(rows: List<ResourceRow>, id: Int, isLoading: Boolean) = runOnUiThread {
        if (id != loadId || isDestroyed) {
            return@runOnUiThread
        }
        adapter?.finishActMode()
        adapter = ResourcesAdapter(this, rows, this, binding.resourcesList)
        binding.resourcesList.adapter = adapter
        binding.resourcesPlaceholder.beVisibleIf(rows.isEmpty() && !isLoading)
        if (!isLoading) {
            binding.progressIndicator.hide()
        }
    }

    private fun closeCursor() {
        cursor?.close()
        cursor = null
    }

    override fun prepareResourceMenu(menu: Menu, rows: List<ResourceRow>) {
        val documents = rows.mapNotNull { it.document }
        val isFolderOpened = documents.isNotEmpty()
        menu.findItem(R.id.cab_remove).isVisible = !isFolderOpened
        menu.findItem(R.id.cab_copy_to).isVisible = isFolderOpened && documents.none { it.isVirtual }
        menu.findItem(R.id.cab_share).isVisible = isFolderOpened && documents.none { it.isDirectory || it.isVirtual }
        menu.findItem(R.id.cab_rename).isVisible = documents.singleOrNull()?.canRename == true
        menu.findItem(R.id.cab_delete).isVisible = isFolderOpened && documents.all { it.canDelete }
    }

    override fun resourceActionPressed(id: Int, rows: List<ResourceRow>) {
        val documents = rows.mapNotNull { it.document }
        when (id) {
            R.id.cab_remove -> removeResources(rows.map { Uri.parse(it.key) })
            R.id.cab_copy_to -> copyToDevice(documents)
            R.id.cab_share -> shareDocuments(documents)
            R.id.cab_rename -> renameDocument(documents.first())
            R.id.cab_delete -> deleteDocuments(documents)
        }
    }

    /** Only the access is given back, the files stay where they are. */
    private fun removeResources(trees: List<Uri>) {
        contentResolver.persistedUriPermissions.filter { it.uri in trees }.forEach {
            val read = if (it.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0
            val write = if (it.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0
            contentResolver.releasePersistableUriPermission(it.uri, read or write)
        }
        refresh()
    }

    private fun openDocument(document: DocumentItem) {
        val flags = if (document.canWrite) ACCESS_FLAGS else Intent.FLAG_GRANT_READ_URI_PERMISSION
        launch(Intent(Intent.ACTION_VIEW).setDataAndType(document.uri, document.openMimeType).addFlags(flags))
    }

    private fun shareDocuments(documents: List<DocumentItem>) {
        val uris = documents.mapTo(ArrayList()) { it.uri }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first()).setType(documents.first().openMimeType)
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).setType("*/*")
        }
        launch(Intent.createChooser(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), getString(org.fossify.commons.R.string.share)))
    }

    private fun launch(intent: Intent) = try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        toast(org.fossify.commons.R.string.no_app_found)
    } catch (e: SecurityException) {
        showErrorToast(e)
    }

    private fun createDocument() {
        val folder = folders.lastOrNull() ?: return
        DocumentNameDialog(this, null) { name, isDirectory ->
            val mimeType = if (isDirectory) DocumentsContract.Document.MIME_TYPE_DIR else getMimeTypeOf(name)
            runOperation { DocumentsContract.createDocument(contentResolver, folder.uri, mimeType, name) ?: throw IOException(name) }
        }
    }

    private fun renameDocument(document: DocumentItem) {
        DocumentNameDialog(this, document.name) { name, _ ->
            runOperation { DocumentsContract.renameDocument(contentResolver, document.uri, name) }
        }
    }

    private fun deleteDocuments(documents: List<DocumentItem>) {
        val names = if (documents.size == 1) "\"${documents.first().name}\"" else resources.getQuantityString(R.plurals.delete_items, documents.size, documents.size)
        ConfirmationDialog(this, String.format(getString(R.string.deletion_confirmation), names)) {
            runOperation {
                documents.forEach {
                    if (!DocumentsContract.deleteDocument(contentResolver, it.uri)) throw IOException(it.name)
                }
            }
        }
    }

    private fun uploadFile() {
        val folder = folders.lastOrNull() ?: return
        FilePickerDialog(this, pickFile = true, showHidden = config.shouldShowHidden(), showFavoritesButton = true) { path ->
            toast(R.string.copying)
            runOperation(R.string.copying_success) {
                val name = path.getFilenameFromPath()
                val target = DocumentsContract.createDocument(contentResolver, folder.uri, getMimeTypeOf(name), name) ?: throw IOException(name)
                try {
                    val output = contentResolver.openOutputStream(target) ?: throw FileNotFoundException(name)
                    output.use { File(path).inputStream().use { input -> input.copyTo(it) } }
                } catch (e: Exception) {
                    // no half-copied files
                    runCatching { DocumentsContract.deleteDocument(contentResolver, target) }
                    throw e
                }
            }
        }
    }

    private fun copyToDevice(documents: List<DocumentItem>) {
        FilePickerDialog(this, internalStoragePath, false, config.shouldShowHidden(), true, showFavoritesButton = true) { destination ->
            handleSAFDialog(destination) {
                if (it) {
                    toast(R.string.copying)
                    runOperation(R.string.copying_success) {
                        documents.forEach { document -> copyDocument(document, destination) }
                    }
                }
            }
        }
    }

    private fun copyDocument(document: DocumentItem, destination: String) {
        val path = getFreePath(destination, document)
        if (document.isDirectory) {
            if (!createDirectorySync(path)) throw IOException(path)
            // a remote folder that is still loading would be copied without some of its files
            val children = queryLoadedChildren(document)
            children.filter { !it.isVirtual }.forEach { copyDocument(it, path) }
            return
        }

        try {
            val input = contentResolver.openInputStream(document.uri) ?: throw FileNotFoundException(document.name)
            input.use {
                val output = getFileOutputStreamSync(path, path.getMimeType()) ?: throw IOException(path)
                output.use { input.copyTo(output) }
            }
        } catch (e: Exception) {
            File(path).delete()
            throw e
        }
    }

    private fun queryLoadedChildren(folder: DocumentItem): List<DocumentItem> {
        repeat(60) {
            queryDocumentChildren(folder.uri).use {
                if (it.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) != true) {
                    return it.getDocumentItems(folder.uri)
                }
            }
            Thread.sleep(500)
        }
        throw IOException(folder.name)
    }

    /** The name comes from another app, so it must not lead out of the folder. Existing files are never overwritten. */
    private fun getFreePath(folder: String, document: DocumentItem): String {
        val name = document.name.replace('/', '_').replace('\u0000', '_').let { if (it.isBlank() || it == "." || it == "..") "_" else it }
        val extension = if (document.isDirectory || !name.contains('.')) "" else ".${name.substringAfterLast('.')}"
        var path = "$folder/$name"
        var number = 1
        while (getDoesFilePathExist(path)) {
            path = "$folder/${name.removeSuffix(extension)} (${number++})$extension"
        }
        return path
    }

    private fun getMimeTypeOf(name: String) = name.getMimeType().ifEmpty { "application/octet-stream" }

    private fun runOperation(successMessage: Int = 0, operation: () -> Unit) {
        binding.progressIndicator.show()
        ensureBackgroundThread {
            try {
                operation()
                if (successMessage != 0) {
                    toast(successMessage)
                }
            } catch (e: Exception) {
                showErrorToast(e)
            }
            runOnUiThread { if (!isDestroyed) refresh() }
        }
    }
}
