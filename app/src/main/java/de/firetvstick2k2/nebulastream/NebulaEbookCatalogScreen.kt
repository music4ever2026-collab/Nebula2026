package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private data class MobileReadEntry(val title: String, val author: String, val genre: String, val threadUrl: String)
private const val MOBILE_READ_WIKI = "https://wiki.mobileread.com/wiki/Free_eBooks-de/de"

@Composable
fun NebulaEbookCatalogScreen(existingTitles: List<String>, onBack: () -> Unit, onBookDownloaded: (String, File) -> Unit, onBookCoverDownloaded: (String, File, String) -> Unit) {
    var entries by remember { mutableStateOf<List<MobileReadEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<MobileReadEntry?>(null) }
    var genre by remember { mutableStateOf("Alle Genres") }
    var sort by remember { mutableStateOf("A–Z") }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("MobileRead-Katalog wird geladen …") }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { loadMobileReadEntries() }
        result.onSuccess { entries = it; status = it.size.toString() + " EPUB-Titel gefunden." }
            .onFailure { status = "Katalogfehler: " + (it.message ?: "Unbekannter Fehler") }
        loading = false
    }
    val genres = listOf("Alle Genres") + entries.map { it.genre }.filter { it.isNotBlank() }.distinct().sorted()
    val visible = entries.filter { genre == "Alle Genres" || it.genre == genre }.let { list ->
        when (sort) {
            "Z–A" -> list.sortedByDescending { it.title.lowercase(Locale.GERMAN) }
            "Autor" -> list.sortedBy { it.author.lowercase(Locale.GERMAN) }
            "Genre" -> list.sortedWith(compareBy<MobileReadEntry> { it.genre.lowercase(Locale.GERMAN) }.thenBy { it.title.lowercase(Locale.GERMAN) })
            else -> list.sortedBy { it.title.lowercase(Locale.GERMAN) }
        }
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF05070B)).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text("Kostenlose deutschsprachige eBooks · MobileRead", color = Color(0xFF9AA9B8), fontSize = 11.sp)
        Spacer(Modifier.height(7.dp))
        var genreExpanded by remember { mutableStateOf(false) }
        var sortExpanded by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { genreExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(genre, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = genreExpanded, onDismissRequest = { genreExpanded = false }) {
                    genres.forEach { value -> DropdownMenuItem(text = { Text(value) }, onClick = { genre = value; genreExpanded = false }) }
                }
            }
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { sortExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(sort)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                    listOf("A–Z", "Z–A", "Autor", "Genre").forEach { value -> DropdownMenuItem(text = { Text(value) }, onClick = { sort = value; sortExpanded = false }) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(status, color = Color(0xFF69C9FF), fontSize = 10.sp)
        if (loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color(0xFF00A8FF)) }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                items(visible, key = { it.threadUrl }) { entry ->
                    val coverUrl by produceState<String?>(initialValue = null, entry.threadUrl) {
                        value = withContext(Dispatchers.IO) { loadMobileReadCover(entry.threadUrl) }
                    }
                    Column(Modifier.clickable { selected = entry }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(0.68f)
                                .background(Brush.verticalGradient(listOf(Color(0xFF24445A), Color(0xFF102536), Color(0xFF31566A))), RoundedCornerShape(5.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!coverUrl.isNullOrBlank()) {
                                AsyncImage(model = coverUrl, contentDescription = "Buchcover", modifier = Modifier.fillMaxSize())
                            } else {
                                Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("NEBULA", color = Color(0xFF69C9FF), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                                    Text(entry.title, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 5, overflow = TextOverflow.Ellipsis)
                                    Text(entry.author, color = Color(0xFFD7C5A5), fontSize = 7.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(entry.title, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(entry.author, color = Color(0xFF9AA9B8), fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    selected?.let { entry ->
        val alreadyAdded = existingTitles.any { it.equals(entry.title, ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { if (!busy) selected = null },
            title = { Text(entry.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Autor: " + entry.author)
                    Text("Genre: " + entry.genre)
                    Text("Der Originalbeitrag wird vor dem Download auf einen Rechtehinweis und einen EPUB-Anhang geprüft.")
                    if (alreadyAdded) Text("Dieses Buch ist bereits im Regal.")
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && !alreadyAdded, onClick = {
                    busy = true
                    status = "Prüfe Beitrag und lade EPUB …"
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { downloadMobileReadEpub(entry, context.filesDir) }
                        result.onSuccess { file ->
                            // Phase 1: Register the complete EPUB immediately. Cover retrieval must never block import.
                            onBookDownloaded(entry.title, file)
                            selected = null
                            status = "Buch wurde hinzugefügt. Cover wird separat geprüft …"
                            // Phase 2: Cover is optional and runs only after the book is safely in the library.
                            val coverPath = withContext(Dispatchers.IO) {
                                runCatching {
                                    val page = Jsoup.connect(entry.threadUrl)
                                        .userAgent("NEBULA-Reader/1.0").timeout(20000).get()
                                    saveMobileReadCover(page, entry.threadUrl, context.filesDir)
                                }.getOrNull()
                            }
                            if (!coverPath.isNullOrBlank()) {
                                onBookCoverDownloaded(entry.title, file, coverPath)
                                status = "Buch und Cover wurden übernommen."
                            } else {
                                status = "Buch wurde hinzugefügt. Kein zusätzliches Cover verfügbar."
                            }
                        }.onFailure { status = "Download nicht möglich: " + (it.message ?: "Unbekannter Fehler") }
                        busy = false
                    }
                }) { Text("Ins Regal hinzufügen") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { selected = null }) { Text("Schließen") } }
        )
    }
}

private fun loadMobileReadEntries(): Result<List<MobileReadEntry>> = runCatching {
    val document = Jsoup.connect(MOBILE_READ_WIKI).userAgent("NEBULA-Reader/1.0").timeout(30000).get()
    val table = document.select("table.wikitable").firstOrNull() ?: error("Die MobileRead-Buchtabelle wurde nicht gefunden.")
    table.select("tr").drop(1).mapNotNull { row ->
        val cells = row.select("td")
        if (cells.size < 7) return@mapNotNull null
        val epubLink = cells[6].select("a[href]").firstOrNull { link ->
            link.text().contains("epub", true) || link.attr("href").contains("epub", true)
        } ?: return@mapNotNull null
        val title = cells[2].text().trim()
        if (title.isBlank()) return@mapNotNull null
        val author = listOf(cells[0].text(), cells[1].text()).filter { it.isNotBlank() }.joinToString(" ").trim()
        MobileReadEntry(title, author, cells[3].text().trim().ifBlank { "Sonstiges" }, epubLink.absUrl("href"))
    }.distinctBy { it.threadUrl }
}

private fun loadMobileReadCover(threadUrl: String): String? = runCatching {
    val page = Jsoup.connect(threadUrl).userAgent("NEBULA-Reader/1.0").timeout(20000).get()
    val thumbnailFieldset = page.select("fieldset.fieldset").firstOrNull { fieldset ->
        fieldset.selectFirst("legend")?.text()?.contains("Attached Thumbnails", true) == true
    } ?: return@runCatching null
    val thumbnail = thumbnailFieldset.selectFirst("img.thumbnail[src], img.thumbnail[data-src], img.thumbnail[data-original]")
        ?: return@runCatching null
    val originalLink = thumbnail.parent()?.takeIf { it.tagName().equals("a", true) }
        ?: thumbnail.parents().firstOrNull { it.tagName().equals("a", true) }
    val candidate = originalLink?.absUrl("href")?.takeIf { it.isNotBlank() }
        ?: sequenceOf("data-src", "data-original", "src").map { attribute ->
            thumbnail.attr(attribute).takeIf { it.isNotBlank() }?.let { URL(URL(threadUrl), it).toString() }
        }.firstOrNull { !it.isNullOrBlank() }
    candidate?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
}.getOrNull()

private fun downloadMobileReadEpub(entry: MobileReadEntry, filesDir: File): Result<File> = runCatching {
    val page = Jsoup.connect(entry.threadUrl).userAgent("NEBULA-Reader/1.0").timeout(30000).get()
    val pageText = page.text()
    val rightsMentioned = pageText.contains("public domain", true) ||
        pageText.contains("gemeinfrei", true) ||
        pageText.contains("creative commons", true) ||
        pageText.contains("life+70", true) ||
        pageText.contains("life + 70", true)
    require(rightsMentioned) { "Im Beitrag fehlt ein eindeutiger Rechtehinweis. Bitte den Beitrag manuell prüfen." }
    val attachment = page.select("a[href]").firstOrNull { link -> link.text().contains(".epub", true) }
        ?: error("Im Forenbeitrag wurde kein EPUB-Anhang gefunden.")
    val downloadUrl = attachment.absUrl("href")
    require(downloadUrl.startsWith("https://") || downloadUrl.startsWith("http://")) { "Der EPUB-Link ist ungültig." }
    val connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20000
        readTimeout = 45000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "NEBULA-Reader/1.0")
    }
    val bytes = connection.inputStream.use { it.readBytes() }
    require(bytes.size > 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
        "Der Server lieferte keine gültige EPUB/ZIP-Datei."
    }
    val directory = File(filesDir, "ebooks").apply { mkdirs() }
    require(directory.isDirectory) { "Der interne Bücherordner konnte nicht angelegt werden." }
    val safeTitle = entry.title.replace(Regex("[^A-Za-z0-9ÄÖÜäöüß _-]"), "_").take(70).ifBlank { "MobileRead_Buch" }
    val target = File(directory, safeTitle + "_" + java.util.UUID.randomUUID().toString().take(8) + ".epub")
    val temporary = File(directory, target.name + ".part")
    try {
        temporary.writeBytes(bytes)
        check(temporary.length() == bytes.size.toLong()) { "Das EPUB konnte nicht vollständig gespeichert werden." }
        check(temporary.renameTo(target)) { "Das EPUB konnte nicht final gespeichert werden." }
        target
    } catch (error: Throwable) {
        temporary.delete()
        target.delete()
        throw error
    }
}


private fun saveMobileReadCover(page: org.jsoup.nodes.Document, threadUrl: String, filesDir: File): String? = runCatching {
    val fieldset = page.select("fieldset.fieldset").firstOrNull {
        it.selectFirst("legend")?.text()?.contains("Attached Thumbnails", true) == true
    } ?: return@runCatching null
    val thumbnail = fieldset.selectFirst("img.thumbnail[src], img.thumbnail[data-src], img.thumbnail[data-original]")
        ?: return@runCatching null
    val anchor = thumbnail.parent()?.takeIf { it.tagName().equals("a", true) }
        ?: thumbnail.parents().firstOrNull { it.tagName().equals("a", true) }
    val imageUrl = anchor?.absUrl("href")?.takeIf { it.isNotBlank() }
        ?: sequenceOf("data-src", "data-original", "src").mapNotNull { attr ->
            thumbnail.attr(attr).takeIf { it.isNotBlank() }?.let { URL(URL(threadUrl), it).toString() }
        }.firstOrNull()
        ?: return@runCatching null
    require(imageUrl.startsWith("https://") || imageUrl.startsWith("http://"))
    val connection = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 20000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "NEBULA-Reader/1.0")
    }
    val bytes = connection.inputStream.use { input ->
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= 12 * 1024 * 1024) { "Das MobileRead-Cover ist größer als 12 MB." }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }
    val mime = connection.contentType.orEmpty().lowercase()
    require(mime.startsWith("image/") || bytes.take(8).toByteArray().let { signature ->
        signature.size >= 3 && signature[0] == 0xFF.toByte() && signature[1] == 0xD8.toByte() && signature[2] == 0xFF.toByte()
    }) { "Der MobileRead-Anhang ist kein Bild." }
    require(bytes.isNotEmpty())
    val directory = File(filesDir, "ebook_covers").apply { mkdirs() }
    val extension = when {
        mime.contains("png") -> ".png"
        mime.contains("webp") -> ".webp"
        else -> ".jpg"
    }
    val target = File(directory, "mobileread_cover_" + java.util.UUID.randomUUID().toString() + extension)
    val temporary = File(directory, target.name + ".part")
    try {
        temporary.writeBytes(bytes)
        check(temporary.length() == bytes.size.toLong())
        check(temporary.renameTo(target))
        target.absolutePath
    } catch (error: Throwable) {
        temporary.delete()
        target.delete()
        throw error
    }
}.getOrNull()
