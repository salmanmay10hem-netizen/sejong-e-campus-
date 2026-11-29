package kr.ecampus.agent

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kr.ecampus.agent.ui.PulseViewModel
import kr.ecampus.agent.ui.components.AmbientAuraBackground
import kr.ecampus.agent.ui.components.FloatingPulseDock
import kr.ecampus.agent.ui.components.MomentumBurstOverlay
import kr.ecampus.agent.ui.components.PulseTab
import kr.ecampus.agent.ui.screens.*
import kr.ecampus.agent.ui.theme.PulseColors
import kr.ecampus.agent.ui.theme.SejongPulseTheme

class MainActivity : ComponentActivity() {
    private val vm: PulseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
        handleDeepLink(intent)

        setContent {
            SejongPulseTheme {
                SejongPulseRoot(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        intent ?: return
        if (intent.getBooleanExtra("open_webview_login", false)) {
            vm.setShowWebViewLogin(true)
        }
        when (intent.getStringExtra("launch_tab")) {
            "focus" -> vm.launchFocusSpark(durationMinutes = 10)
            "plan" -> vm.selectTab(PulseTab.PLAN)
            "courses" -> vm.selectTab(PulseTab.COURSES)
            "gemini" -> vm.selectTab(PulseTab.GEMINI)
        }
    }
}

@Composable
private fun SejongPulseRoot(vm: PulseViewModel) {
    val currentTab by vm.currentTab.collectAsState()
    val energy by vm.energyLevel.collectAsState()
    val zenMode by vm.zenMode.collectAsState()
    val banner by vm.bannerMessage.collectAsState()
    val xpBurst by vm.xpBurst.collectAsState()
    val showSettings by vm.showSettings.collectAsState()
    val showWebView by vm.showWebViewLogin.collectAsState()
    val showBrainDump by vm.showBrainDump.collectAsState()
    val showGeminiConnect by vm.showGeminiConnect.collectAsState()
    val showGeminiWeb by vm.showGeminiWeb.collectAsState()
    val showQuickAdd by vm.showQuickAddTask.collectAsState()

    val accent = PulseColors.forEnergy(energy)

    LaunchedEffect(banner) {
        if (banner != null) {
            delay(4500L)
            vm.clearBanner()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PulseColors.CanvasOled)
    ) {
        AmbientAuraBackground(
            energy = energy,
            zenReducedMotion = zenMode
        )

        AnimatedContent(
            targetState = currentTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "tabTransition",
            modifier = Modifier.fillMaxSize()
        ) { tab ->
            when (tab) {
                PulseTab.PULSE -> PulseHomeScreen(vm)
                PulseTab.PLAN -> LiquidPlannerScreen(vm)
                PulseTab.FOCUS -> FocusStudioScreen(vm)
                PulseTab.COURSES -> EcampusHubScreen(vm)
                PulseTab.GEMINI -> GeminiTutorLabScreen(vm)
            }
        }

        // Dopamine-safe XP Momentum particle burst on step/sprint wins
        MomentumBurstOverlay(
            burstEventId = xpBurst.first,
            xpLabel = xpBurst.second,
            zenReducedMotion = zenMode
        )

        // Transient calm status pill banner
        AnimatedVisibility(
            visible = banner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 6.dp, start = 18.dp, end = 18.dp)
        ) {
            banner?.let { msg ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xEE111827))
                        .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .clickable { vm.clearBanner() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = msg,
                        color = PulseColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Floating Frosted Bottom Dock
        FloatingPulseDock(
            currentTab = currentTab,
            accent = accent,
            onSelect = { vm.selectTab(it) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        )

        if (showSettings) {
            SettingsSheetDialog(vm = vm, onDismiss = { vm.setShowSettings(false) })
        }
        if (showWebView) {
            SejongWebViewLoginDialog(
                onCookiesCaptured = { vm.onWebViewCookiesCaptured(it) },
                onDismiss = { vm.setShowWebViewLogin(false) }
            )
        }
        if (showBrainDump) {
            BrainDumpDialog(vm = vm, onDismiss = { vm.setShowBrainDump(false) })
        }
        if (showGeminiConnect) {
            ConnectGeminiDialog(vm = vm, onDismiss = { vm.setShowGeminiConnect(false) })
        }
        if (showGeminiWeb) {
            GeminiWebWorkspaceDialog(vm = vm, onDismiss = { vm.setShowGeminiWeb(false) })
        }
        if (showQuickAdd) {
            QuickAddTaskDialog(vm = vm, onDismiss = { vm.setShowQuickAddTask(false) })
        }
    }
}
