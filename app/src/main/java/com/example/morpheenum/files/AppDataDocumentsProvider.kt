package com.example.morpheenum.files

import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import com.example.morpheenum.R
import java.io.File
import java.io.FileNotFoundException

/**
 * Shows MorpheEnum's app data folder (`/data/data/<package>`) as a location in the system file
 * manager (DocumentsUI / "Files"), so its JSON files, settings and cache can be opened, edited,
 * copied out or deleted without root or adb.
 *
 * Only the system file picker can reach it ([android.Manifest.permission.MANAGE_DOCUMENTS]);
 * other apps see a file only when the user picks it for them.
 */
class AppDataDocumentsProvider : DocumentsProvider() {

    private lateinit var authority: String
    private lateinit var paths: DocumentPaths
    private lateinit var rootDir: File

    override fun attachInfo(context: Context, info: ProviderInfo) {
        authority = info.authority
        super.attachInfo(context, info)
    }

    override fun onCreate(): Boolean {
        rootDir = requireContext().dataDir
        paths = DocumentPaths(rootDir)
        return true
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val context = requireContext()
        return MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION).apply {
            newRow().apply {
                add(Root.COLUMN_ROOT_ID, ROOT)
                add(Root.COLUMN_DOCUMENT_ID, DocumentPaths.ROOT_ID)
                add(Root.COLUMN_TITLE, context.getString(R.string.app_name))
                add(Root.COLUMN_SUMMARY, context.getString(R.string.documents_root_summary))
                add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD or Root.FLAG_LOCAL_ONLY)
                add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
                add(Root.COLUMN_MIME_TYPES, "*/*")
                add(Root.COLUMN_AVAILABLE_BYTES, rootDir.usableSpace)
            }
        }
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION).apply {
            addRow(documentId, paths.resolve(documentId).also { if (!it.exists()) throw FileNotFoundException(documentId) })
        }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val dir = paths.resolve(parentDocumentId)
        return MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION).apply {
            dir.listFiles().orEmpty().sortedBy { it.name.lowercase() }.forEach { child ->
                // Symlinks out of the data folder are left out.
                paths.idOf(child)?.let { addRow(it, child) }
            }
            setNotificationUri(
                requireContext().contentResolver,
                DocumentsContract.buildChildDocumentsUri(authority, parentDocumentId),
            )
        }
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val file = paths.resolve(documentId)
        if (file.isDirectory) throw FileNotFoundException("$documentId is a folder")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val dir = paths.resolve(parentDocumentId)
        val file = File(dir, DocumentPaths.uniqueName(dir, displayName))
        val created = if (mimeType == Document.MIME_TYPE_DIR) file.mkdir() else file.createNewFile()
        if (!created) throw FileNotFoundException("Couldn't create ${file.name}")
        notifyChildren(parentDocumentId)
        return paths.idOf(file)!!
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val file = paths.resolve(documentId)
        val target = File(file.parentFile, DocumentPaths.uniqueName(file.parentFile!!, displayName))
        if (!file.renameTo(target)) throw FileNotFoundException("Couldn't rename ${file.name}")
        notifyParentOf(target)
        return paths.idOf(target)!!
    }

    override fun deleteDocument(documentId: String) {
        val file = paths.resolve(documentId)
        if (documentId == DocumentPaths.ROOT_ID || !file.deleteRecursively()) {
            throw FileNotFoundException("Couldn't delete ${file.name}")
        }
        notifyParentOf(file)
    }

    override fun removeDocument(documentId: String, parentDocumentId: String) = deleteDocument(documentId)

    override fun moveDocument(sourceDocumentId: String, sourceParentDocumentId: String, targetParentDocumentId: String): String {
        val file = paths.resolve(sourceDocumentId)
        val targetDir = paths.resolve(targetParentDocumentId)
        val target = File(targetDir, DocumentPaths.uniqueName(targetDir, file.name))
        if (!file.renameTo(target)) throw FileNotFoundException("Couldn't move ${file.name}")
        notifyChildren(sourceParentDocumentId)
        notifyChildren(targetParentDocumentId)
        return paths.idOf(target)!!
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        try {
            paths.isChild(parentDocumentId, documentId)
        } catch (e: FileNotFoundException) {
            false
        }

    override fun getDocumentType(documentId: String): String = mimeTypeOf(paths.resolve(documentId))

    private fun MatrixCursor.addRow(documentId: String, file: File) {
        val isRoot = documentId == DocumentPaths.ROOT_ID
        var flags = 0
        if (file.isDirectory) {
            if (file.canWrite()) flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
        } else if (file.canWrite()) {
            flags = flags or Document.FLAG_SUPPORTS_WRITE
        }
        if (!isRoot && file.parentFile?.canWrite() == true) {
            flags = flags or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME or
                Document.FLAG_SUPPORTS_MOVE or Document.FLAG_SUPPORTS_REMOVE
        }
        newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, documentId)
            add(Document.COLUMN_DISPLAY_NAME, if (isRoot) requireContext().getString(R.string.app_name) else file.name)
            add(Document.COLUMN_MIME_TYPE, mimeTypeOf(file))
            add(Document.COLUMN_SIZE, if (file.isDirectory) null else file.length())
            add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            add(Document.COLUMN_FLAGS, flags)
        }
    }

    private fun notifyParentOf(file: File) {
        file.parentFile?.let(paths::idOf)?.let(::notifyChildren)
    }

    private fun notifyChildren(parentDocumentId: String) {
        requireContext().contentResolver.notifyChange(
            DocumentsContract.buildChildDocumentsUri(authority, parentDocumentId), null,
        )
    }

    private companion object {
        const val ROOT = "app-data"

        val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE, Root.COLUMN_SUMMARY,
            Root.COLUMN_FLAGS, Root.COLUMN_ICON, Root.COLUMN_MIME_TYPES, Root.COLUMN_AVAILABLE_BYTES,
        )
        val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
        )

        fun mimeTypeOf(file: File): String {
            if (file.isDirectory) return Document.MIME_TYPE_DIR
            val extension = file.extension.lowercase()
            return when (extension) {
                "json" -> "application/json"
                "xml" -> "text/xml"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                    ?: "application/octet-stream"
            }
        }
    }
}
