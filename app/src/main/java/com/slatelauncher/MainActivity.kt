package com.slatelauncher

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.slatelauncher.data.AppEntry
import com.slatelauncher.data.AppRepository
import com.slatelauncher.data.CalendarRepository
import com.slatelauncher.data.CalendarState
import com.slatelauncher.data.LauncherPrefs
import com.slatelauncher.data.LauncherSettings
import com.slatelauncher.domain.HardwareFocusController
import com.slatelauncher.domain.RailResolver
import com.slatelauncher.eink.EpdRefreshController
import com.slatelauncher.eink.OnyxEpdRefreshController
import com.slatelauncher.ui.components.BottomDock
import com.slatelauncher.ui.components.FixedLoupe
import com.slatelauncher.ui.components.LauncherModal
import com.slatelauncher.ui.components.ModalSheetOverlay
import com.slatelauncher.ui.components.ScrubState
import com.slatelauncher.ui.components.ThumbRail
import com.slatelauncher.ui.components.ThumbZone
import com.slatelauncher.ui.components.WidgetDeck
import com.slatelauncher.ui.components.WidgetTab
import com.slatelauncher.ui.theme.SlateTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * Slate Home Launcher Activity.
 *
 * Uses separate Android View hosts (WidgetDeckView, ThumbZoneView, ThumbRailView, FixedLoupeView)
 * so BOOX per-View Onyx EPD refresh modes can target fast vs. quality regions independently.
 */
class MainActivity : ComponentActivity() {
    private lateinit var appRepository: AppRepository
    private lateinit var launcherPrefs: LauncherPrefs
    private lateinit var calendarRepository: CalendarRepository
    private lateinit var audioManager: AudioManager
    private val epdController: EpdRefreshController = OnyxEpdRefreshController()
    private val mainHandler = Handler(Looper.getMainLooper())

    // Separate Android View hosts for per-region e-ink refresh control
    private lateinit var rootContainer: FrameLayout
    private lateinit var lowerRow: LinearLayout
    private lateinit var widgetDeckView: ComposeView
    private lateinit var thumbZoneView: ComposeView
    private lateinit var thumbRailView: ComposeView
    private lateinit var railDividerView: View
    private lateinit var fixedLoupeView: ComposeView
    private lateinit var bottomDockView: ComposeView
    private lateinit var modalOverlayView: ComposeView
    private lateinit var flashOverlayView: View

    // Reactive UI state
    private var activeWidgetTab by mutableStateOf(WidgetTab.TODAY)
    private var activeLetterKey by mutableStateOf<String?>(null)
    private var focusIndex by mutableIntStateOf(HardwareFocusController.IDLE_FOCUS)
    private var scrubState by mutableStateOf(ScrubState())
    private var activeModal by mutableStateOf<LauncherModal?>(null)
    private var nowTime by mutableStateOf(LocalDateTime.now())
    private var calendarState by mutableStateOf<CalendarState>(CalendarState.PermissionMissing)
    private var isAudioPlaying by mutableStateOf(false)
    private val settingsFlow = MutableStateFlow(LauncherSettings())
    private var frozenRecentPackages by mutableStateOf<List<String>>(emptyList())

    private val calendarPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshCalendar() }

    private val timeTickReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            nowTime = LocalDateTime.now()
            isAudioPlaying = audioManager.isMusicActive
            refreshCalendar()
        }
    }
    private var timeReceiverRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        appRepository = AppRepository(applicationContext)
        launcherPrefs = LauncherPrefs(applicationContext)
        calendarRepository = CalendarRepository(applicationContext)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        buildMultiViewLayout()
        setContentView(rootContainer)

        // Apply per-View e-ink modes
        epdController.setQualityMode(widgetDeckView)
        epdController.setQualityMode(thumbZoneView)
        epdController.setFastMode(fixedLoupeView)

        appRepository.start()
        lifecycleScope.launch {
            launcherPrefs.settings.collect { settings ->
                settingsFlow.value = settings
                appRepository.setIgnoreLeadingThe(settings.ignoreLeadingThe)
                applyHandednessOrder(settings.leftHanded)
            }
        }
        bindComposeHosts()
    }

    override fun onStart() {
        super.onStart()
        nowTime = LocalDateTime.now()
        isAudioPlaying = audioManager.isMusicActive
        frozenRecentPackages = settingsFlow.value.recentPackages
        refreshCalendar()

        if (!timeReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            registerReceiver(timeTickReceiver, filter)
            timeReceiverRegistered = true
        }
    }

    override fun onStop() {
        super.onStop()
        if (timeReceiverRegistered) {
            unregisterReceiver(timeTickReceiver)
            timeReceiverRegistered = false
        }
        // Reset to ★ in onStop so returning Home paints cleanly once instead of flashing an old letter
        activeLetterKey = null
        focusIndex = HardwareFocusController.IDLE_FOCUS
        scrubState = ScrubState(active = false)
        activeModal = null
    }

    override fun onDestroy() {
        appRepository.stop()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing Home returns cleanly to ★ and closes overlays
        activeLetterKey = null
        focusIndex = HardwareFocusController.IDLE_FOCUS
        activeModal = null
    }

    private fun refreshCalendar() {
        calendarState = calendarRepository.loadUpcoming()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildMultiViewLayout() {
        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(AndroidColor.WHITE)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AndroidColor.WHITE)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Apply system bar padding cleanly without translucent overlap
        ViewCompat.setOnApplyWindowInsetsListener(mainColumn) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // 1. Full-width Top Widget Deck View (~32% of screen)
        widgetDeckView = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                0.33f
            )
        }

        // 2. Lower Container holding ThumbZone + ThumbRail + FixedLoupe strictly below Widget Deck
        val lowerStack = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                0.67f
            )
        }

        lowerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        thumbZoneView = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            )
        }

        railDividerView = View(this).apply {
            setBackgroundColor(AndroidColor.BLACK)
            layoutParams = LinearLayout.LayoutParams(
                dp(2),
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        thumbRailView = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                dp(36),
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        lowerRow.addView(thumbZoneView)
        lowerRow.addView(railDividerView)
        lowerRow.addView(thumbRailView)

        // 3. Fixed-position Loupe View pinned in the calm top band of the lower thumb region
        fixedLoupeView = ComposeView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            ).apply {
                topMargin = dp(12)
                marginStart = dp(12)
                marginEnd = dp(48)
            }
        }

        lowerStack.addView(lowerRow)
        lowerStack.addView(fixedLoupeView)

        // 4. Bottom Dock View (Search | Recent | Quick Note)
        bottomDockView = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        mainColumn.addView(widgetDeckView)
        mainColumn.addView(lowerStack)
        mainColumn.addView(bottomDockView)

        // Modal overlay view (Cover / Search / Recent / Settings)
        modalOverlayView = ComposeView(this).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Generic GC16 flash fallback overlay
        flashOverlayView = View(this).apply {
            setBackgroundColor(AndroidColor.BLACK)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        rootContainer.addView(mainColumn)
        rootContainer.addView(modalOverlayView)
        rootContainer.addView(flashOverlayView)
    }

    private fun applyHandednessOrder(leftHanded: Boolean) {
        lowerRow.removeAllViews()
        val loupeParams = fixedLoupeView.layoutParams as FrameLayout.LayoutParams
        if (leftHanded) {
            lowerRow.addView(thumbRailView)
            lowerRow.addView(railDividerView)
            lowerRow.addView(thumbZoneView)
            loupeParams.marginStart = dp(48)
            loupeParams.marginEnd = dp(12)
        } else {
            lowerRow.addView(thumbZoneView)
            lowerRow.addView(railDividerView)
            lowerRow.addView(thumbRailView)
            loupeParams.marginStart = dp(12)
            loupeParams.marginEnd = dp(48)
        }
        fixedLoupeView.layoutParams = loupeParams
    }

    private fun resolvePinnedApps(allApps: List<AppEntry>, settings: LauncherSettings): List<AppEntry> {
        val byPkg = allApps.associateBy { it.packageName }
        val configured = settings.pinnedPackages.mapNotNull { byPkg[it] }
        if (configured.isNotEmpty()) return configured.take(6)

        // Sensible Day-1 fallback pins from installed apps
        val preferred = listOf(
            "com.amazon.kindle",
            "org.koreader.launcher",
            "com.overdrive.mobile.android.libby",
            "md.obsidian",
            "au.com.shiftyjelly.pocketcasts",
            "com.readwise.reader",
            "info.plateaukao.einkbro",
            "org.thoughtcrime.securesms"
        ).mapNotNull { byPkg[it] }

        return (preferred + allApps).distinctBy { it.componentKey }.take(6)
    }

    private fun launchEntry(entry: AppEntry) {
        val isReading = entry.packageName in AppRepository.KNOWN_READING_PACKAGES
        lifecycleScope.launch {
            launcherPrefs.recordLaunch(entry.packageName, isReading)
        }
        appRepository.launch(entry)
    }

    private fun triggerFullRefresh() {
        epdController.requestFullRefresh(rootContainer) {
            flashOverlayView.visibility = View.VISIBLE
            mainHandler.postDelayed({ flashOverlayView.visibility = View.GONE }, 120L)
        }
    }

    private fun sendMediaKey(keyCode: Int) {
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        mainHandler.postDelayed({ isAudioPlaying = audioManager.isMusicActive }, 180L)
    }

    private fun bindComposeHosts() {
        widgetDeckView.setContent {
            SlateTheme {
                val allApps by appRepository.apps.collectAsState()
                val settings by settingsFlow.collectAsState()
                val byPkg = allApps.associateBy { it.packageName }
                val readingApps = allApps.filter { it.packageName in AppRepository.KNOWN_READING_PACKAGES }
                val lastReading = settings.lastReadingPackage?.let { byPkg[it] }

                WidgetDeck(
                    activeTab = activeWidgetTab,
                    now = nowTime,
                    calendarState = calendarState,
                    readingApps = readingApps,
                    lastReadingApp = lastReading,
                    isAudioPlaying = isAudioPlaying,
                    tasks = settings.tasks,
                    onSelectTab = { activeWidgetTab = it },
                    onRequestCalendarPermission = {
                        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                    },
                    onLaunchApp = ::launchEntry,
                    onToggleTask = { id -> lifecycleScope.launch { launcherPrefs.toggleTask(id) } },
                    onMediaAction = { action ->
                        when (action) {
                            "PLAY_PAUSE" -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                            "PREV" -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                            "NEXT" -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                        }
                    },
                    onOpenDeviceSpike = {
                        startActivity(Intent(this, DeviceSpikeActivity::class.java))
                    }
                )
            }
        }

        thumbZoneView.setContent {
            SlateTheme {
                val allApps by appRepository.apps.collectAsState()
                val settings by settingsFlow.collectAsState()
                val pinned = resolvePinnedApps(allApps, settings)
                val populated = allApps.map { it.bucketKey }.toSet()
                val letterApps = activeLetterKey?.let { key -> allApps.filter { it.bucketKey == key } }.orEmpty()

                ThumbZone(
                    activeLetterKey = activeLetterKey,
                    pinnedApps = pinned,
                    covers = settings.covers,
                    letterApps = letterApps,
                    populatedKeys = populated,
                    focusIndex = focusIndex,
                    onLaunchApp = ::launchEntry,
                    onOpenCover = { primary ->
                        val byPkg = allApps.associateBy { it.packageName }
                        val members = settings.covers[primary.packageName].orEmpty().mapNotNull { byPkg[it] }
                        if (members.isNotEmpty()) {
                            activeModal = LauncherModal.Cover(primary, listOf(primary) + members.filter { it.packageName != primary.packageName })
                            modalOverlayView.visibility = View.VISIBLE
                        }
                    },
                    onTogglePin = { entry ->
                        lifecycleScope.launch { launcherPrefs.togglePin(entry.packageName) }
                    },
                    onSelectLetterKey = { key ->
                        activeLetterKey = key
                        focusIndex = HardwareFocusController.IDLE_FOCUS
                    }
                )
            }
        }

        thumbRailView.setContent {
            SlateTheme {
                val allApps by appRepository.apps.collectAsState()
                val settings by settingsFlow.collectAsState()
                val populated = allApps.map { it.bucketKey }.toSet()

                ThumbRail(
                    activeLetterKey = activeLetterKey,
                    populatedKeys = populated,
                    installedOnly = settings.installedOnlyRail,
                    scrubState = scrubState,
                    onScrubChanged = { scrubState = it },
                    onCommitKey = { resolved ->
                        activeModal = null
                        modalOverlayView.visibility = View.GONE
                        activeLetterKey = if (resolved == RailResolver.HOME_KEY) null else resolved
                        focusIndex = HardwareFocusController.IDLE_FOCUS
                    }
                )
            }
        }

        fixedLoupeView.setContent {
            SlateTheme {
                val allApps by appRepository.apps.collectAsState()
                val previewApps = if (scrubState.active && scrubState.resolvedKey != RailResolver.HOME_KEY) {
                    allApps.filter { it.bucketKey == scrubState.resolvedKey }
                } else emptyList()

                FixedLoupe(scrubState = scrubState, previewApps = previewApps)
            }
        }

        bottomDockView.setContent {
            SlateTheme {
                BottomDock(
                    activeModal = activeModal,
                    onSearch = {
                        toggleModal(LauncherModal.Search)
                    },
                    onRecent = {
                        toggleModal(LauncherModal.Recent)
                    },
                    onQuickNote = {
                        startActivity(Intent(this, QuickNoteActivity::class.java))
                    }
                )
            }
        }

        modalOverlayView.setContent {
            SlateTheme {
                val modal = activeModal
                val allApps by appRepository.apps.collectAsState()
                val settings by settingsFlow.collectAsState()
                val byPkg = allApps.associateBy { it.packageName }
                val recentApps = frozenRecentPackages.mapNotNull { byPkg[it] }

                if (modal != null) {
                    ModalSheetOverlay(
                        modal = modal,
                        allApps = allApps,
                        recentApps = recentApps,
                        settings = settings,
                        onDismiss = { closeModal() },
                        onLaunchApp = { app ->
                            closeModal()
                            launchEntry(app)
                        },
                        onToggleInstalledOnly = { v -> lifecycleScope.launch { launcherPrefs.setInstalledOnlyRail(v) } },
                        onToggleLeftHanded = { v -> lifecycleScope.launch { launcherPrefs.setLeftHanded(v) } },
                        onToggleVolumeAudioRelease = { v -> lifecycleScope.launch { launcherPrefs.setReleaseVolumeOnAudio(v) } },
                        onOpenDeviceSpike = {
                            closeModal()
                            startActivity(Intent(this, DeviceSpikeActivity::class.java))
                        },
                        onOpenDefaultHomePicker = {
                            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                        },
                        onOpenSystemSettings = {
                            activeModal = LauncherModal.Settings
                        },
                        onFullRefresh = {
                            closeModal()
                            triggerFullRefresh()
                        }
                    )
                }
            }
        }
    }

    private fun toggleModal(target: LauncherModal) {
        if (activeModal == target) {
            closeModal()
        } else {
            activeModal = target
            modalOverlayView.visibility = View.VISIBLE
        }
    }

    private fun closeModal() {
        activeModal = null
        modalOverlayView.visibility = View.GONE
    }

    // =========================================================================
    // Hardware Volume Key Navigation + Audio Volume Pass-Through
    // =========================================================================
    private var longPressConsumed = false

    private fun shouldReleaseVolumeToAudio(): Boolean =
        settingsFlow.value.releaseVolumeOnAudio && audioManager.isMusicActive

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (shouldReleaseVolumeToAudio()) return super.onKeyDown(keyCode, event)
            if (event.repeatCount == 0) {
                longPressConsumed = false
                event.startTracking()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        if (shouldReleaseVolumeToAudio()) return super.onKeyLongPress(keyCode, event)
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                longPressConsumed = true
                launchFocusedApp()
                true
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                longPressConsumed = true
                closeModal()
                activeLetterKey = null
                focusIndex = HardwareFocusController.IDLE_FOCUS
                true
            }
            else -> super.onKeyLongPress(keyCode, event)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (shouldReleaseVolumeToAudio()) return super.onKeyUp(keyCode, event)
            if (!longPressConsumed) {
                stepFocusBy(if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) +1 else -1)
            }
            longPressConsumed = false
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun stepFocusBy(delta: Int) {
        val allApps = appRepository.apps.value
        val settings = settingsFlow.value
        val key = activeLetterKey
        if (key == null) {
            val pinned = resolvePinnedApps(allApps, settings)
            focusIndex = HardwareFocusController.stepHome(focusIndex, pinned.size, delta)
        } else {
            val populated = allApps.map { it.bucketKey }.toSet()
            val result = HardwareFocusController.stepLetter(
                currentKey = key,
                currentFocus = focusIndex,
                populatedKeys = populated,
                countForKey = { k -> allApps.count { it.bucketKey == k }.coerceAtMost(7) },
                delta = delta
            )
            activeLetterKey = result.activeKey
            focusIndex = result.focusIndex
        }
    }

    private fun launchFocusedApp() {
        if (focusIndex == HardwareFocusController.IDLE_FOCUS) return
        val allApps = appRepository.apps.value
        val settings = settingsFlow.value
        val target = if (activeLetterKey == null) {
            resolvePinnedApps(allApps, settings).getOrNull(focusIndex)
        } else {
            allApps.filter { it.bucketKey == activeLetterKey }.take(7).getOrNull(focusIndex)
        }
        if (target != null) launchEntry(target)
    }
}
