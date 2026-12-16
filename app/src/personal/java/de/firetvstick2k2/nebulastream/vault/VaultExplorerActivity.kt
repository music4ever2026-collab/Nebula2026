package de.firetvstick2k2.nebulastream.vault

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import de.firetvstick2k2.nebulastream.NebulaVaultExplorerScreen

class VaultExplorerActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!de.firetvstick2k2.nebulastream.BuildConfig.PERSONAL_EDITION) {
            finish()
            return
        }
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF00A8FF),
                background = Color.Black,
                surface = Color(0xFF080B12),
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                NebulaVaultExplorerScreen()
            }
        }
    }
}
