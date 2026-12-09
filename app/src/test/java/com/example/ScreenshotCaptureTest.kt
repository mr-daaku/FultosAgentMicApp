package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.example.data.FultosSettings
import com.example.link.AgentStatus
import com.example.link.ConnectionEvent
import com.example.link.LinkConnectionPhase
import com.example.link.LinkErrorMapper
import com.example.link.MonitorInfo
import com.example.link.PlanItem
import com.example.link.TranscriptEntry
import com.example.ui.components.BurgundyGlowBackground
import com.example.ui.components.FultosTab
import com.example.ui.components.SlidingPillBottomNav
import com.example.ui.home.HomeScreen
import com.example.ui.home.MicUiState
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.FultosTheme
import com.example.ui.theme.FultosTokens
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.os.Looper
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotCaptureTest {

    private fun renderToPng(name: String, content: @Composable () -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        activity.setContent(content = content)
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        looper.idleFor(java.time.Duration.ofMillis(120))

        val root = activity.window.decorView
        val width = 780
        val height = 1688
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, width, height)
        looper.idleFor(java.time.Duration.ofMillis(120))

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        root.draw(canvas)

        val outDir = File("../docs/screens").apply { mkdirs() }
        FileOutputStream(File(outDir, name)).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        controller.pause().stop().destroy()
    }

    private fun syntheticPcFrame(): androidx.compose.ui.graphics.ImageBitmap {
        val bmp = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(22, 24, 34))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.rgb(36, 40, 58)
        c.drawRoundRect(36f, 36f, 924f, 470f, 18f, 18f, p)
        p.color = Color.rgb(168, 61, 90)
        c.drawRect(36f, 36f, 924f, 84f, p)
        p.color = Color.rgb(251, 239, 243)
        p.textSize = 26f
        c.drawText("FultosAgent Desktop  •  VS Code & Terminal", 60f, 68f, p)
        p.color = Color.rgb(123, 224, 168)
        p.textSize = 22f
        c.drawText("> git status   (clean working tree)", 68f, 145f, p)
        p.color = Color.rgb(201, 169, 179)
        c.drawText("> Running FultosAgent v0.5.0 on port 8766...", 68f, 195f, p)
        return bmp.asImageBitmap()
    }

    @Composable
    private fun PreviewShell(tab: FultosTab, showNav: Boolean = true, content: @Composable (PaddingValues) -> Unit) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            FultosTheme {
                BurgundyGlowBackground {
                    Scaffold(
                        containerColor = FultosTokens.BgDeep.copy(alpha = 0f),
                        bottomBar = { if (showNav) SlidingPillBottomNav(selectedTab = tab, onSelectTab = {}) },
                        modifier = Modifier.fillMaxSize(),
                        content = content,
                    )
                }
            }
        }
    }

    @Test
    fun captureAllVisualVerificationScreens() {
        val saved = FultosSettings(
            serverIp = "192.168.1.42",
            port = 8766,
            pairingKey = "K7QM-92XD-4T8Z",
            events = listOf(
                ConnectionEvent(1765190020000L, "sent 41 chunks, 131 200 bytes, last=3200"),
                ConnectionEvent(1765190000000L, "Connected to My PC (192.168.1.42)"),
                ConnectionEvent(1765189900000L, "BAD_KEY: Check PC status bar", isError = true),
            ),
        )
        val sampleHistory = listOf(
            TranscriptEntry("2", "Chrome khol diya hai, GitHub check kar raha hoon.", isReply = true),
            TranscriptEntry("1", "Chrome kholo aur GitHub check karo", isReply = false),
        )
        val samplePlan = listOf(
            PlanItem(1, "Transcribe voice command", "done"),
            PlanItem(2, "Open Chrome window", "doing"),
        )
        val frame = syntheticPcFrame()

        renderToPng("scanner_screen.png") {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                FultosTheme {
                    com.example.ui.qr.QrScannerScreen(
                        hasCameraPermission = true,
                        isConnecting = false,
                        scannerError = null,
                        previewForceTorch = true,
                        onRequestPermission = {},
                        onUriScanned = {},
                        onCancel = {},
                    )
                }
            }
        }

        renderToPng("home_disconnected.png") {
            PreviewShell(FultosTab.HOME) { pad ->
                HomeScreen(
                    phase = LinkConnectionPhase.DISCONNECTED,
                    settings = saved,
                    frame = null, latencyMs = 0L, actualFps = 0,
                    agentStatus = AgentStatus(), history = emptyList(), plan = emptyList(),
                    micState = MicUiState.IDLE, micLevel = 0f, errorBanner = null, fullscreen = false,
                    contentPadding = pad,
                    onConnectSaved = {}, onDisconnect = {}, onOpenSettings = {}, onToggleFullscreen = {},
                    onMicPressStart = {}, onMicPressEnd = {}, onMicToggleTap = {}, onStopTask = {}, onSendTextCommand = {},
                )
            }
        }

        renderToPng("home_connected.png") {
            PreviewShell(FultosTab.HOME) { pad ->
                HomeScreen(
                    phase = LinkConnectionPhase.CONNECTED,
                    settings = saved,
                    frame = frame, latencyMs = 14L, actualFps = 8,
                    agentStatus = AgentStatus(state = "working", task = "Opening Chrome", step = "2/4"),
                    history = sampleHistory, plan = samplePlan,
                    micState = MicUiState.IDLE, micLevel = 0f, errorBanner = null,
                    toastMessage = "Connected to My PC", toastIsError = false,
                    fullscreen = false, contentPadding = pad,
                    onConnectSaved = {}, onDisconnect = {}, onOpenSettings = {}, onToggleFullscreen = {},
                    onMicPressStart = {}, onMicPressEnd = {}, onMicToggleTap = {}, onStopTask = {}, onSendTextCommand = {},
                )
            }
        }

        renderToPng("home_connected_toast.png") {
            PreviewShell(FultosTab.HOME) { pad ->
                HomeScreen(
                    phase = LinkConnectionPhase.CONNECTED,
                    settings = saved,
                    frame = frame, latencyMs = 14L, actualFps = 8,
                    agentStatus = AgentStatus(state = "idle", task = "Ready", step = "0/0"),
                    history = sampleHistory, plan = samplePlan,
                    micState = MicUiState.IDLE, micLevel = 0f, errorBanner = null,
                    toastMessage = LinkErrorMapper.friendlyMessage("NO_PROVIDER"), toastIsError = true,
                    fullscreen = false, contentPadding = pad,
                    onConnectSaved = {}, onDisconnect = {}, onOpenSettings = {}, onToggleFullscreen = {},
                    onMicPressStart = {}, onMicPressEnd = {}, onMicToggleTap = {}, onStopTask = {}, onSendTextCommand = {},
                )
            }
        }

        renderToPng("home_recording.png") {
            PreviewShell(FultosTab.HOME) { pad ->
                HomeScreen(
                    phase = LinkConnectionPhase.CONNECTED,
                    settings = saved,
                    frame = frame, latencyMs = 12L, actualFps = 8,
                    agentStatus = AgentStatus(state = "listening", task = "Listening", step = "1/3"),
                    history = sampleHistory, plan = samplePlan,
                    micState = MicUiState.RECORDING, micLevel = 0.72f, errorBanner = null, fullscreen = false,
                    contentPadding = pad,
                    onConnectSaved = {}, onDisconnect = {}, onOpenSettings = {}, onToggleFullscreen = {},
                    onMicPressStart = {}, onMicPressEnd = {}, onMicToggleTap = {}, onStopTask = {}, onSendTextCommand = {},
                )
            }
        }

        renderToPng("home_fullscreen.png") {
            PreviewShell(FultosTab.HOME, showNav = false) { pad ->
                HomeScreen(
                    phase = LinkConnectionPhase.CONNECTED,
                    settings = saved,
                    frame = frame, latencyMs = 11L, actualFps = 12,
                    agentStatus = AgentStatus(state = "working", task = "Building project", step = "3/4"),
                    history = sampleHistory, plan = samplePlan,
                    micState = MicUiState.IDLE, micLevel = 0f, errorBanner = null, fullscreen = true,
                    contentPadding = pad,
                    onConnectSaved = {}, onDisconnect = {}, onOpenSettings = {}, onToggleFullscreen = {},
                    onMicPressStart = {}, onMicPressEnd = {}, onMicToggleTap = {}, onStopTask = {}, onSendTextCommand = {},
                )
            }
        }

        renderToPng("home_error.png") {
            PreviewShell(FultosTab.HOME) { pad ->
                HomeScreen(
                    phase = LinkConnectionPhase.DISCONNECTED,
                    settings = saved,
                    frame = null, latencyMs = 0L, actualFps = 0,
                    agentStatus = AgentStatus(), history = emptyList(), plan = emptyList(),
                    micState = MicUiState.IDLE, micLevel = 0f,
                    errorBanner = LinkErrorMapper.friendlyMessage("UNREACHABLE"),
                    fullscreen = false, contentPadding = pad,
                    onConnectSaved = {}, onDisconnect = {}, onOpenSettings = {}, onToggleFullscreen = {},
                    onMicPressStart = {}, onMicPressEnd = {}, onMicToggleTap = {}, onStopTask = {}, onSendTextCommand = {},
                )
            }
        }

        renderToPng("settings_screen.png") {
            PreviewShell(FultosTab.SETTINGS) { pad ->
                SettingsScreen(
                    settings = saved,
                    phase = LinkConnectionPhase.DISCONNECTED,
                    monitors = listOf(MonitorInfo(1, 1920, 1080, true), MonitorInfo(2, 2560, 1440, false)),
                    errorBanner = LinkErrorMapper.friendlyMessage("DISABLED"),
                    isMicTesting = true,
                    micTestLevel = 0.65f,
                    contentPadding = pad,
                    onConnect = { _, _, _ -> }, onDisconnect = {}, onForgetKey = {},
                    onSaveVoice = { _, _ -> }, onSaveScreen = { _, _, _, _, _ -> }, onToggleMicTest = {},
                )
            }
        }

        renderToPng("settings_screen_lower.png") {
            PreviewShell(FultosTab.SETTINGS) { pad ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .padding(bottom = pad.calculateBottomPadding()),
                ) {
                    com.example.ui.settings.ScreenSection(
                        settings = saved,
                        monitors = listOf(MonitorInfo(1, 1920, 1080, true), MonitorInfo(2, 2560, 1440, false)),
                        onSelectQuality = {}, onSelectFps = {}, onSelectMaxWidth = {}, onSelectMonitor = {}, onTogglePauseBackground = {},
                    )
                    com.example.ui.settings.AboutSection()
                }
            }
        }
    }
}

