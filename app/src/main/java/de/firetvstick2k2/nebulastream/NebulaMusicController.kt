package de.firetvstick2k2.nebulastream

import android.content.ComponentName
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

@Composable
fun rememberNebulaMusicController(): MediaController? {
    val context = LocalContext.current
    val future = remember(context) {
        MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, NebulaMusicService::class.java))
        ).buildAsync()
    }
    var controller by remember(future) { mutableStateOf<MediaController?>(null) }
    DisposableEffect(future) {
        future.addListener({
            runCatching { controller = future.get() }
        }, context.mainExecutor)
        onDispose {
            MediaController.releaseFuture(future)
        }
    }
    return controller
}
