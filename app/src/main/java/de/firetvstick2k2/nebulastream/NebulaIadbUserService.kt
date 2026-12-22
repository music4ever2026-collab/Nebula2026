package de.firetvstick2k2.nebulastream

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import kotlin.system.exitProcess

class NebulaIadbUserService() : IUserService.Stub() {
    @Keep
    constructor(context: Context) : this()

    override fun destroy() {
        exitProcess(0)
    }

    override fun exit() {
        destroy()
    }

    override fun listFilesJson(path: String?): String {
        val requestedPath = path?.takeIf { it.isNotBlank() }
            ?: throw IOException("iADB-Ordnerpfad fehlt oder ist leer")
        val folder = File(requestedPath).canonicalFile
        if (!folder.isDirectory) throw IOException("Kein Ordner oder nicht erreichbar: $path")
        val children = folder.listFiles() ?: throw IOException("Zugriff verweigert oder Ordner nicht lesbar: $path")
        val result = JSONArray()
        children.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }).forEach { file ->
            result.put(JSONObject()
                .put("path", file.absolutePath)
                .put("name", file.name)
                .put("directory", file.isDirectory)
                .put("size", if (file.isFile) file.length() else 0L)
                .put("modified", file.lastModified()))
        }
        return result.toString()
    }

    override fun listAccessibleRootsJson(): String {
        val candidates = listOf(
            "Interner Speicher" to "/storage/emulated/0",
            "Android / data" to "/storage/emulated/0/Android/data",
            "Android / obb" to "/storage/emulated/0/Android/obb",
            "Speicher und SD / USB" to "/storage",
            "Eingebundene Medien" to "/mnt/media_rw",
            "ADB temporäre Dateien" to "/data/local/tmp"
        )
        val result = JSONArray()
        candidates.forEach { (label, path) ->
            val folder = File(path)
            if (folder.isDirectory && folder.canRead() && folder.listFiles() != null) {
                result.put(JSONObject().put("name", label).put("path", folder.absolutePath)
                    .put("writable", folder.canWrite()))
            }
        }
        return result.toString()
    }

    override fun createDirectory(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val target = File(path).canonicalFile
        return runCatching { target.mkdirs() }.getOrDefault(false)
    }

    override fun rename(path: String?, newName: String?): Boolean {
        if (path == null || newName.isNullOrBlank() || newName.contains('/') || newName.contains('\\')) return false
        val source = File(path).canonicalFile
        val target = File(source.parentFile, newName).canonicalFile
        if (source == target || target.exists()) return false
        return source.renameTo(target)
    }

    override fun delete(path: String?): Boolean {
        if (path == null) return false
        return deleteRecursively(File(path))
    }

    override fun copy(source: String?, target: String?): Boolean {
        require(!source.isNullOrBlank()) { "iADB-Kopierquelle fehlt." }
        require(!target.isNullOrBlank()) { "iADB-Kopierziel fehlt." }
        val from = File(source!!).canonicalFile
        val to = File(target!!).canonicalFile
        require(from.exists()) { "iADB-Kopierquelle existiert nicht: $from" }
        require(!to.exists()) { "iADB-Kopierziel existiert bereits: $to" }
        require(from != to) { "iADB-Quelle und -Ziel sind identisch." }
        require(!(from.isDirectory && to.toPath().startsWith(from.toPath()))) {
            "iADB-Kopieren in den eigenen Ordner oder einen Unterordner ist nicht möglich."
        }
        try {
            copyRecursively(from, to)
            true
        } catch (failure: Throwable) {
            // Das Ziel war vor Beginn garantiert nicht vorhanden und gehört
            // damit vollständig zu dieser Kopiertransaktion. Der konkrete
            // Rollback-Fehler muss über Binder bis zur Explorer-Oberfläche
            // gelangen und darf nicht in einem bloßen false verschwinden.
            val rollbackFailure = if (to.exists()) {
                runCatching {
                    if (!deleteRecursively(to)) {
                        throw IOException("Teilweise iADB-Zielkopie konnte nicht vollständig entfernt werden: $to")
                    }
                }.exceptionOrNull()
            } else null
            rollbackFailure?.let(failure::addSuppressed)
            val detail = buildString {
                append("iADB-Kopie fehlgeschlagen: ")
                append(failure.message ?: failure.javaClass.simpleName)
                if (rollbackFailure != null) {
                    append("; zusätzlich ist die Rücknahme fehlgeschlagen: ")
                    append(rollbackFailure.message ?: rollbackFailure.javaClass.simpleName)
                } else {
                    append("; das neu angelegte Teilziel wurde zurückgenommen.")
                }
            }
            throw IllegalStateException(detail, failure)
        }
    }

    override fun move(source: String?, target: String?): Boolean {
        if (source == null || target == null) return false
        val from = File(source).canonicalFile
        val to = File(target).canonicalFile
        if (to.exists() || from == to || (from.isDirectory && to.toPath().startsWith(from.toPath()))) return false
        if (from.renameTo(to)) return true
        return runCatching {
            copyRecursively(from, to)
            if (!deleteRecursively(from)) throw IOException("Quelle konnte nach dem Kopieren nicht gelöscht werden")
            true
        }.getOrDefault(false)
    }

    override fun getFD(path: String?, mode: Int): ParcelFileDescriptor? {
        if (path == null) return null
        return runCatching { ParcelFileDescriptor.open(File(path), mode) }.getOrNull()
    }

    override fun openFile(path: String?, mode: Int): ParcelFileDescriptor? = getFD(path, mode)

    private fun copyRecursively(source: File, target: File) {
        if (source.isDirectory) {
            if (!target.exists() && !target.mkdirs()) throw IOException("Ordner konnte nicht angelegt werden: $target")
            source.listFiles()?.forEach { child -> copyRecursively(child, File(target, child.name)) }
                ?: throw IOException("Ordner kann nicht gelesen werden: $source")
        } else {
            target.parentFile?.let { if (!it.exists() && !it.mkdirs()) throw IOException("Zielordner nicht verfügbar: $it") }
            FileInputStream(source).use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
        }
    }

    private fun deleteRecursively(file: File): Boolean {
        if (file.isDirectory) {
            val children = file.listFiles() ?: return false
            if (children.any { !deleteRecursively(it) }) return false
        }
        return file.delete()
    }
}