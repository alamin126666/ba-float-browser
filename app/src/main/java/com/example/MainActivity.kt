package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.navigation.MainDestination
import com.example.core.permissions.PermissionHelper
import com.example.core.security.AppLockManager
import com.example.core.security.UrlSecurityValidator
import com.example.features.browser.BrowserScreen
import com.example.features.browser.BrowserViewModel
import com.example.features.floating.FloatingScreen
import com.example.features.floating.FloatingViewModel
import com.example.features.home.HomeScreen
import com.example.features.home.HomeViewModel
import com.example.features.library.LibraryScreen
import com.example.features.library.LibraryViewModel
import com.example.features.settings.SettingsScreen
import com.example.features.settings.SettingsViewModel
import com.example.features.splitview.SplitViewScreen
import com.example.features.splitview.SplitViewViewModel
import com.example.ui.components.AppLockGateScreen
import com.example.ui.components.FloatBottomNavigationBar
import com.example.ui.components.FloatNavigationRail
import com.example.ui.components.FullScreenVideoOverlay
import com.example.ui.components.OverlayPermissionDialog
import com.example.ui.theme.CanvasBackground
import com.example.ui.theme.FloatBrowserTheme

class MainActivity : FragmentActivity() {

    companion object {
        const val EXTRA_OPEN_BROWSER_URL = "extra_open_browser_url"
    }

    private var isInPipMode by mutableStateOf(false)
    private val pendingIncomingUrl = mutableStateOf<String?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelper.hasNotificationPermission(this)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val appContainer = (application as FloatBrowserApplication).container

        setContent {
            FloatBrowserTheme {
                FloatBrowserRoot(
                    activity = this,
                    container = appContainer,
                    isInPipMode = isInPipMode,
                    incomingUrl = pendingIncomingUrl.value,
                    onConsumeIncomingUrl = { pendingIncomingUrl.value = null },
                    onEnterPip = { enterBrowserPipMode() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val fromExtra = intent.getStringExtra(EXTRA_OPEN_BROWSER_URL)
        val fromData = if (intent.action == Intent.ACTION_VIEW) intent.dataString else null
        val candidate = fromExtra ?: fromData
        if (!candidate.isNullOrBlank() && UrlSecurityValidator.isAllowedWebNavigation(candidate)) {
            pendingIncomingUrl.value = candidate
        }
    }

    private fun enterBrowserPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
                .onFailure {
                    Toast.makeText(this, "Picture-in-Picture unavailable on this device", Toast.LENGTH_SHORT).show()
                }
        } else {
            Toast.makeText(this, "Picture-in-Picture requires Android 8.0+", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun FloatBrowserRoot(
    activity: FragmentActivity,
    container: AppContainer,
    isInPipMode: Boolean,
    incomingUrl: String?,
    onConsumeIncomingUrl: () -> Unit,
    onEnterPip: () -> Unit
) {
    val prefs by container.preferencesDataStore.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = container.browserManager.currentPreferences
    )
    val floatingWindows by container.floatingWindowManager.windows.collectAsStateWithLifecycle()
    val fullScreenVideo by container.videoPlayerManager.fullScreenState.collectAsStateWithLifecycle()

    val lockRequired = prefs.biometricLockEnabled || prefs.pinLockHash.isNotEmpty()
    var isUnlocked by remember { mutableStateOf(false) }
    var showOverlayDialog by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest: MainDestination = when {
        backStackEntry?.destination?.hasRoute<MainDestination.Browser>() == true -> MainDestination.Browser
        backStackEntry?.destination?.hasRoute<MainDestination.Floating>() == true -> MainDestination.Floating
        backStackEntry?.destination?.hasRoute<MainDestination.Library>() == true -> MainDestination.Library
        backStackEntry?.destination?.hasRoute<MainDestination.Settings>() == true -> MainDestination.Settings
        backStackEntry?.destination?.hasRoute<MainDestination.SplitView>() == true -> MainDestination.SplitView
        else -> MainDestination.Home
    }

    // Handle external http/https VIEW intents or "Open in Full Browser" from FloatingWindowService
    LaunchedEffect(incomingUrl) {
        if (!incomingUrl.isNullOrBlank()) {
            container.browserManager.createTab(url = incomingUrl, makeActive = true)
            navController.navigate(MainDestination.Browser) {
                launchSingleTop = true
            }
            onConsumeIncomingUrl()
        }
    }

    // Trigger BiometricPrompt automatically if enabled on initial lock
    LaunchedEffect(lockRequired, isUnlocked) {
        if (lockRequired && !isUnlocked && prefs.biometricLockEnabled && AppLockManager.canUseBiometric(activity)) {
            AppLockManager.promptBiometric(
                activity = activity,
                onSuccess = { isUnlocked = true },
                onError = { msg -> Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show() }
            )
        }
    }

    if (lockRequired && !isUnlocked) {
        AppLockGateScreen(
            biometricEnabled = prefs.biometricLockEnabled && AppLockManager.canUseBiometric(activity),
            hasPinLock = prefs.pinLockHash.isNotEmpty(),
            onRequestBiometric = {
                AppLockManager.promptBiometric(
                    activity = activity,
                    onSuccess = { isUnlocked = true },
                    onError = { msg -> Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show() }
                )
            },
            onVerifyPin = { entered ->
                AppLockManager.verifyPin(entered, prefs.pinLockHash, prefs.pinLockSalt)
            },
            onUnlocked = { isUnlocked = true }
        )
        return
    }

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(
            container.preferencesDataStore,
            container.browserRepository,
            container.browserManager,
            container.floatingWindowManager
        )
    )
    val browserViewModel: BrowserViewModel = viewModel(
        factory = BrowserViewModel.Factory(
            activity.applicationContext,
            container.preferencesDataStore,
            container.browserRepository,
            container.browserManager,
            container.floatingWindowManager,
            container.videoPlayerManager
        )
    )
    val floatingViewModel: FloatingViewModel = viewModel(
        factory = FloatingViewModel.Factory(
            container.floatingWindowManager,
            container.preferencesDataStore,
            container.videoPlayerManager
        )
    )
    val splitViewModel: SplitViewViewModel = viewModel(
        factory = SplitViewViewModel.Factory(container.browserManager)
    )
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(
            container.browserRepository,
            container.downloadRepository,
            container.browserManager
        )
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            container.preferencesDataStore,
            container.browserRepository,
            container.browserManager
        )
    )

    fun navigateTopLevel(dest: MainDestination) {
        navController.navigate(dest) {
            popUpTo(MainDestination.Home) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isInPipMode) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier)
        ) {
            val useNavigationRail = maxWidth >= 600.dp && !isInPipMode && currentDest != MainDestination.SplitView
            val showBottomBar = !useNavigationRail && !isInPipMode && currentDest != MainDestination.SplitView

            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavigationRail) {
                    FloatNavigationRail(
                        currentDestination = currentDest,
                        onNavigate = ::navigateTopLevel
                    )
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = MainDestination.Home,
                            enterTransition = {
                                fadeIn(animationSpec = tween(210)) + scaleIn(
                                    initialScale = 0.975f,
                                    animationSpec = tween(210)
                                )
                            },
                            exitTransition = { fadeOut(animationSpec = tween(150)) },
                            popEnterTransition = {
                                fadeIn(animationSpec = tween(210)) + scaleIn(
                                    initialScale = 0.975f,
                                    animationSpec = tween(210)
                                )
                            },
                            popExitTransition = { fadeOut(animationSpec = tween(150)) }
                        ) {
                            composable<MainDestination.Home> {
                                HomeScreen(
                                    viewModel = homeViewModel,
                                    onOpenBrowserUrl = { url, incognito ->
                                        homeViewModel.openUrlInNewTab(url, incognito)
                                        navigateTopLevel(MainDestination.Browser)
                                    },
                                    onSelectExistingTab = { tabId ->
                                        homeViewModel.selectTab(tabId)
                                        navigateTopLevel(MainDestination.Browser)
                                    },
                                    onOpenFloatingSection = { navigateTopLevel(MainDestination.Floating) },
                                    onRequestOverlayPermission = { showOverlayDialog = true },
                                    onOpenSplitView = { navController.navigate(MainDestination.SplitView) },
                                    onOpenLibraryTab = { idx ->
                                        libraryViewModel.selectTab(idx)
                                        navigateTopLevel(MainDestination.Library)
                                    }
                                )
                            }

                            composable<MainDestination.Browser> {
                                BrowserScreen(
                                    viewModel = browserViewModel,
                                    onRequestOverlayPermission = { showOverlayDialog = true },
                                    onNavigateToSplitView = { navController.navigate(MainDestination.SplitView) },
                                    onNavigateToHome = { navigateTopLevel(MainDestination.Home) },
                                    onEnterPip = onEnterPip
                                )
                            }

                            composable<MainDestination.Floating> {
                                FloatingScreen(
                                    viewModel = floatingViewModel,
                                    onRequestOverlayPermission = { showOverlayDialog = true },
                                    onOpenSplitView = { navController.navigate(MainDestination.SplitView) },
                                    onEnterPip = onEnterPip
                                )
                            }

                            composable<MainDestination.Library> {
                                LibraryScreen(
                                    viewModel = libraryViewModel,
                                    onOpenUrl = { navigateTopLevel(MainDestination.Browser) },
                                    onSessionRestored = { navigateTopLevel(MainDestination.Browser) }
                                )
                            }

                            composable<MainDestination.Settings> {
                                SettingsScreen(
                                    viewModel = settingsViewModel,
                                    onOpenDownloadsLibrary = {
                                        libraryViewModel.selectTab(2)
                                        navigateTopLevel(MainDestination.Library)
                                    }
                                )
                            }

                            composable<MainDestination.SplitView>(
                                enterTransition = {
                                    slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(220))
                                },
                                exitTransition = {
                                    slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(180))
                                },
                                popEnterTransition = {
                                    fadeIn(tween(200))
                                },
                                popExitTransition = {
                                    slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(180))
                                }
                            ) {
                                SplitViewScreen(
                                    viewModel = splitViewModel,
                                    onBackToBrowser = { navController.popBackStack() }
                                )
                            }
                        }
                    }

                    if (showBottomBar) {
                        FloatBottomNavigationBar(
                            currentDestination = currentDest,
                            floatingCount = floatingWindows.size,
                            onNavigate = ::navigateTopLevel
                        )
                    }
                }
            }
        }

        // Fullscreen HTML5 Video Overlay + Gesture Controls
        FullScreenVideoOverlay(
            state = fullScreenVideo,
            gesturesEnabled = prefs.videoGesturesEnabled,
            gestureSensitivity = prefs.videoGestureSensitivity,
            onExecuteVideoJs = { script ->
                container.browserManager.activeTabId.value?.let { tabId ->
                    container.browserManager.executeVideoControlJs(tabId, script)
                }
            },
            onEnterPip = onEnterPip,
            onStartBackgroundAudio = {
                val activeTab = container.browserManager.tabs.value.firstOrNull {
                    it.id == container.browserManager.activeTabId.value
                }
                container.videoPlayerManager.startBackgroundAudioService(
                    title = activeTab?.title ?: "Video Playback",
                    url = activeTab?.url.orEmpty(),
                    isPlaying = true
                )
            },
            onExitFullScreen = { container.videoPlayerManager.exitFullScreen() }
        )

        if (showOverlayDialog) {
            OverlayPermissionDialog(
                onGrantClick = {
                    showOverlayDialog = false
                    activity.startActivity(PermissionHelper.buildOverlayPermissionIntent(activity))
                },
                onDismiss = { showOverlayDialog = false }
            )
        }
    }
}
