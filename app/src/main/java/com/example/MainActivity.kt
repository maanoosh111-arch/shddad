package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.notifications.FloatingTopBarService
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SoundsScreen
import com.example.ui.theme.ShaddadTheme

private enum class ShaddadTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME(R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    QIBLA(R.string.nav_qibla, Icons.Rounded.Explore, Icons.Outlined.Explore, "nav_qibla"),
    SOUNDS(R.string.nav_sounds, Icons.Rounded.MusicNote, Icons.Outlined.MusicNote, "nav_sounds"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShaddadApp()
        }
    }
}

@Composable
private fun ShaddadApp(
    viewModel: ShaddadViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(ShaddadTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingEnableOverlayAfterSettings by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissionStatus()
        viewModel.syncLiveBarAndAlarmNow()
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.syncLiveBarAndAlarmNow()
        }
    }

    val requestOverlayPermission: () -> Unit = {
        pendingEnableOverlayAfterSettings = true
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            context.startActivity(intent)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setUiVisible(true)
                Lifecycle.Event.ON_STOP -> viewModel.setUiVisible(false)
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.refreshPermissionStatus()
                    if (pendingEnableOverlayAfterSettings && FloatingTopBarService.canDrawOverlays(context)) {
                        pendingEnableOverlayAfterSettings = false
                        viewModel.setFloatingOverlayEnabled(true)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Request notification permission politely on first launch (Android 13+) for the live top bar
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!askedOnce && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.notificationsGranted) {
            askedOnce = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.syncLiveBarAndAlarmNow()
        }
    }

    // Show user notices / audio cache feedback in Snackbar
    val noticeMessage = state.userNotice ?: state.playback.statusMessage
    LaunchedEffect(noticeMessage) {
        if (!noticeMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(noticeMessage)
            viewModel.clearUserNotice()
        }
    }

    // Back from secondary tabs returns to Home tab cleanly
    if (currentTab != ShaddadTab.HOME) {
        BackHandler { currentTab = ShaddadTab.HOME }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ShaddadTheme(themeMode = state.preferences.themeMode) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 840.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                ShaddadTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useNavRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                            ) {
                                ShaddadTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                ShaddadTab.HOME -> HomeScreen(
                                    state = state,
                                    onSelectCounterMode = viewModel::setIqamahCounterMode,
                                    onToggleCounterMode = viewModel::toggleIqamahCounterMode,
                                    onToggleFloatingOverlay = {
                                        val currentlyOn = state.preferences.floatingOverlayEnabled &&
                                            FloatingTopBarService.canDrawOverlays(context)
                                        if (currentlyOn) {
                                            viewModel.setFloatingOverlayEnabled(false)
                                        } else if (FloatingTopBarService.canDrawOverlays(context)) {
                                            viewModel.setFloatingOverlayEnabled(true)
                                        } else {
                                            requestOverlayPermission()
                                        }
                                    },
                                    onOpenSoundsTab = { currentTab = ShaddadTab.SOUNDS },
                                    onStartSimulation = viewModel::startSimulationPreview,
                                    onEndAdhanNow = viewModel::markAdhanEndedNow,
                                    onStopSimulation = viewModel::stopSimulationPreview,
                                    onStopAudio = viewModel::stopAudio,
                                )
                                ShaddadTab.QIBLA -> QiblaScreen()
                                ShaddadTab.SOUNDS -> SoundsScreen(
                                    state = state,
                                    onSetAdhanAlertMode = viewModel::setAdhanAlertMode,
                                    onSetIqamahAlertMode = viewModel::setIqamahAlertMode,
                                    onSelectAdhanTrack = viewModel::selectAdhanTrack,
                                    onSelectIqamahTrack = viewModel::selectIqamahTrack,
                                    onCustomAudioSelected = viewModel::setCustomAudio,
                                    onPreviewTrack = viewModel::previewTrack,
                                    onPreviewCustom = viewModel::previewCustom,
                                    onDownloadTrack = viewModel::downloadTrack,
                                    onTestVibration = viewModel::testVibration,
                                )
                                ShaddadTab.SETTINGS -> SettingsScreen(
                                    state = state,
                                    onToggleTopLiveBar = { enabled ->
                                        if (enabled && !state.notificationsGranted) {
                                            requestNotifications()
                                        }
                                        viewModel.setTopLiveBarEnabled(enabled)
                                    },
                                    onToggleFloatingOverlay = { enabled ->
                                        if (enabled && !FloatingTopBarService.canDrawOverlays(context)) {
                                            requestOverlayPermission()
                                        } else {
                                            viewModel.setFloatingOverlayEnabled(enabled)
                                        }
                                    },
                                    onToggleInAppMiniBar = viewModel::setShowInAppMiniBar,
                                    onSetCounterMode = viewModel::setIqamahCounterMode,
                                    onSetAdhanDuration = viewModel::setAdhanDurationMinutes,
                                    onSetIqamahMinutes = viewModel::setIqamahMinutes,
                                    onSetMinuteOffset = viewModel::setMinuteOffset,
                                    onSetUse24Hour = viewModel::setUse24HourFormat,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSyncNow = viewModel::syncLiveBarAndAlarmNow,
                                    onRequestNotificationPermission = requestNotifications,
                                    onRequestOverlayPermission = requestOverlayPermission,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
