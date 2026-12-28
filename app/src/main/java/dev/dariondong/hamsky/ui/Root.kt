package dev.dariondong.hamsky.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dariondong.hamsky.R
import dev.dariondong.hamsky.ui.components.QqBottomBar
import dev.dariondong.hamsky.ui.screens.CatalogScreen
import dev.dariondong.hamsky.ui.screens.DetailScreen
import dev.dariondong.hamsky.ui.screens.FeedScreen
import dev.dariondong.hamsky.ui.screens.HomeScreen
import dev.dariondong.hamsky.ui.screens.MeScreen
import dev.dariondong.hamsky.ui.screens.PassScreen
import dev.dariondong.hamsky.ui.theme.HamSkyTheme
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.ui.theme.QqBlueDeep
import dev.dariondong.hamsky.ui.theme.QqSky
import dev.dariondong.hamsky.util.PermissionSnapshot
import dev.dariondong.hamsky.util.readPermissions

@Composable
fun HamSkyRoot(viewModel: MainViewModel) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissions = remember(ui.permissionTick) { readPermissions(context) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.bumpPermissionTick()
    }

    val requestNotificationPermission: () -> Unit = {
        val needsRuntimePermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsRuntimePermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchAppNotificationSettings(context)
        }
    }
    val openNotificationSettings: () -> Unit = { launchAppNotificationSettings(context) }
    val openExactAlarmSettings: () -> Unit = { launchExactAlarmSettings(context) }

    HamSkyTheme {
        BackHandler(
            enabled = ui.selectedNorad != null || ui.catalogOpen || ui.tab != AppTab.HOME,
        ) {
            when {
                ui.selectedNorad != null -> viewModel.closeSatellite()
                ui.catalogOpen -> viewModel.closeCatalog()
                else -> viewModel.selectTab(AppTab.HOME)
            }
        }

        when {
            !ui.ready -> LoadingScreen()
            ui.selectedNorad != null -> DetailScreen(
                ui = ui,
                onBack = viewModel::closeSatellite,
                onToggleFavorite = viewModel::toggleFavorite,
            )
            ui.catalogOpen -> CatalogScreen(
                ui = ui,
                onBack = viewModel::closeCatalog,
                onOpenSatellite = viewModel::openSatellite,
                onToggleFavorite = viewModel::toggleFavorite,
            )
            else -> MainTabs(
                ui = ui,
                viewModel = viewModel,
                permissions = permissions,
                onRefresh = viewModel::refresh,
                onRequestNotificationPermission = requestNotificationPermission,
                onOpenNotificationSettings = openNotificationSettings,
                onOpenExactAlarmSettings = openExactAlarmSettings,
                onFollowPopular = viewModel::followPopularActive,
            )
        }
    }
}

@Composable
private fun MainTabs(
    ui: UiState,
    viewModel: MainViewModel,
    permissions: PermissionSnapshot,
    onRefresh: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onFollowPopular: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(ui.message) {
        val message = ui.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = message, withDismissAction = true)
        viewModel.clearMessage()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            QqBottomBar(selected = ui.tab) { tab -> viewModel.selectTab(tab) }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val screenModifier = Modifier.padding(padding)
        when (ui.tab) {
            AppTab.HOME -> HomeScreen(
                ui = ui,
                permissions = permissions,
                onOpenCatalog = viewModel::openCatalog,
                onOpenSatellite = viewModel::openSatellite,
                onToggleFavorite = viewModel::toggleFavorite,
                onFollowPopular = onFollowPopular,
                onRefresh = onRefresh,
                onOpenPassTab = { viewModel.selectTab(AppTab.PASS) },
                onOpenMe = { viewModel.selectTab(AppTab.ME) },
                onRequestNotificationPermission = onRequestNotificationPermission,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                modifier = screenModifier,
            )
            AppTab.PASS -> PassScreen(
                ui = ui,
                onOpenSatellite = viewModel::openSatellite,
                onToggleFavorite = viewModel::toggleFavorite,
                onRefresh = onRefresh,
                modifier = screenModifier,
            )
            AppTab.FEED -> FeedScreen(
                ui = ui,
                onAskAi = viewModel::askAi,
                onOpenAiSettings = viewModel::openAiSettings,
                onOpenSatellite = viewModel::openSatellite,
                onRefresh = onRefresh,
                modifier = screenModifier,
            )
            AppTab.ME -> MeScreen(
                ui = ui,
                permissions = permissions,
                onRefresh = onRefresh,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onSetNotifyEnabled = viewModel::setNotifyEnabled,
                onSetNotifyAtStart = viewModel::setNotifyAtStart,
                onSetLeadMinutes = viewModel::setLeadMinutes,
                onSetMinElevation = viewModel::setMinElevation,
                onSetNotifyScope = viewModel::setNotifyScope,
                onUpdateCallsign = viewModel::updateCallsign,
                onUpdateLocation = viewModel::updateLocation,
                onSetAiConfig = viewModel::setAiConfig,
                onClearAiBriefing = viewModel::clearAiBriefing,
                requestOpenAiDialog = ui.aiDialogRequested,
                onAiDialogRequestConsumed = viewModel::consumeAiDialogRequest,
                modifier = screenModifier,
            )
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(QqBlueDeep, QqBlue, QqSky))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_satellite),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(52.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "HamSky",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = "正在连接星空…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = QqBlue,
            )
        }
    }
}

private fun launchAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    runCatching { context.startActivity(intent) }
        .onFailure { launchAppDetails(context) }
}

private fun launchExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= 31) {
        val intent = Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.parse("package:${context.packageName}"),
        )
        runCatching { context.startActivity(intent) }
            .onFailure { launchAppDetails(context) }
    } else {
        launchAppDetails(context)
    }
}

private fun launchAppDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
