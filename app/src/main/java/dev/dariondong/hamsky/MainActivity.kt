package dev.dariondong.hamsky

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import dev.dariondong.hamsky.notify.NotificationContract
import dev.dariondong.hamsky.ui.AppTab
import dev.dariondong.hamsky.ui.HamSkyRoot
import dev.dariondong.hamsky.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)
        setContent {
            HamSkyRoot(viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onForeground()
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val noradId = intent?.getIntExtra(NotificationContract.EXTRA_OPEN_NORAD, -1) ?: -1
        if (noradId > 0) {
            viewModel.openSatellite(noradId)
            return
        }
        val tab = intent?.getStringExtra(NotificationContract.EXTRA_OPEN_TAB)
        if (tab == NotificationContract.TAB_FEED) viewModel.openTab(AppTab.FEED)
    }
}
