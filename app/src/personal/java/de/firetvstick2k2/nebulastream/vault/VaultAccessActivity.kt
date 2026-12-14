package de.firetvstick2k2.nebulastream.vault

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract.Document
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import de.firetvstick2k2.nebulastream.BuildConfig
import de.firetvstick2k2.nebulastream.NebulaDiagnosticLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val VaultBlack = Color(0xFF05080D)
private val VaultPanel = Color(0xFF0B1420)
private val VaultBlue = Color(0xFF00A8FF)
private val VaultBlueSoft = Color(0xFF69C9FF)
private val VaultText = Color(0xFFEAF4FC)
private val VaultMuted = Color(0xFF91A4B5)
private const val PREFS = "nebula_vault_access"
private const val SALT_KEY = "access_salt"
private const val HASH_KEY = "access_hash"
private const val CONTAINERS_KEY = "created_containers"
private const val KDF_ITERATIONS = 310_000

class VaultAccessActivity : ComponentActivity() {
    private var pendingContainerPassword: CharArray? = null
    private var pendingContainerName: String? = null
    private var launchingDocumentPicker = false
    private var activeVaultSession: VaultSafContainerStore.OpenedVault? = null

    private val chooseStorageFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        launchingDocumentPicker = false
        val password = pendingContainerPassword
        val name = pendingContainerName
        pendingContainerPassword = null
        pendingContainerName = null

        if (treeUri == null || password == null || name == null) {
            password?.fill('\u0000')
            return@registerForActivityResult
        }

        lifecycleScope.launch {
            var created: Triple<String, Uri, Uri>? = null
            var failure: Throwable? = null
            try {
                created = withContext(Dispatchers.IO) {
                    createContainerInSelectedFolder(treeUri, name, password)
                }
            } catch (problem: Throwable) {
                failure = problem
            } finally {
                password.fill('\u0000')
            }

            if (failure == null && created != null) {
                rememberCreatedContainer(created.first, created.second, created.third)
                NebulaDiagnosticLogger.writeAsync(this@VaultAccessActivity, "VAULT", "Encrypted container created and verified in selected storage location")
                showOverview()
            } else {
                NebulaDiagnosticLogger.writeAsync(this@VaultAccessActivity, "VAULT", "Container creation failed: ${failure?.javaClass?.simpleName}", "WARN")
                showOverview("Tresor konnte nicht sicher erstellt werden: ${failure?.message ?: "Unbekannter Speicherfehler"}")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.PERSONAL_EDITION) {
            finish()
            return
        }
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 13)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 13)
        NebulaDiagnosticLogger.registerModule("VAULT", "NEBULA Vault")
        NebulaDiagnosticLogger.writeAsync(this, "VAULT", "Private area authentication screen opened")
        setContent {
            VaultTheme {
                Surface(Modifier.fillMaxSize(), color = VaultBlack) {
                    VaultAccessScreen(
                        hasPassword = hasAccessPassword(),
                        onAuthenticated = {
                            NebulaDiagnosticLogger.writeAsync(this, "VAULT", "Private area authentication succeeded")
                            showOverview()
                        }
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !launchingDocumentPicker) finish()
    }

    override fun onDestroy() {
        activeVaultSession?.sessionDirectory?.deleteRecursively()
        activeVaultSession = null
        super.onDestroy()
    }

    private fun showOverview(message: String? = null) {
        setContent {
            VaultTheme {
                Surface(Modifier.fillMaxSize(), color = VaultBlack) {
                    NebulaVaultOverview(
                        containers = readCreatedContainers(),
                        message = message,
                        onCreateContainer = ::beginContainerCreation,
                        onOpenContainer = ::beginContainerOpen
                    )
                }
            }
        }
    }

    private fun beginContainerOpen(name: String, uri: Uri, password: CharArray) {
        lifecycleScope.launch {
            var opened: VaultSafContainerStore.OpenedVault? = null
            var failure: Throwable? = null
            try {
                opened = withContext(Dispatchers.IO) {
                    VaultSafContainerStore.openAndExtract(contentResolver, uri, cacheDir, password)
                }
            } catch (problem: Throwable) {
                failure = problem
            } finally {
                password.fill('\\u0000')
            }

            if (failure == null && opened != null) {
                activeVaultSession?.sessionDirectory?.deleteRecursively()
                activeVaultSession = opened
                NebulaDiagnosticLogger.writeAsync(this@VaultAccessActivity, "VAULT", "Encrypted container authenticated and opened")
                showVaultContents(name, opened)
            } else {
                NebulaDiagnosticLogger.writeAsync(this@VaultAccessActivity, "VAULT", "Vault opening failed: ${failure?.javaClass?.simpleName}", "WARN")
                showOverview("Tresor konnte nicht geöffnet werden: ${failure?.message ?: "Unbekannter Fehler"}")
            }
        }
    }

    private fun showVaultContents(name: String, opened: VaultSafContainerStore.OpenedVault) {
        setContent {
            VaultTheme {
                Surface(Modifier.fillMaxSize(), color = VaultBlack) {
                    NebulaVaultContents(
                        name = name,
                        files = opened.files,
                        onBack = {
                            activeVaultSession?.sessionDirectory?.deleteRecursively()
                            activeVaultSession = null
                            showOverview()
                        }
                    )
                }
            }
        }
    }

    private fun beginContainerCreation(nameInput: String, password: CharArray) {
        val safeName = nameInput.trim()
            .removeSuffix(".nfault")
            .replace(Regex("[^A-Za-z0-9 _.-]"), "_")
            .trim()
            .trim('.')
            .ifBlank { "Mein Tresor" } + ".nfault"
        pendingContainerName = safeName
        pendingContainerPassword = password
        launchingDocumentPicker = true
        try {
            chooseStorageFolder.launch(null)
        } catch (failure: Throwable) {
            launchingDocumentPicker = false
            pendingContainerPassword?.fill('\u0000')
            pendingContainerPassword = null
            pendingContainerName = null
            showOverview("Ordnerauswahl konnte nicht geöffnet werden: ${failure.message ?: "Unbekannter Fehler"}")
        }
    }

    private fun createContainerInSelectedFolder(
        treeUri: Uri,
        fileName: String,
        password: CharArray
    ): Triple<String, Uri, Uri> {
        require(treeUri.scheme == ContentResolver.SCHEME_CONTENT) {
            "Android hat keinen gültigen Speicherordner zurückgegeben"
        }
        val rootDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
        require(rootDocumentId.isNotBlank()) { "Der ausgewählte Speicherordner ist ungültig" }
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocumentId)

        // Keep read/write access to this exact folder across app restarts.
        val accessFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        contentResolver.takePersistableUriPermission(treeUri, accessFlags)
        val persisted = contentResolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isReadPermission && it.isWritePermission
        }
        if (!persisted) {
            throw IOException("Android konnte die dauerhafte Lese- und Schreibberechtigung für diesen Ordner nicht sichern")
        }

        // Refuse an existing exact filename before asking the provider to create anything.
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocumentId)
        val children = contentResolver.query(
            childrenUri,
            arrayOf(Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null
        ) ?: throw IOException("Der ausgewählte Ordner kann nicht gelesen werden")
        children.use { cursor ->
            val nameColumn = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
            if (nameColumn < 0) throw IOException("Der Speicheranbieter liefert keine Dateinamen")
            while (cursor.moveToNext()) {
                if (cursor.getString(nameColumn).equals(fileName, ignoreCase = true)) {
                    throw IOException("Eine Datei mit dem Namen '$fileName' existiert in diesem Ordner bereits. Bitte einen anderen Namen oder Ordner wählen.")
                }
            }
        }

        val fileUri = DocumentsContract.createDocument(
            contentResolver,
            rootUri,
            "application/octet-stream",
            fileName
        ) ?: throw IOException("Der ausgewählte Speicheranbieter konnte die .nfault-Datei nicht anlegen")

        try {
            VaultSafContainerStore.createEmptyAndVerify(contentResolver, fileUri, cacheDir, password)
            val actualName = contentResolver.query(
                fileUri,
                arrayOf(Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val column = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
                    if (column >= 0) cursor.getString(column) else null
                } else null
            }?.takeIf { it.isNotBlank() }
                ?: throw IOException("Der Speicheranbieter konnte den tatsächlichen Dateinamen nicht bestätigen")

            // Store both the document URI and its parent tree URI for this vault.
            return Triple(actualName, fileUri, treeUri)
        } catch (failure: Throwable) {
            runCatching { DocumentsContract.deleteDocument(contentResolver, fileUri) }
            throw failure
        }
    }

    private fun rememberCreatedContainer(name: String, uri: Uri, treeUri: Uri) {
        val encodedName = Base64.encodeToString(name.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val encodedTreeUri = Base64.encodeToString(treeUri.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val entry = "$encodedName|$uri|$encodedTreeUri"
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val entries = prefs.getStringSet(CONTAINERS_KEY, emptySet()).orEmpty().toMutableSet()
        entries.removeAll { it.split('|', limit = 3).getOrNull(1) == uri.toString() }
        entries.add(entry)
        prefs.edit().putStringSet(CONTAINERS_KEY, entries).apply()
    }

    private fun readCreatedContainers(): List<Pair<String, Uri>> {
        val entries = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getStringSet(CONTAINERS_KEY, emptySet()).orEmpty()
        return entries.mapNotNull { entry ->
            val parts = entry.split('|', limit = 3)
            if (parts.size < 2 || parts[0].isBlank() || parts[1].isBlank()) return@mapNotNull null
            try {
                // Older two-field entries remain readable; new entries also retain the tree URI.
                val name = String(Base64.decode(parts[0], Base64.NO_WRAP), Charsets.UTF_8)
                name to Uri.parse(parts[1])
            } catch (_: IllegalArgumentException) {
                null
            }
        }.sortedBy { it.first.lowercase() }
    }

    private fun hasAccessPassword(): Boolean =
        getSharedPreferences(PREFS, MODE_PRIVATE).contains(HASH_KEY)

    private fun saveAccessPassword(password: CharArray) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(password, salt)
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString(SALT_KEY, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(HASH_KEY, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
        salt.fill(0)
        hash.fill(0)
    }

    private fun verifyAccessPassword(password: CharArray): Boolean {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val salt = prefs.getString(SALT_KEY, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
        val expected = prefs.getString(HASH_KEY, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
        val actual = derive(password, salt)
        val valid = java.security.MessageDigest.isEqual(expected, actual)
        salt.fill(0)
        expected.fill(0)
        actual.fill(0)
        return valid
    }

    private fun derive(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, KDF_ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    @Composable
    private fun VaultAccessScreen(hasPassword: Boolean, onAuthenticated: () -> Unit) {
        var password by remember { mutableStateOf("") }
        var confirmation by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        val creating = !hasPassword
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = VaultBlueSoft, modifier = Modifier.size(42.dp))
            Spacer(Modifier.height(16.dp))
            Text("NEBULA VAULT", color = VaultBlueSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("Privater Bereich", color = VaultText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(26.dp))
            Text(if (creating) "Lege dein persönliches Zugangspasswort fest." else "Bitte gib dein Zugangspasswort ein.",
                color = VaultMuted, fontSize = 14.sp)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = password, onValueChange = { password = it; error = null },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Passwort") }, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
            )
            if (creating) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = confirmation, onValueChange = { confirmation = it; error = null },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Passwort wiederholen") }, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
            }
            error?.let { Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(18.dp))
            Button(
                enabled = !busy && password.isNotEmpty() && (!creating || confirmation == password),
                onClick = {
                    busy = true
                    val chars = password.toCharArray()
                    val accepted = if (creating) { saveAccessPassword(chars); true } else verifyAccessPassword(chars)
                    chars.fill('\u0000')
                    busy = false
                    if (accepted) onAuthenticated() else {
                        error = "Das Passwort ist nicht korrekt."
                        NebulaDiagnosticLogger.writeAsync(this@VaultAccessActivity, "VAULT", "Private area authentication rejected", "WARN")
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = VaultBlue),
                shape = RoundedCornerShape(12.dp)
            ) { Text(if (creating) "Zugang einrichten" else "Entsperren", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun VaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(
        primary = VaultBlue, secondary = VaultBlueSoft,
        background = VaultBlack, surface = VaultPanel,
        onPrimary = Color.White, onBackground = VaultText, onSurface = VaultText
    ), content = content)
}

@Composable
private fun NebulaVaultOverview(
    containers: List<Pair<String, Uri>>,
    message: String?,
    onCreateContainer: (String, CharArray) -> Unit,
    onOpenContainer: (String, Uri, CharArray) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var openingContainer by remember { mutableStateOf<Pair<String, Uri>?>(null) }
    var errorMessage by remember(message) { mutableStateOf(message) }
    Box(Modifier.fillMaxSize().background(VaultBlack)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("NEBULA", color = VaultBlueSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("VAULT", color = VaultText, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
                Icon(Icons.Outlined.Lock, contentDescription = "Privater Bereich", tint = VaultBlueSoft, modifier = Modifier.size(25.dp))
            }
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = VaultPanel)
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PRIVATER BEREICH", color = VaultBlueSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                        Spacer(Modifier.height(5.dp))
                        Text("Deine Tresore", color = VaultText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(containers.size.toString(), color = VaultBlueSoft, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (containers.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(104.dp).background(Color(0xFF0D2031), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = VaultBlueSoft, modifier = Modifier.size(48.dp))
                        }
                        Spacer(Modifier.height(22.dp))
                        Text("Noch keine Tresore", color = VaultText, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(9.dp))
                        Text("Deine .nfault-Container aus den jeweils gewählten Speicherorten erscheinen hier, sobald sie angelegt wurden.",
                            color = VaultMuted, fontSize = 14.sp, lineHeight = 21.sp)
                        Spacer(Modifier.height(22.dp))
                        Button(onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = VaultBlue), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("  Ersten Tresor erstellen", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
                    containers.forEach { (name, _) ->
                        Card(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { openingContainer = name to containers.first { it.first == name }.second },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = VaultPanel)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = VaultBlueSoft, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = VaultText, fontWeight = FontWeight.SemiBold)
                                    Text("Antippen zum Öffnen · verschlüsselt", color = VaultMuted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { showCreateDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = VaultBlue), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("  Weiteren Tresor erstellen", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            errorMessage?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }
            Text("GESCHÜTZTER PRIVATBEREICH", color = VaultMuted, fontSize = 10.sp, letterSpacing = 1.4.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 22.dp))
        }
    }

    openingContainer?.let { selected ->
        VaultUnlockDialog(
            name = selected.first,
            onDismiss = { openingContainer = null },
            onUnlock = { password ->
                openingContainer = null
                onOpenContainer(selected.first, selected.second, password)
            }
        )
    }

    if (showCreateDialog) {
        VaultCreateDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, password ->
                showCreateDialog = false
                errorMessage = null
                onCreateContainer(name, password)
            }
        )
    }
}

@Composable
private fun VaultCreateDialog(
    onDismiss: () -> Unit,
    onCreate: (String, CharArray) -> Unit
) {
    var name by remember { mutableStateOf("Mein Tresor") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && password.length >= 8 && password == confirmation
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neuen Tresor erstellen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text("Tresorname") }, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it }, singleLine = true,
                    label = { Text("Tresorpasswort (mindestens 8 Zeichen)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmation, onValueChange = { confirmation = it }, singleLine = true,
                    label = { Text("Passwort wiederholen") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Wähle im nächsten Schritt den gewünschten Speicherort. Jeder Tresor kann in einem eigenen Ordner liegen. Maximal 10 GiB, ohne Vorreservierung.",
                    color = VaultMuted, fontSize = 12.sp, lineHeight = 17.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.trim(), password.toCharArray()) }, enabled = valid) {
                Text("Speicherort wählen")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
private fun VaultUnlockDialog(
    name: String,
    onDismiss: () -> Unit,
    onUnlock: (CharArray) -> Unit
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tresor entsperren") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, color = VaultMuted)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text("Tresorpasswort") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onUnlock(password.toCharArray()); password = "" }, enabled = password.isNotEmpty()) {
                Text("Öffnen")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
private fun NebulaVaultContents(
    name: String,
    files: List<VaultSafContainerStore.ExtractedFile>,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val categories = listOf("Bilder", "Videos", "Dateien")
    val visibleFiles = files.filter { file ->
        when (selectedTab) {
            0 -> file.mimeType.startsWith("image/")
            1 -> file.mimeType.startsWith("video/")
            else -> !file.mimeType.startsWith("image/") && !file.mimeType.startsWith("video/")
        }
    }
    Column(Modifier.fillMaxSize().background(VaultBlack)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Zurück", tint = VaultBlueSoft)
            }
            Column(Modifier.weight(1f)) {
                Text("NEBULA VAULT", color = VaultBlueSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text(name, color = VaultText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Text("${files.size}", color = VaultBlueSoft, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        TabRow(selectedTabIndex = selectedTab, containerColor = VaultPanel, contentColor = VaultBlueSoft) {
            categories.forEachIndexed { index, label ->
                Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
            }
        }
        if (visibleFiles.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    when (selectedTab) {
                        0 -> "Noch keine Bilder im Tresor"
                        1 -> "Noch keine Videos im Tresor"
                        else -> "Noch keine weiteren Dateien im Tresor"
                    },
                    color = VaultMuted
                )
            }
        } else {
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                visibleFiles.forEach { item ->
                    Card(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = VaultPanel),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when {
                                item.mimeType.startsWith("image/") -> coil.compose.AsyncImage(
                                    model = item.file,
                                    contentDescription = item.name,
                                    modifier = Modifier.size(58.dp)
                                )
                                item.mimeType.startsWith("video/") -> Icon(
                                    Icons.Filled.VideoLibrary, contentDescription = null,
                                    tint = VaultBlueSoft, modifier = Modifier.size(48.dp)
                                )
                                else -> Icon(
                                    Icons.Filled.InsertDriveFile, contentDescription = null,
                                    tint = VaultMuted, modifier = Modifier.size(42.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.name, color = VaultText, fontWeight = FontWeight.Medium, maxLines = 2)
                                Text(formatVaultBytes(item.size), color = VaultMuted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
        Text(
            "Inhalt ist nur während der geöffneten Sitzung entschlüsselt.",
            color = VaultMuted, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(12.dp)
        )
    }
}

private fun formatVaultBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    bytes < 1024L * 1024L * 1024L -> "${bytes / (1024L * 1024L)} MB"
    else -> "${bytes / (1024L * 1024L * 1024L)} GB"
}
