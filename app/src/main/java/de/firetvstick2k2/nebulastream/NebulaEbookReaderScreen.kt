package de.firetvstick2k2.nebulastream

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.io.File
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

private val ReaderWoodDark = Color(0xFF4A2818)
private val ReaderWood = Color(0xFF8A512C)
private val ReaderWoodLight = Color(0xFFC28A50)
private val ReaderShelfBack = Color(0xFF17110E)

@Composable
fun NebulaEbookReaderScreen(books: List<EbookLibraryItem>, onBookDownloaded: (String, File) -> Unit, onBookCoverDownloaded: (String, File, String?) -> Unit, onRemoveBook: (EbookLibraryItem) -> Unit, onChooseCover: (EbookLibraryItem) -> Unit, onRemoveCustomCover: (EbookLibraryItem) -> Unit) {
    var showCatalog by remember { mutableStateOf(false) }
    var openedBook by remember { mutableStateOf<EbookLibraryItem?>(null) }
    var actionBook by remember { mutableStateOf<EbookLibraryItem?>(null) }
    var confirmDeleteBook by remember { mutableStateOf<EbookLibraryItem?>(null) }
    var showBookManagement by remember { mutableStateOf(false) }
    val headerActions = when {
        openedBook != null -> emptyList()
        showCatalog -> listOf(NebulaHeaderAction("ebook-catalog-back") {
            TextButton(onClick = { showCatalog = false }) { Text("‹ Regal", color = Color(0xFF00A8FF)) }
        })
        else -> listOf(NebulaHeaderAction("ebook-free-library") {
            Text(
                "Kostenlose Bibliothek",
                modifier = Modifier.clickable { showCatalog = true }.padding(horizontal = 8.dp, vertical = 6.dp),
                color = Color(0xFF69C9FF),
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1
            )
        })
    }
    PublishNebulaHeaderActions("ebook-reader", headerActions)
    if (showCatalog) {
        NebulaEbookCatalogScreen(
            existingTitles = books.map { it.title },
            onBack = { showCatalog = false },
            onBookDownloaded = { title, file -> onBookDownloaded(title, file) },
            onBookCoverDownloaded = { title, file, coverPath ->
                onBookCoverDownloaded(title, file, coverPath)
                showCatalog = false
            }
        )
        return
    }
    if (openedBook != null) {
        NebulaBookReadingScreen(book = openedBook!!, onBack = { openedBook = null })
        return
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF05070B)).padding(horizontal=12.dp, vertical=7.dp), verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Column(Modifier.fillMaxWidth().weight(1f).background(ReaderShelfBack,RoundedCornerShape(5.dp)).padding(horizontal=7.dp,vertical=8.dp)) {
            repeat(5) { shelfIndex ->
                val shelfBooks=books.drop(shelfIndex*4).take(4)
                Box(Modifier.fillMaxWidth().weight(1f).background(Brush.verticalGradient(listOf(Color(0xFF241710),Color(0xFF120D0A)))),contentAlignment=Alignment.BottomCenter) {
                    if(shelfBooks.isEmpty() && shelfIndex==2 && books.isEmpty()) {
                        Column(Modifier.align(Alignment.Center).padding(horizontal=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(androidx.compose.ui.res.stringResource(R.string.reader_empty_title),color=Color(0xFFD8B995),fontSize=14.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
                            Spacer(Modifier.height(5.dp))
                            Text(androidx.compose.ui.res.stringResource(R.string.reader_empty_hint),color=Color(0xFF9D8A78),fontSize=11.sp,textAlign=TextAlign.Center)
                        }
                    } else Row(Modifier.fillMaxWidth().padding(horizontal=5.dp).padding(bottom=13.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.Bottom) {
                        shelfBooks.forEachIndexed { index,book ->
                            Column(Modifier.width(72.dp).height(120.dp).background(Brush.horizontalGradient(listOf(Color(0xFF24445A),Color(0xFF102536),Color(0xFF31566A))),RoundedCornerShape(topStart=3.dp,topEnd=3.dp)).combinedClickable(onClick = { openedBook = book }, onLongClick = { actionBook = book }).padding(horizontal=3.dp,vertical=6.dp),verticalArrangement=Arrangement.SpaceBetween,horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(book.format,color=Color(0xFFD7C5A5),fontSize=8.sp,fontWeight=FontWeight.Bold)
                                val shelfCoverPath = book.coverPath ?: book.catalogCoverPath ?: book.embeddedCoverPath
                                if (!shelfCoverPath.isNullOrBlank() && File(shelfCoverPath).isFile) {
                                    AsyncImage(model = File(shelfCoverPath), contentDescription = "Cover von ${book.title}", modifier = Modifier.fillMaxWidth().weight(1f), contentScale = ContentScale.Crop)
                                } else {
                                    Text(book.title,color=Color.White,fontSize=8.sp,fontWeight=FontWeight.SemiBold,maxLines=7,textAlign=TextAlign.Center)
                                }
                            }
                        }
                    }
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(13.dp).background(Brush.verticalGradient(listOf(ReaderWoodLight,ReaderWood,ReaderWoodDark))))
                }
            }
        }
        Text(androidx.compose.ui.res.stringResource(R.string.reader_book_count,books.size),Modifier.fillMaxWidth(),color=Color(0xFF718092),fontSize=11.sp,textAlign=TextAlign.Center)
        TextButton(onClick = { showBookManagement = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Bücher verwalten", color = Color(0xFF69C9FF))
        }
    }
    if (showBookManagement) {
        AlertDialog(
            onDismissRequest = { showBookManagement = false },
            title = { Text("Bücherverwaltung") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (books.isEmpty()) Text("Noch keine Bücher im Regal.")
                    books.forEach { book ->
                        Column(Modifier.fillMaxWidth().background(Color(0xFF18212D), RoundedCornerShape(8.dp)).padding(8.dp)) {
                            Text(book.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(book.format, color = Color(0xFF9AA9B8), fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { onChooseCover(book); showBookManagement = false }) { Text("Cover") }
                                if (!book.coverPath.isNullOrBlank()) {
                                    TextButton(onClick = { onRemoveCustomCover(book) }) { Text("Auto-Cover") }
                                }
                                TextButton(onClick = { confirmDeleteBook = book; showBookManagement = false }) { Text("Löschen") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBookManagement = false }) { Text("Schließen") } }
        )
    }
    actionBook?.let { book ->
        AlertDialog(
            onDismissRequest = { actionBook = null },
            title = { Text(book.title) },
            text = { Text("Cover hinzufügen oder ändern – oder das Buch aus dem Rocky Media Center-Regal entfernen.") },
            confirmButton = {
                TextButton(onClick = { onChooseCover(book); actionBook = null }) { Text("Cover hinzufügen/ändern") }
            },
            dismissButton = {
                Row {
                    if (!book.coverPath.isNullOrBlank()) {
                        TextButton(onClick = { onRemoveCustomCover(book); actionBook = null }) { Text("Auto-Cover") }
                    }
                    TextButton(onClick = { confirmDeleteBook = book; actionBook = null }) { Text("Entfernen") }
                    TextButton(onClick = { actionBook = null }) { Text("Schließen") }
                }
            }
        )
    }
    confirmDeleteBook?.let { book ->
        AlertDialog(
            onDismissRequest = { confirmDeleteBook = null },
            title = { Text("Buch löschen?") },
            text = { Text("„${book.title}“ und die interne Rocky Media Center-Kopie werden entfernt. Die ursprüngliche Datei außerhalb von Rocky Media Center bleibt erhalten.") },
            confirmButton = {
                TextButton(onClick = { onRemoveBook(book); confirmDeleteBook = null }) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteBook = null }) { Text("Abbrechen") } }
        )
    }
}


private fun readerLabel(key: String): String {
    val language = java.util.Locale.getDefault().language
    val translations = mapOf(
        "en" to listOf("Previous page", "Next page", "Previous chapter", "Next chapter", "Loading…", "The book could not be opened.", "The PDF page could not be displayed."),
        "de" to listOf("Vorherige Seite", "Nächste Seite", "Vorheriges Kapitel", "Nächstes Kapitel", "Wird geladen …", "Buch konnte nicht geöffnet werden.", "PDF-Seite konnte nicht dargestellt werden."),
        "ar" to listOf("الصفحة السابقة", "الصفحة التالية", "الفصل السابق", "الفصل التالي", "جارٍ التحميل …", "تعذّر فتح الكتاب.", "تعذّر عرض صفحة PDF."),
        "fr" to listOf("Page précédente", "Page suivante", "Chapitre précédent", "Chapitre suivant", "Chargement …", "Impossible d’ouvrir le livre.", "Impossible d’afficher la page PDF."),
        "tr" to listOf("Önceki sayfa", "Sonraki sayfa", "Önceki bölüm", "Sonraki bölüm", "Yükleniyor …", "Kitap açılamadı.", "PDF sayfası görüntülenemedi."),
        "am" to listOf("ቀዳሚ ገጽ", "ቀጣይ ገጽ", "ቀዳሚ ምዕራፍ", "ቀጣይ ምዕራፍ", "በመጫን ላይ …", "መጽሐፉን መክፈት አልተቻለም።", "የPDF ገጹን ማሳየት አልተቻለም።"),
        "ru" to listOf("Предыдущая страница", "Следующая страница", "Предыдущая глава", "Следующая глава", "Загрузка …", "Не удалось открыть книгу.", "Не удалось отобразить страницу PDF."),
        "ce" to listOf("Хьалха агӀо", "ТӀаьхьа агӀо", "Хьалха дакъа", "ТӀаьхьа дакъа", "Чуьйоьшуш …", "Книжка ачаьлла ца йоьлу.", "PDF агӀо гойту ца йоьлу."),
        "fa" to listOf("صفحهٔ قبل", "صفحهٔ بعد", "فصل قبل", "فصل بعد", "در حال بارگذاری …", "باز کردن کتاب ممکن نشد.", "نمایش صفحهٔ PDF ممکن نشد."),
        "lv" to listOf("Iepriekšējā lapa", "Nākamā lapa", "Iepriekšējā nodaļa", "Nākamā nodaļa", "Ielādē …", "Neizdevās atvērt grāmatu.", "Neizdevās parādīt PDF lapu.")
    )
    val fallback = translations["en"]!!
    val values = translations[language] ?: fallback
    val index = when (key) {
        "pdf_previous" -> 0
        "pdf_next" -> 1
        "epub_previous" -> 2
        "epub_next" -> 3
        "loading" -> 4
        "open_error" -> 5
        else -> 6
    }
    return values[index]
}

private fun parseSecureEpubXml(file: File): org.w3c.dom.Document {
    val xmlBytes = file.readBytes()
    // EPUB package XML must not need a DTD. Reject it explicitly so that
    // parser implementations without the Xerces DOCTYPE feature stay safe.
    val declarationScan = String(xmlBytes, Charsets.ISO_8859_1)
    require(!Regex("<!DOCTYPE\\b", RegexOption.IGNORE_CASE).containsMatchIn(declarationScan)) {
        "EPUB-XML mit DOCTYPE-Deklaration wird aus Sicherheitsgründen nicht unterstützt."
    }

    val factory = DocumentBuilderFactory.newInstance()
    runCatching { factory.isXIncludeAware = false }
    factory.isExpandEntityReferences = false
    listOf(
        "http://apache.org/xml/features/disallow-doctype-decl" to true,
        "http://xml.org/sax/features/external-general-entities" to false,
        "http://xml.org/sax/features/external-parameter-entities" to false,
        "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false
    ).forEach { (feature, enabled) ->
        // Android XML parsers differ: unsupported hardening flags must not
        // prevent otherwise valid EPUBs from opening. DOCTYPE is rejected above.
        runCatching { factory.setFeature(feature, enabled) }
    }
    return factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
}

private data class EpubChapter(val title: String, val html: String, val baseUrl: String)
private data class ReaderSettings(val fontSize: Float = 19f, val fontFamily: String = "Serif", val lineSpacing: Float = 1.65f, val margin: Float = 7f, val theme: String = "Sepia")

private fun readerSettingLabel(key: String): String {
    val language = java.util.Locale.getDefault().language
    val labels = mapOf(
        "de" to listOf("Leseeinstellungen", "Schriftgröße", "Schriftart", "Zeilenabstand", "Seitenränder", "Darstellung", "Serif", "Sans", "Monospace", "Hell", "Dunkel", "Sepia", "Schließen"),
        "en" to listOf("Reading settings", "Font size", "Font family", "Line spacing", "Page margins", "Appearance", "Serif", "Sans", "Monospace", "Light", "Dark", "Sepia", "Close"),
        "fr" to listOf("Paramètres de lecture", "Taille du texte", "Police", "Interligne", "Marges", "Apparence", "Serif", "Sans", "Monospace", "Clair", "Sombre", "Sépia", "Fermer"),
        "tr" to listOf("Okuma ayarları", "Yazı boyutu", "Yazı tipi", "Satır aralığı", "Kenar boşlukları", "Görünüm", "Serif", "Sans", "Monospace", "Açık", "Koyu", "Sepya", "Kapat"),
        "ru" to listOf("Настройки чтения", "Размер шрифта", "Шрифт", "Межстрочный интервал", "Поля", "Оформление", "Serif", "Sans", "Monospace", "Светлая", "Тёмная", "Сепия", "Закрыть"),
        "ar" to listOf("إعدادات القراءة", "حجم الخط", "نوع الخط", "تباعد الأسطر", "الهوامش", "المظهر", "Serif", "Sans", "Monospace", "فاتح", "داكن", "سيبيا", "إغلاق"),
        "fa" to listOf("تنظیمات مطالعه", "اندازه قلم", "نوع قلم", "فاصله خطوط", "حاشیه‌ها", "ظاهر", "Serif", "Sans", "Monospace", "روشن", "تیره", "سپیا", "بستن"),
        "am" to listOf("የንባብ ቅንብሮች", "የፊደል መጠን", "የፊደል አይነት", "የመስመር ክፍተት", "የገጽ ዳርቻ", "መልክ", "Serif", "Sans", "Monospace", "ብርሃን", "ጨለማ", "ሴፒያ", "ዝጋ"),
        "ce" to listOf("Йеша йозанаш", "Жима хьажор", "Жима тайпа", "Терахьанан йоза", "АгӀонан йист", "Кеп", "Serif", "Sans", "Monospace", "Седа", "Босса", "Sepia", "ДӀадаккха"),
        "lv" to listOf("Lasīšanas iestatījumi", "Fonta lielums", "Fonta veids", "Rindstarpa", "Lappuses malas", "Izskats", "Serif", "Sans", "Monospace", "Gaišs", "Tumšs", "Sēpija", "Aizvērt")
    )
    val values = labels[language] ?: labels["en"]!!
    val index = when (key) { "title" -> 0; "size" -> 1; "font" -> 2; "spacing" -> 3; "margin" -> 4; "theme" -> 5; "serif" -> 6; "sans" -> 7; "mono" -> 8; "light" -> 9; "dark" -> 10; "sepia" -> 11; else -> 12 }
    return values[index]
}

@Composable
private fun NebulaBookReadingScreen(book: EbookLibraryItem, onBack: () -> Unit) {
    val context = LocalContext.current
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var readerError by remember(book.uri) { mutableStateOf<String?>(null) }
    val progressPrefs = remember(book.uri) { context.getSharedPreferences("nebula_reader_progress", android.content.Context.MODE_PRIVATE) }
    val progressKey = remember(book.uri) { "position_" + book.uri.hashCode().toUInt().toString(16) }
    var pageIndex by remember(book.uri) { mutableIntStateOf(progressPrefs.getInt(progressKey, 0).coerceAtLeast(0)) }
    var pdfRenderer by remember(book.uri) { mutableStateOf<PdfRenderer?>(null) }
    var pdfDescriptor by remember(book.uri) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var pdfBitmap by remember(book.uri) { mutableStateOf<Bitmap?>(null) }
    var chapters by remember(book.uri) { mutableStateOf<List<EpubChapter>>(emptyList()) }
    var loading by remember(book.uri) { mutableStateOf(true) }
    val settingsPrefs = remember(book.uri) { context.getSharedPreferences("nebula_reader_settings", android.content.Context.MODE_PRIVATE) }
    var readerSettings by remember(book.uri) { mutableStateOf(ReaderSettings(
        fontSize = settingsPrefs.getFloat("font_size", 19f).coerceIn(14f, 30f),
        fontFamily = settingsPrefs.getString("font_family", "Serif") ?: "Serif",
        lineSpacing = settingsPrefs.getFloat("line_spacing", 1.65f).coerceIn(1.2f, 2.2f),
        margin = settingsPrefs.getFloat("margin", 7f).coerceIn(3f, 14f),
        theme = settingsPrefs.getString("theme", "Sepia") ?: "Sepia"
    )) }
    var showReaderSettings by remember(book.uri) { mutableStateOf(false) }

    var pdfScale by remember(book.uri) { mutableFloatStateOf(1f) }
    val pdfTransform = rememberTransformableState { zoom, _, _ -> pdfScale = (pdfScale * zoom).coerceIn(1f, 4f) }

    DisposableEffect(book.uri) {
        onDispose {
            runCatching { pdfRenderer?.close() }
            runCatching { pdfDescriptor?.close() }
            runCatching { pdfBitmap?.recycle() }
        }
    }

    LaunchedEffect(book.uri) {
        loading = true
        readerError = null
        withContext(Dispatchers.IO) {
            try {
                if (book.format == "PDF") {
                    val descriptor = context.contentResolver.openFileDescriptor(Uri.parse(book.uri), "r")
                        ?: error("PDF-Datei kann nicht geöffnet werden.")
                    val renderer = PdfRenderer(descriptor)
                    pdfDescriptor = descriptor
                    pdfRenderer = renderer
                    pageIndex = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                } else if (book.format == "EPUB") {
                    val root = File(context.cacheDir, "epub_" + book.uri.hashCode().toUInt().toString(16))
                    root.deleteRecursively()
                    root.mkdirs()
                    context.contentResolver.openInputStream(Uri.parse(book.uri)).use { input ->
                        requireNotNull(input) { "EPUB-Datei kann nicht gelesen werden." }
                        ZipInputStream(input).use { zip ->
                            while (true) {
                                val entry = zip.nextEntry ?: break
                                val target = File(root, entry.name).canonicalFile
                                require(target.path.startsWith(root.canonicalPath + File.separator) || target == root) { "Ungültiger EPUB-Pfad." }
                                if (entry.isDirectory) target.mkdirs() else {
                                    target.parentFile?.mkdirs()
                                    target.outputStream().use { output -> zip.copyTo(output) }
                                }
                                zip.closeEntry()
                            }
                        }
                    }
                    val container = File(root, "META-INF/container.xml").readText()
                    val opfPath = Regex("full-path=[\"']([^\"']+)[\"']").find(container)?.groupValues?.get(1)
                        ?: error("EPUB-Inhaltsverzeichnis fehlt.")
                    val opfFile = File(root, opfPath)
                    val opf = parseSecureEpubXml(opfFile)
                    val manifest = mutableMapOf<String, String>()
                    val items = opf.getElementsByTagName("item")
                    for (i in 0 until items.length) {
                        val item = items.item(i) as Element
                        manifest[item.getAttribute("id")] = item.getAttribute("href")
                    }
                    val spine = opf.getElementsByTagName("itemref")
                    val loaded = mutableListOf<EpubChapter>()
                    for (i in 0 until spine.length) {
                        val ref = spine.item(i) as Element
                        val href = manifest[ref.getAttribute("idref")] ?: continue
                        val chapterFile = File(opfFile.parentFile, href).canonicalFile
                        if (!chapterFile.path.startsWith(root.canonicalPath + File.separator)) continue
                        if (!chapterFile.isFile) continue
                        val raw = chapterFile.readText()
                        val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(raw)?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim().orEmpty().ifBlank { "Kapitel ${i+1}" }
                        loaded += EpubChapter(title, raw, chapterFile.parentFile?.toURI()?.toString().orEmpty())
                    }
                    require(loaded.isNotEmpty()) { "Das EPUB enthält keine lesbaren Kapitel." }
                    chapters = loaded
                    pageIndex = pageIndex.coerceIn(0, loaded.lastIndex)
                } else error("Dieses Format wird im Reader nicht unterstützt.")
            } catch (e: Exception) {
                readerError = e.message ?: readerLabel("open_error")
            }
        }
        loading = false
    }

    LaunchedEffect(book.uri, pageIndex, loading) {
        if (!loading) progressPrefs.edit().putInt(progressKey, pageIndex).apply()
    }

    LaunchedEffect(pdfRenderer, pageIndex) {
        val renderer = pdfRenderer ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching {
                val page = renderer.openPage(pageIndex)
                val width = (page.width * 2).coerceAtLeast(1)
                val height = (page.height * 2).coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()
                val old = pdfBitmap
                pdfBitmap = bitmap
                if (old !== bitmap) old?.recycle()
            }.onFailure { readerError = it.message ?: readerLabel("pdf_error") }
        }
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF080B12))) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF101722)).padding(horizontal=12.dp, vertical=10.dp), verticalAlignment=Alignment.CenterVertically) {
            Text("‹", Modifier.clickable(onClick=onBack).padding(end=14.dp), color=Color(0xFF69C9FF), fontSize=30.sp)
            Column(Modifier.weight(1f)) {
                Text(book.title, color=Color.White, fontWeight=FontWeight.SemiBold, maxLines=1)
                Text(book.format, color=Color(0xFF69C9FF), fontSize=11.sp)
            }
            TextButton(onClick = { showReaderSettings = true }) { Text("Aa", color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold) }
        }
        if (showReaderSettings) {
            AlertDialog(
                onDismissRequest = { showReaderSettings = false },
                title = { Text(readerSettingLabel("title")) },
                text = {
                    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(readerSettingLabel("size"), color = MaterialTheme.colorScheme.onSurface)
                        Slider(value = readerSettings.fontSize, onValueChange = { readerSettings = readerSettings.copy(fontSize = it) }, valueRange = 14f..30f)
                        Text("${readerSettings.fontSize.toInt()} sp", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(readerSettingLabel("font"), color = MaterialTheme.colorScheme.onSurface)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Serif" to "serif", "Sans" to "sans", "Monospace" to "mono").forEach { (value, label) ->
                                FilterChip(selected = readerSettings.fontFamily == value, onClick = { readerSettings = readerSettings.copy(fontFamily = value) }, label = { Text(readerSettingLabel(label)) })
                            }
                        }
                        Text(readerSettingLabel("spacing"), color = MaterialTheme.colorScheme.onSurface)
                        Slider(value = readerSettings.lineSpacing, onValueChange = { readerSettings = readerSettings.copy(lineSpacing = it) }, valueRange = 1.2f..2.2f)
                        Text(String.format(java.util.Locale.ROOT, "%.2f", readerSettings.lineSpacing), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(readerSettingLabel("margin"), color = MaterialTheme.colorScheme.onSurface)
                        Slider(value = readerSettings.margin, onValueChange = { readerSettings = readerSettings.copy(margin = it) }, valueRange = 3f..14f)
                        Text("${readerSettings.margin.toInt()} %", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(readerSettingLabel("theme"), color = MaterialTheme.colorScheme.onSurface)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Light" to "light", "Dark" to "dark", "Sepia" to "sepia").forEach { (value, label) ->
                                FilterChip(selected = readerSettings.theme == value, onClick = { readerSettings = readerSettings.copy(theme = value) }, label = { Text(readerSettingLabel(label)) })
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showReaderSettings = false }) { Text(readerSettingLabel("close")) } },
                containerColor = Color(0xFF18212D),
                titleContentColor = Color.White,
                textContentColor = Color.White
            )
        }
        LaunchedEffect(book.uri, readerSettings) {
            settingsPrefs.edit().putFloat("font_size", readerSettings.fontSize).putString("font_family", readerSettings.fontFamily)
                .putFloat("line_spacing", readerSettings.lineSpacing).putFloat("margin", readerSettings.margin)
                .putString("theme", readerSettings.theme).apply()
        }
        when {
            loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment=Alignment.Center) { Column(horizontalAlignment=Alignment.CenterHorizontally) { CircularProgressIndicator(color=Color(0xFF69C9FF)); Spacer(Modifier.height(10.dp)); Text(readerLabel("loading"), color=Color.LightGray) } }
            readerError != null -> Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment=Alignment.Center) { Text(readerError!!, color=Color(0xFFFFB4AB), textAlign=TextAlign.Center) }
            book.format == "PDF" -> {
                Box(Modifier.weight(1f).fillMaxWidth().padding(8.dp).background(Color.White), contentAlignment=Alignment.Center) {
                    val bitmap = pdfBitmap
                    if (bitmap != null) AndroidView(factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER; adjustViewBounds = true } }, update = { it.setImageBitmap(bitmap); it.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }, modifier=Modifier.fillMaxSize().graphicsLayer(scaleX=pdfScale, scaleY=pdfScale).transformable(pdfTransform))
                }
                val count = pdfRenderer?.pageCount ?: 0
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.SpaceBetween) {
                    TextButton(onClick={ if(pageIndex>0) pageIndex-- }, enabled=pageIndex>0) { Text("‹ " + readerLabel("pdf_previous")) }
                    Text("${pageIndex+1} / $count", color=Color.White)
                    TextButton(onClick={ if(pageIndex<count-1) pageIndex++ }, enabled=pageIndex<count-1) { Text(readerLabel("pdf_next") + " ›") }
                }
            }
            book.format == "EPUB" && chapters.isNotEmpty() -> {
                key(isLandscape, book.uri) {
                    AndroidView(
                        factory = { ctx -> WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = true
                            settings.allowContentAccess = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.defaultTextEncodingName = "UTF-8"
                            webViewClient = WebViewClient()
                            setBackgroundColor(android.graphics.Color.rgb(250,247,239))
                        } },
                        update = { web ->
                            val chapter = chapters[pageIndex.coerceIn(chapters.indices)]
                            val (background, foreground) = when (readerSettings.theme) {
                                "Dark" -> "#17191D" to "#E6E1D8"
                                "Light" -> "#FFFFFF" to "#242424"
                                else -> "#FAF7EF" to "#28231E"
                            }
                            val font = when (readerSettings.fontFamily) { "Sans" -> "sans-serif"; "Monospace" -> "monospace"; else -> "serif" }
                            val css = "<style>html,body{width:100%;box-sizing:border-box;font-family:$font;font-size:${readerSettings.fontSize}px;line-height:${readerSettings.lineSpacing};color:$foreground;background:$background;padding:${readerSettings.margin}%;overflow-wrap:break-word;} img{max-width:100%;height:auto;} h1,h2,h3{line-height:1.25}</style>"
                            web.loadDataWithBaseURL(chapter.baseUrl, "<html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1.0'>$css</head><body>${chapter.html}</body></html>", "text/html", "UTF-8", null)
                        },
                        modifier=Modifier.weight(1f).fillMaxWidth()
                    )
                }
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.SpaceBetween) {
                    TextButton(onClick={ if(pageIndex>0) pageIndex-- }, enabled=pageIndex>0) { Text("‹ " + readerLabel("epub_previous")) }
                    Text("${pageIndex+1} / ${chapters.size}", color=Color.White)
                    TextButton(onClick={ if(pageIndex<chapters.lastIndex) pageIndex++ }, enabled=pageIndex<chapters.lastIndex) { Text(readerLabel("epub_next") + " ›") }
                }
            }
        }
    }
}
