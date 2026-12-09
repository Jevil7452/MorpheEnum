package com.example.morpheenum.files

import java.io.File
import java.io.FileNotFoundException

/**
 * Maps document IDs of [AppDataDocumentsProvider] to files under one root folder, and back.
 *
 * A document ID is the path relative to the root, with `/` separators and a leading `/`;
 * the root itself is [ROOT_ID]. Resolving never leaves the root: `..` segments and symlinks
 * that point outside it are rejected.
 */
class DocumentPaths(root: File) {
    private val root: File = root.absoluteFile
    private val canonicalRoot: File = root.canonicalFile

    /** The file for [documentId]. Throws [FileNotFoundException] if it would be outside the root. */
    fun resolve(documentId: String): File {
        if (!documentId.startsWith(ROOT_ID)) throw FileNotFoundException("Bad document ID: $documentId")
        val relative = documentId.removePrefix(ROOT_ID)
        val file = if (relative.isEmpty()) root else File(root, relative)
        if (!isInsideRoot(file)) throw FileNotFoundException("Outside the app's data folder: $documentId")
        return file
    }

    /** The document ID of [file], or null if it isn't inside the root. */
    fun idOf(file: File): String? {
        if (!isInsideRoot(file)) return null
        val relative = file.absoluteFile.toRelativeString(root).replace(File.separatorChar, '/')
        return if (relative.isEmpty()) ROOT_ID else ROOT_ID + relative
    }

    /** True if [childId] is [parentId] or lies somewhere below it. */
    fun isChild(parentId: String, childId: String): Boolean {
        val parent = resolve(parentId).canonicalFile
        var file: File? = resolve(childId).canonicalFile
        while (file != null) {
            if (file == parent) return true
            file = file.parentFile
        }
        return false
    }

    private fun isInsideRoot(file: File): Boolean {
        val canonical = file.canonicalFile
        return canonical == canonicalRoot || canonical.path.startsWith(canonicalRoot.path + File.separator)
    }

    companion object {
        const val ROOT_ID = "/"

        /**
         * A file name in [dir] based on [displayName] that doesn't exist yet: `notes.txt`,
         * then `notes (1).txt`, `notes (2).txt`, ...
         */
        fun uniqueName(dir: File, displayName: String): String {
            val name = displayName.replace('/', '_').ifBlank { "untitled" }
            if (!File(dir, name).exists()) return name
            val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
            val base = name.substring(0, dot)
            val extension = name.substring(dot)
            return generateSequence(1) { it + 1 }
                .map { "$base ($it)$extension" }
                .first { !File(dir, it).exists() }
        }
    }
}
