package de.firetvstick2k2.nebulastream.vault

import android.content.Context
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException

/** Personal source-set only. App-private, excluded from Android backup and private media export. */
internal class CbFavoriteStore(context: Context) {
    private val file = File(context.applicationContext.noBackupFilesDir, "personal-cb-favorites-v1.txt")
    private val atomic = AtomicFile(file)
    @Synchronized fun read(): List<String> {
        try {
            val bytes = atomic.openRead().use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(n > 0 && out.size() + n <= CbFavoriteIds.MAX_BYTES)
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            return CbFavoriteIds.decode(bytes)
        } catch (e: FileNotFoundException) {
            if (file.exists() || File(file.path + ".bak").exists() || File(file.path + ".new").exists()) throw e
            return emptyList()
        }
    }

    @Synchronized fun toggle(username: String): List<String> {
        // Read actual current list to avoid overwriting changes; corrupted data fails closed.
        val next = CbFavoriteIds.toggle(read(), username)
        val bytes = CbFavoriteIds.encode(next)
        val out = atomic.startWrite()
        try {
            out.write(bytes)
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
            throw e
        }
        check(read() == next)
        return next
    }
}
