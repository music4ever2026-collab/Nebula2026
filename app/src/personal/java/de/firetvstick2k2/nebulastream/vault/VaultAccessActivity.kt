package de.firetvstick2k2.nebulastream.vault

import android.net.Uri
import androidx.compose.ui.res.stringResource
import de.firetvstick2k2.nebulastream.R
import de.firetvstick2k2.nebulastream.VideoScreenWakePolicy
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.media.AudioManager
import android.provider.OpenableColumns
import android.provider.DocumentsContract
import java.security.MessageDigest
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import android.content.res.Configuration
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.core.net.toUri
import coil.compose.AsyncImage
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale

private val PrivateBlack = Color(0xFF05080D)
private val PrivatePanel = Color(0xFF101A27)
private val PrivateBlue = Color(0xFF00A8FF)
private val Categories = listOf("Bilder", "Videos", "Dateien")

class VaultAccessActivity : FragmentActivity() {
    private val privateRoot: File by lazy { File(noBackupFilesDir, "nebula_private_area") }
    private var selectedCategory by mutableStateOf<String?>(null)
    private var entries by mutableStateOf<List<File>>(emptyList())
    private var selectedForExport by mutableStateOf<Set<String>>(emptySet())
    private var counts by mutableStateOf(mapOf("Bilder" to 0, "Videos" to 0, "Dateien" to 0))
    private var status by mutableStateOf("")
    private var busy by mutableStateOf(false)
    private var pendingDelete by mutableStateOf<File?>(null)
    private var previewFile by mutableStateOf<File?>(null)
    private var previewStream by mutableStateOf<PrivateM3uChannel?>(null)
    private var showPrivateM3u by mutableStateOf(false)
    private var privateStreamFailed by mutableStateOf(false)
    private var videoPlayer: ExoPlayer? = null
    private var muteConfirmStep by mutableIntStateOf(0)
    private var requestedVolume by mutableFloatStateOf(1f)
    private var videoVolume by mutableFloatStateOf(0f)
    private var videoPlaying by mutableStateOf(false)
    private var privateVideoKeepsScreen by mutableStateOf(false)
    private var privateActivityVisible by mutableStateOf(false)
    private var videoToolsVisible by mutableStateOf(true)
    private var videoControllerVisible by mutableStateOf(true)
    private var videoFullscreen by mutableStateOf(false)
    private var videoResizeMode by mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    private var imageFullscreen by mutableStateOf(false)
    private var imageScale by mutableFloatStateOf(1f)
    private var imageOffset by mutableStateOf(Offset.Zero)
    private var videoScale by mutableFloatStateOf(1f)
    private var videoOffset by mutableStateOf(Offset.Zero)
    private var previousSystemMusicVolume: Int? = null
    private var showBackupPasswordDialog by mutableStateOf(false)
    private var showRestorePasswordDialog by mutableStateOf(false)
    private var backupPassword by mutableStateOf("")
    private var backupPasswordConfirm by mutableStateOf("")
    private var restorePassword by mutableStateOf("")
    private var pendingBackupPassword: CharArray? = null
    private var pendingRestoreUri: Uri? = null
    private var pendingExportFile: File? = null
    private var pendingExportFiles: List<File> = emptyList()
    private var cbHeaderTapCount by mutableIntStateOf(0)
    private var cbLastHeaderTapAt = 0L
    private var showCbInfo by mutableStateOf(false)
    private var showCbDirectory by mutableStateOf(false)
    private var showScDirectory by mutableStateOf(false)
    private var showVsDirectory by mutableStateOf(false)

    private val backupCreatePicker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val password = pendingBackupPassword
        pendingBackupPassword = null
        if (uri != null && password != null) createEncryptedBackup(uri, password)
        else password?.fill(0.toChar())
    }
    private val backupRestorePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            restorePassword = ""
            showRestorePasswordDialog = true
        }
    }
    private val exportPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val file = pendingExportFile
        pendingExportFile = null
        if (uri != null && file != null) exportVaultFile(uri, file)
    }
    private val exportFolderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val files = pendingExportFiles
        pendingExportFiles = emptyList()
        if (uri != null && files.isNotEmpty()) exportVaultFilesToFolder(uri, files)
    }

    private val importPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) importFiles(uris)
    }

    private fun forceSystemMusicMute() {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        if (previousSystemMusicVolume == null) previousSystemMusicVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
    }

    private fun restoreSystemMusicVolume() {
        val previous = previousSystemMusicVolume ?: return
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, previous, 0)
        previousSystemMusicVolume = null
    }

    private fun privateVideoOpen() = previewStream != null || (previewFile != null && selectedCategory == "Videos")

    private fun closePrivateMedia() {
        previewFile = null
        previewStream = null
        privateStreamFailed = false
        runCatching { videoPlayer?.release() }
        videoPlayer = null
        restoreSystemMusicVolume()
        videoVolume = 0f
        videoPlaying = false
        privateVideoKeepsScreen = false
        videoFullscreen = false
        imageFullscreen = false
        videoToolsVisible = true
        videoControllerVisible = true
        muteConfirmStep = 0
        requestedVolume = 1f
    }

    override fun onStart() {
        super.onStart()
        privateActivityVisible = true
    }

    override fun onStop() {
        privateActivityVisible = false
        // Private streams do not keep playing when the private activity is hidden.
        if (previewStream != null) closePrivateMedia()
        super.onStop()
    }

    override fun onDestroy() {
        privateActivityVisible = false
        privateVideoKeepsScreen = false
        pendingBackupPassword?.fill(0.toChar())
        pendingBackupPassword = null
        restoreSystemMusicVolume()
        videoPlayer?.release()
        videoPlayer = null
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            privateVideoOpen()) {
            muteConfirmStep = 1
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        // Refresh category contents and counts after returning from the Vault Explorer.
        refreshStorage()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!de.firetvstick2k2.nebulastream.BuildConfig.PERSONAL_EDITION) { finish(); return }
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 13)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 13)
        refreshStorage()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = PrivateBlue, background = PrivateBlack, surface = PrivatePanel, onBackground = Color.White, onSurface = Color.White)) {
                PrivateScreen()
            }
        }
    }

    @Composable
    private fun PrivateHeader(isLandscape: Boolean) {
        Column(
            modifier = Modifier.clickable {
                val now = System.currentTimeMillis()
                cbHeaderTapCount = if (now - cbLastHeaderTapAt > 2200L) 1 else cbHeaderTapCount + 1
                cbLastHeaderTapAt = now
                if (cbHeaderTapCount >= 6) {
                    cbHeaderTapCount = 0
                    showCbInfo = true
                }
            },
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 0.dp else 3.dp)
        ) {
            if (!isLandscape) {
                Text(stringResource(R.string.app_name), color = PrivateBlue, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                Text("PRIVATER BEREICH", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Text("DEINE DATEIEN – NUR IN ROCKY MEDIA CENTER", color = Color(0xFF79CFFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            } else Text("Rocky Media Center · PRIVATER BEREICH", color = PrivateBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }

    @Composable
    private fun PrivateScreen() {
        BackHandler(enabled = selectedCategory != null) { selectedCategory = null; entries = emptyList(); refreshStorage() }
        val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        Surface(Modifier.fillMaxSize(), color = PrivateBlack) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .padding(horizontal = if (isLandscape) 12.dp else 18.dp, vertical = if (isLandscape) 4.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 14.dp)
            ) {
                if (selectedCategory == null) {
                    // Reserve space for the close action outside the scrolling content.
                    // Even short landscape windows and enlarged fonts can reach all controls.
                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 12.dp)
                    ) {
                        PrivateHeader(isLandscape)
                        Text("ÜBERSICHT", color = Color(0xFF9EADBC), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { backupPassword = ""; backupPasswordConfirm = ""; showBackupPasswordDialog = true }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Backup erstellen") }
                            OutlinedButton(onClick = { backupRestorePicker.launch(arrayOf("application/octet-stream", "application/zip", "*/*")) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Backup einspielen") }
                        }
                        Categories.forEach { category ->
                            val count = counts[category] ?: 0
                            val icon = when (category) { "Bilder" -> "▧"; "Videos" -> "▶"; else -> "▤" }
                            Surface(
                                color = PrivatePanel, shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth().clickable { entries = emptyList(); selectedCategory = category; refreshEntries(category) }
                            ) {
                                Row(Modifier.padding(horizontal = 18.dp, vertical = 19.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(icon, color = PrivateBlue, fontSize = 27.sp, modifier = Modifier.width(48.dp))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(category, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                        Text(if (count == 1) "1 Element" else "$count Elemente", color = Color(0xFF9EADBC), fontSize = 12.sp)
                                    }
                                    Text("$count", color = PrivateBlue, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        OutlinedButton(onClick = { showPrivateM3u = true }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                            Text(stringResource(R.string.private_m3u_title), color = PrivateBlue)
                        }
                        if (showCbInfo) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showCbDirectory = true },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrivateBlue),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, PrivateBlue),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Text("CB", fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                }
                                OutlinedButton(
                                    onClick = { showScDirectory = true },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF8A65)),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF8A65)),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Text("SC", fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                }
                                OutlinedButton(
                                    onClick = { showVsDirectory = true },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF8C9EFF)),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8C9EFF)),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Text("VS", fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                }
                            }
                        }
                        Text(stringResource(R.string.private_overview_storage_hint), color = Color(0xFF9EADBC), fontSize = 12.sp)
                        if (status.isNotBlank()) Text(status, color = Color(0xFF9EADBC), fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { finish() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.private_overview_close)) }
                } else {
                    PrivateHeader(isLandscape)
                    val category = selectedCategory!!
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selectedCategory = null; entries = emptyList(); refreshStorage() }) { Text("‹ Zur Übersicht", color = PrivateBlue) }
                        Spacer(Modifier.weight(1f))
                        Text("${entries.size} Elemente", color = Color(0xFF9EADBC), fontSize = 12.sp)
                        TextButton(onClick = { selectedForExport = if (selectedForExport.size == entries.size) emptySet() else entries.map { it.absolutePath }.toSet() }, enabled = !busy && entries.isNotEmpty()) {
                            Text(if (selectedForExport.size == entries.size) "Auswahl aufheben" else "Alle markieren", color = PrivateBlue)
                        }
                    }
                    if (!isLandscape) Text(category.uppercase(Locale.ROOT), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    if (selectedForExport.isNotEmpty()) {
                        Button(onClick = {
                            pendingExportFiles = entries.filter { it.absolutePath in selectedForExport }
                            exportFolderPicker.launch(null)
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text("Auswahl exportieren (${selectedForExport.size})")
                        }
                    }
                    if (isLandscape) {
                        TextButton(onClick = {
                            startActivity(android.content.Intent(this@VaultAccessActivity, VaultExplorerActivity::class.java).apply {
                                putExtra("vault_selection_mode", true)
                                putExtra("vault_category", category)
                                putExtra("vault_target_path", File(privateRoot, category).absolutePath)
                            })
                        }, enabled = !busy, modifier = Modifier.align(Alignment.End), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)) {
                            Text(if (busy) "Bitte warten …" else "＋ Dateien hinzufügen", color = PrivateBlue)
                        }
                    } else {
                        Button(onClick = {
                            startActivity(android.content.Intent(this@VaultAccessActivity, VaultExplorerActivity::class.java).apply {
                                putExtra("vault_selection_mode", true)
                                putExtra("vault_category", category)
                                putExtra("vault_target_path", File(privateRoot, category).absolutePath)
                            })
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(if (busy) "Bitte warten …" else "＋ Dateien hinzufügen")
                        }
                    }
                    if (entries.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Noch keine Dateien in diesem Bereich.", color = Color(0xFF9EADBC))
                        }
                    } else {
                        if (category == "Videos") {
                            LazyVerticalGrid(
                                columns = if (isLandscape) GridCells.Adaptive(minSize = 220.dp) else GridCells.Fixed(1),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                gridItems(entries, key = { it.name }) { file ->
                                    PrivateVideoPreviewCard(
                                        file = file,
                                        folder = File(privateRoot, "Videos"),
                                        selected = file.absolutePath in selectedForExport,
                                        busy = busy,
                                        sizeLabel = formatSize(file.length()),
                                        onSelect = { checked ->
                                            selectedForExport = if (checked) selectedForExport + file.absolutePath else selectedForExport - file.absolutePath
                                        },
                                        onOpen = { previewFile = file },
                                        onExport = { pendingExportFile = file; exportPicker.launch(file.name) },
                                        onDelete = { pendingDelete = file }
                                    )
                                }
                            }
                        } else if (isLandscape && category == "Bilder") {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 150.dp),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                gridItems(entries, key = { it.absolutePath }) { file ->
                                    Column(Modifier.fillMaxWidth().clickable { previewFile = file }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        AsyncImage(model = file, contentDescription = file.name, modifier = Modifier.fillMaxWidth().height(104.dp), contentScale = ContentScale.Crop)
                                        Text(file.name, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, fontSize = 12.sp)
                                    }
                                }
                            }
                        } else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(entries, key = { it.absolutePath }) { file ->
                                Surface(color = PrivatePanel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = file.absolutePath in selectedForExport,
                                            onCheckedChange = { checked -> selectedForExport = if (checked) selectedForExport + file.absolutePath else selectedForExport - file.absolutePath },
                                            enabled = !busy
                                        )
                                        if (category == "Bilder") {
                                            AsyncImage(model = file, contentDescription = file.name, modifier = Modifier.size(58.dp).clickable { previewFile = file }, contentScale = ContentScale.Crop)
                                        } else {
                                            Text(if (category == "Videos") "▶" else "▤", color = PrivateBlue, fontSize = 22.sp, modifier = Modifier.width(58.dp).clickable { if (category == "Videos") previewFile = file })
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f).clickable { if (category != "Dateien") previewFile = file }) {
                                            Text(file.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                            Text(formatSize(file.length()), color = Color(0xFF9EADBC), fontSize = 11.sp)
                                        }
                                        TextButton(onClick = { pendingExportFile = file; exportPicker.launch(file.name) }, enabled = !busy) { Text("Export", color = PrivateBlue) }
                                        TextButton(onClick = { pendingDelete = file }) { Text("Löschen", color = Color(0xFFFF8A80)) }
                                    }
                                }
                            }
                        }
                    }
                    if (status.isNotBlank()) Text(status, color = Color(0xFF9EADBC), fontSize = 11.sp)
                }
            }
        }

        if (showCbDirectory) {
            CbRoomDirectoryDialog(
                context = this@VaultAccessActivity,
                activityVisible = privateActivityVisible,
                onDismiss = { showCbDirectory = false }
            )
        }

        if (showScDirectory) {
            ScRoomDirectoryDialog(
                context = this@VaultAccessActivity,
                onDismiss = { showScDirectory = false }
            )
        }

        if (showVsDirectory) {
            VsVideoSearchDialog(
                activityVisible = privateActivityVisible,
                onDismiss = { showVsDirectory = false }
            )
        }

        if (showPrivateM3u) {
            PrivateM3uDialog(
                activity = this@VaultAccessActivity,
                folder = File(noBackupFilesDir, "nebula_private_playlists"),
                onClose = { if (previewStream != null) closePrivateMedia(); showPrivateM3u = false },
                onPlay = { channel ->
                    if (PrivateM3u.validUrl(channel.url)) {
                        closePrivateMedia()
                        previewStream = channel
                    }
                }
            )
        }

        val file = previewFile
        val stream = previewStream
        if (file != null || stream != null) {
            val isVideoPreview = stream != null || selectedCategory == "Videos"
            val mediaIdentity = stream?.url ?: file!!.absolutePath
            val mediaTitle = stream?.title ?: file!!.name
            val isMediaFullscreen = if (isVideoPreview) videoFullscreen else imageFullscreen
            LaunchedEffect(mediaIdentity, isVideoPreview, isLandscape) {
                if (isVideoPreview && isLandscape) videoFullscreen = true
                imageScale = 1f
                imageOffset = Offset.Zero
                videoScale = 1f
                videoOffset = Offset.Zero
                videoToolsVisible = true
            }

            Dialog(
                onDismissRequest = ::closePrivateMedia,
                properties = DialogProperties(usePlatformDefaultWidth = !isMediaFullscreen)
            ) {
                val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
                val keepVideoScreenOn = VideoScreenWakePolicy.visibleVideo(isVideoPreview, privateActivityVisible, privateVideoKeepsScreen)
                DisposableEffect(dialogWindow, keepVideoScreenOn) {
                    val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    // The video lives in a Dialog window, not in the activity's main window.
                    val ownsFlag = dialogWindow != null && keepVideoScreenOn &&
                        (dialogWindow.attributes.flags and flag) == 0
                    if (ownsFlag) dialogWindow?.addFlags(flag)
                    onDispose { if (ownsFlag) dialogWindow?.clearFlags(flag) }
                }
                DisposableEffect(dialogWindow, isMediaFullscreen) {
                    if (dialogWindow != null) {
                        val insetsController = WindowInsetsControllerCompat(dialogWindow, dialogWindow.decorView)
                        WindowCompat.setDecorFitsSystemWindows(dialogWindow, !isMediaFullscreen)
                        if (isMediaFullscreen) {
                            insetsController.systemBarsBehavior =
                                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            insetsController.hide(WindowInsetsCompat.Type.systemBars())
                        } else {
                            insetsController.show(WindowInsetsCompat.Type.systemBars())
                        }
                    }
                    onDispose {
                        if (dialogWindow != null) {
                            WindowInsetsControllerCompat(dialogWindow, dialogWindow.decorView)
                                .show(WindowInsetsCompat.Type.systemBars())
                            WindowCompat.setDecorFitsSystemWindows(dialogWindow, true)
                        }
                    }
                }
                Surface(
                    color = PrivatePanel,
                    shape = if (isMediaFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp),
                    modifier = if (isMediaFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.fillMaxSize().padding(if (isMediaFullscreen) 0.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isMediaFullscreen) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(mediaTitle, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, modifier = Modifier.weight(1f))
                                TextButton(onClick = { if (isVideoPreview) videoFullscreen = true else imageFullscreen = true }) { Text("⛶ Vollbild", color = PrivateBlue) }
                            }
                        } else if (!isVideoPreview) {
                            TextButton(onClick = { imageFullscreen = false }, modifier = Modifier.align(Alignment.End)) { Text("Fenster", color = PrivateBlue) }
                        } else if (stream != null) {
                            TextButton(onClick = { videoFullscreen = false }, modifier = Modifier.align(Alignment.End)) {
                                Text(stringResource(R.string.private_m3u_window), color = PrivateBlue)
                            }
                        }
                        if (selectedCategory == "Bilder" && file != null && stream == null) {
                            val imageFiles = entries.filter { it.isFile && it.extension.lowercase(Locale.ROOT) in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif") }
                            val imageIndex = imageFiles.indexOfFirst { it.absolutePath == file.absolutePath }
                            AsyncImage(
                                model = file,
                                contentDescription = file.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = imageScale
                                        scaleY = imageScale
                                        translationX = imageOffset.x
                                        translationY = imageOffset.y
                                    }
                                    .pointerInput(file.absolutePath) {
                                        var swipeDistance = 0f
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            if (zoom != 1f || imageScale > 1f) {
                                                imageScale = (imageScale * zoom).coerceIn(1f, 5f)
                                                imageOffset = if (imageScale > 1f) {
                                                    val panBoost = 1.8f
                                                    imageOffset + pan * panBoost
                                                } else Offset.Zero
                                            } else {
                                                swipeDistance += pan.x
                                                if (swipeDistance < -100f && imageIndex >= 0 && imageIndex < imageFiles.lastIndex) {
                                                    imageScale = 1f; imageOffset = Offset.Zero
                                                    previewFile = imageFiles[imageIndex + 1]
                                                    swipeDistance = 0f
                                                } else if (swipeDistance > 100f && imageIndex > 0) {
                                                    imageScale = 1f; imageOffset = Offset.Zero
                                                    previewFile = imageFiles[imageIndex - 1]
                                                    swipeDistance = 0f
                                                }
                                            }
                                        }
                                    }
                            )
                        } else if (isVideoPreview) {
                            AndroidView(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                factory = { context ->
                                    PlayerView(context).apply {
                                        val playerView = this
                                        var lastTouchX = 0f
                                        var lastTouchY = 0f
                                        val scaleDetector = ScaleGestureDetector(
                                            context,
                                            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                                                override fun onScale(detector: ScaleGestureDetector): Boolean {
                                                    videoScale = (videoScale * detector.scaleFactor).coerceIn(1f, 4f)
                                                    val maxX = (playerView.width * (videoScale - 1f)) / 2f
                                                    val maxY = (playerView.height * (videoScale - 1f)) / 2f
                                                    videoOffset = Offset(
                                                        videoOffset.x.coerceIn(-maxX, maxX),
                                                        videoOffset.y.coerceIn(-maxY, maxY)
                                                    )
                                                    playerView.videoSurfaceView?.apply {
                                                        scaleX = videoScale
                                                        scaleY = videoScale
                                                        translationX = videoOffset.x
                                                        translationY = videoOffset.y
                                                    }
                                                    return true
                                                }
                                            }
                                        )
                                        setOnTouchListener { view, event ->
                                            scaleDetector.onTouchEvent(event)
                                            when (event.actionMasked) {
                                                MotionEvent.ACTION_DOWN -> {
                                                    lastTouchX = event.x
                                                    lastTouchY = event.y
                                                    false
                                                }
                                                MotionEvent.ACTION_POINTER_DOWN -> true
                                                MotionEvent.ACTION_MOVE -> {
                                                    if (event.pointerCount >= 2) {
                                                        true
                                                    } else if (videoScale > 1f) {
                                                        val dx = event.x - lastTouchX
                                                        val dy = event.y - lastTouchY
                                                        val maxX = (view.width * (videoScale - 1f)) / 2f
                                                        val maxY = (view.height * (videoScale - 1f)) / 2f
                                                        videoOffset = Offset(
                                                            (videoOffset.x + dx).coerceIn(-maxX, maxX),
                                                            (videoOffset.y + dy).coerceIn(-maxY, maxY)
                                                        )
                                                        playerView.videoSurfaceView?.apply {
                                                            translationX = videoOffset.x
                                                            translationY = videoOffset.y
                                                        }
                                                        lastTouchX = event.x
                                                        lastTouchY = event.y
                                                        true
                                                    } else {
                                                        lastTouchX = event.x
                                                        lastTouchY = event.y
                                                        false
                                                    }
                                                }
                                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> false
                                                else -> event.pointerCount >= 2
                                            }
                                        }
                                        this.player = videoPlayer
                                        useController = true
                                        resizeMode = if (videoFullscreen) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else videoResizeMode
                                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                                        setControllerShowTimeoutMs(3_000)
                                        setControllerHideOnTouch(true)
                                        setControllerAutoShow(true)
                                        setControllerVisibilityListener(
                                            PlayerView.ControllerVisibilityListener { visibility ->
                                                videoControllerVisible = visibility == View.VISIBLE
                                                videoToolsVisible = visibility == View.VISIBLE
                                            }
                                        )
                                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                                        val player = videoPlayer ?: ExoPlayer.Builder(context).build().also { created ->
                                            videoPlayer = created
                                            created.volume = 0f
                                            if (stream == null) forceSystemMusicMute()
                                            videoVolume = 0f
                                            val item = if (stream != null) MediaItem.Builder().setUri(stream.url).apply {
                                                if (stream.hls) setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
                                            }.build() else MediaItem.fromUri(file!!.toUri())
                                            created.addListener(object : androidx.media3.common.Player.Listener {
                                                override fun onEvents(player: androidx.media3.common.Player, events: androidx.media3.common.Player.Events) {
                                                    if (videoPlayer !== created) return
                                                    privateVideoKeepsScreen = VideoScreenWakePolicy.playback(
                                                        isPlaying = player.isPlaying,
                                                        playWhenReady = player.playWhenReady,
                                                        buffering = player.playbackState == androidx.media3.common.Player.STATE_BUFFERING,
                                                        failed = player.playerError != null,
                                                        suppressed = player.playbackSuppressionReason != androidx.media3.common.Player.PLAYBACK_SUPPRESSION_REASON_NONE
                                                    )
                                                }
                                                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                                                    if (videoPlayer === created) {
                                                        privateVideoKeepsScreen = false
                                                        if (stream != null) { privateStreamFailed = true; videoPlaying = false }
                                                    }
                                                }
                                            })
                                            created.setMediaItem(item)
                                            created.prepare()
                                            created.playWhenReady = true
                                            videoPlaying = true
                                        }
                                        this.player = player
                                    }
                                },
                                update = {
                                    it.keepScreenOn = dialogWindow == null && keepVideoScreenOn
                                    it.player = videoPlayer
                                    it.videoSurfaceView?.apply {
                                        scaleX = videoScale
                                        scaleY = videoScale
                                        translationX = videoOffset.x
                                        translationY = videoOffset.y
                                    }
                                    it.resizeMode = if (videoFullscreen) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else videoResizeMode
                                    it.setControllerShowTimeoutMs(3_000)
                                    it.setControllerHideOnTouch(true)
                                    it.setControllerAutoShow(true)
                                    it.setControllerVisibilityListener(
                                        PlayerView.ControllerVisibilityListener { visibility ->
                                            videoControllerVisible = visibility == View.VISIBLE
                                            videoToolsVisible = visibility == View.VISIBLE
                                        }
                                    )
                                }
                            )
                            if (stream != null && privateStreamFailed) Text(
                                stringResource(R.string.private_m3u_play_error), color = Color(0xFFFF8A80)
                            )
                            if ((videoToolsVisible || !videoPlaying) && !videoFullscreen) Column(
                                Modifier.fillMaxWidth().background(Color(0xE6101722)).padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = ::closePrivateMedia) { Text("Stop", color = PrivateBlue) }
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Bildformat", color = Color(0xFF9EADBC), style = MaterialTheme.typography.labelSmall)
                                    Spacer(Modifier.width(6.dp))
                                    listOf(
                                        "Fit" to AspectRatioFrameLayout.RESIZE_MODE_FIT,
                                        "Zoom" to AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                                        "Stretch" to AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    ).forEach { (label, mode) ->
                                        TextButton(
                                            onClick = { videoResizeMode = mode },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                label,
                                                color = if (videoResizeMode == mode) PrivateBlue else Color(0xFF9EADBC),
                                                fontWeight = if (videoResizeMode == mode) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    TextButton(onClick = { muteConfirmStep = 1; requestedVolume = 1f }) {
                                        Text(if (videoVolume == 0f) "Stumm" else "Ton", color = PrivateBlue)
                                    }
                                    Slider(
                                        value = videoVolume,
                                        onValueChange = { value ->
                                            if (value > 0f) { requestedVolume = value; muteConfirmStep = 1 }
                                            else { videoVolume = 0f; videoPlayer?.volume = 0f }
                                        },
                                        valueRange = 0f..1f,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("0–100%", color = PrivateBlue, style = MaterialTheme.typography.labelSmall)
                                }
                                Text("AUTO-MUTE AKTIV · LAUTSTÄRKE NUR NACH BESTÄTIGUNG", color = Color(0xFF79CFFF), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (!isVideoPreview && !isMediaFullscreen) {
                            TextButton(onClick = { previewFile = null }, modifier = Modifier.align(Alignment.End)) { Text("Schließen", color = PrivateBlue) }
                        }
                    }
                }
            }
        }


        if (showBackupPasswordDialog) {
            AlertDialog(
                onDismissRequest = { showBackupPasswordDialog = false; backupPassword = ""; backupPasswordConfirm = "" },
                title = { Text("Rocky Media Center-Backup erstellen") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Eigenes Passwort festlegen (mindestens 12 Zeichen). Rocky Media Center speichert es nicht.")
                        OutlinedTextField(value = backupPassword, onValueChange = { backupPassword = it }, label = { Text("Passwort") }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                        OutlinedTextField(value = backupPasswordConfirm, onValueChange = { backupPasswordConfirm = it }, label = { Text("Passwort wiederholen") }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (backupPassword.length < 12) status = "Das Backup-Passwort muss mindestens 12 Zeichen lang sein."
                        else if (backupPassword != backupPasswordConfirm) status = "Die Passwörter stimmen nicht überein."
                        else {
                            pendingBackupPassword = backupPassword.toCharArray()
                            showBackupPasswordDialog = false
                            backupPassword = ""; backupPasswordConfirm = ""
                            backupCreatePicker.launch("RockyMediaCenter_Backup_" + System.currentTimeMillis() + ".NFC")
                        }
                    }) { Text("Speicherort wählen") }
                },
                dismissButton = { TextButton(onClick = { showBackupPasswordDialog = false; backupPassword = ""; backupPasswordConfirm = "" }) { Text("Abbrechen") } },
                containerColor = PrivatePanel,
                titleContentColor = Color.White,
                textContentColor = Color.White
            )
        }

        if (showRestorePasswordDialog) {
            AlertDialog(
                onDismissRequest = { showRestorePasswordDialog = false; restorePassword = ""; pendingRestoreUri = null },
                title = { Text("Rocky Media Center-Backup öffnen") },
                text = {
                    OutlinedTextField(value = restorePassword, onValueChange = { restorePassword = it }, label = { Text("Backup-Passwort") }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                },
                confirmButton = {
                    TextButton(onClick = {
                        val uri = pendingRestoreUri
                        if (uri != null && restorePassword.isNotEmpty()) {
                            val password = restorePassword.toCharArray()
                            pendingRestoreUri = null
                            showRestorePasswordDialog = false
                            restorePassword = ""
                            restoreEncryptedBackup(uri, password)
                        }
                    }) { Text("Wiederherstellen") }
                },
                dismissButton = { TextButton(onClick = { showRestorePasswordDialog = false; restorePassword = ""; pendingRestoreUri = null }) { Text("Abbrechen") } },
                containerColor = PrivatePanel,
                titleContentColor = Color.White,
                textContentColor = Color.White
            )
        }

        if (muteConfirmStep > 0 && privateVideoOpen()) {
            val prompts = listOf("", "Möchtest du den Ton wirklich einschalten?", "Bist du dir sicher? Der Tresor startet Videos absichtlich immer lautlos.", "Letzte Sicherheitsabfrage: Ton jetzt ausdrücklich aktivieren?")
            AlertDialog(
                onDismissRequest = { muteConfirmStep = 0; requestedVolume = 1f },
                title = { Text("Rocky Media Center · Auto-Mute") },
                text = { Text(prompts[muteConfirmStep.coerceIn(1, 3)]) },
                confirmButton = {
                    TextButton(onClick = {
                        if (muteConfirmStep >= 3) {
                            videoVolume = requestedVolume.coerceIn(0.05f, 1f)
                            videoPlayer?.volume = videoVolume
                            if (previewStream == null) {
                                val audio = getSystemService(AUDIO_SERVICE) as AudioManager
                                val previous = previousSystemMusicVolume ?: 0
                                val target = if (previous > 0) previous else (audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 2).coerceAtLeast(1)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                            }
                            muteConfirmStep = 0
                        } else muteConfirmStep++
                    }) { Text(if (muteConfirmStep >= 3) "Ton freigeben" else "Ja, weiter") }
                },
                dismissButton = { TextButton(onClick = { muteConfirmStep = 0; requestedVolume = 1f; videoVolume = 0f; videoPlayer?.volume = 0f; if (previewStream == null) forceSystemMusicMute() }) { Text("Stumm lassen") } },
                containerColor = PrivatePanel,
                titleContentColor = Color.White,
                textContentColor = Color.White
            )
        }

        pendingDelete?.let { file ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Datei löschen?") },
                text = { Text("${file.name} wird dauerhaft aus dem privaten Bereich entfernt.") },
                confirmButton = {
                    TextButton(onClick = {
                        val deleted = runCatching { file.delete() }.getOrDefault(false)
                        status = if (deleted) "Datei gelöscht." else "Datei konnte nicht gelöscht werden."
                        pendingDelete = null
                        selectedCategory?.let(::refreshEntries)
                        refreshStorage()
                    }) { Text("Löschen", color = Color(0xFFFF8A80)) }
                },
                dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Abbrechen") } },
                containerColor = PrivatePanel,
                titleContentColor = Color.White,
                textContentColor = Color.White
            )
        }
    }


    private fun createEncryptedBackup(destination: Uri, password: CharArray) {
        busy = true
        status = "Verschlüsseltes Backup wird erstellt …"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    ensurePrivateFolders()
                    val temp = File(cacheDir, "nebula_backup_" + System.currentTimeMillis() + ".zip")
                    try {
                        val zip = ZipFile(temp, password)
                        Categories.forEach { category ->
                            val folder = File(privateRoot, category)
                            val params = ZipParameters().apply {
                                compressionMethod = CompressionMethod.DEFLATE
                                isEncryptFiles = true
                                encryptionMethod = EncryptionMethod.AES
                                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                            }
                            zip.addFolder(folder, params)
                        }
                        check(zip.fileHeaders.isNotEmpty()) { "Der Tresor enthält keine sicherbaren Inhalte." }
                        check(zip.isEncrypted) { "Die Backup-Dateien wurden nicht verschlüsselt." }
                        contentResolver.openOutputStream(destination, "w")?.use { output ->
                            temp.inputStream().buffered().use { input -> input.copyTo(output, 1024 * 1024) }
                        } ?: throw IOException("Zieldatei kann nicht geschrieben werden.")
                        val destinationDigest = contentResolver.openInputStream(destination)?.use { input ->
                            val digest = MessageDigest.getInstance("SHA-256")
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                digest.update(buffer, 0, n)
                            }
                            digest.digest()
                        } ?: throw IOException("Backup konnte nach dem Schreiben nicht geprüft werden.")
                        check(sha256(temp).contentEquals(destinationDigest)) { "Die Backup-Datei ist beim Speichern beschädigt worden." }
                        temp.length()
                    } finally {
                        temp.delete()
                    }
                }
            }
            password.fill(0.toChar())
            busy = false
            status = result.fold(
                { "Verschlüsseltes Rocky Media Center-Backup (.NFC) erstellt und geprüft: " + formatSize(it) + "." },
                { "Backup fehlgeschlagen: " + (it.message ?: it.javaClass.simpleName) }
            )
        }
    }

    private fun restoreEncryptedBackup(source: Uri, password: CharArray) {
        busy = true
        status = "Backup wird geprüft und vorbereitet …"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val archive = File(cacheDir, "nebula_restore_" + System.currentTimeMillis() + ".NFC")
                    val staging = File(cacheDir, "nebula_restore_stage_" + System.currentTimeMillis())
                    val committed = mutableListOf<Pair<File, File?>>()
                    try {
                        contentResolver.openInputStream(source)?.use { input ->
                            archive.outputStream().buffered().use { output -> input.copyTo(output, 1024 * 1024) }
                        } ?: throw IOException("Backup-Datei kann nicht gelesen werden.")
                        val zip = ZipFile(archive, password)
                        check(zip.isValidZipFile) { "Die ausgewählte Datei ist kein gültiges ZIP-Backup." }
                        val headers = zip.fileHeaders
                        check(headers.isNotEmpty()) { "Das Backup ist leer." }
                        headers.forEach { header ->
                            val name = header.fileName.replace('\\', '/').trimEnd('/')
                            val parts = name.split('/')
                            check(name.isNotBlank() && !name.startsWith("/") && !name.startsWith("\\") && parts.none { it == ".." || it == "." || it.isBlank() }) {
                                "Ungültiger oder unsicherer Archivpfad."
                            }
                            check(parts.firstOrNull()?.let { it in Categories } == true) { "Das Archiv ist kein kompatibles privates Backup." }
                        }
                        staging.mkdirs()
                        zip.extractAll(staging.absolutePath)
                        val sourceRoot = staging.canonicalFile
                        val stagedFiles = Categories.flatMap { category ->
                            val categoryRoot = File(staging, category).canonicalFile
                            categoryRoot.walkTopDown()
                                .filter { it.isFile && it.name != ".nomedia" }
                                .map { category to (categoryRoot to it) }
                                .toList()
                        }
                        check(stagedFiles.isNotEmpty()) { "Das Backup enthält keine Dateien." }
                        val prepared = stagedFiles.map { (category, paths) ->
                            val (categoryRoot, staged) = paths
                            check(category in Categories) { "Unbekannte Tresor-Kategorie." }
                            check(categoryRoot.toPath().startsWith(sourceRoot.toPath()) &&
                                staged.canonicalFile.toPath().startsWith(categoryRoot.toPath())) {
                                "Unsicherer Dateipfad im Backup."
                            }
                            val targetFolder = File(privateRoot, category).apply { mkdirs() }
                            staged to File(targetFolder, staged.name)
                        }
                        val duplicateTargets = prepared.map { it.second.absolutePath }
                        check(duplicateTargets.distinct().size == duplicateTargets.size) { "Das Backup enthält doppelte Dateinamen in derselben Kategorie." }
                        prepared.forEachIndexed { index, (staged, target) ->
                            val backup = if (target.exists()) File(staging, "rollback_$index").also { old ->
                                target.copyTo(old, overwrite = true)
                                check(old.length() == target.length() && sha256(old).contentEquals(sha256(target))) {
                                    "Vorhandene Datei konnte nicht sicher für das Zurückrollen gesichert werden: " + target.name
                                }
                            } else null
                            val temporary = File(target.parentFile, ".${target.name}.restore_tmp")
                            try {
                                staged.inputStream().buffered().use { input ->
                                    temporary.outputStream().buffered().use { output -> input.copyTo(output, 1024 * 1024) }
                                }
                                check(temporary.length() == staged.length() && sha256(temporary).contentEquals(sha256(staged))) {
                                    "Dateiprüfung fehlgeschlagen: " + staged.name
                                }
                                if (target.exists() && !target.delete()) throw IOException("Vorhandene Datei kann nicht ersetzt werden: " + target.name)
                                if (!temporary.renameTo(target)) throw IOException("Neue Datei kann nicht eingesetzt werden: " + target.name)
                                check(target.length() == staged.length() && sha256(target).contentEquals(sha256(staged))) {
                                    "Prüfung nach dem Ersetzen fehlgeschlagen: " + staged.name
                                }
                                committed += target to backup
                            } catch (failure: Throwable) {
                                temporary.delete()
                                if (backup != null && backup.exists()) backup.copyTo(target, overwrite = true)
                                throw failure
                            }
                        }
                        committed.size
                    } catch (failure: Throwable) {
                        committed.asReversed().forEach { (target, backup) ->
                            runCatching {
                                if (backup != null && backup.exists()) backup.copyTo(target, overwrite = true)
                                else target.delete()
                            }
                        }
                        throw failure
                    } finally {
                        archive.delete()
                        staging.deleteRecursively()
                    }
                }
            }
            password.fill(0.toChar())
            busy = false
            status = result.fold(
                { "Backup erfolgreich geprüft: " + it + " Datei(en) wurden wiederhergestellt." },
                { "Wiederherstellung abgebrochen: " + (it.message ?: it.javaClass.simpleName) + ". Vorhandene Tresordaten bleiben erhalten." }
            )
            refreshStorage()
            selectedCategory?.let(::refreshEntries)
        }
    }

    private fun exportVaultFile(destination: Uri, source: File) {
        busy = true
        status = "Datei wird exportiert …"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val sourceHash = sha256(source)
                    contentResolver.openOutputStream(destination, "w")?.use { output ->
                        source.inputStream().buffered().use { input -> input.copyTo(output, 1024 * 1024) }
                    } ?: throw IOException("Zieldatei kann nicht geschrieben werden.")
                    val outputHash = contentResolver.openInputStream(destination)?.use { input ->
                        val digest = MessageDigest.getInstance("SHA-256")
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            digest.update(buffer, 0, n)
                        }
                        digest.digest()
                    } ?: throw IOException("Export konnte nicht geprüft werden.")
                    check(sourceHash.contentEquals(outputHash)) { "Die Prüfsumme der exportierten Datei stimmt nicht." }
                    source.length()
                }
            }
            busy = false
            status = result.fold(
                { "Datei exportiert und geprüft: " + source.name + " (" + formatSize(it) + ")." },
                { "Export fehlgeschlagen: " + (it.message ?: it.javaClass.simpleName) }
            )
        }
    }

    private fun exportVaultFilesToFolder(treeUri: Uri, files: List<File>) {
        busy = true
        status = "Ausgewählte Dateien werden exportiert …"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val rootId = DocumentsContract.getTreeDocumentId(treeUri)
                    val created = mutableListOf<Uri>()
                    var totalBytes = 0L
                    try {
                        files.forEach { source ->
                            val targetUri = DocumentsContract.createDocument(
                                contentResolver,
                                DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId),
                                "application/octet-stream",
                                source.name
                            ) ?: throw IOException("Zieldatei konnte nicht angelegt werden: ${source.name}")
                            created += targetUri
                            val sourceHash = sha256(source)
                            contentResolver.openOutputStream(targetUri, "w")?.use { output ->
                                source.inputStream().buffered().use { input -> input.copyTo(output, 1024 * 1024) }
                            } ?: throw IOException("Zieldatei kann nicht geschrieben werden: ${source.name}")
                            val targetHash = contentResolver.openInputStream(targetUri)?.use { input ->
                                val digest = MessageDigest.getInstance("SHA-256")
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    digest.update(buffer, 0, n)
                                }
                                digest.digest()
                            } ?: throw IOException("Export konnte nicht geprüft werden: ${source.name}")
                            check(sourceHash.contentEquals(targetHash)) { "Prüfsumme stimmt nicht: ${source.name}" }
                            totalBytes += source.length()
                        }
                        totalBytes
                    } catch (failure: Throwable) {
                        created.forEach { runCatching { DocumentsContract.deleteDocument(contentResolver, it) } }
                        throw failure
                    }
                }
            }
            busy = false
            selectedForExport = emptySet()
            status = result.fold(
                { "${files.size} Datei(en) exportiert und geprüft (${formatSize(it)}). Originale bleiben im Tresor." },
                { "Export fehlgeschlagen: ${it.message ?: it.javaClass.simpleName}. Originale bleiben im Tresor." }
            )
        }
    }

    private fun sha256(file: File): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest()
    }

    private fun ensurePrivateFolders() {
        privateRoot.mkdirs()
        Categories.forEach { name ->
            val folder = File(privateRoot, name)
            folder.mkdirs()
            File(folder, ".nomedia").takeIf { !it.exists() }?.createNewFile()
        }
    }

    private fun refreshStorage() {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                ensurePrivateFolders()
                Categories.associateWith { category ->
                    File(privateRoot, category).listFiles()?.count { it.isFile && it.name != ".nomedia" } ?: 0
                }
            }
            counts = result
            selectedCategory?.let(::refreshEntries)
        }
    }

    private fun refreshEntries(category: String) {
        selectedForExport = emptySet()
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                ensurePrivateFolders()
                File(privateRoot, category).listFiles()
                    ?.filter { it.isFile && it.name != ".nomedia" }
                    ?.sortedBy { it.name.lowercase(Locale.ROOT) }
                    ?: emptyList()
            }
            if (selectedCategory == category) entries = loaded
        }
    }

    private fun importFiles(uris: List<Uri>) {
        val category = selectedCategory ?: return
        busy = true
        lifecycleScope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    ensurePrivateFolders()
                    val targetFolder = File(privateRoot, category)
                    var copied = 0
                    uris.forEach { uri ->
                        val originalName = displayName(uri)
                        val safeName = sanitizeName(originalName)
                        val destination = uniqueDestination(targetFolder, safeName)
                        try {
                            val input = contentResolver.openInputStream(uri) ?: throw IOException("Quelldatei kann nicht geöffnet werden: $originalName")
                            input.use { source ->
                                destination.outputStream().buffered().use { output -> source.copyTo(output, 1024 * 1024) }
                            }
                            copied++
                        } catch (failure: Throwable) {
                            destination.delete()
                            throw failure
                        }
                    }
                    copied
                }
                status = "$imported Datei(en) nach $category kopiert."
            } catch (failure: Throwable) {
                status = "Import fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally {
                busy = false
                refreshEntries(category)
                refreshStorage()
            }
        }
    }

    private fun uniqueDestination(folder: File, name: String): File {
        val base = name.substringBeforeLast('.', name)
        val extension = name.substringAfterLast('.', "").let { if (it.isBlank() || it == name) "" else ".$it" }
        var candidate = File(folder, name)
        var index = 1
        while (candidate.exists()) {
            candidate = File(folder, "$base (Kopie $index)$extension")
            index++
        }
        return candidate
    }

    private fun sanitizeName(value: String): String {
        val cleaned = value.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F\\\\/:*?\"<>|]"), "_")
            .trim().trim('.')
        return cleaned.ifBlank { "Datei_${System.currentTimeMillis()}" }
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0) ?: "Datei"
        }
        return uri.lastPathSegment?.substringAfterLast(':') ?: "Datei"
    }

    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.GERMANY, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.GERMANY, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.GERMANY, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}
