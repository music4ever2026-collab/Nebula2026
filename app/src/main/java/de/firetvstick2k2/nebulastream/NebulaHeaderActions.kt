package de.firetvstick2k2.nebulastream

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf

/** Module-owned actions rendered in the global NEBULA header. */
internal data class NebulaHeaderAction(val id: String, val content: @Composable () -> Unit)

internal object NebulaHeaderActionRegistry {
    private val byOwner = mutableStateMapOf<String, List<NebulaHeaderAction>>()
    val actions: List<NebulaHeaderAction> get() = byOwner.values.flatten()
    fun publish(owner: String, actions: List<NebulaHeaderAction>) { byOwner[owner] = actions }
    fun clear(owner: String) { byOwner.remove(owner) }
}

@Composable
internal fun PublishNebulaHeaderActions(owner: String, actions: List<NebulaHeaderAction>) {
    SideEffect { NebulaHeaderActionRegistry.publish(owner, actions) }
    DisposableEffect(owner) { onDispose { NebulaHeaderActionRegistry.clear(owner) } }
}
