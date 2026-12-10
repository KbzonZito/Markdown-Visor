package com.kbzonzito.markdownvisor.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StoragePathsTest {
    @Test
    fun `paths to document ids`() {
        assertEquals("primary:Obsidian/Bóveda/a.md", StoragePaths.documentIdForPath("/storage/emulated/0/Obsidian/Bóveda/a.md"))
        assertEquals("primary:Notas", StoragePaths.documentIdForPath("/sdcard/Notas"))
        assertEquals("1A2B-3C4D:Notas/a.md", StoragePaths.documentIdForPath("/storage/1a2b-3c4d/Notas/a.md"))
        assertNull(StoragePaths.documentIdForPath("/data/data/app/files/a.md"))
    }

    @Test
    fun `paths hidden in file manager uris`() {
        assertEquals(
            "/storage/emulated/0/Documents/Mi nota.md",
            StoragePaths.pathInUri("content://com.google.android.apps.nbu.files.provider/1/file%3A%2F%2F%2Fstorage%2Femulated%2F0%2FDocuments%2FMi%2520nota.md"),
        )
        assertEquals(
            "/storage/emulated/0/Obsidian/a.md",
            StoragePaths.pathInUri("content://com.mixplorer.fileprovider/storage/emulated/0/Obsidian/a.md"),
        )
        assertNull(StoragePaths.pathInUri("content://com.android.providers.downloads.documents/document/42"))
    }

    @Test
    fun `relative path inside a tree`() {
        assertEquals("sub/a.md", StoragePaths.relativePath("primary:Obsidian/Bóveda", "primary:Obsidian/Bóveda/sub/a.md"))
        assertEquals("sub/a.md", StoragePaths.relativePath("primary:obsidian/bóveda", "primary:Obsidian/Bóveda/sub/a.md"))
        assertNull(StoragePaths.relativePath("primary:Obsidian/Bóveda", "primary:Obsidian/Bóveda2/a.md"))
        assertNull(StoragePaths.relativePath("primary:Obsidian/Bóveda", "primary:Obsidian/Bóveda"))
        assertEquals("Notas/a.md", StoragePaths.relativePath("primary:", "primary:Notas/a.md"))
    }
}
