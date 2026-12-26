package de.firetvstick2k2.nebulastream

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.os.LocaleListCompat
import de.firetvstick2k2.nebulastream.licensing.readNebulaLicenseDisplayInfo

private val MenuBlack = Color(0xFF000000)
private val MenuPanel = Color(0xFF080B12)
private val MenuBlue = Color(0xFF00A8FF)
private val MenuMuted = Color(0xFF9AA9B8)

@Composable
fun NebulaMenuDialog(
    playlists: List<TvPlaylist>,
    activePlaylistId: String?,
    groups: List<String>,
    selectedGroup: String,
    onDismiss: () -> Unit,
    onSelectPlaylist: (TvPlaylist) -> Unit,
    onImportFile: () -> Unit,
    onImportUrl: () -> Unit,
    onOpenEpg: () -> Unit,
    onOpenEpgSettings: () -> Unit,
    onOpenBackup: () -> Unit,
    onSelectGroup: (String) -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenDiscovery: () -> Unit,
    onOpenPlayer: () -> Unit,
    onDeletePlaylist: (TvPlaylist) -> Unit,
    onRenamePlaylist: (TvPlaylist) -> Unit,
    onExportPlaylist: (TvPlaylist) -> Unit,
    onImportEbooks: () -> Unit
) {
    var page by remember { mutableStateOf("home") }
    val context = LocalContext.current
    val currentLanguage = LocalConfiguration.current.locales[0].language.ifBlank { "de" }

    fun goBack() {
        when (page) {
            "home" -> onDismiss()
            "books", "m3u", "diagnostics", "alarm", "timer", "languages" -> page = "settings"
            else -> page = "home"
        }
    }
    val pageScroll = key(page) { androidx.compose.foundation.rememberScrollState() }
    Dialog(onDismissRequest = ::goBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MenuBlack) {
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(pageScroll)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.app_name), color = MenuBlue, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                        Text(
                            when (page) {
                                "settings" -> stringResource(R.string.menu_settings)
                                "books" -> stringResource(R.string.reader_settings_title)
                                "m3u" -> stringResource(R.string.menu_m3u_title)
                                "diagnostics" -> stringResource(R.string.menu_diagnostics)
                                "alarm" -> stringResource(R.string.menu_set_alarm)
                                "timer" -> stringResource(R.string.menu_set_sleep_timer)
                                "languages" -> stringResource(R.string.menu_language)
                                "media" -> stringResource(R.string.menu_media)
                                "program" -> stringResource(R.string.menu_program)
                                else -> stringResource(R.string.menu_title)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = ::goBack) {
                        Text(if (page == "home") stringResource(R.string.menu_close) else stringResource(R.string.menu_back), color = MenuBlue)
                    }
                }
                HorizontalDivider(color = MenuBlue.copy(alpha = 0.45f))
                when (page) {
                    "settings" -> {
                        Text(stringResource(R.string.settings_media_group), color = MenuBlue, fontWeight = FontWeight.Bold)
                        MenuEntry(stringResource(R.string.reader_settings_title), icon = "📚") { page = "books" }
                        MenuEntry(stringResource(R.string.menu_m3u_title), icon = "📂") { page = "m3u" }
                        HorizontalDivider(color = MenuBlue.copy(alpha = 0.25f))
                        Text(stringResource(R.string.settings_radio_tv_group), color = MenuBlue, fontWeight = FontWeight.Bold)
                        MenuEntry(stringResource(R.string.menu_manage_tv), icon = "🗓️") { onOpenEpgSettings() }
                        MenuEntry(stringResource(R.string.menu_set_alarm), icon = "⏰") { page = "alarm" }
                        MenuEntry(stringResource(R.string.menu_set_sleep_timer), icon = "◷") { page = "timer" }
                        HorizontalDivider(color = MenuBlue.copy(alpha = 0.25f))
                        Text(stringResource(R.string.settings_system_group), color = MenuBlue, fontWeight = FontWeight.Bold)
                        MenuEntry(stringResource(R.string.menu_diagnostics), icon = "🧰") { page = "diagnostics" }
                        MenuEntry(stringResource(R.string.menu_backup_restore), icon = "💾") { onOpenBackup() }
                        MenuEntry(stringResource(R.string.menu_languages), icon = "🌐") { page = "languages" }
                    }
                    "books" -> {
                        Text(stringResource(R.string.reader_settings_description), color = MenuMuted)
                        MenuEntry(stringResource(R.string.reader_add_books), icon = "📚") { onImportEbooks() }
                    }
                    "m3u" -> {
                        Text(stringResource(R.string.menu_m3u_description), color = MenuMuted)
                        MenuEntry(stringResource(R.string.menu_add_m3u_file), icon = "📂") { onImportFile() }
                        MenuEntry(stringResource(R.string.menu_add_m3u_url), icon = "🔗") { onImportUrl() }
                        HorizontalDivider(color = MenuBlue.copy(alpha = 0.25f))
                        if (playlists.isEmpty()) Text(stringResource(R.string.menu_no_playlists), color = MenuMuted)
                        else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            playlists.forEach { playlist ->
                                Column(Modifier.fillMaxWidth().background(MenuPanel, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 6.dp)) {
                                    Column(Modifier.fillMaxWidth().clickable { onSelectPlaylist(playlist) }.padding(vertical = 8.dp)) {
                                        Text(playlist.name, color = if (activePlaylistId == playlist.id) MenuBlue else Color.White,
                                            fontWeight = FontWeight.SemiBold, maxLines = 2)
                                        Text(stringResource(R.string.menu_playlist_channel_count, playlist.channels.size) +
                                            if (activePlaylistId == playlist.id) " · " + stringResource(R.string.menu_playlist_active) else "",
                                            color = MenuMuted, style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(onClick = { onExportPlaylist(playlist) }, modifier = Modifier.fillMaxWidth(),
                                        enabled = playlist.channels.isNotEmpty()) {
                                        Text(stringResource(R.string.menu_export_playlist), color = MenuBlue)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(onClick = { onRenamePlaylist(playlist) }, modifier = Modifier.weight(1f)) {
                                            Text(stringResource(R.string.menu_rename_playlist), color = MenuBlue)
                                        }
                                        TextButton(onClick = { onDeletePlaylist(playlist) }, modifier = Modifier.weight(1f)) {
                                            Text(stringResource(R.string.menu_delete), color = Color(0xFFFF8A80))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "languages" -> {
                        Text(stringResource(R.string.menu_language), color = MenuBlue, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.menu_language_hint), color = MenuMuted)
                        Column(
                            Modifier.fillMaxWidth()
                                .background(MenuPanel, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            listOf(
                                Triple("de", "🇩🇪", stringResource(R.string.language_german)),
                                Triple("en", "🇬🇧", stringResource(R.string.language_english)),
                                Triple("ar", "🇸🇦", stringResource(R.string.language_arabic)),
                                Triple("fr", "🇫🇷", stringResource(R.string.language_french)),
                                Triple("tr", "🇹🇷", stringResource(R.string.language_turkish)),
                                Triple("am", "🇪🇹", stringResource(R.string.language_amharic)),
                                Triple("ru", "🇷🇺", stringResource(R.string.language_russian)),
                                Triple("ce", "🏔️", stringResource(R.string.language_chechen)),
                                Triple("fa", "🇮🇷", stringResource(R.string.language_persian)),
                                Triple("lv", "🇱🇻", stringResource(R.string.language_latvian))
                            ).forEach { (tag, icon, label) ->
                                MenuEntry(label, selected = currentLanguage == tag, icon = icon, flagRes = if (tag == "fa") R.drawable.flag_lion_sun else null) {
                                    context.getSharedPreferences("nebula_settings", android.content.Context.MODE_PRIVATE)
                                        .edit().putString("app_language", tag).apply()
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        context.getSystemService(LocaleManager::class.java).applicationLocales =
                                            LocaleList.forLanguageTags(tag)
                                    } else {
                                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                                        (context as? android.app.Activity)?.recreate()
                                    }
                                }
                            }
                        }
                    }
                    "media" -> {
                        Text(stringResource(R.string.menu_playlists), color = MenuBlue, fontWeight = FontWeight.Bold)
                        if (playlists.isEmpty()) Text(stringResource(R.string.menu_no_playlists), color = MenuMuted)
                        playlists.forEach { playlist ->
                            MenuEntry(playlist.name + "  ·  " + playlist.channels.size, activePlaylistId == playlist.id, icon = "📺") {
                                onSelectPlaylist(playlist)
                            }
                        }
                        MenuEntry(stringResource(R.string.menu_import_file), icon = "📂") { onImportFile() }
                        MenuEntry(stringResource(R.string.menu_import_url), icon = "🔗") { onImportUrl() }
                        HorizontalDivider(color = MenuBlue.copy(alpha = 0.25f))
                        Text(stringResource(R.string.menu_groups), color = MenuBlue, fontWeight = FontWeight.Bold)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            groups.forEach { group ->
                                MenuEntry(group, selectedGroup == group, icon = "📁") { onSelectGroup(group) }
                            }
                        }
                    }
                    "program" -> MenuEntry(stringResource(R.string.menu_open_epg), icon = "🗓️") { onOpenEpg() }
                    "diagnostics" -> NebulaDiagnosticsScreen(modifier = Modifier.fillMaxWidth())
                    "alarm" -> NebulaAlarmSettingsPanel(modifier = Modifier.fillMaxWidth())
                    "timer" -> NebulaSleepTimerPanel(modifier = Modifier.fillMaxWidth().weight(1f), onClose = { page = "settings" })
                    "license" -> {
                        val licenseInfo = remember(page) { readNebulaLicenseDisplayInfo(context) }
                        val appVersion = remember(context) {
                            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "—" }
                                .getOrDefault("—")
                        }
                        val isPersonal = BuildConfig.PERSONAL_EDITION
                        Text(stringResource(R.string.menu_license).uppercase(), color = MenuBlue, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.menu_license_hint), color = MenuMuted)
                        Spacer(Modifier.height(6.dp))
                        Column(
                            Modifier.fillMaxWidth().background(MenuPanel, RoundedCornerShape(14.dp)).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                if (licenseInfo.activated) "✓ " + stringResource(R.string.license_status_active) else if (licenseInfo.expired) stringResource(R.string.license_status_expired) else stringResource(R.string.license_status_inactive),
                                color = if (licenseInfo.activated) Color(0xFF63D99A) else Color(0xFFFF8A80),
                                fontWeight = FontWeight.Bold
                            )
                            HorizontalDivider(color = MenuBlue.copy(alpha = 0.25f))
                            LicenseInfoRow(stringResource(R.string.license_product), stringResource(R.string.app_name))
                            LicenseInfoRow(stringResource(R.string.license_type), licenseInfo.licenseType)
                            licenseInfo.validUntil?.let { expiry ->
                                LicenseInfoRow(stringResource(if (licenseInfo.expired) R.string.license_expired_on else R.string.license_valid_until), expiry)
                            }
                            LicenseInfoRow(stringResource(R.string.about_edition), stringResource(if (isPersonal) R.string.edition_personal else R.string.edition_share))
                            LicenseInfoRow(stringResource(R.string.about_version), appVersion)
                        }
                        Text(
                            stringResource(R.string.license_readonly_note),
                            color = MenuMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    "about" -> {
                        val appVersion = remember(context) {
                            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "—" }
                                .getOrDefault("—")
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.app_name), color = MenuBlue, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.about_tagline), color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.menu_about_hint), color = MenuMuted)
                            Column(Modifier.fillMaxWidth().background(MenuPanel, RoundedCornerShape(14.dp)).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                LicenseInfoRow(stringResource(R.string.about_version), appVersion)
                                LicenseInfoRow(stringResource(R.string.about_edition), stringResource(if (BuildConfig.PERSONAL_EDITION) R.string.edition_personal else R.string.edition_share))
                                LicenseInfoRow(stringResource(R.string.about_developer), "Andre Schlüter")
                            }
                            Text(stringResource(R.string.about_acknowledgements_title), color = MenuBlue, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.about_acknowledgements_intro), color = MenuMuted)
                            listOf(
                                "AndroidX & Jetpack Compose" to stringResource(R.string.about_lib_androidx),
                                "AndroidX Media3 (ExoPlayer)" to stringResource(R.string.about_lib_media3),
                                "Room" to stringResource(R.string.about_lib_room),
                                "Coil" to stringResource(R.string.about_lib_coil),
                                "LibVLC" to stringResource(R.string.about_lib_libvlc),
                                "Apache Commons Compress" to stringResource(R.string.about_lib_compress),
                                "XZ for Java" to stringResource(R.string.about_lib_xz),
                                "Zip4j" to stringResource(R.string.about_lib_zip4j),
                                "Junrar" to stringResource(R.string.about_lib_junrar),
                                "FileContainer – iAdb API" to stringResource(R.string.about_lib_iadb)
                            ).forEach { (name, purpose) ->
                                Column(Modifier.fillMaxWidth().background(MenuPanel, RoundedCornerShape(10.dp)).padding(11.dp)) {
                                    Text(name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(purpose, color = MenuMuted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Text(stringResource(R.string.about_licenses_note), color = MenuMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    else -> {
                        MenuEntry(stringResource(R.string.menu_settings), icon = "⚙️") { page = "settings" }
                        MenuEntry(stringResource(R.string.menu_license), icon = "🔐") { page = "license" }
                        MenuEntry(stringResource(R.string.menu_about), icon = "ℹ️") { page = "about" }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.app_name), color = MenuMuted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun MenuEntry(label: String, selected: Boolean = false, enabled: Boolean = true, icon: String = "•", flagRes: Int? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) Color(0xFF071A28) else MenuPanel, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (flagRes != null) Image(painter = painterResource(flagRes), contentDescription = null, modifier = Modifier.width(34.dp).height(23.dp)) else Text(icon, modifier = Modifier.width(34.dp), fontSize = 20.sp)
        if (selected) Text("✓", color = MenuBlue, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 10.dp))
        Text(label, color = when { !enabled -> MenuMuted.copy(alpha = 0.55f); selected -> MenuBlue; else -> Color.White },
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f))
        if (!enabled) Text("•", color = MenuMuted)
    }
}


@Composable
private fun LicenseInfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MenuMuted)
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}
