package com.slatelauncher

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slatelauncher.data.AppRepository
import com.slatelauncher.eink.OnyxEpdRefreshController
import com.slatelauncher.ui.components.SlateOutlinedButton
import com.slatelauncher.ui.theme.SlateColors
import com.slatelauncher.ui.theme.SlateTheme
import java.util.Locale

/**
 * Day-1 Palma 3 Device Spike Diagnostics.
 *
 * Verifies:
 * 1. Real screen metrics (`widthPixels x heightPixels`, `densityDpi`, computed 28-slot height in dp & mm).
 * 2. Default Home launcher persistence (`resolveActivity(CATEGORY_HOME)`).
 * 3. Live hardware `KeyEvent` codes (Volume Up, Volume Down, Left Function key).
 * 4. Onyx `EpdController` reflection probe on Palma 3's Android 16 ROM.
 * 5. Stylus `PointerType` / `TOOL_TYPE_STYLUS` detection.
 * 6. Total apps visible to `LauncherApps` (reveals BOOX frozen-app filtering).
 */
class DeviceSpikeActivity : ComponentActivity() {
    private val keyEvents = mutableStateListOf<String>()
    private var lastTouchProbe by mutableStateOf("Tap or touch stylus in the test box below")
    private var defaultHomeStatus by mutableStateOf("")
    private var visibleAppCount by mutableStateOf(0)

    private lateinit var appRepository: AppRepository
    private val epdController = OnyxEpdRefreshController()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appRepository = AppRepository(applicationContext)

        val metrics = resources.displayMetrics
        val railPx = (metrics.heightPixels * 0.58f)
        val slotPx = railPx / 28f
        val slotDp = slotPx / metrics.density
        val slotMm = (slotPx / metrics.ydpi.coerceAtLeast(1f)) * 25.4f
        val epdProbe = epdController.probe()

        refreshDynamicProbes()

        setContent {
            SlateTheme {
                DeviceSpikeScreen(
                    deviceSummary = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    displaySummary = "${metrics.widthPixels}×${metrics.heightPixels} px · ${metrics.densityDpi} dpi (density=${String.format(Locale.US, "%.2f", metrics.density)})",
                    railMathSummary = String.format(Locale.US, "28 slots below widget ≈ %.1f px / %.1f dp / %.2f mm each", slotPx, slotDp, slotMm),
                    defaultHomeStatus = defaultHomeStatus,
                    visibleAppCount = visibleAppCount,
                    epdFound = epdProbe.epdControllerFound,
                    epdMethods = epdProbe.availableMethods,
                    keyEvents = keyEvents,
                    lastTouchProbe = lastTouchProbe,
                    onTouchSample = { lastTouchProbe = it },
                    onOpenHomePicker = { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) },
                    onTestFullRefresh = {
                        epdController.requestFullRefresh(window.decorView) {
                            keyEvents.add(0, "EPD fallback flash triggered")
                        }
                    },
                    onClose = { finish() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDynamicProbes()
    }

    private fun refreshDynamicProbes() {
        appRepository.refresh()
        visibleAppCount = appRepository.apps.value.size
        val isDefault = appRepository.isDefaultHomeLauncher()
        val currentHome = appRepository.resolveCurrentHomePackage()
        defaultHomeStatus = if (isDefault) "YES ($currentHome)" else "NO (current: $currentHome)"
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = when (event.action) {
            KeyEvent.ACTION_DOWN -> "DOWN"
            KeyEvent.ACTION_UP -> "UP"
            else -> event.action.toString()
        }
        val name = KeyEvent.keyCodeToString(event.keyCode)
        keyEvents.add(0, "$action $name (code=${event.keyCode}, scan=${event.scanCode}, rep=${event.repeatCount})")
        if (keyEvents.size > 12) keyEvents.removeAt(keyEvents.lastIndex)

        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
private fun DeviceSpikeScreen(
    deviceSummary: String,
    displaySummary: String,
    railMathSummary: String,
    defaultHomeStatus: String,
    visibleAppCount: Int,
    epdFound: Boolean,
    epdMethods: List<String>,
    keyEvents: List<String>,
    lastTouchProbe: String,
    onTouchSample: (String) -> Unit,
    onOpenHomePicker: () -> Unit,
    onTestFullRefresh: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper)
            .systemBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Palma 3 Device Spike", color = SlateColors.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            SlateOutlinedButton("Close", onClick = onClose)
        }
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(SlateColors.Ink))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SpikeCard("Hardware & Display") {
                SpikeLine("Device", deviceSummary)
                SpikeLine("Metrics", displaySummary)
                SpikeLine("Rail math", railMathSummary)
                SpikeLine("LauncherApps", "$visibleAppCount visible launchable apps")
            }

            SpikeCard("Default Home Persistence") {
                SpikeLine("Slate is Home", defaultHomeStatus)
                Spacer(Modifier.height(6.dp))
                SlateOutlinedButton("Open Default Home Picker", onClick = onOpenHomePicker)
            }

            SpikeCard("Onyx EPD Controller Probe") {
                SpikeLine("EpdController", if (epdFound) "FOUND on ROM" else "Not present (using fallback)")
                if (epdMethods.isNotEmpty()) {
                    Text(
                        text = epdMethods.take(6).joinToString("\n"),
                        color = SlateColors.InkMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                }
                Spacer(Modifier.height(6.dp))
                SlateOutlinedButton("Test GC16 Refresh", onClick = onTestFullRefresh)
            }

            SpikeCard("Pointer & Stylus Probe") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .border(1.5.dp, SlateColors.Ink)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                onTouchSample("type=${down.type} · x=${down.position.x.toInt()}, y=${down.position.y.toInt()}")
                            }
                        }
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lastTouchProbe, color = SlateColors.Ink, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }

            SpikeCard("Live Hardware KeyEvent Log") {
                Text("Press Volume Up, Volume Down, or Left Key:", color = SlateColors.InkMuted, fontSize = 11.sp)
                if (keyEvents.isEmpty()) {
                    Text("(no keys received yet)", color = SlateColors.InkMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                } else {
                    keyEvents.forEach { line ->
                        Text(line, color = SlateColors.Ink, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpikeCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, SlateColors.Ink)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, color = SlateColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.fillMaxWidth().height(1.dp).background(SlateColors.RuleSoft))
        content()
    }
}

@Composable
private fun SpikeLine(label: String, value: String) {
    Text("$label: $value", color = SlateColors.Ink, fontSize = 12.sp)
}
