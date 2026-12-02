package de.firetvstick2k2.nebulastream

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.os.LocaleListCompat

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
    onSelectGroup: (String) -> Unit
) {
    var page by remember { mutableStateOf("home") }
    val context = LocalContext.current
    val currentLanguage = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        .substringBefore('-').ifBlank { "de" }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MenuBlack) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NEBULA", color = MenuBlue, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                        Text(
                            when (page) {
                                "settings" -> stringResource(R.string.menu_settings)
                                "media" -> stringResource(R.string.menu_media)
                                "program" -> stringResource(R.string.menu_program)
                                else -> stringResource(R.string.menu_title)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = { if (page == "home") onDismiss() else page = "home" }) {
                        Text(if (page == "home") stringResource(R.string.menu_close) else stringResource(R.string.menu_back), color = MenuBlue)
                    }
                }
                HorizontalDivider(color = MenuBlue.copy(alpha = 0.45f))
                when (page) {
                    "settings" -> {
                        Text(stringResource(R.string.menu_language), color = MenuBlue, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.menu_language_hint), color = MenuMuted)
                        listOf(
                            "de" to stringResource(R.string.language_german),
                            "en" to stringResource(R.string.language_english),
                            "ar" to stringResource(R.string.language_arabic),
                            "fr" to stringResource(R.string.language_french),
                            "tr" to stringResource(R.string.language_turkish)
                        ).forEach { (tag, label) ->
                            MenuEntry(label, selected = currentLanguage == tag) {
                                context.getSharedPreferences("nebula_settings", android.content.Context.MODE_PRIVATE)
                                    .edit().putString("app_language", tag).apply()
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                            }
                        }
                    }
                    "media" -> {
                        Text(stringResource(R.string.menu_playlists), color = MenuBlue, fontWeight = FontWeight.Bold)
                        if (playlists.isEmpty()) Text(stringResource(R.string.menu_no_playlists), color = MenuMuted)
                        playlists.forEach { playlist ->
                            MenuEntry(playlist.name + "  ·  " + playlist.channels.size, activePlaylistId == playlist.id) {
                                onSelectPlaylist(playlist)
                            }
                        }
                        MenuEntry(stringResource(R.string.menu_import_file)) { onImportFile() }
                        MenuEntry(stringResource(R.string.menu_import_url)) { onImportUrl() }
                        HorizontalDivider(color = MenuBlue.copy(alpha = 0.25f))
                        Text(stringResource(R.string.menu_groups), color = MenuBlue, fontWeight = FontWeight.Bold)
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(groups) { group -> MenuEntry(group, selectedGroup == group) { onSelectGroup(group) } }
                        }
                    }
                    "program" -> MenuEntry(stringResource(R.string.menu_open_epg)) { onOpenEpg() }
                    else -> {
                        MenuEntry(stringResource(R.string.menu_media)) { page = "media" }
                        MenuEntry(stringResource(R.string.menu_program)) { page = "program" }
                        MenuEntry(stringResource(R.string.menu_settings)) { page = "settings" }
                        HorizontalDivider(color = MenuBlue.copy(alpha = 0.25f))
                        Text(stringResource(R.string.menu_future), color = MenuBlue, fontWeight = FontWeight.Bold)
                        MenuEntry(stringResource(R.string.menu_browser), enabled = false) {}
                        MenuEntry(stringResource(R.string.menu_library), enabled = false) {}
                        MenuEntry(stringResource(R.string.menu_vpn), enabled = false) {}
                        Text(stringResource(R.string.menu_future_hint), color = MenuMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("NEBULA STREAM", color = MenuMuted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun MenuEntry(label: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) Color(0xFF071A28) else MenuPanel, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (selected) "✓  " else "  ", color = MenuBlue, fontWeight = FontWeight.Bold)
        Text(label, color = when { !enabled -> MenuMuted.copy(alpha = 0.55f); selected -> MenuBlue; else -> Color.White },
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f))
        if (!enabled) Text("•", color = MenuMuted)
    }
}
