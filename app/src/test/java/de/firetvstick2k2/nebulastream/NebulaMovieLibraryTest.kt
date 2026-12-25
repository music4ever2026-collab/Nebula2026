package de.firetvstick2k2.nebulastream

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class NebulaMovieLibraryTest {
    @get:Rule val folder = TemporaryFolder()
    private fun media(id: Int, name: String = "Film$id.mp4", modified: Long = 12L) =
        MovieMediaRef("content://media/external/video/media/$id", name, 1024, modified)

    @Test fun importIsMetadataOnlyAndDeduplicated() {
        val root = folder.newFolder()
        val library = NebulaMovieLibrary(root)
        val unsafe = MovieMediaRef("https://example.invalid/video.mp4", "Web.mp4", 100, 1)
        val summary = library.importMovies(listOf(media(1), media(1), media(2), unsafe), 100)
        assertEquals(MovieImport(2, 1, 1, false), summary)
        assertEquals(2, library.count())
        assertArrayEquals(arrayOf("library.json"), root.list()!!.sortedArray())
        assertEquals(2, NebulaMovieLibrary(root).count())
    }

    @Test fun rejectsUnsafeAndChangedMediaIdentity() {
        assertFalse(NebulaMovieLibrary.validMedia(media(1).copy(uri = "file:///tmp/film.mp4")))
        assertFalse(NebulaMovieLibrary.validMedia(media(1).copy(uri = "content://user@provider/film")))
        assertFalse(NebulaMovieLibrary.validMedia(media(1).copy(bytes = 0)))
        assertFalse(NebulaMovieLibrary.sameMedia(media(1), media(1, modified = 13)))
        assertFalse(NebulaMovieLibrary.sameMedia(media(1), media(1, "Other.mp4")))
        assertTrue(NebulaMovieLibrary.sameMedia(media(1), media(1)))
    }

    @Test fun titleSortSearchAndShelvesSurviveReload() {
        val root = folder.newFolder()
        val library = NebulaMovieLibrary(root)
        library.importMovies(listOf(media(1, "Zeta.mp4"), media(2, "Alpha.mp4")), 100)
        val movies = library.view(null, false, MovieOrder.TITLE)
        assertEquals(listOf("Alpha", "Zeta"), movies.map { it.title })
        val shelf = library.createShelf("My shelf")
        val second = library.createShelf("Another")
        library.assign(movies[0].id, listOf(shelf.id, second.id))
        library.rename(movies[0].id, "New title")
        library.renameShelf(shelf.id, "Favorites")
        val reload = NebulaMovieLibrary(root)
        assertEquals("New title", reload.view(shelf.id, false, MovieOrder.TITLE, "new").single().title)
        assertEquals(setOf(shelf.id, second.id), reload.get(movies[0].id).shelves)
        reload.deleteShelf(shelf.id)
        assertEquals(2, reload.count())
        assertEquals(setOf(second.id), reload.get(movies[0].id).shelves)
    }

    @Test fun duplicateShelfAndUnknownMembershipRejected() {
        val library = NebulaMovieLibrary(folder.newFolder())
        library.importMovies(listOf(media(1)), 100)
        library.createShelf("Favorite")
        assertThrows(IllegalArgumentException::class.java) { library.createShelf("favorite") }
        val record = library.view(null, false, MovieOrder.TITLE).single()
        assertThrows(IllegalArgumentException::class.java) { library.assign(record.id, listOf("nonexistent")) }
        assertTrue(library.get(record.id).shelves.isEmpty())
    }

    @Test fun resumeOnlyForMatchingIdentityAndActualProgress() {
        val root = folder.newFolder()
        val library = NebulaMovieLibrary(root)
        library.importMovies(listOf(media(1), media(2)), 100)
        assertFalse(library.watch(media(1), 2000, 0, 101))
        assertTrue(library.watch(media(1), 40_000, 120_000, 102))
        assertFalse(library.watch(media(1), 42_000, 120_000, 103))
        val reload = NebulaMovieLibrary(root)
        assertEquals(40_000L, reload.resumeAt(media(1), 120_000))
        assertEquals(0L, reload.resumeAt(media(1, modified = 99), 120_000))
        assertEquals("Film1", reload.view(null, true, MovieOrder.WATCHED).single().title)
        assertTrue(reload.watch(media(1), 119_000, 120_000, 105))
        assertTrue(reload.view(null, true, MovieOrder.WATCHED).isEmpty())
    }

    @Test fun explicitRelinkResetsResumeAndRefusesDuplicateUri() {
        val library = NebulaMovieLibrary(folder.newFolder())
        library.importMovies(listOf(media(1), media(2)), 100)
        val record = library.view(null, false, MovieOrder.TITLE).first()
        library.watch(media(1), 20_000, 120_000, 110)
        assertThrows(IllegalArgumentException::class.java) { library.relink(record.id, media(2)) }
        library.relink(record.id, media(3))
        assertEquals(media(3), library.get(record.id).media)
        assertEquals(0L, library.get(record.id).position)
        assertEquals(0L, library.get(record.id).watched)
    }

    @Test fun cancelledImportDoesNotReplaceIndex() {
        val root = folder.newFolder()
        val library = NebulaMovieLibrary(root)
        library.importMovies(listOf(media(1)), 100)
        val index = File(root, "library.json")
        val bytes = index.readBytes()
        assertThrows(IllegalStateException::class.java) { library.importMovies(listOf(media(2)), 101) { true } }
        assertArrayEquals(bytes, index.readBytes())
        assertEquals(1, library.count())
    }

    @Test fun corruptIndexFailsClosed() {
        val root = folder.newFolder()
        val index = File(root, "library.json"); index.writeText("not valid json")
        assertThrows(Exception::class.java) { NebulaMovieLibrary(root) }
        assertEquals("not valid json", index.readText())
    }

    @Test fun onlyOwnedCoversAreCopiedAndRemoved() {
        val root = folder.newFolder()
        val original = folder.newFile("original.mp4").apply { writeText("original fixture") }
        val library = NebulaMovieLibrary(root)
        library.importMovies(listOf(media(1)), 100)
        val id = library.view(null, false, MovieOrder.TITLE).single().id
        val pngHeader = byteArrayOf(137.toByte(),80,78,71,13,10,26,10)
        library.setCover(id, "png", ByteArrayInputStream(pngHeader))
        val cover = library.coverFor(id)!!
        assertArrayEquals(pngHeader, cover.readBytes())
        assertThrows(IllegalArgumentException::class.java) {
            library.setCover(id, "png", ByteArrayInputStream(ByteArray(8)))
        }
        assertEquals(cover, library.coverFor(id))
        library.remove(id)
        assertFalse(cover.exists())
        assertEquals("original fixture", original.readText())
        assertEquals(0, NebulaMovieLibrary(root).count())
    }
}
