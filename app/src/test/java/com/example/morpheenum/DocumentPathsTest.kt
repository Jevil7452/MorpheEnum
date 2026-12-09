package com.example.morpheenum

import com.example.morpheenum.files.DocumentPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException

class DocumentPathsTest {
    @get:Rule val temp = TemporaryFolder()

    private lateinit var root: File
    private lateinit var paths: DocumentPaths

    @Before fun setUp() {
        root = temp.newFolder("data")
        File(root, "files").mkdir()
        File(root, "files/added_sources.json").writeText("{}")
        paths = DocumentPaths(root)
    }

    @Test fun rootIdResolvesToRoot() {
        assertEquals(root.canonicalFile, paths.resolve("/").canonicalFile)
        assertEquals("/", paths.idOf(root))
    }

    @Test fun idsRoundTrip() {
        val file = File(root, "files/added_sources.json")
        val id = paths.idOf(file)
        assertEquals("/files/added_sources.json", id)
        assertEquals(file.canonicalFile, paths.resolve(id!!).canonicalFile)
    }

    @Test(expected = FileNotFoundException::class)
    fun dotDotCannotLeaveRoot() {
        paths.resolve("/files/../../outside.txt")
    }

    @Test(expected = FileNotFoundException::class)
    fun idWithoutLeadingSlashIsRejected() {
        paths.resolve("files")
    }

    @Test fun fileOutsideRootHasNoId() {
        assertNull(paths.idOf(temp.newFile("elsewhere.txt")))
    }

    @Test fun isChildFollowsTheTree() {
        assertTrue(paths.isChild("/", "/files/added_sources.json"))
        assertTrue(paths.isChild("/files", "/files/added_sources.json"))
        assertFalse(paths.isChild("/files/added_sources.json", "/files"))
    }

    @Test fun uniqueNameAddsCounterBeforeExtension() {
        val dir = File(root, "files")
        assertEquals("new.json", DocumentPaths.uniqueName(dir, "new.json"))
        assertEquals("added_sources (1).json", DocumentPaths.uniqueName(dir, "added_sources.json"))
        File(dir, "added_sources (1).json").createNewFile()
        assertEquals("added_sources (2).json", DocumentPaths.uniqueName(dir, "added_sources.json"))
        assertEquals("a_b", DocumentPaths.uniqueName(dir, "a/b"))
    }
}
