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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dariondong.hamsky.R
import dev.dariondong.hamsky.notify.RealtimeNotifications
import dev.dariondong.hamsky.ui.components.QqBottomBar
import dev.dariondong.hamsky.ui.screens.CatalogScreen
import dev.dariondong.hamsky.ui.screens.DetailScreen
import dev.dariondong.hamsky.ui.screens.FeedScreen
import dev.dariondong.hamsky.ui.screens.HomeScreen
import dev.dariondong.hamsky.ui.screens.MapScreen
import dev.dariondong.hamsky.ui.screens.MeScreen
import dev.dariondong.hamsky.ui.screens.PassScreen
import dev.dariondong.hamsky.ui.theme.HamSkyTheme
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.util.PermissionSnapshot
import dev.dariondong.hamsky.util.readPermissions

@Composable
fun HamSkyRoot(viewModel: MainViewModel) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val news by viewModel.newsState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissions = remember(ui.permissionTick) { readPermissions(context) }
    var splashDone by remember { mutableStateOf(false) }
    var pendingTestNotification by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.bumpPermissionTick()
        if (granted && pendingTestNotification) {
            val posted = RealtimeNotifications.showTestNotification(context)
            pendingTestNotification = false
            viewModel.flash(if (posted) "测试通知已发送" else "无法发送通知，请检查通知权限")
        } else if (!granted) {
            pendingTestNotification = false
        }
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
    val sendTestNotification: () -> Unit = {
        if (permissions.notificationsEnabled) {
            val posted = RealtimeNotifications.showTestNotification(context)
            viewModel.flash(if (posted) "测试通知已发送" else "无法发送通知")
        } else {
            val needsRuntimePermission = Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            if (needsRuntimePermission) {
                pendingTestNotification = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                launchAppNotificationSettings(context)
            }
        }
    }

    var lastDetailNorad by remember { mutableStateOf<Int?>(null) }
    if (ui.selectedNorad != null) lastDetailNorad = ui.selectedNorad
    val detailUi = if (ui.selectedNorad != null || lastDetailNorad == null) {
        ui
    } else {
        ui.copy(selectedNorad = lastDetailNorad)
    }

    HamSkyTheme {
        BackHandler(
            enabled = ui.settings.onboardingCompleted &&
                (ui.aboutOpen || ui.mapOpen || ui.selectedNorad != null ||
                    ui.catalogOpen || ui.tab != AppTab.HOME),
        ) {
            when {
                ui.aboutOpen -> viewModel.closeAbout()
                ui.mapOpen -> viewModel.closeMap()
                ui.selectedNorad != null -> viewModel.closeSatellite()
                ui.catalogOpen -> viewModel.closeCatalog()
                else -> viewModel.selectTab(AppTab.HOME)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            AnimatedVisibility(
                visible = !ui.ready || !splashDone,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(240)),
            ) {
                NativeSplashScreen(onFinished = { splashDone = true })
            }

            AnimatedVisibility(
                visible = ui.ready && splashDone && !ui.settings.onboardingCompleted,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(200)),
            ) {
                OnboardingScreen(
                    settings = ui.settings,
                    onComplete = viewModel::completeOnboarding,
                )
            }

            AnimatedVisibility(
                visible = ui.ready && splashDone && ui.settings.onboardingCompleted,
                enter = fadeIn(tween(360)) + scaleIn(
                    initialScale = 0.97f,
                    animationSpec = tween(360),
                ),
                exit = fadeOut(tween(200)),
            ) {
                MainTabs(
                    ui = ui,
                    news = news,
                    viewModel = viewModel,
                    permissions = permissions,
                    onRequestNotificationPermission = requestNotificationPermission,
                    onOpenNotificationSettings = openNotificationSettings,
                    onOpenExactAlarmSettings = openExactAlarmSettings,
                    onTestNotification = sendTestNotification,
                    onFollowPopular = viewModel::followPopularActive,
                )
            }

            AnimatedVisibility(
                visible = ui.ready && splashDone && ui.settings.onboardingCompleted && ui.catalogOpen,
                enter = slideInHorizontally(tween(300)) { it } + fadeIn(tween(220)),
                exit = slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200)),
            ) {
                CatalogScreen(
                    ui = ui,
                    onBack = viewModel::closeCatalog,
                    onOpenSatellite = viewModel::openSatellite,
                    onToggleFavorite = viewModel::toggleFavorite,
                )
            }

            AnimatedVisibility(
                visible = ui.ready && splashDone && ui.settings.onboardingCompleted && ui.selectedNorad != null,
                enter = slideInHorizontally(tween(310)) { it } + fadeIn(tween(220)),
                exit = slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200)),
            ) {
                DetailScreen(
                    ui = detailUi,
                    onBack = viewModel::closeSatellite,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onOpenMap = viewModel::openMap,
                    onSubmitReport = { apiName, report, callsign, grid, onResult ->
                        viewModel.submitReport(apiName, report, callsign, grid, onResult)
                    },
                )
            }

            AnimatedVisibility(
                visible = ui.ready && splashDone && ui.settings.onboardingCompleted && ui.mapOpen && ui.selectedNorad != null,
                enter = slideInHorizontally(tween(300)) { it } + fadeIn(tween(220)),
                exit = slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200)),
            ) {
                MapScreen(
                    ui = detailUi,
                    onBack = viewModel::closeMap,
                )
            }

            AnimatedVisibility(
                visible = ui.ready && splashDone && ui.settings.onboardingCompleted && ui.aboutOpen,
                enter = slideInHorizontally(tween(300)) { it } + fadeIn(tween(220)),
                exit = slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200)),
            ) {
                AboutScreen(onBack = viewModel::closeAbout)
            }
        }
    }
}

@Composable
private fun MainTabs(
    ui: UiState,
    news: NewsState,
    viewModel: MainViewModel,
    permissions: PermissionSnapshot,
    onRequestNotificationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onTestNotification: () -> Unit,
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
        AnimatedContent(
            targetState = ui.tab,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                (
                    fadeIn(tween(200)) + slideInHorizontally(tween(240)) {
                        if (forward) it / 8 else -it / 8
                    }
                    ) togetherWith (
                    fadeOut(tween(140)) + slideOutHorizontally(tween(200)) {
                        if (forward) -it / 8 else it / 8
                    }
                    )
            },
            label = "tab-content",
        ) { tab ->
            when (tab) {
                AppTab.HOME -> HomeScreen(
                    ui = ui,
                    permissions = permissions,
                    onOpenCatalog = viewModel::openCatalog,
                    onOpenSatellite = viewModel::openSatellite,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onFollowPopular = onFollowPopular,
                    onOpenPassTab = { viewModel.selectTab(AppTab.PASS) },
                    onOpenMe = { viewModel.selectTab(AppTab.ME) },
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                )
                AppTab.PASS -> PassScreen(
                    ui = ui,
                    onOpenCatalog = viewModel::openCatalog,
                    onOpenSatellite = viewModel::openSatellite,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onRefresh = viewModel::refresh,
                    onTogglePassMuted = viewModel::togglePassMuted,
                )
                AppTab.FEED -> FeedScreen(
                    ui = ui,
                    news = news,
                    onAskAi = viewModel::askAi,
                    onAskActivities = viewModel::askActivities,
                    onOpenAiSettings = viewModel::openAiSettings,
                    onOpenSatellite = viewModel::openSatellite,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onRefreshReports = viewModel::refresh,
                    onRefreshNews = viewModel::refreshNews,
                    onTranslateNews = viewModel::translateNewsItem,
                )
                AppTab.ME -> MeScreen(
                    ui = ui,
                    permissions = permissions,
                    onRefresh = viewModel::refresh,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                    onSetNotifyEnabled = viewModel::setNotifyEnabled,
                    onSetNotifyAtStart = viewModel::setNotifyAtStart,
                    onSetNotifyActivity = viewModel::setNotifyActivity,
                    onSetLiveActivity = viewModel::setLiveActivityEnabled,
                    onPreviewLiveNotification = viewModel::previewLiveNotification,
                    onOpenAbout = viewModel::openAbout,
                    onSetSpaceTrack = viewModel::setSpaceTrack,
                    onSetCustomTleUrl = viewModel::setCustomTleUrl,
                    onTestNotification = onTestNotification,
                    onSetLeadMinutes = viewModel::setLeadMinutes,
                    onSetMinElevation = viewModel::setMinElevation,
                    onSetNotifyScope = viewModel::setNotifyScope,
                    onUpdateCallsign = viewModel::updateCallsign,
                    onUpdateLocation = viewModel::updateLocation,
                    onUpdateAvatar = viewModel::updateAvatar,
                    onClearAvatar = viewModel::clearAvatar,
                    onSetAiConfig = viewModel::setAiConfig,
                    onClearAiBriefing = viewModel::clearAiBriefing,
                    requestOpenAiDialog = ui.aiDialogRequested,
                    onAiDialogRequestConsumed = viewModel::consumeAiDialogRequest,
                )
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(Color(0xFF0B2237)),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.height(14.dp))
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
