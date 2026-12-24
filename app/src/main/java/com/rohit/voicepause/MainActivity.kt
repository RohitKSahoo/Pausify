package com.rohit.voicepause

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rohit.voicepause.audio.SpeakerVerifier
import com.rohit.voicepause.ui.components.PausifyBottomNav
import com.rohit.voicepause.ui.components.PausifyHeader
import com.rohit.voicepause.ui.components.UpdateDialog
import com.rohit.voicepause.ui.screen.ActivityScreen
import com.rohit.voicepause.ui.screen.ControlsScreen
import com.rohit.voicepause.ui.screen.HomeScreen
import com.rohit.voicepause.ui.screen.Screen
import com.rohit.voicepause.ui.screen.SettingsScreen
import com.rohit.voicepause.ui.screen.VoiceEnrollmentScreen
import com.rohit.voicepause.ui.theme.BackgroundDark
import com.rohit.voicepause.ui.theme.PausifyRed
import com.rohit.voicepause.ui.theme.VoicePauseTheme
import com.rohit.voicepause.updater.UpdateCheckJobService
import com.rohit.voicepause.updater.UpdateCheckResult
import com.rohit.voicepause.updater.UpdateInfo
import com.rohit.voicepause.updater.UpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class AppOverlay {
    NONE,
    LIVE_MONITOR,
    ENROLLMENT
}

private enum class PendingPermissionAction {
    START_SERVICE,
    OPEN_ENROLLMENT
}

class MainActivity : ComponentActivity() {

    companion object {
        private const val TOGGLE_DEBOUNCE_MS = 750L
    }

    private var pendingAction: PendingPermissionAction? = null
    private var openEnrollmentCallback: (() -> Unit)? = null
    private var showPermissionDialogCallback: ((permanentlyDenied: Boolean) -> Unit)? = null
    private var showMessageCallback: ((message: String, openSettings: Boolean) -> Unit)? = null
    private var lastToggleTimeMs: Long = 0L
    private var notificationPromptedThisSession: Boolean = false
    private var pendingUpdateTrigger = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(UpdateCheckJobService.EXTRA_TRIGGER_UPDATE_CHECK, false)) {
            pendingUpdateTrigger.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        Settings.migrate(this)
        UpdateManager.cleanupOldApks(this)
        UpdateCheckJobService.schedule(this)
        if (intent?.getBooleanExtra(UpdateCheckJobService.EXTRA_TRIGGER_UPDATE_CHECK, false) == true) {
            pendingUpdateTrigger.value = true
        }

        setContent {
            VoicePauseTheme {
                val isRunning by VoiceMonitorService.isRunningFlow.collectAsState()
                val scope = rememberCoroutineScope()
                val snackbarHostState = remember { SnackbarHostState() }
                val lifecycleOwner = LocalLifecycleOwner.current

                var overlay by rememberSaveable { mutableStateOf(AppOverlay.NONE) }
                var permissionDialogState by remember { mutableStateOf<Boolean?>(null) }

                // In-app GitHub updater UI state
                var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
                var isCheckingUpdate by remember { mutableStateOf(false) }
                var downloadProgress by remember { mutableStateOf<Float?>(null) }
                var downloadError by remember { mutableStateOf<String?>(null) }
                var pendingApkFile by remember { mutableStateOf<File?>(null) }
                val triggerFromNotification by pendingUpdateTrigger

                fun runUpdateCheck(manual: Boolean, ignoreSkipped: Boolean = manual) {
                    if (isCheckingUpdate) return
                    isCheckingUpdate = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            UpdateManager.checkForUpdates(
                                this@MainActivity,
                                force = manual,
                                ignoreSkipped = ignoreSkipped
                            )
                        }
                        isCheckingUpdate = false
                        when (result) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                downloadError = null
                                downloadProgress = null
                                updateInfo = result.info
                            }
                            is UpdateCheckResult.UpToDate -> if (manual) {
                                snackbarHostState.showSnackbar("You're on the latest version (v${result.currentVersion})")
                            }
                            is UpdateCheckResult.Skipped -> if (manual) {
                                snackbarHostState.showSnackbar("Update v${result.latestVersion} was previously skipped")
                            }
                            is UpdateCheckResult.Error -> if (manual) {
                                snackbarHostState.showSnackbar(result.message)
                            }
                            is UpdateCheckResult.Cooldown -> Unit
                        }
                    }
                }

                // Silent startup check (respects 6h cooldown + ETag cache)
                LaunchedEffect(Unit) {
                    if (!pendingUpdateTrigger.value) {
                        runUpdateCheck(manual = false)
                    }
                }

                // Notification tap deep-link (cold start or warm onNewIntent)
                LaunchedEffect(triggerFromNotification) {
                    if (triggerFromNotification) {
                        pendingUpdateTrigger.value = false
                        runUpdateCheck(manual = true, ignoreSkipped = true)
                    }
                }

                // Auto-resume APK installation when returning from "Install unknown apps" settings.
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            val apk = pendingApkFile
                            if (apk != null && apk.exists() && UpdateManager.canRequestPackageInstalls(this@MainActivity)) {
                                pendingApkFile = null
                                UpdateManager.installApk(this@MainActivity, apk)
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val pages = remember { listOf(Screen.Home, Screen.Controls, Screen.Settings) }
                val pagerState = rememberPagerState(pageCount = { pages.size })

                DisposableEffect(Unit) {
                    openEnrollmentCallback = { overlay = AppOverlay.ENROLLMENT }
                    showPermissionDialogCallback = { permanentlyDenied ->
                        permissionDialogState = permanentlyDenied
                    }
                    showMessageCallback = { message, openSettings ->
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = message,
                                actionLabel = if (openSettings) "Settings" else null,
                                duration = SnackbarDuration.Long
                            )
                            if (openSettings && result == SnackbarResult.ActionPerformed) {
                                openAppSettings()
                            }
                        }
                    }
                    onDispose {
                        openEnrollmentCallback = null
                        showPermissionDialogCallback = null
                        showMessageCallback = null
                    }
                }

                // Back returns from overlay first, then back to Home tab before exiting.
                BackHandler(enabled = overlay != AppOverlay.NONE || pagerState.currentPage != 0) {
                    if (overlay != AppOverlay.NONE) {
                        overlay = AppOverlay.NONE
                    } else {
                        scope.launch { pagerState.animateScrollToPage(0) }
                    }
                }

                Scaffold(
                    containerColor = BackgroundDark,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (overlay == AppOverlay.NONE) {
                            PausifyBottomNav(
                                currentRoute = pages[pagerState.currentPage].route,
                                onItemSelected = { screen ->
                                    val targetIndex = pages.indexOf(screen)
                                    if (targetIndex != -1) {
                                        scope.launch {
                                            pagerState.animateScrollToPage(targetIndex)
                                        }
                                    }
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(BackgroundDark)
                            .then(
                                if (overlay == AppOverlay.NONE) {
                                    Modifier.padding(innerPadding)
                                } else {
                                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                                }
                            )
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Keep brand header pinned while HorizontalPager pages swipe underneath
                            PausifyHeader()

                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                // Keep all 3 tabs composed so switching away from Home never destroys
                                // the Filament Scene/SurfaceView (fixes native crash on tab switch).
                                // All screens observe Settings.settingsVersion reactively so no stale cache.
                                beyondViewportPageCount = 2,
                                userScrollEnabled = overlay == AppOverlay.NONE
                            ) { pageIndex ->
                                when (pages[pageIndex]) {
                                    Screen.Home -> {
                                        HomeScreen(
                                            isRunning = isRunning,
                                            onToggleService = {
                                                handleServiceToggle(isRunning)
                                            }
                                        )
                                    }

                                    Screen.Controls -> {
                                        ControlsScreen(
                                            onOpenActivity = {
                                                overlay = AppOverlay.LIVE_MONITOR
                                            }
                                        )
                                    }

                                    Screen.Settings -> {
                                        SettingsScreen(
                                            isRunning = isRunning,
                                            onToggleService = {
                                                handleServiceToggle(isRunning)
                                            },
                                            onBack = {
                                                scope.launch { pagerState.animateScrollToPage(0) }
                                            },
                                            onNavigateToEnrollment = {
                                                requestMicPermissionFor(PendingPermissionAction.OPEN_ENROLLMENT)
                                            },
                                            isCheckingUpdate = isCheckingUpdate,
                                            onCheckForUpdates = {
                                                runUpdateCheck(manual = true, ignoreSkipped = true)
                                            }
                                        )
                                    }

                                    Screen.Activity -> Unit
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = overlay == AppOverlay.LIVE_MONITOR,
                            enter = slideInVertically(
                                initialOffsetY = { it },
                                animationSpec = tween(500)
                            ) + fadeIn(),
                            exit = slideOutVertically(
                                targetOffsetY = { it },
                                animationSpec = tween(500)
                            ) + fadeOut()
                        ) {
                            ActivityScreen(
                                onClose = {
                                    overlay = AppOverlay.NONE
                                },
                                onEndSession = {
                                    stopVoicePause()
                                    overlay = AppOverlay.NONE
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = overlay == AppOverlay.ENROLLMENT,
                            enter = slideInHorizontally(
                                initialOffsetX = { it },
                                animationSpec = tween(400)
                            ) + fadeIn(),
                            exit = slideOutHorizontally(
                                targetOffsetX = { it },
                                animationSpec = tween(400)
                            ) + fadeOut()
                        ) {
                            EnrollmentOverlay(
                                onBack = { overlay = AppOverlay.NONE }
                            )
                        }
                    }
                }

                updateInfo?.let { info ->
                    val readyFile = pendingApkFile?.takeIf { it.exists() }
                    UpdateDialog(
                        info = info,
                        downloadProgress = downloadProgress,
                        downloadError = downloadError,
                        downloadedReady = readyFile != null,
                        onUpdateOrInstall = {
                            if (readyFile != null) {
                                if (UpdateManager.canRequestPackageInstalls(this@MainActivity)) {
                                    pendingApkFile = null
                                    UpdateManager.installApk(this@MainActivity, readyFile)
                                } else {
                                    UpdateManager.openUnknownSourcesSettings(this@MainActivity)
                                }
                                return@UpdateDialog
                            }

                            downloadError = null
                            downloadProgress = 0f
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    UpdateManager.downloadApk(this@MainActivity, info) { progress ->
                                        downloadProgress = progress
                                    }
                                }
                                downloadProgress = null
                                res.onSuccess { file ->
                                    pendingApkFile = file
                                    if (UpdateManager.canRequestPackageInstalls(this@MainActivity)) {
                                        pendingApkFile = null
                                        UpdateManager.installApk(this@MainActivity, file)
                                    } else {
                                        UpdateManager.openUnknownSourcesSettings(this@MainActivity)
                                        snackbarHostState.showSnackbar("Allow installs from Pausify to continue updating.")
                                    }
                                }.onFailure { err ->
                                    downloadError = err.message ?: "Download failed."
                                }
                            }
                        },
                        onDownloadManual = {
                            UpdateManager.openReleaseInBrowser(this@MainActivity, info.downloadUrl ?: info.releasePageUrl)
                        },
                        onSkip = {
                            UpdateManager.skipVersion(this@MainActivity, info.latestVersion)
                            updateInfo = null
                            downloadError = null
                        },
                        onDismiss = {
                            updateInfo = null
                            downloadError = null
                        }
                    )
                }

                permissionDialogState?.let { permanentlyDenied ->
                    AlertDialog(
                        onDismissRequest = { permissionDialogState = null },
                        containerColor = Color(0xFF111111),
                        titleContentColor = Color.White,
                        textContentColor = Color(0xFFD1D1D1),
                        title = {
                            Text(
                                if (permanentlyDenied) "Microphone Permission Disabled"
                                else "Microphone Permission Required"
                            )
                        },
                        text = {
                            Text(
                                if (permanentlyDenied) {
                                    "Pausify needs microphone access to detect your voice. Please enable it in app settings."
                                } else {
                                    "Pausify uses your microphone on-device to detect speech and pause media playback. Audio is never uploaded."
                                }
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    permissionDialogState = null
                                    if (permanentlyDenied) {
                                        openAppSettings()
                                    } else {
                                        launchPendingPermissionRequest()
                                    }
                                }
                            ) {
                                Text(
                                    if (permanentlyDenied) "Open Settings" else "Allow",
                                    color = PausifyRed
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { permissionDialogState = null }) {
                                Text("Cancel", color = Color(0xFF9E9E9E))
                            }
                        }
                    )
                }
            }
        }
    }

    /**
     * Loads SpeakerVerifier lazily on Dispatchers.IO only while enrollment is open,
     * avoiding main-thread blocking on startup and duplicate ONNX sessions at rest.
     */
    @Composable
    private fun EnrollmentOverlay(onBack: () -> Unit) {
        val context = this
        var verifier by remember { mutableStateOf<SpeakerVerifier?>(null) }

        LaunchedEffect(Unit) {
            val candidate = SpeakerVerifier(context.applicationContext)
            try {
                withContext(Dispatchers.IO) {
                    candidate.initialize()
                }
                if (isActive) {
                    verifier = candidate
                } else {
                    withContext(NonCancellable + Dispatchers.IO) { candidate.release() }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) { candidate.release() }
                throw e
            }
        }

        DisposableEffect(Unit) {
            onDispose {
                verifier?.release()
                verifier = null
            }
        }

        val currentVerifier = verifier
        if (currentVerifier == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BackgroundDark),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = PausifyRed)
            }
        } else {
            VoiceEnrollmentScreen(
                speakerVerifier = currentVerifier,
                onBack = onBack
            )
        }
    }

    // ======================
    // PERMISSION & SERVICE
    // ======================

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val micGranted = permissions[Manifest.permission.RECORD_AUDIO] == true || hasRecordAudioPermission()
            val action = pendingAction
            pendingAction = null

            if (!micGranted) {
                val permanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
                    this,
                    Manifest.permission.RECORD_AUDIO
                )
                showPermissionDialogCallback?.invoke(permanentlyDenied)
                return@registerForActivityResult
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                action == PendingPermissionAction.START_SERVICE &&
                permissions[Manifest.permission.POST_NOTIFICATIONS] == false
            ) {
                showMessageCallback?.invoke(
                    "Notifications are off — monitoring runs without a shade status bar control.",
                    true
                )
            }

            executeAction(action)
        }

    private fun handleServiceToggle(isRunning: Boolean) {
        val now = System.currentTimeMillis()
        // Prevent rapid double-taps from triggering startForegroundService + stopService races (API 31+)
        if (now - lastToggleTimeMs < TOGGLE_DEBOUNCE_MS) return
        lastToggleTimeMs = now

        if (isRunning) {
            stopVoicePause()
        } else {
            requestMicPermissionFor(PendingPermissionAction.START_SERVICE)
        }
    }

    private fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    private fun requestMicPermissionFor(action: PendingPermissionAction) {
        pendingAction = action

        if (hasRecordAudioPermission()) {
            // Ask for notification permission at most once per session on Android 13+ when starting service
            if (action == PendingPermissionAction.START_SERVICE &&
                !notificationPromptedThisSession &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPromptedThisSession = true
                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                return
            }
            pendingAction = null
            executeAction(action)
            return
        }

        if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.RECORD_AUDIO)) {
            showPermissionDialogCallback?.invoke(false)
            return
        }

        launchPendingPermissionRequest()
    }

    private fun launchPendingPermissionRequest() {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (pendingAction == PendingPermissionAction.START_SERVICE &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    private fun executeAction(action: PendingPermissionAction?) {
        when (action) {
            PendingPermissionAction.START_SERVICE -> startVoicePauseInternal()
            PendingPermissionAction.OPEN_ENROLLMENT -> openEnrollmentCallback?.invoke()
            null -> Unit
        }
    }

    private fun startVoicePauseInternal() {
        if (!hasRecordAudioPermission()) {
            showPermissionDialogCallback?.invoke(true)
            return
        }

        val intent = Intent(this, VoiceMonitorService::class.java)
        try {
            ContextCompat.startForegroundService(this, intent)
        } catch (e: SecurityException) {
            showMessageCallback?.invoke("Microphone permission was revoked.", true)
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                showMessageCallback?.invoke(
                    "Unable to start monitoring in the current app state. Please try again.",
                    false
                )
            } else {
                showMessageCallback?.invoke("Could not start monitoring service: ${e.message}", false)
            }
        }
    }

    private fun stopVoicePause() {
        stopService(Intent(this, VoiceMonitorService::class.java))
    }

    private fun openAppSettings() {
        val intent = Intent(
            AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        startActivity(intent)
    }
}
