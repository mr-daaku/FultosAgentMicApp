package com.example

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.data.FultosSettings
import com.example.data.VoiceMode
import com.example.link.AgentStatus
import com.example.link.LinkConnectionPhase
import com.example.link.LinkErrorMapper
import com.example.link.PlanItem
import com.example.link.TranscriptEntry
import com.example.ui.home.HomeScreen
import com.example.ui.home.MicUiState
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.FultosTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w390dp-h844dp-xhdpi")
class FultosUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `disconnected home shows setup button when no PC saved`() {
        var openedSettings = false
        composeRule.setContent {
            FultosTheme {
                HomeScreen(
                    phase = LinkConnectionPhase.DISCONNECTED,
                    settings = FultosSettings(),
                    frame = null,
                    latencyMs = 0L,
                    actualFps = 0,
                    agentStatus = AgentStatus(),
                    history = emptyList(),
                    plan = emptyList(),
                    micState = MicUiState.IDLE,
                    micLevel = 0f,
                    errorBanner = null,
                    fullscreen = false,
                    contentPadding = PaddingValues(0.dp),
                    onConnectSaved = {},
                    onDisconnect = {},
                    onOpenSettings = { openedSettings = true },
                    onToggleFullscreen = {},
                    onMicPressStart = {},
                    onMicPressEnd = {},
                    onMicToggleTap = {},
                    onStopTask = {},
                    onSendTextCommand = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Not connected").assertIsDisplayed()
        composeRule.onNodeWithText("Phone aur PC same Wi-Fi/hotspot par hone chahiye").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_scan_connect_button").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_setup_button").performClick()
        assertTrue(openedSettings)
    }

    @Test
    fun `connected home displays HUD transcript sheet error toast and reconnecting banner`() {
        composeRule.setContent {
            FultosTheme {
                HomeScreen(
                    phase = LinkConnectionPhase.RECONNECTING,
                    settings = FultosSettings(serverIp = "192.168.1.42", port = 8766, pairingKey = "K7QM-92XD-4T8Z"),
                    frame = null,
                    latencyMs = 18L,
                    actualFps = 8,
                    agentStatus = AgentStatus(state = "working", task = "Opening Chrome", step = "2/4"),
                    history = listOf(
                        TranscriptEntry("2", "Chrome khol diya", isReply = true),
                        TranscriptEntry("1", "Chrome kholo", isReply = false),
                    ),
                    plan = listOf(
                        PlanItem(1, "Transcribe voice", "done"),
                        PlanItem(2, "Open Chrome", "doing"),
                    ),
                    micState = MicUiState.IDLE,
                    micLevel = 0.4f,
                    errorBanner = null,
                    toastMessage = LinkErrorMapper.friendlyMessage("NO_PROVIDER"),
                    toastIsError = true,
                    fullscreen = false,
                    contentPadding = PaddingValues(0.dp),
                    onConnectSaved = {},
                    onDisconnect = {},
                    onOpenSettings = {},
                    onToggleFullscreen = {},
                    onMicPressStart = {},
                    onMicPressEnd = {},
                    onMicToggleTap = {},
                    onStopTask = {},
                    onSendTextCommand = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_toast_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("reconnecting_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Opening Chrome • 2/4").assertIsDisplayed()
        composeRule.onNodeWithTag("transcript_strip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Plan Checklist").assertIsDisplayed()
        composeRule.onNodeWithText("Open Chrome").assertIsDisplayed()
    }

    @Test
    fun `qr scanner displays viewfinder hint torch cancel and paste controls`() {
        var cancelled = false
        composeRule.setContent {
            FultosTheme {
                com.example.ui.qr.QrScannerScreen(
                    hasCameraPermission = true,
                    isConnecting = false,
                    scannerError = "Ye Fultos pairing QR nahi hai.",
                    previewForceTorch = true,
                    onRequestPermission = {},
                    onUriScanned = {},
                    onCancel = { cancelled = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("qr_scanner_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_viewfinder").assertIsDisplayed()
        composeRule.onNodeWithText("PC par Settings > Link > Show QR kholo").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_torch_button").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_paste_link_button").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_error_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_cancel_button").performClick()
        assertTrue(cancelled)
    }

    @Test
    fun `settings auto formats key enables auto VAD mode and shows BAD_KEY error`() {
        var selectedVoiceMode: VoiceMode? = null
        var testedHost: String? = null
        var testedPort: Int? = null
        var scanClicked = false
        composeRule.setContent {
            FultosTheme {
                SettingsScreen(
                    settings = FultosSettings(),
                    phase = LinkConnectionPhase.DISCONNECTED,
                    monitors = emptyList(),
                    errorBanner = LinkErrorMapper.friendlyMessage("BAD_KEY"),
                    isMicTesting = false,
                    micTestLevel = 0f,
                    contentPadding = PaddingValues(0.dp),
                    onConnect = { _, _, _ -> },
                    onDisconnect = {},
                    onScanAndConnect = { scanClicked = true },
                    onTestReachability = { ip, port ->
                        testedHost = ip
                        testedPort = port
                    },
                    onForgetKey = {},
                    onSaveVoice = { mode, _ -> selectedVoiceMode = mode },
                    onSaveScreen = { _, _, _, _, _ -> },
                    onToggleMicTest = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_error_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_scan_connect_button").performClick()
        assertTrue(scanClicked)
        composeRule.onNodeWithTag("settings_tab_link").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_voice").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_about").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_ip_input").performTextInput("10.23.38.230:9001")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("9001").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_test_button").performClick()
        assertTrue(testedHost == "10.23.38.230" && testedPort == 9001)

        composeRule.onNodeWithTag("settings_key_input").performTextInput("k7qm92xd4t8z")
        composeRule.onNodeWithTag("settings_tab_voice").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_list").performScrollToNode(hasTestTag("settings_voice_card"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_mode_auto").performClick()
        assertTrue(selectedVoiceMode == VoiceMode.AUTO)

        composeRule.onNodeWithTag("settings_tab_screen").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_list").performScrollToNode(hasTestTag("settings_about_card"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_about_card").assertIsDisplayed()
    }
}


