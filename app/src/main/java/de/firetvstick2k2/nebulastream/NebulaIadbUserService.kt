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
        val requestedFolder = File(requestedPath)
        if (java.nio.file.Files.isSymbolicLink(requestedFolder.toPath())) {
            throw IOException("Symbolische Links werden nicht als iADB-Ordner geöffnet: $path")
        }
        val folder = requestedFolder.canonicalFile
        if (!folder.isDirectory) throw IOException("Kein Ordner oder nicht erreichbar: $path")
        val children = folder.listFiles() ?: throw IOException("Zugriff verweigert oder Ordner nicht lesbar: $path")
        val result = JSONArray()
        children.sortedWith(compareBy<File> { java.nio.file.Files.isSymbolicLink(it.toPath()) || !it.isDirectory }.thenBy { it.name.lowercase() }).forEach { file ->
            val symbolicLink = java.nio.file.Files.isSymbolicLink(file.toPath())
            result.put(JSONObject()
                .put("path", file.absolutePath)
                .put("name", file.name)
                .put("directory", !symbolicLink && file.isDirectory)
                .put("symbolicLink", symbolicLink)
                .put("size", if (!symbolicLink && file.isFile) file.length() else 0L)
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
        val sourceFile = File(source!!)
        require(!java.nio.file.Files.isSymbolicLink(sourceFile.toPath())) {
            "iADB-Symbolic-Links werden aus Sicherheitsgründen nicht kopiert."
        }
        val from = sourceFile.canonicalFile
        val to = File(target!!).canonicalFile
        require(from.exists()) { "iADB-Kopierquelle existiert nicht: $from" }
        require(!to.exists()) { "iADB-Kopierziel existiert bereits: $to" }
        require(from != to) { "iADB-Quelle und -Ziel sind identisch." }
        require(!(from.isDirectory && to.toPath().startsWith(from.toPath()))) {
            "iADB-Kopieren in den eigenen Ordner oder einen Unterordner ist nicht möglich."
        }
        return try {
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
        if (source.isNullOrBlank() || target.isNullOrBlank()) return false
        val sourceFile = File(source)
        if (java.nio.file.Files.isSymbolicLink(sourceFile.toPath())) return false
        val from = sourceFile.canonicalFile
        val to = File(target).canonicalFile
        if (!from.exists() || to.exists() || from == to ||
            (from.isDirectory && to.toPath().startsWith(from.toPath()))) return false
        if (from.renameTo(to)) return true

        try {
            copyRecursively(from, to)
        } catch (failure: Throwable) {
            // Ein fehlgeschlagener Fallback darf kein unvollständiges Ziel hinterlassen.
            // Die Quelle wurde in dieser Phase noch nicht angefasst.
            val rollbackFailure = if (to.exists()) {
                runCatching {
                    if (!deleteRecursively(to)) {
                        throw IOException("Teilweise iADB-Zielkopie konnte nicht vollständig entfernt werden: $to")
                    }
                }.exceptionOrNull()
            } else null
            rollbackFailure?.let(failure::addSuppressed)
            val detail = buildString {
                append("iADB-Verschieben fehlgeschlagen: ")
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

        // Erst nach einer vollständigen Zielkopie wird die Quelle entfernt.
        // Bei einem Löschfehler bleibt die vollständige Zielkopie bewusst erhalten.
        if (!deleteRecursively(from)) {
            throw IllegalStateException(
                "iADB-Zielkopie wurde vollständig erstellt, aber die Quelle konnte nicht vollständig entfernt werden. " +
                    "Die Zielkopie bleibt zur Datensicherung erhalten: $to"
            )
        }
        return true
    }

    override fun getFD(path: String?, mode: Int): ParcelFileDescriptor? {
        if (path == null) return null
        return runCatching { ParcelFileDescriptor.open(File(path), mode) }.getOrNull()
    }

    override fun openFile(path: String?, mode: Int): ParcelFileDescriptor? = getFD(path, mode)

    private fun copyRecursively(source: File, target: File) {
        // File.isDirectory folgt Links. Jede Ebene prüfen, bevor rekursiv
        // gelesen wird, damit Links weder aus dem Quellbaum herausführen noch
        // Zyklen in der Verzeichnisstruktur erzeugen können.
        if (java.nio.file.Files.isSymbolicLink(source.toPath())) {
            throw IOException("Symbolischer Link im iADB-Quellbaum wird nicht kopiert: $source")
        }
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
        // Einen Link selbst entfernen, niemals sein referenziertes Ziel traversieren.
        if (java.nio.file.Files.isSymbolicLink(file.toPath())) return file.delete()
        if (file.isDirectory) {
            val children = file.listFiles() ?: return false
            if (children.any { !deleteRecursively(it) }) return false
        }
        return file.delete()
    }
}