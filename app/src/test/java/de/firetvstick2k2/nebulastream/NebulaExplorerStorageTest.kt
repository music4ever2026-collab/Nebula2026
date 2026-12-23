package de.firetvstick2k2.nebulastream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NebulaExplorerStorageTest {
    private val directRoot = ExplorerPaneState(
        documentId = "/storage/emulated/0",
        documentIds = listOf("/storage/emulated/0"),
        filePath = "/storage/emulated/0",
        rootName = "Internal storage"
    )

    @Test
    fun bothEmptyPanesUseDirectStorageWhenAvailable() {
        val left = resolveExplorerInitialPane(ExplorerPaneState(), directRoot)
        val right = resolveExplorerInitialPane(ExplorerPaneState(), directRoot)

        assertTrue(left.ready)
        assertTrue(right.ready)
        assertEquals(directRoot.filePath, left.filePath)
        assertEquals(directRoot.filePath, right.filePath)
        assertTrue(left.tree.isBlank())
        assertTrue(right.tree.isBlank())

        val navigatedRight = right.copy(filePath = "/storage/emulated/0/Download")
        assertEquals("/storage/emulated/0", left.filePath)
        assertEquals("/storage/emulated/0/Download", navigatedRight.filePath)
    }

    @Test
    fun savedLeftFolderDoesNotPreventDirectInitializationOfRightPane() {
        val savedLeft = directRoot.copy(filePath = "/storage/emulated/0/Music")
        val left = resolveExplorerInitialPane(savedLeft, directRoot)
        val right = resolveExplorerInitialPane(ExplorerPaneState(), directRoot)
        assertEquals(savedLeft, left)
        assertEquals(directRoot, right)
    }

    @Test
    fun explicitSavedSafAndIadbLocationsAreNotOverwritten() {
        val saf = ExplorerPaneState(tree = "content://example/tree/usb", documentId = "usb")
        val adb = ExplorerPaneState(adbPath = "/sdcard/Android/data")
        assertEquals(saf, resolveExplorerInitialPane(saf, directRoot))
        assertEquals(adb, resolveExplorerInitialPane(adb, directRoot))
    }

    @Test
    fun missingDirectPermissionLeavesEmptyPaneInsteadOfSelectingSaf() {
        val blank = resolveExplorerInitialPane(ExplorerPaneState(), null)
        val previousDirect = resolveExplorerInitialPane(directRoot, null)
        assertFalse(blank.ready)
        assertFalse(previousDirect.ready)
        assertTrue(blank.tree.isBlank())
        assertTrue(previousDirect.tree.isBlank())
    }
}
