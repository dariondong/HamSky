package dev.dariondong.hamsky

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.dariondong.hamsky.ui.screens.DeskClockScreen
import dev.dariondong.hamsky.ui.theme.HamSkyTheme

/**
 * Landscape, always-on desk clock. The heavy pass calculation and the 3D
 * globe are self-contained here, so opening this screen does not disturb the
 * main app's navigation stack.
 */
class DeskClockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            HamSkyTheme(darkTheme = true) {
                DeskClockScreen(onClose = { finish() })
            }
        }
    }
}
