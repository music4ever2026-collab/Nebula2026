package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import coil.compose.AsyncImage

@Composable
fun TvLogoGalleryDialog(
    channel: TvChannel,
    onDismiss: () -> Unit,
    onChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val logos = remember { TvLogoAssets.available(context) }
    var query by remember { mutableStateOf("") }
    val current = TvLogoAssets.manualFor(context, channel)
    var selected by remember(channel.name, channel.tvgId) { mutableStateOf(current) }
    val filtered = remember(logos, query) {
        logos.filter { it.substringBeforeLast('.').contains(query.trim(), ignoreCase = true) }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize(0.96f),
            color = Color(0xFF05080D),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.tv_logo_title), color = Color(0xFF087BFF),
                            fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        Text(channel.name, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                        if (channel.tvgId.isNotBlank()) {
                            Text(stringResource(R.string.tv_logo_channel_id, channel.tvgId), color = Color(0xFF9AA9B8),
                                style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = Color(0xFF69C9FF)) }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.tv_logo_search)) },
                    placeholder = { Text(stringResource(R.string.tv_logo_search_hint)) }
                )
                Button(
                    onClick = {
                        TvLogoAssets.clearManual(context, channel)
                        onChanged()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.tv_logo_auto_match)) }
                Text(
                    if (current == null) "Aktuell: automatische Erkennung"
                    else "Manuell zugeordnet: " + current.substringBeforeLast('.'),
                    color = Color(0xFF9AA9B8), style = MaterialTheme.typography.labelSmall
                )
                if (filtered.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.tv_logo_none), color = Color(0xFF9AA9B8))
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it }) { filename ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selected = filename
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (filename == selected) Color(0xFF08233B) else Color(0xFF0B111A)
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(9.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AsyncImage(
                                        model = "file:///android_asset/tvlogos/" + filename,
                                        contentDescription = filename,
                                        modifier = Modifier.size(66.dp)
                                    )
                                    Text(
                                        filename.substringBeforeLast('.'),
                                        color = if (filename == selected) Color(0xFF69C9FF) else Color.White,
                                        fontSize = 10.sp, maxLines = 2,
                                        fontWeight = if (filename == selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel), color = Color(0xFF9AA9B8))
                    }
                    Button(
                        enabled = selected != null,
                        onClick = {
                            selected?.let { filename ->
                                TvLogoAssets.assignManual(context, channel, filename)
                                onChanged()
                                onDismiss()
                            }
                        }
                    ) { Text(stringResource(R.string.action_close)) }
                }
            }
        }
    }
}
