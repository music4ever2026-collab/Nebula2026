package de.firetvstick2k2.nebulastream.vault

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.database.Cursor
import android.graphics.BitmapFactory
import android.view.WindowManager
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.ui.input.pointer.pointerInput
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import de.firetvstick2k2.nebulastream.NebulaDiagnosticLogger
import de.firetvstick2k2.nebulastream.vault.nfc.NfcContainer
import de.firetvstick2k2.nebulastream.vault.nfc.NfcContainerFileStore
import de.firetvstick2k2.nebulastream.vault.nfc.NfcSafContainerStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.nio.file.StandardOpenOption

private val NfcBlack = Color(0xFF05080D)
private val NfcPanel = Color(0xFF101A27)
private val NfcBlue = Color(0xFF00A8FF)

class VaultAccessActivity : FragmentActivity() {
    private var selectedSources by mutableStateOf<List<Uri>>(emptyList())
    private var destinationTree by mutableStateOf<Uri?>(null)
    private var openedContainer by mutableStateOf<File?>(null)
    // Begrenzte Parallelität beim Erzeugen vieler Galerie-Vorschauen.
    private val thumbnailLoadSemaphore = Semaphore(2)
    private var openedEntries by mutableStateOf<List<EntryRow>>(emptyList())
    private var status by mutableStateOf("Nur lokaler Gerätespeicher. Keine Cloud-Anbieter.")
    private var busy by mutableStateOf(false)
    private var password by mutableStateOf("")
    private var containerName by mutableStateOf("Privater-Container.NFC")
    private var savedContainers by mutableStateOf<List<ContainerRow>>(emptyList())
    private var showBiometricOffer by mutableStateOf(false)
    private var pendingBiometricContainer by mutableStateOf<Uri?>(null)
    private var showCreateDialog by mutableStateOf(false)
    private var showUnlockDialog by mutableStateOf(false)
    private var pendingOpenContainer by mutableStateOf<Uri?>(null)
    private var openedContainerName by mutableStateOf("Tresor")
    private var selectedCategory by mutableStateOf<String?>(null)
    private var selectedMedia by mutableStateOf<EntryRow?>(null)
    private var openedContainerUri by mutableStateOf<Uri?>(null)
    private var selectedForDeletion by mutableStateOf<Set<String>>(emptySet())
    private var showDeleteConfirm by mutableStateOf(false)
    private var pendingDeletePaths by mutableStateOf<Set<String>>(emptySet())
    private var imageSwipeDelta by mutableFloatStateOf(0f)
    private var mediaTemp by mutableStateOf<File?>(null)
    private var player by mutableStateOf<ExoPlayer?>(null)
    private var muteConfirmStep by mutableStateOf(0)
    private var pendingRemoveContainer by mutableStateOf<Uri?>(null)

    private data class EntryRow(val path: String, val directory: Boolean, val size: Long)
    private data class ContainerRow(val uri: Uri, val name: String, val size: Long)

    private val sourcePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty() && openedContainer != null && selectedCategory != null) onSourcesPickedForContainerAdd(it)
        else {
            selectedSources = it
            if (it.isNotEmpty()) status = "${it.size} Quelldatei(en) ausgewählt."
        }
    }
    private val containerFilePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val name = displayName(uri)
                require(name.endsWith(".NFC", true)) { "Bitte eine NEBULA-.NFC-Datei auswählen." }
                val prefs = getSharedPreferences("nebula_nfc", MODE_PRIVATE)
                val files = prefs.getStringSet("external_container_uris", emptySet())?.toMutableSet() ?: mutableSetOf()
                files.add(uri.toString())
                prefs.edit().putStringSet("external_container_uris", files).apply()
                refreshContainerList()
                status = "Tresor-Datei ausgewählt: $name"
            } catch (failure: Throwable) {
                status = "Tresor-Datei konnte nicht eingebunden werden: ${failure.message ?: failure.javaClass.simpleName}"
            }
        }
    }
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                val granted = contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission && it.isWritePermission }
                check(granted) { "Android hat die dauerhafte Lese-/Schreibfreigabe nicht bestätigt." }
                destinationTree = uri
                getSharedPreferences("nebula_nfc", MODE_PRIVATE).edit().putString("storage_tree_uri", uri.toString()).apply()
                refreshContainerList()
                status = "Vault-Speicherordner dauerhaft verbunden."
            } catch (failure: Throwable) {
                status = "Speicherfreigabe fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!de.firetvstick2k2.nebulastream.BuildConfig.PERSONAL_EDITION) { finish(); return }
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 13)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 13)
        restoreStorageFolder()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = NfcBlue, background = NfcBlack, surface = NfcPanel, onBackground = Color.White, onSurface = Color.White)) {
                Screen()
            }
        }
    }

    @Composable
    private fun Screen() {
        val configuration = LocalConfiguration.current
        val mediaFullscreen = selectedMedia != null && configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        BackHandler(enabled = openedContainer != null) {
            when {
                selectedMedia != null -> closeMediaViewer()
                selectedCategory != null -> { selectedCategory = null; selectedForDeletion = emptySet() }
                else -> status = "Der Tresor bleibt geöffnet. Zum Schließen bitte „Tresor schließen“ verwenden."
            }
        }
        SideEffect {
            if (mediaFullscreen) {
                // Truly edge-to-edge immersive media: content reaches every display edge,
                // while both status and navigation bars are hidden (including gesture area).
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                window.statusBarColor = android.graphics.Color.BLACK
                window.navigationBarColor = android.graphics.Color.BLACK
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    window.isNavigationBarContrastEnforced = false
                    window.isStatusBarContrastEnforced = false
                }
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
                window.decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            } else {
                WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
                WindowCompat.setDecorFitsSystemWindows(window, true)
                window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
        }
        Surface(Modifier.fillMaxSize(), color = NfcBlack) {
            Column(
                Modifier.fillMaxSize().then(if (mediaFullscreen) Modifier else Modifier.padding(horizontal = 18.dp, vertical = 16.dp)),
                verticalArrangement = if (mediaFullscreen) Arrangement.Top else Arrangement.spacedBy(13.dp)
            ) {
                if (!mediaFullscreen) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("NEBULA", color = NfcBlue, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 7.sp)
                        Text("VAULT", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
                        Text("DEIN PRIVATER SPEICHER", color = Color(0xFF79CFFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    }
                }
                if (openedContainer == null) {
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Kompakte Schnellnavigation in der gewünschten Reihenfolge.
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            VaultQuickAction("▣", "Ordner", Modifier.weight(1f)) { folderPicker.launch(destinationTree) }
                            VaultQuickAction("↻", "Prüfen", Modifier.weight(1f)) { checkStorageAccess() }
                            VaultQuickAction("＋", "Datei", Modifier.weight(1f)) { containerFilePicker.launch(arrayOf("*/*")) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            VaultQuickAction("＋", "Neuer Tresor", Modifier.weight(1f)) { showCreateDialog = true }
                            VaultQuickAction("▤", "Ausgeblendete", Modifier.weight(1f), enabled = destinationTree != null) { restoreHiddenContainers() }
                            Spacer(Modifier.weight(1f))
                        }
                        Surface(color = Color(0xFF0B1522), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(horizontal = 20.dp, vertical = 17.dp)) {
                                Text("PRIVATER BEREICH", color = Color(0xFF79CFFF), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Deine Tresore", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Text(savedContainers.size.toString(), color = Color(0xFF79CFFF), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(savedContainers, key = { it.uri.toString() }) { item ->
                                Surface(color = NfcPanel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { pendingOpenContainer = item.uri; password = ""; showUnlockDialog = true }) {
                                    Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("▣", color = Color(0xFF79CFFF), fontSize = 30.sp)
                                        Spacer(Modifier.width(14.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(item.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                            Text("Antippen zum Öffnen · passwortgeschützt", color = Color(0xFF9EADBC), fontSize = 12.sp)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("›", color = NfcBlue, fontSize = 28.sp)
                                            TextButton(onClick = { pendingRemoveContainer = item.uri }, contentPadding = PaddingValues(0.dp)) { Text("Entfernen", color = Color(0xFFFF9A9A), fontSize = 10.sp) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (selectedMedia != null) {
                    val media = selectedMedia!!
                    Column(
                        Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = if (mediaFullscreen) Arrangement.Center else Arrangement.spacedBy(10.dp)
                    ) {
                        if (!mediaFullscreen) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("‹", color = NfcBlue, fontSize = 30.sp, modifier = Modifier.clickable { closeMediaViewer() })
                                Text(media.path.substringAfterLast('/'), color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (isVideo(media.path)) {
                            var videoZoomed by remember(media.path) { mutableStateOf(false) }
                            OutlinedButton(
                                onClick = { videoZoomed = !videoZoomed },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp)
                            ) {
                                Text(if (videoZoomed) "Ansicht einpassen" else "Video vergrößern")
                            }
                            AndroidView(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                factory = { context -> PlayerView(context).apply {
                                    useController = true
                                    resizeMode = if (videoZoomed) androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM else androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    player = this@VaultAccessActivity.player
                                } },
                                update = { it.player = player; it.resizeMode = if (videoZoomed) androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM else androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT }
                            )
                            if (!mediaFullscreen) {
                                Text("AUTO-MUTE AKTIV · TON STANDARDMÄSSIG AUS", color = Color(0xFF79CFFF), fontSize = 11.sp)
                                OutlinedButton({ muteConfirmStep = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Ton ausdrücklich einschalten …") }
                            }
                        } else {
                            val bitmap = remember(mediaTemp) { mediaTemp?.let { BitmapFactory.decodeFile(it.absolutePath) } }
                            if (bitmap != null) {
                                var scale by remember(media.path) { mutableFloatStateOf(1f) }
                                var panX by remember(media.path) { mutableFloatStateOf(0f) }
                                var panY by remember(media.path) { mutableFloatStateOf(0f) }
                                Box(
                                    Modifier.weight(1f).fillMaxWidth()
                                        .pointerInput(media.path, openedEntries) {
                                            var swipeDistance = 0f
                                            detectTransformGestures { _, pan, zoom, _ ->
                                                val newScale = (scale * zoom).coerceIn(1f, 6f)
                                                scale = newScale
                                                if (newScale > 1.01f) {
                                                    panX = (panX + pan.x).coerceIn(-size.width * (newScale - 1f), size.width * (newScale - 1f))
                                                    panY = (panY + pan.y).coerceIn(-size.height * (newScale - 1f), size.height * (newScale - 1f))
                                                    swipeDistance = 0f
                                                } else {
                                                    panX = 0f
                                                    panY = 0f
                                                    if (kotlin.math.abs(zoom - 1f) < 0.015f) swipeDistance += pan.x
                                                }
                                            }
                                            if (scale <= 1.01f && kotlin.math.abs(swipeDistance) > 65f) {
                                                showAdjacentImage(if (swipeDistance < 0f) 1 else -1)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap.asImageBitmap(),
                                        contentDescription = media.path,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = panX, translationY = panY)
                                    )
                                }
                                if (!mediaFullscreen) Text("ZOOM: zwei Finger · Verschieben: ziehen · Wischen: nächstes Bild", color = Color(0xFF79CFFF), fontSize = 10.sp)
                            }
                        }
                    }
                } else {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("NEBULA VAULT", color = Color(0xFF79CFFF), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp); Text(openedContainerName, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold) }; Text(openedEntries.count { !it.directory }.toString(), color = Color(0xFF79CFFF), fontSize = 25.sp, fontWeight = FontWeight.Bold) }
                        if (selectedCategory == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                VaultCategoryTile("▧", "Bilder", openedEntries.count { !it.directory && isImage(it.path) }, Modifier.weight(1f)) { selectedCategory = "Bilder" }
                                VaultCategoryTile("▣", "Videos", openedEntries.count { !it.directory && isVideo(it.path) }, Modifier.weight(1f)) { selectedCategory = "Videos" }
                                VaultCategoryTile("▤", "Dateien", openedEntries.count { !it.directory && !isImage(it.path) && !isVideo(it.path) }, Modifier.weight(1f)) { selectedCategory = "Dateien" }
                            }
                        }
                        if (selectedCategory == null) {
                            Text("Wähle eine Rubrik, um deren Inhalte zu verwalten.", color = Color(0xFF9EADBC), style = MaterialTheme.typography.bodySmall)
                        } else {
                            val categoryEntries = openedEntries.filter { !it.directory && when (selectedCategory) { "Bilder" -> isImage(it.path); "Videos" -> isVideo(it.path); else -> !isImage(it.path) && !isVideo(it.path) } }
                            val imageCategory = selectedCategory == "Bilder"
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("‹", color = NfcBlue, fontSize = 26.sp, modifier = Modifier.clickable { selectedCategory = null; selectedForDeletion = emptySet() })
                                Text(selectedCategory!!, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { selectedForDeletion = if (selectedForDeletion.size == categoryEntries.size) emptySet() else categoryEntries.map { it.path }.toSet() }) { Text(if (selectedForDeletion.size == categoryEntries.size && categoryEntries.isNotEmpty()) "Auswahl aufheben" else "Alle markieren") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = { sourcePicker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("＋ Hinzufügen") }
                                OutlinedButton(onClick = { exportContainerEntries(selectedForDeletion) }, enabled = selectedForDeletion.isNotEmpty() && !busy && destinationTree != null) { Text("Kopieren (${selectedForDeletion.size})") }
                                OutlinedButton(onClick = { if (selectedForDeletion.isNotEmpty()) { pendingDeletePaths = selectedForDeletion; showDeleteConfirm = true } }, enabled = selectedForDeletion.isNotEmpty() && !busy) { Text("Löschen (${selectedForDeletion.size})") }
                            }
                            if (imageCategory) {
                                LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    gridItems(categoryEntries, key = { it.path }) { entry ->
                                        Surface(color = NfcPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { if (selectedForDeletion.isNotEmpty()) selectedForDeletion = if (entry.path in selectedForDeletion) selectedForDeletion - entry.path else selectedForDeletion + entry.path else prepareMedia(entry) }) {
                                            Column(Modifier.padding(10.dp)) {
                                                Box {
                                                    VaultImageThumbnail(entry)
                                                    Checkbox(checked = entry.path in selectedForDeletion, onCheckedChange = { checked -> selectedForDeletion = if (checked) selectedForDeletion + entry.path else selectedForDeletion - entry.path }, modifier = Modifier.align(Alignment.TopEnd))
                                                }
                                                Text(entry.path.substringAfterLast('/'), color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                                Text(entry.size.toString() + " Byte", color = Color(0xFF9EADBC), fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(categoryEntries, key = { it.path }) { entry ->
                                        Surface(color = NfcPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { if (selectedForDeletion.isNotEmpty()) selectedForDeletion = if (entry.path in selectedForDeletion) selectedForDeletion - entry.path else selectedForDeletion + entry.path else prepareMedia(entry) }) {
                                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                if (isVideo(entry.path)) Text("▶", color = NfcBlue, fontSize = 25.sp) else Text("▤", color = NfcBlue, fontSize = 25.sp)
                                                Spacer(Modifier.width(12.dp))
                                                Column(Modifier.weight(1f)) { Text(entry.path.substringAfterLast('/'), color = Color.White, fontWeight = FontWeight.SemiBold); Text(entry.size.toString() + " Byte", color = Color(0xFF9EADBC), fontSize = 11.sp) }
                                                Checkbox(checked = entry.path in selectedForDeletion, onCheckedChange = { checked -> selectedForDeletion = if (checked) selectedForDeletion + entry.path else selectedForDeletion - entry.path })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (selectedCategory == null) Spacer(Modifier.weight(1f))
                        if (selectedCategory == null) { Button({ exportContainerEntries(openedEntries.filter { !it.directory }.map { it.path }.toSet()) }, enabled = !busy && destinationTree != null && openedEntries.any { !it.directory }, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Alle Dateien herauskopieren") } }
                        OutlinedButton({ closeOpenedContainer() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Tresor schließen") }
                    }
                }
                if (showDeleteConfirm) {
                    AlertDialog(
                        onDismissRequest = { showDeleteConfirm = false; pendingDeletePaths = emptySet() },
                        title = { Text("Dateien endgültig aus dem Tresor löschen?") },
                        text = { Text("${pendingDeletePaths.size} Datei(en) werden aus dem passwortgeschützten Container entfernt. Die Änderung wird erst übernommen, wenn der neue Container vollständig geprüft wurde.") },
                        confirmButton = { TextButton(enabled = !busy, onClick = { showDeleteConfirm = false; deleteContainerEntries(pendingDeletePaths) }) { Text("Endgültig löschen") } },
                        dismissButton = { TextButton(onClick = { showDeleteConfirm = false; pendingDeletePaths = emptySet() }) { Text("Abbrechen") } },
                        containerColor = NfcPanel, titleContentColor = Color.White, textContentColor = Color.White
                    )
                }
                if (showUnlockDialog) {
                    AlertDialog(
                        onDismissRequest = { showUnlockDialog = false; pendingOpenContainer = null; password = "" },
                        title = { Text("Tresor entsperren") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Gib das Passwort für den ausgewählten Container ein.")
                                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Container-Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                            }
                        },
                        confirmButton = {
                            TextButton(enabled = password.isNotEmpty() && !busy, onClick = {
                                val target = pendingOpenContainer
                                showUnlockDialog = false
                                if (target != null) requestContainerBiometric(target, password.toCharArray())
                            }) { Text("Entsperren") }
                        },
                        dismissButton = { TextButton(onClick = { showUnlockDialog = false; pendingOpenContainer = null; password = "" }) { Text("Abbrechen") } },
                        containerColor = NfcPanel, titleContentColor = Color.White, textContentColor = Color.White
                    )
                }
                if (showCreateDialog) { AlertDialog(onDismissRequest = { showCreateDialog = false }, title = { Text("Neuen Tresor erstellen") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(containerName, { containerName = it.take(100) }, label = { Text("Name des Tresors") }, singleLine = true); OutlinedTextField(password, { password = it }, label = { Text("Container-Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation()); Button({ sourcePicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Dateien auswählen: " + selectedSources.size) }; OutlinedButton({ folderPicker.launch(null) }, modifier = Modifier.fillMaxWidth()) { Text(if (destinationTree == null) "Speicherort auswählen" else "Speicherort ändern") } } }, confirmButton = { TextButton(onClick = { showCreateDialog = false; createContainer() }, enabled = selectedSources.isNotEmpty() && destinationTree != null && password.length >= 8) { Text("Erstellen") } }, dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Abbrechen") } }, containerColor = NfcPanel, titleContentColor = Color.White, textContentColor = Color.White) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = NfcBlue, trackColor = NfcPanel)
                if (!mediaFullscreen) {
                    Text(status, color = Color(0xFF9FB2C4), style = MaterialTheme.typography.bodySmall)
                    TextButton({ finish() }, modifier = Modifier.align(Alignment.End)) { Text("Schließen") }
                }
            }
        }
        if (pendingRemoveContainer != null) {
            val target = pendingRemoveContainer!!
            AlertDialog(onDismissRequest = { pendingRemoveContainer = null }, title = { Text("Tresor aushängen?") }, text = { Text("Der Tresor wird nur aus deiner NEBULA-Liste entfernt. Die Containerdatei am Speicherort bleibt unverändert.") }, confirmButton = { TextButton(onClick = { unmountContainer(target); pendingRemoveContainer = null }) { Text("Aushängen") } }, dismissButton = { TextButton(onClick = { pendingRemoveContainer = null }) { Text("Abbrechen") } }, containerColor = NfcPanel, titleContentColor = Color.White, textContentColor = Color.White)
        }
        if (muteConfirmStep > 0) {
            val prompts = listOf("", "Möchtest du den Ton wirklich einschalten?", "Bist du dir sicher? Auto-Mute ist bewusst voreingestellt.", "Letzte Bestätigung: Ton jetzt ausdrücklich aktivieren?")
            AlertDialog(
                onDismissRequest = { muteConfirmStep = 0 },
                title = { Text("NEBULA · Auto-Mute") },
                text = { Text(prompts[muteConfirmStep]) },
                confirmButton = { TextButton(onClick = { if (muteConfirmStep >= 3) { player?.volume = 1f; muteConfirmStep = 0 } else muteConfirmStep++ }) { Text(if (muteConfirmStep >= 3) "Ton einschalten" else "Ja, weiter") } },
                dismissButton = { TextButton(onClick = { muteConfirmStep = 0 }) { Text("Stumm lassen") } },
                containerColor = NfcPanel, titleContentColor = Color.White, textContentColor = Color.White
            )
        }
        if (showBiometricOffer) {
            AlertDialog(
                onDismissRequest = { showBiometricOffer = false; pendingBiometricContainer = null },
                title = { Text("Fingerabdruck für diesen Container?") },
                text = { Text("Möchtest du diesen Container künftig zusätzlich mit deinem Fingerabdruck schützen? Das Container-Passwort bleibt weiterhin erforderlich.") },
                confirmButton = { TextButton(onClick = {
                    val target = pendingBiometricContainer
                    showBiometricOffer = false
                    if (target != null) {
                        if (BiometricManager.from(this@VaultAccessActivity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS) enrollContainerBiometric(target)
                        else status = "Auf diesem Gerät ist kein verwendbarer Fingerabdruck eingerichtet. Bitte zuerst die Android-Fingerabdrucksperre einrichten."
                    }
                }) { Text("Ja, aktivieren") } },
                dismissButton = { TextButton(onClick = {
                    pendingBiometricContainer?.let { uri ->
                        val dismissed = dismissedBiometricOffers().toMutableSet()
                        dismissed.add(uri.toString())
                        getSharedPreferences("nebula_nfc_biometrics", MODE_PRIVATE).edit().putStringSet("dismissed_offers", dismissed).apply()
                    }
                    showBiometricOffer = false
                    pendingBiometricContainer = null
                }) { Text("Vorerst nicht") } },
                containerColor = NfcPanel, titleContentColor = Color.White, textContentColor = Color.White
            )
        }
    }

    private fun isImage(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
    private fun isVideo(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in setOf("mp4", "m4v", "mkv", "webm", "mov", "3gp")

    @Composable
    private fun VaultImageThumbnail(entry: EntryRow) {
        val bitmap by produceState<android.graphics.Bitmap?>(null, entry.path, openedContainer, password) {
            value = withContext(Dispatchers.IO) {
                thumbnailLoadSemaphore.withPermit {
                    val source = openedContainer
                    if (source == null) null else runCatching {
                        val temp = File(cacheDir, "vault-thumb-${entry.path.hashCode()}-${System.nanoTime()}.tmp")
                        val secret = password.toCharArray()
                        try {
                            FileChannel.open(source.toPath(), StandardOpenOption.READ).use { channel ->
                                NfcContainer.open(channel, secret).use { reader ->
                                    temp.outputStream().use { output -> reader.extract(entry.path, output) }
                                }
                            }
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(temp.absolutePath, bounds)
                            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null
                            else {
                                val sample = maxOf(1, kotlin.math.ceil(maxOf(bounds.outWidth, bounds.outHeight) / 160.0).toInt())
                                BitmapFactory.decodeFile(
                                    temp.absolutePath,
                                    BitmapFactory.Options().apply {
                                        inSampleSize = sample
                                        inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                                    }
                                )
                            }
                        } finally {
                            secret.fill(0.toChar())
                            temp.delete()
                        }
                    }.getOrNull()
                }
            }
        }
        Surface(Modifier.size(58.dp), color = Color(0xFF0B1725), shape = RoundedCornerShape(10.dp)) {
            if (bitmap != null) Image(bitmap!!.asImageBitmap(), contentDescription = entry.path, modifier = Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("▧", color = NfcBlue, fontSize = 25.sp) }
        }
    }
    @Composable
    private fun VaultCategoryTile(icon: String, title: String, count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
        Surface(modifier.height(190.dp).clickable(onClick = onClick), color = Color(0xFF0B1725), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(icon, color = Color(0xFF79CFFF), fontSize = 42.sp)
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(count.toString(), color = Color(0xFF9EADBC), fontSize = 13.sp)
            }
        }
    }

    @Composable
    private fun VaultQuickAction(
        icon: String,
        label: String,
        modifier: Modifier = Modifier,
        enabled: Boolean = true,
        onClick: () -> Unit
    ) {
        Surface(
            modifier = modifier.height(62.dp).clickable(enabled = enabled, onClick = onClick),
            color = Color(0xFF0B1522),
            shape = RoundedCornerShape(14.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1A4B70))
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(icon, color = if (enabled) NfcBlue else Color.Gray, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(label, color = if (enabled) Color(0xFFDCE8F3) else Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }

    @Composable
    private fun VaultActionTile(icon: String, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
        Surface(modifier.height(94.dp).clickable(onClick = onClick), color = Color(0xFF101F30), shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1A4B70))) {
            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.Center) {
                Text(icon, color = NfcBlue, fontSize = 22.sp)
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(subtitle, color = Color(0xFF9EADBC), fontSize = 10.sp)
            }
        }
    }

    private fun biometricPrompt(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) != BiometricManager.BIOMETRIC_SUCCESS) {
            onFailure("Auf diesem Gerät ist kein starker Fingerabdruck verfügbar.")
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onSuccess() }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onFailure(errString.toString()) }
                override fun onAuthenticationFailed() { status = "Fingerabdruck nicht erkannt. Bitte erneut versuchen." }
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Abbrechen")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(info)
    }

    private fun containerBiometricIds(): MutableSet<String> =
        getSharedPreferences("nebula_nfc_biometrics", MODE_PRIVATE)
            .getStringSet("enabled_containers", emptySet())?.toMutableSet() ?: mutableSetOf()

    private fun dismissedBiometricOffers(): Set<String> =
        getSharedPreferences("nebula_nfc_biometrics", MODE_PRIVATE)
            .getStringSet("dismissed_offers", emptySet()).orEmpty()

    private fun enrollContainerBiometric(uri: Uri) {
        biometricPrompt(
            "NEBULA – Container schützen",
            "Fingerabdruck bestätigen, um den Schutz für diesen Container zu aktivieren",
            onSuccess = {
                val ids = containerBiometricIds()
                ids.add(uri.toString())
                getSharedPreferences("nebula_nfc_biometrics", MODE_PRIVATE).edit()
                    .putStringSet("enabled_containers", ids).apply()
                pendingBiometricContainer = null
                status = "Fingerabdruckschutz für diesen Container aktiviert."
            },
            onFailure = { message ->
                pendingBiometricContainer = null
                status = "Fingerabdruckschutz nicht aktiviert: $message"
            }
        )
    }

    private fun onSourcesPickedForContainerAdd(sources: List<Uri>) {
        if (sources.isEmpty()) return
        selectedSources = emptyList()
        addFilesToContainer(sources)
    }

    private fun checkStorageAccess() {
        val tree = destinationTree
        if (tree == null) {
            status = "Bitte zuerst den Vault-Speicherordner auswählen."
            folderPicker.launch(null)
            return
        }
        val permission = contentResolver.persistedUriPermissions.firstOrNull {
            it.uri == tree && it.isReadPermission && it.isWritePermission
        }
        if (permission == null) {
            destinationTree = null
            getSharedPreferences("nebula_nfc", MODE_PRIVATE).edit().remove("storage_tree_uri").apply()
            status = "Die dauerhafte Ordnerfreigabe fehlt. Bitte den Vault-Speicher erneut verbinden."
            folderPicker.launch(null)
            return
        }
        refreshContainerList()
        status = "Vault-Speicher verbunden. Erstellen, Öffnen und Wiederherstellen verwenden diesen Ordner."
    }

    private fun requestContainerBiometric(uri: Uri, secret: CharArray) {
        if (uri.toString() !in containerBiometricIds()) {
            openContainer(uri, secret)
            return
        }
        biometricPrompt(
            "NEBULA – Container entsperren",
            "Zweite Sicherheitsstufe: Fingerabdruck bestätigen",
            onSuccess = { openContainer(uri, secret) },
            onFailure = { message -> secret.fill('\u0000'); status = "Container bleibt gesperrt: $message" }
        )
    }

    private fun createContainer() {
        val target = destinationTree ?: return
        val secret = password.toCharArray()
        val sources = selectedSources.toList()
        val name = containerName.trim().let { if (it.endsWith(".NFC", true)) it else "$it.NFC" }
        busy = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    require(secret.size >= 8) { "Das Passwort muss mindestens 8 Zeichen haben." }
                    require(name.matches(Regex("[A-Za-z0-9._ -]{1,96}\\.NFC", RegexOption.IGNORE_CASE))) { "Bitte einen einfachen Dateinamen ohne Sonderzeichen verwenden." }
                    val entries = sources.map { uri ->
                        val display = displayName(uri).replace('/', '_').replace('\\', '_')
                        require(display.isNotBlank()) { "Eine ausgewählte Datei hat keinen gültigen Namen." }
                        NfcContainer.SourceEntry(display, false, querySize(uri)) { contentResolver.openInputStream(uri) ?: error("Quelldatei kann nicht gelesen werden.") }
                    }
                    require(entries.map { it.path.lowercase() }.distinct().size == entries.size) { "Mehrere ausgewählte Dateien haben denselben Namen." }
                    val temp = File(cacheDir, "nfc-create-${System.nanoTime()}.tmp")
                    try {
                        NfcContainerFileStore.createOrReplace(temp.toPath(), secret, entries)
                        val sourceFingerprint = containerFingerprint(temp)
                        val saved = NfcSafContainerStore.createOrReplace(contentResolver, treeDocumentUri(target), null, name, temp.toPath(), secret, cacheDir.toPath())
                        NebulaDiagnosticLogger.write(this@VaultAccessActivity, "VAULT_NFC_CREATE", "Container gespeichert: name=$name; bytes=${temp.length()}; $sourceFingerprint")
                        saved
                    } finally { temp.delete() }
                }
                status = "Container erfolgreich erstellt: ${displayName(result)}"
                val hidden = getSharedPreferences("nebula_nfc", MODE_PRIVATE).getStringSet("hidden_containers", emptySet())?.toMutableSet() ?: mutableSetOf()
                hidden.remove(result.toString())
                getSharedPreferences("nebula_nfc", MODE_PRIVATE).edit().putStringSet("hidden_containers", hidden).apply()
                selectedSources = emptyList()
                pendingBiometricContainer = result
                showBiometricOffer = true
                withContext(Dispatchers.Main) { refreshContainerList() }
            } catch (failure: Throwable) {
                status = "Erstellung fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally { secret.fill('\u0000'); busy = false }
        }
    }

    private fun addFilesToContainer(newUris: List<Uri>) {
        val source = openedContainer ?: return
        val documentUri = openedContainerUri ?: return
        val category = selectedCategory ?: return
        val secret = password.toCharArray()
        busy = true
        lifecycleScope.launch {
            val staged = mutableListOf<File>()
            try {
                val newTemp = withContext(Dispatchers.IO) {
                    val existing = FileChannel.open(source.toPath(), StandardOpenOption.READ).use { channel ->
                        NfcContainer.open(channel, secret).use { reader ->
                            reader.entries.map { entry ->
                                val temp = File(cacheDir, "vault-rebuild-${System.nanoTime()}-${entry.path.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")}")
                                if (!entry.directory) FileChannel.open(source.toPath(), StandardOpenOption.READ).use { ch ->
                                    NfcContainer.open(ch, secret).use { reader -> temp.outputStream().use { output -> reader.extract(entry.path, output) } }
                                }
                                staged.add(temp)
                                NfcContainer.SourceEntry(entry.path, entry.directory, entry.size, if (entry.directory) null else ({ temp.inputStream() }))
                            }
                        }
                    }
                    val additions = newUris.map { uri ->
                        val name = displayName(uri).replace('/', '_').replace('\\', '_')
                        val path = name
                        val matchesCategory = when (category) {
                            "Bilder" -> isImage(path)
                            "Videos" -> isVideo(path)
                            else -> !isImage(path) && !isVideo(path)
                        }
                        require(matchesCategory) { "Die Datei passt nicht in die Rubrik $category: $name" }
                        require(existing.none { it.path.equals(path, true) }) { "Eine Datei mit diesem Namen existiert bereits: $path" }
                        val size = querySize(uri)
                        NfcContainer.SourceEntry(path, false, size) { contentResolver.openInputStream(uri) ?: error("Quelldatei kann nicht gelesen werden.") }
                    }
                    val combined = existing + additions
                    require(combined.map { it.path.lowercase() }.distinct().size == combined.size) { "Doppelte Dateinamen im Tresor." }
                    val rebuilt = File(cacheDir, "vault-rebuilt-${System.nanoTime()}.nfc")
                    NfcContainerFileStore.createOrReplace(rebuilt.toPath(), secret, combined)
                    rebuilt
                }
                val result = withContext(Dispatchers.IO) {
                    NfcSafContainerStore.createOrReplace(contentResolver, treeDocumentUri(requireNotNull(destinationTree)), documentUri, displayName(documentUri), newTemp.toPath(), secret, cacheDir.toPath())
                }
                val refreshed = File(cacheDir, "nfc-open-${System.nanoTime()}.tmp")
                contentResolver.openInputStream(result)?.use { input -> refreshed.outputStream().use { input.copyTo(it) } } ?: error("Aktualisierter Tresor kann nicht erneut gelesen werden.")
                openedContainer?.delete()
                migrateContainerBiometric(documentUri, result)
                openedContainer = refreshed
                openedContainerUri = result
                openedEntries = withContext(Dispatchers.IO) { FileChannel.open(refreshed.toPath(), StandardOpenOption.READ).use { NfcContainer.open(it, secret).use { r -> r.entries.map { EntryRow(it.path, it.directory, it.size) } } } }
                status = "${newUris.size} Datei(en) wurden sicher in den Bereich ${category} übernommen."
            } catch (failure: Throwable) {
                status = "Hinzufügen fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally { staged.forEach { it.delete() }; secret.fill(0.toChar()); busy = false }
        }
    }

    private fun deleteContainerEntries(paths: Set<String>) {
        val source = openedContainer ?: return
        val documentUri = openedContainerUri ?: return
        if (paths.isEmpty()) return
        val secret = password.toCharArray()
        busy = true
        lifecycleScope.launch {
            val staged = mutableListOf<File>()
            try {
                val rebuilt = withContext(Dispatchers.IO) {
                    val remaining = FileChannel.open(source.toPath(), StandardOpenOption.READ).use { channel ->
                        NfcContainer.open(channel, secret).use { reader ->
                            reader.entries.filterNot { it.path in paths }.map { entry ->
                                val temp = File(cacheDir, "vault-retain-${System.nanoTime()}-${entry.path.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")}")
                                if (!entry.directory) FileChannel.open(source.toPath(), StandardOpenOption.READ).use { ch -> NfcContainer.open(ch, secret).use { reader -> temp.outputStream().use { output -> reader.extract(entry.path, output) } } }
                                staged.add(temp)
                                NfcContainer.SourceEntry(entry.path, entry.directory, entry.size, if (entry.directory) null else ({ temp.inputStream() }))
                            }
                        }
                    }
                    val output = File(cacheDir, "vault-delete-${System.nanoTime()}.nfc")
                    NfcContainerFileStore.createOrReplace(output.toPath(), secret, remaining)
                    output
                }
                val replaced = withContext(Dispatchers.IO) { NfcSafContainerStore.createOrReplace(contentResolver, treeDocumentUri(requireNotNull(destinationTree)), documentUri, displayName(documentUri), rebuilt.toPath(), secret, cacheDir.toPath()) }
                val refreshed = File(cacheDir, "nfc-open-${System.nanoTime()}.tmp")
                contentResolver.openInputStream(replaced)?.use { input -> refreshed.outputStream().use { input.copyTo(it) } } ?: error("Aktualisierter Tresor kann nicht gelesen werden.")
                openedContainer?.delete()
                migrateContainerBiometric(documentUri, replaced)
                openedContainer = refreshed
                openedContainerUri = replaced
                openedEntries = withContext(Dispatchers.IO) { FileChannel.open(refreshed.toPath(), StandardOpenOption.READ).use { NfcContainer.open(it, secret).use { r -> r.entries.map { EntryRow(it.path, it.directory, it.size) } } } }
                selectedForDeletion = emptySet()
                status = "${paths.size} Datei(en) wurden sicher aus dem Tresor gelöscht."
            } catch (failure: Throwable) {
                status = "Löschen fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally { staged.forEach { it.delete() }; secret.fill(0.toChar()); busy = false }
        }
    }

    private fun prepareMedia(entry: EntryRow) {
        val source = openedContainer ?: return
        val secret = password.toCharArray()
        busy = true
        lifecycleScope.launch {
            try {
                val temp = withContext(Dispatchers.IO) {
                    val output = File(cacheDir, "vault-preview-${System.nanoTime()}-${entry.path.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")}")
                    try {
                        FileChannel.open(source.toPath(), StandardOpenOption.READ).use { channel ->
                            NfcContainer.open(channel, secret).use { reader -> output.outputStream().use { stream -> reader.extract(entry.path, stream) } }
                        }
                        output
                    } catch (failure: Throwable) { output.delete(); throw failure }
                }
                closeMediaViewer()
                mediaTemp = temp
                selectedMedia = entry
                if (isVideo(entry.path)) {
                    player = ExoPlayer.Builder(this@VaultAccessActivity).build().apply {
                        volume = 0f
                        setMediaItem(MediaItem.fromUri(Uri.fromFile(temp)))
                        prepare()
                        playWhenReady = false
                    }
                }
            } catch (failure: Throwable) { status = "Medien-Datei kann nicht geöffnet werden: ${failure.message}" }
            finally { secret.fill('\u0000'); busy = false }
        }
    }

    private fun migrateContainerBiometric(oldUri: Uri, newUri: Uri) {
        val ids = containerBiometricIds()
        if (ids.remove(oldUri.toString())) {
            ids.add(newUri.toString())
            getSharedPreferences("nebula_nfc_biometrics", MODE_PRIVATE).edit().putStringSet("enabled_containers", ids).apply()
        }
    }

    private fun showAdjacentImage(direction: Int) {
        val images = openedEntries.filter { !it.directory && isImage(it.path) }
        val current = selectedMedia ?: return
        val index = images.indexOfFirst { it.path == current.path }
        val next = images.getOrNull(index + direction) ?: return
        prepareMedia(next)
    }

    private fun closeMediaViewer() {
        player?.release()
        player = null
        mediaTemp?.delete()
        mediaTemp = null
        selectedMedia = null
        muteConfirmStep = 0
    }

    private fun closeOpenedContainer() {
        closeMediaViewer()
        selectedCategory = null
        openedContainer?.delete()
        openedContainer = null
        openedContainerUri = null
        openedEntries = emptyList()
        selectedForDeletion = emptySet()
        password = ""
        status = "Tresor geschlossen. Der entschlüsselte Schlüssel und die temporäre Datei wurden freigegeben."
    }

    private fun unmountContainer(uri: Uri) {
        val prefs = getSharedPreferences("nebula_nfc", MODE_PRIVATE)
        val hidden = prefs.getStringSet("hidden_containers", emptySet())?.toMutableSet() ?: mutableSetOf()
        hidden.add(uri.toString())
        prefs.edit().putStringSet("hidden_containers", hidden).apply()
        val biometricIds = containerBiometricIds()
        biometricIds.remove(uri.toString())
        getSharedPreferences("nebula_nfc_biometrics", MODE_PRIVATE).edit().putStringSet("enabled_containers", biometricIds).apply()
        refreshContainerList()
        status = "Tresor aus der Liste ausgeblendet. Die Originaldatei bleibt im verbundenen Speicherordner."
    }

    private fun restoreHiddenContainers() {
        val prefs = getSharedPreferences("nebula_nfc", MODE_PRIVATE)
        val hidden = prefs.getStringSet("hidden_containers", emptySet()).orEmpty()
        if (hidden.isEmpty()) {
            status = "Es sind keine ausgeblendeten Tresore vorhanden."
            refreshContainerList()
            return
        }
        prefs.edit().remove("hidden_containers").apply()
        refreshContainerList()
        status = "Ausgeblendete Tresore werden wieder in der Liste angezeigt. Die Originaldateien bleiben unverändert."
    }

    private fun restoreStorageFolder() {
        val prefs = getSharedPreferences("nebula_nfc", MODE_PRIVATE)
        val saved = prefs.getString("storage_tree_uri", null) ?: return
        val uri = runCatching { Uri.parse(saved) }.getOrNull() ?: return
        val permission = contentResolver.persistedUriPermissions.firstOrNull { it.uri == uri && it.isReadPermission && it.isWritePermission }
        if (permission != null) {
            destinationTree = uri
            refreshContainerList()
        } else {
            prefs.edit().remove("storage_tree_uri").apply()
            status = "Die Android-Ordnerfreigabe ist nicht mehr gültig. Bitte Speicherordner einmal neu auswählen."
        }
    }

    override fun onResume() {
        super.onResume()
        // Keine automatische SAF-Prüfung beim Zurückkehren in die Activity.
        // Der Benutzer startet die Speicherprüfung bewusst über den sichtbaren Button.
    }

    private fun refreshContainerList() {
        val tree = destinationTree
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching {
                val prefs = getSharedPreferences("nebula_nfc", MODE_PRIVATE)
                val hidden = prefs.getStringSet("hidden_containers", emptySet()).orEmpty()
                val rows = linkedMapOf<String, ContainerRow>()
                if (tree != null) {
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                    contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                        while (cursor.moveToNext()) {
                            val name = cursor.getString(nameCol) ?: continue
                            if (!name.endsWith(".NFC", true)) continue
                            val id = cursor.getString(idCol) ?: continue
                            val doc = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                            if (doc.toString() !in hidden) rows[doc.toString()] = ContainerRow(doc, name, if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L)
                        }
                    }
                }
                val selected = prefs.getStringSet("external_container_uris", emptySet())?.toSet().orEmpty()
                selected.forEach { raw ->
                    val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return@forEach
                    if (raw in hidden) return@forEach
                    runCatching {
                        val name = displayName(uri)
                        if (name.endsWith(".NFC", true)) rows[raw] = ContainerRow(uri, name, querySize(uri))
                    }
                }
                rows.values.sortedBy { it.name.lowercase() }
            } }
            result.onSuccess { savedContainers = it }.onFailure { status = "Containerliste kann nicht gelesen werden: ${it.message}" }
        }
    }

    private fun openContainer(uri: Uri, secret: CharArray) {
        busy = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val temp = File(cacheDir, "nfc-open-${System.nanoTime()}.tmp")
                    val selectedName = displayName(uri)
                    contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { output -> input.copyTo(output) } } ?: error("Container kann nicht gelesen werden.")
                    val fingerprint = containerFingerprint(temp)
                    NebulaDiagnosticLogger.write(this@VaultAccessActivity, "VAULT_NFC_OPEN", "Datei in Cache kopiert: name=$selectedName; bytes=${temp.length()}; $fingerprint")
                    try {
                        FileChannel.open(temp.toPath(), StandardOpenOption.READ).use { channel ->
                            NfcContainer.open(channel, secret).use { reader ->
                                NebulaDiagnosticLogger.write(this@VaultAccessActivity, "VAULT_NFC_OPEN", "Manifest authentifiziert: name=$selectedName; entries=${reader.entries.size}")
                                reader.entries.map { EntryRow(it.path, it.directory, it.size) }
                            }
                        }
                    } catch (failure: Throwable) {
                        NebulaDiagnosticLogger.write(this@VaultAccessActivity, "VAULT_NFC_OPEN", "Container-Authentifizierung fehlgeschlagen: name=$selectedName; $fingerprint", "ERROR", failure)
                        temp.delete()
                        throw failure
                    }
                    temp
                }
                openedContainer?.delete()
                openedContainer = result
                openedContainerUri = uri
                openedContainerName = displayName(uri)
                openedEntries = withContext(Dispatchers.IO) {
                    FileChannel.open(result.toPath(), StandardOpenOption.READ).use { channel ->
                        NfcContainer.open(channel, secret).use { reader -> reader.entries.map { EntryRow(it.path, it.directory, it.size) } }
                    }
                }
                openedContainerName = displayName(uri)
                selectedCategory = null
                status = "Container geöffnet und Inhaltsverzeichnis authentifiziert."
                if (uri.toString() !in containerBiometricIds() && uri.toString() !in dismissedBiometricOffers()) {
                    pendingBiometricContainer = uri
                    showBiometricOffer = true
                }
            } catch (failure: Throwable) {
                status = "Öffnen fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally { secret.fill('\u0000'); busy = false }
        }
    }

    /** Kopiert ausgewählte Dateien heraus; der ursprüngliche Container bleibt unverändert. */
    private fun exportContainerEntries(paths: Set<String>) {
        val source = openedContainer ?: return
        val target = destinationTree ?: run { status = "Bitte zuerst den Zielordner über „Ordner“ auswählen."; return }
        if (paths.isEmpty()) return
        val secret = password.toCharArray()
        busy = true
        lifecycleScope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    var copied = 0
                    FileChannel.open(source.toPath(), StandardOpenOption.READ).use { channel ->
                        NfcContainer.open(channel, secret).use { reader ->
                            val entries = reader.entries.filter { !it.directory && it.path in paths }
                            require(entries.size == paths.size) { "Mindestens eine ausgewählte Datei wurde nicht gefunden." }
                            val parent = treeDocumentUri(target)
                            val names = mutableSetOf<String>()
                            val children = DocumentsContract.buildChildDocumentsUriUsingTree(target, DocumentsContract.getTreeDocumentId(target))
                            contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
                                while (cursor.moveToNext()) cursor.getString(0)?.let(names::add)
                            }
                            entries.forEach { entry ->
                                val name = entry.path.substringAfterLast("/")
                                require(name.isNotBlank() && name != "." && name != ".." && !entry.path.contains("/")) { "Unterordnerpfade werden beim Export derzeit nicht unterstützt: ${entry.path}" }
                                val dot = name.lastIndexOf(".")
                                val base = if (dot > 0) name.substring(0, dot) else name
                                val ext = if (dot > 0) name.substring(dot) else ""
                                var outputName = name
                                var suffix = 1
                                while (outputName in names) { outputName = "$base (Kopie $suffix)$ext"; suffix++ }
                                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.removePrefix(".").lowercase()) ?: "application/octet-stream"
                                val doc = DocumentsContract.createDocument(contentResolver, parent, mime, outputName) ?: error("Zieldatei konnte nicht angelegt werden: $outputName")
                                try {
                                    contentResolver.openOutputStream(doc, "w")?.use { reader.extract(entry.path, it) } ?: error("Zieldatei kann nicht beschrieben werden: $outputName")
                                } catch (failure: Throwable) { runCatching { DocumentsContract.deleteDocument(contentResolver, doc) }; throw failure }
                                names.add(outputName)
                                copied++
                            }
                        }
                    }
                    copied
                }
                status = "$count Datei(en) wurden kopiert. Der ursprüngliche Tresor ist unverändert."
                selectedForDeletion = emptySet()
            } catch (failure: Throwable) { status = "Export fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}" }
            finally { secret.fill(0.toChar()); busy = false }
        }
    }

    private fun extractContainer() {
        val source = openedContainer ?: return
        val target = destinationTree ?: return
        val secret = password.toCharArray()
        busy = true
        lifecycleScope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    var extracted = 0
                    FileChannel.open(source.toPath(), StandardOpenOption.READ).use { channel ->
                        NfcContainer.open(channel, secret).use { reader ->
                            reader.entries.filterNot { it.directory }.forEach { entry ->
                                val segments = entry.path.split('/')
                                require(segments.size == 1) { "Unterordner werden im nächsten Ausbauschritt unterstützt. Bitte zunächst Dateien ohne Unterordner testen." }
                                val document = DocumentsContract.createDocument(contentResolver, treeDocumentUri(target), "application/octet-stream", segments.last())
                                    ?: error("Zieldatei konnte nicht angelegt werden: ${entry.path}")
                                try {
                                    contentResolver.openOutputStream(document, "w")?.use { output -> reader.extract(entry.path, output) }
                                        ?: error("Zieldatei kann nicht beschrieben werden.")
                                    extracted++
                                } catch (failure: Throwable) {
                                    runCatching { DocumentsContract.deleteDocument(contentResolver, document) }
                                    throw failure
                                }
                            }
                        }
                    }
                    extracted
                }
                status = "$count Datei(en) erfolgreich wiederhergestellt."
            } catch (failure: Throwable) {
                status = "Wiederherstellung fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally { secret.fill('\u0000'); busy = false }
        }
    }

    /**
     * Fingerprint only the immutable header and encrypted manifest, not file contents.
     * This lets diagnostics compare the cryptographic input before and after SAF storage
     * without recording passwords, keys, plaintext, or reading multi-gigabyte payloads.
     */
    private fun containerFingerprint(file: File): String {
        return runCatching {
            RandomAccessFile(file, "r").use { input ->
                require(input.length() >= 88L) { "Container ist zu kurz für Header und Footer." }
                val header = ByteArray(56).also(input::readFully)
                input.seek(input.length() - 32L)
                val footer = ByteArray(32).also(input::readFully)
                val footerBuffer = ByteBuffer.wrap(footer).order(ByteOrder.BIG_ENDIAN)
                footerBuffer.position(8)
                val manifestOffset = footerBuffer.long
                val manifestLength = footerBuffer.long
                val declaredLength = footerBuffer.long
                require(declaredLength == input.length() && manifestLength in 1L..(32L * 1024L * 1024L))
                require(manifestOffset >= 56L && manifestOffset + manifestLength == input.length() - 32L)
                val manifest = ByteArray(manifestLength.toInt())
                input.seek(manifestOffset)
                input.readFully(manifest)
                val digest = MessageDigest.getInstance("SHA-256")
                digest.update(header)
                digest.update(manifest)
                val shortHash = digest.digest().take(8).joinToString("") { "%02x".format(it) }
                "bytes=${input.length()}; headerManifestSha256=$shortHash"
            }
        }.getOrElse { "fingerprint=unavailable(${it.javaClass.simpleName})" }
    }

    private fun treeDocumentUri(treeUri: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(
        treeUri, DocumentsContract.getTreeDocumentId(treeUri)
    )

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0) ?: "Datei"
        }
        return uri.lastPathSegment?.substringAfterLast(':') ?: "Datei"
    }

    private fun querySize(uri: Uri): Long {
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getLong(0)
        }
        throw IllegalArgumentException("Dateigröße der Quelldatei ist nicht verfügbar.")
    }

    override fun onDestroy() {
        player?.release()
        mediaTemp?.delete()
        openedContainer?.delete()
        super.onDestroy()
    }
}
