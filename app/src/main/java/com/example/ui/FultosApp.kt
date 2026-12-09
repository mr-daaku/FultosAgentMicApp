package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.FultosViewModel
import com.example.link.LinkConnectionPhase
import com.example.ui.components.BurgundyGlowBackground
import com.example.ui.components.FultosTab
import com.example.ui.components.SlidingPillBottomNav
import com.example.ui.home.HomeScreen
import com.example.ui.qr.QrScannerScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.FultosTokens

@Composable
fun FultosApp(viewModel: FultosViewModel) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val frame by viewModel.screenFrame.collectAsStateWithLifecycle()
    val latencyMs by viewModel.latencyMs.collectAsStateWithLifecycle()
    val actualFps by viewModel.actualFps.collectAsStateWithLifecycle()
    val agentStatus by viewModel.agentStatus.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    val monitors by viewModel.monitors.collectAsStateWithLifecycle()
    val micState by viewModel.micState.collectAsStateWithLifecycle()
    val micLevel by viewModel.micLevel.collectAsStateWithLifecycle()
    val isMicTesting by viewModel.isMicTesting.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val toastIsError by viewModel.toastIsError.collectAsStateWithLifecycle()
    val probeStatus by viewModel.probeStatus.collectAsStateWithLifecycle()
    val scannerError by viewModel.scannerError.collectAsStateWithLifecycle()
    val isFallbackConnecting by viewModel.isFallbackConnecting.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(FultosTab.HOME) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var scannerOpen by rememberSaveable { mutableStateOf(false) }
    var pendingMicAction by rememberSaveable { mutableStateOf<String?>(null) }
    var hasCameraPermission by rememberSaveable {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            when (pendingMicAction) {
                "record" -> viewModel.startMicRecording()
                "toggle" -> viewModel.toggleMic()
                "test" -> viewModel.toggleMicTest()
            }
        } else {
            viewModel.setPermissionDeniedError()
        }
        pendingMicAction = null
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }

    fun openQrScanner() {
        viewModel.clearScannerError()
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasCameraPermission = granted
        scannerOpen = true
        if (!granted) cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun withMicPermission(actionTag: String, block: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) block() else {
            pendingMicAction = actionTag
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackground()
                Lifecycle.Event.ON_START -> {
                    hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    viewModel.onAppForeground()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val keepScreenOn = (phase == LinkConnectionPhase.CONNECTED && currentTab == FultosTab.HOME) || fullscreen
    DisposableEffect(keepScreenOn) {
        val window = (context as? Activity)?.window
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    BackHandler(enabled = scannerOpen || fullscreen || currentTab == FultosTab.SETTINGS) {
        when {
            scannerOpen -> scannerOpen = false
            fullscreen -> fullscreen = false
            else -> currentTab = FultosTab.HOME
        }
    }

    if (scannerOpen) {
        QrScannerScreen(
            hasCameraPermission = hasCameraPermission,
            isConnecting = isFallbackConnecting,
            scannerError = scannerError,
            onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            onUriScanned = { raw ->
                viewModel.connectFromQrUri(raw) {
                    scannerOpen = false
                    currentTab = FultosTab.HOME
                }
            },
            onCancel = { scannerOpen = false },
        )
        return
    }

    val showBottomNav = !fullscreen || currentTab != FultosTab.HOME || phase == LinkConnectionPhase.DISCONNECTED

    BurgundyGlowBackground {
        Scaffold(
            containerColor = FultosTokens.BgDeep.copy(alpha = 0f),
            bottomBar = {
                if (showBottomNav) {
                    SlidingPillBottomNav(
                        selectedTab = currentTab,
                        onSelectTab = { if (it != FultosTab.SETTINGS) viewModel.stopMicTest(); currentTab = it },
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { innerPadding ->
            val resolvedPadding = if (showBottomNav) innerPadding else PaddingValues(0.dp)
            when (currentTab) {
                FultosTab.HOME -> HomeScreen(
                    phase = phase, settings = settings, frame = frame, latencyMs = latencyMs, actualFps = actualFps,
                    agentStatus = agentStatus, history = history, plan = plan, micState = micState, micLevel = micLevel,
                    errorBanner = errorBanner, toastMessage = toastMessage, toastIsError = toastIsError,
                    fullscreen = fullscreen, contentPadding = resolvedPadding,
                    onConnectSaved = { viewModel.connectSaved() },
                    onDisconnect = { fullscreen = false; viewModel.disconnect() },
                    onScanAndConnect = ::openQrScanner,
                    onOpenSettings = { currentTab = FultosTab.SETTINGS },
                    onToggleFullscreen = { fullscreen = !fullscreen },
                    onDismissToast = { viewModel.dismissToast() },
                    onMicPressStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); withMicPermission("record") { viewModel.startMicRecording() } },
                    onMicPressEnd = { viewModel.stopMic(cancel = false) },
                    onMicToggleTap = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); withMicPermission("toggle") { viewModel.toggleMic() } },
                    onStopTask = { viewModel.sendStopTask() },
                    onSendTextCommand = { viewModel.sendTextCommand(it) },
                )
                FultosTab.SETTINGS -> SettingsScreen(
                    settings = settings, phase = phase, monitors = monitors, errorBanner = errorBanner,
                    probeStatus = probeStatus, isMicTesting = isMicTesting, micTestLevel = micLevel, contentPadding = resolvedPadding,
                    onConnect = { ip, port, key -> viewModel.connectWith(ip, port, key); currentTab = FultosTab.HOME },
                    onDisconnect = { viewModel.disconnect() },
                    onScanAndConnect = ::openQrScanner,
                    onTestReachability = { ip, port -> viewModel.testLinkReachability(ip, port) },
                    onScanLan = { onFound -> viewModel.scanLanForPc(onFound) },
                    onForgetKey = { viewModel.forgetSavedKey() },
                    onSaveVoice = { mode, lang -> viewModel.saveVoice(mode, lang) },
                    onSaveScreen = { q, fps, w, mon, bg -> viewModel.saveScreen(q, fps, w, mon, bg) },
                    onToggleMicTest = { withMicPermission("test") { viewModel.toggleMicTest() } },
                )
            }
        }
    }
}
