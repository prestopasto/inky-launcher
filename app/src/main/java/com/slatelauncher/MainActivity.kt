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
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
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
import com.slatelauncher.ui.components.LauncherModal
import com.slatelauncher.ui.components.ModalSheetOverlay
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
    private lateinit var slateLayout: SlateLayout
    private lateinit var widgetDeckView: ComposeView
    private lateinit var thumbZoneView: ComposeView
    private lateinit var thumbRailView: ComposeView
    private lateinit var railDividerView: View
    private lateinit var bottomDockView: ComposeView
    private lateinit var modalOverlayView: ComposeView
    private lateinit var flashOverlayView: View

    // Reactive UI state
    private var activeWidgetTab by mutableStateOf(WidgetTab.TODAY)
    private var activeLetterKey by mutableStateOf<String?>(null)
    private var focusIndex by mutableIntStateOf(HardwareFocusController.IDLE_FOCUS)
    private var activeModal by mutableStateOf<LauncherModal?>(null)
    private var statusBanner by mutableStateOf<String?>(null)
    private val clearBannerRunnable = Runnable { statusBanner = null }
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

        appRepository.start()
        lifecycleScope.launch {
            launcherPrefs.settings.collect { settings ->
                settingsFlow.value = settings
                appRepository.setIgnoreLeadingThe(settings.ignoreLeadingThe)
                applyHandednessOrder(settings.leftHanded)
            }
        }
        bindComposeHosts()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    activeModal != null -> closeModal()
                    activeLetterKey != null -> {
                        activeLetterKey = null
                        focusIndex = HardwareFocusController.IDLE_FOCUS
                    }
                }
            }
        })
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

        // 1. Full-width Top Widget Deck View (~33% of screen)
        widgetDeckView = ComposeView(this)

        // 2. Bottom Thumb Zone + Divider + 28-Slot Thumb Rail strictly below Widget Deck
        thumbZoneView = ComposeView(this)
        railDividerView = View(this).apply { setBackgroundColor(AndroidColor.BLACK) }
        thumbRailView = ComposeView(this)

        // 3. Bottom Dock View (Search | Recent | Quick Note)
        bottomDockView = ComposeView(this)

        // Custom exact-measure ViewGroup: guarantees MeasureSpec.EXACTLY for every ComposeView
        // (prevents LinearLayout weight UNSPECIFIED passes from crashing scrollable Compose lists).
        slateLayout = SlateLayout(
            context = this,
            widgetDeck = widgetDeckView,
            thumbZone = thumbZoneView,
            railDivider = railDividerView,
            thumbRail = thumbRailView,
            bottomDock = bottomDockView,
            railWidthPx = dp(36),
            dividerWidthPx = dp(2),
            dockHeightPx = dp(48)
        ).apply {
            setBackgroundColor(AndroidColor.WHITE)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Apply system bar padding cleanly without translucent overlap
        ViewCompat.setOnApplyWindowInsetsListener(slateLayout) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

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

        rootContainer.addView(slateLayout)
        rootContainer.addView(modalOverlayView)
        rootContainer.addView(flashOverlayView)
    }

    private fun applyHandednessOrder(leftHanded: Boolean) {
        slateLayout.leftHanded = leftHanded
    }

    private fun resolveFavoriteApps(allApps: List<AppEntry>, settings: LauncherSettings): List<AppEntry> {
        val favoriteSet = settings.pinnedPackages.toSet()
        if (favoriteSet.isEmpty()) return emptyList()
        return allApps
            .filter { it.packageName in favoriteSet }
            .distinctBy { it.componentKey }
            .sortedWith(compareBy<AppEntry> { it.bucketKey == "#" }.thenBy { it.sortKey }.thenBy { it.label })
    }

    private fun showBanner(message: String) {
        mainHandler.removeCallbacks(clearBannerRunnable)
        statusBanner = message
        mainHandler.postDelayed(clearBannerRunnable, 1800L)
    }

    private fun toggleFavorite(entry: AppEntry) {
        lifecycleScope.launch {
            val added = launcherPrefs.togglePin(entry.packageName)
            showBanner(if (added) "★ Added ${entry.label} to favorites" else "Removed ${entry.label} from favorites")
        }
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
                val favorites = resolveFavoriteApps(allApps, settings)
                val favoritePackages = settings.pinnedPackages.toSet()
                val letterApps = activeLetterKey?.let { key -> allApps.filter { it.bucketKey == key } }.orEmpty()

                ThumbZone(
                    activeLetterKey = activeLetterKey,
                    favoriteApps = favorites,
                    favoritePackages = favoritePackages,
                    letterApps = letterApps,
                    focusIndex = focusIndex,
                    statusBanner = statusBanner,
                    onLaunchApp = ::launchEntry,
                    onToggleFavorite = ::toggleFavorite,
                    onOpenFavoritesPicker = { toggleModal(LauncherModal.Favorites) }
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
                    onSelectKey = { resolved ->
                        activeModal = null
                        modalOverlayView.visibility = View.GONE
                        activeLetterKey = if (resolved == RailResolver.HOME_KEY) null else resolved
                        focusIndex = HardwareFocusController.IDLE_FOCUS
                    }
                )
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
                val favoritePackages = settings.pinnedPackages.toSet()

                if (modal != null) {
                    ModalSheetOverlay(
                        modal = modal,
                        allApps = allApps,
                        recentApps = recentApps,
                        favoritePackages = favoritePackages,
                        settings = settings,
                        onDismiss = { closeModal() },
                        onLaunchApp = { app ->
                            closeModal()
                            launchEntry(app)
                        },
                        onToggleFavorite = ::toggleFavorite,
                        onOpenFavoritesPicker = {
                            activeModal = LauncherModal.Favorites
                            modalOverlayView.visibility = View.VISIBLE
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
                        onOpenSlateSettings = {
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
            val favorites = resolveFavoriteApps(allApps, settings)
            focusIndex = HardwareFocusController.stepHome(focusIndex, favorites.size, delta)
        } else {
            val populated = allApps.map { it.bucketKey }.toSet()
            val result = HardwareFocusController.stepLetter(
                currentKey = key,
                currentFocus = focusIndex,
                populatedKeys = populated,
                countForKey = { k -> allApps.count { it.bucketKey == k } },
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
            resolveFavoriteApps(allApps, settings).getOrNull(focusIndex)
        } else {
            allApps.filter { it.bucketKey == activeLetterKey }.getOrNull(focusIndex)
        }
        if (target != null) launchEntry(target)
    }
}

/**
 * Exact-measurement root ViewGroup hosting the separate e-ink ComposeViews:
 * - Full-width WidgetDeck at top (~33% of usable height)
 * - ThumbZone + divider + ThumbRail strictly below WidgetDeck
 * - Full-width BottomDock at the bottom
 *
 * Every child is measured with MeasureSpec.EXACTLY so scrollable Compose lists never encounter
 * LinearLayout's UNSPECIFIED pre-measure pass.
 */
private class SlateLayout(
    context: Context,
    private val widgetDeck: View,
    private val thumbZone: View,
    private val railDivider: View,
    private val thumbRail: View,
    private val bottomDock: View,
    private val railWidthPx: Int,
    private val dividerWidthPx: Int,
    private val dockHeightPx: Int
) : ViewGroup(context) {
    var leftHanded: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    init {
        addView(widgetDeck)
        addView(thumbZone)
        addView(railDivider)
        addView(thumbRail)
        addView(bottomDock)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalW = MeasureSpec.getSize(widthMeasureSpec)
        val totalH = MeasureSpec.getSize(heightMeasureSpec)
        val innerW = (totalW - paddingLeft - paddingRight).coerceAtLeast(0)
        val innerH = (totalH - paddingTop - paddingBottom).coerceAtLeast(0)

        val dockH = dockHeightPx.coerceAtMost(innerH)
        val contentH = (innerH - dockH).coerceAtLeast(0)
        val deckH = (contentH * 0.33f).toInt()
        val lowerH = (contentH - deckH).coerceAtLeast(0)
        val railW = railWidthPx.coerceAtMost(innerW)
        val divW = dividerWidthPx.coerceAtMost((innerW - railW).coerceAtLeast(0))
        val zoneW = (innerW - railW - divW).coerceAtLeast(0)

        widgetDeck.measure(
            MeasureSpec.makeMeasureSpec(innerW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(deckH, MeasureSpec.EXACTLY)
        )
        thumbZone.measure(
            MeasureSpec.makeMeasureSpec(zoneW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(lowerH, MeasureSpec.EXACTLY)
        )
        railDivider.measure(
            MeasureSpec.makeMeasureSpec(divW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(lowerH, MeasureSpec.EXACTLY)
        )
        thumbRail.measure(
            MeasureSpec.makeMeasureSpec(railW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(lowerH, MeasureSpec.EXACTLY)
        )
        bottomDock.measure(
            MeasureSpec.makeMeasureSpec(innerW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(dockH, MeasureSpec.EXACTLY)
        )

        setMeasuredDimension(totalW, totalH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val left = paddingLeft
        val top = paddingTop
        val innerW = (r - l - paddingLeft - paddingRight).coerceAtLeast(0)

        val deckH = widgetDeck.measuredHeight
        val lowerH = thumbZone.measuredHeight
        val lowerTop = top + deckH
        val dockTop = lowerTop + lowerH

        widgetDeck.layout(left, top, left + innerW, lowerTop)

        if (leftHanded) {
            val railRight = left + thumbRail.measuredWidth
            val divRight = railRight + railDivider.measuredWidth
            thumbRail.layout(left, lowerTop, railRight, dockTop)
            railDivider.layout(railRight, lowerTop, divRight, dockTop)
            thumbZone.layout(divRight, lowerTop, left + innerW, dockTop)
        } else {
            val zoneRight = left + thumbZone.measuredWidth
            val divRight = zoneRight + railDivider.measuredWidth
            thumbZone.layout(left, lowerTop, zoneRight, dockTop)
            railDivider.layout(zoneRight, lowerTop, divRight, dockTop)
            thumbRail.layout(divRight, lowerTop, left + innerW, dockTop)
        }

        bottomDock.layout(left, dockTop, left + innerW, dockTop + bottomDock.measuredHeight)
    }
}
