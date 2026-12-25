package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun NebulaBrowserSourceDialog(snapshot: BrowserDomSnapshot, message: String?, exporting: Boolean,
                                       onClose: () -> Unit, onCopy: (String) -> Unit, onExport: () -> Unit) {
    var page by remember(snapshot) { mutableIntStateOf(0) }
    var search by remember(snapshot) { mutableStateOf("") }
    var hit by remember(snapshot) { mutableIntStateOf(-1) }
    var searched by remember(snapshot) { mutableStateOf(false) }
    val count = BrowserSourcePolicy.pageCount(snapshot.text)
    val part = remember(snapshot, page) { BrowserSourcePolicy.page(snapshot.text, page) }
    val scroll = key(page, snapshot) { rememberScrollState() }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF080B12)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.browser_source_title), fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), color = Color(0xFF00A8FF))
                    TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
                }
                Text(stringResource(R.string.browser_source_dom_label), color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.browser_source_original_unavailable), color = Color(0xFF9AA9B8), fontSize = 13.sp)
                Text(stringResource(R.string.browser_source_note), color = Color(0xFF9AA9B8), fontSize = 11.sp)
                if (snapshot.truncated) Text(stringResource(R.string.browser_source_truncated), color = Color(0xFFFFB74D), fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = search, onValueChange = { search = it.take(160); searched = false; hit = -1 },
                        modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text(stringResource(R.string.action_search)) })
                    TextButton(enabled = search.isNotBlank(), onClick = {
                        val from = if(hit >= 0) hit + search.length else page * BrowserSourcePolicy.PAGE_CHARS
                        hit = snapshot.text.indexOf(search, from.coerceAtMost(snapshot.text.length), ignoreCase = true)
                        if (hit < 0 && from > 0) hit = snapshot.text.indexOf(search, ignoreCase = true)
                        searched = true
                        if (hit >= 0) page = (hit / BrowserSourcePolicy.PAGE_CHARS).coerceIn(0, count - 1)
                    }) { Text(stringResource(R.string.action_search)) }
                }
                if (searched) Text(if(hit < 0) stringResource(R.string.browser_source_not_found) else stringResource(R.string.browser_source_found, hit + 1),
                    color = Color(0xFF9AA9B8), fontSize = 12.sp)
                Surface(Modifier.weight(1f).fillMaxWidth(), color = Color.Black) {
                    Box(Modifier.fillMaxSize().verticalScroll(scroll).padding(10.dp)) {
                        SelectionContainer {
                            Text(part, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Color.White)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { page-- }, enabled = page > 0) { Text("◀") }
                    Text("${page + 1} / $count · ${snapshot.text.length}", color = Color(0xFF9AA9B8))
                    TextButton(onClick = { page++ }, enabled = page + 1 < count) { Text("▶") }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { onCopy(part) }) { Text(stringResource(R.string.browser_source_copy_page)) }
                    Button(onClick = { onCopy(snapshot.text) }) { Text(stringResource(R.string.browser_source_copy_all)) }
                    Button(onClick = onExport, enabled = !exporting) { Text(stringResource(R.string.browser_source_save)) }
                }
                if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(it, color = Color(0xFF9AA9B8), fontSize = 13.sp) }
            }
        }
    }
}
