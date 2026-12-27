package com.inkylauncher

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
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
import com.inkylauncher.data.AndroidWidgetHostController
import com.inkylauncher.data.AppEntry
import com.inkylauncher.data.AppIconCache
import com.inkylauncher.data.AppRepository
import com.inkylauncher.data.AvailableAndroidWidget
import com.inkylauncher.data.CalendarRepository
import com.inkylauncher.data.CalendarState
import com.inkylauncher.data.IconPackInfo
import com.inkylauncher.data.IconPackManager
import com.inkylauncher.data.LauncherPrefs
import com.inkylauncher.data.LauncherSettings
import com.inkylauncher.domain.BuiltInWidgetKind
import com.inkylauncher.domain.HardwareFocusController
import com.inkylauncher.domain.RailResolver
import com.inkylauncher.domain.WidgetRenderMode
import com.inkylauncher.domain.WidgetSlot
import com.inkylauncher.eink.EpdRefreshController
import com.inkylauncher.eink.OnyxEpdRefreshController
import com.inkylauncher.ui.components.LauncherModal
import com.inkylauncher.ui.components.LauncherModalStack
import com.inkylauncher.ui.components.ModalSheetOverlay
import com.inkylauncher.ui.components.ThumbRail
import com.inkylauncher.ui.components.ThumbZone
import com.inkylauncher.ui.components.WidgetDeck
import com.inkylauncher.ui.components.WidgetRail
import com.inkylauncher.ui.theme.InkyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * Inky Home Launcher Activity.
 *
 * Uses separate Android View hosts (WidgetDeckView, ThumbZoneView, ThumbRailView)
 * inside an exact-measure ViewGroup so BOOX per-View Onyx EPD refresh modes work cleanly
 * and scrollable Compose lists never see UNSPECIFIED constraints.
 */
class MainActivity : ComponentActivity() {
    private lateinit var appRepository: AppRepository
    private lateinit var launcherPrefs: LauncherPrefs
    private lateinit var calendarRepository: CalendarRepository
    private lateinit var audioManager: AudioManager
    private lateinit var widgetHostController: AndroidWidgetHostController
    private val epdController: EpdRefreshController = OnyxEpdRefreshController()
    private val mainHandler = Handler(Looper.getMainLooper())

    // Separate Android View hosts for per-region e-ink refresh control
    private lateinit var rootContainer: FrameLayout
    private lateinit var inkyLayout: InkyLayout
    private lateinit var widgetDeckView: ComposeView
    private lateinit var widgetRailView: ComposeView
    private lateinit var sectionDividerView: View
    private lateinit var thumbZoneView: ComposeView
    private lateinit var thumbRailView: ComposeView
    private lateinit var modalOverlayView: ComposeView

    // Reactive UI state
    private var activeWidgetIndex by mutableIntStateOf(0)
    private var showingWidgetSwitcher by mutableStateOf(false)
    private var activeRailKey by mutableStateOf(RailResolver.HOME_KEY)
    private var focusIndex by mutableIntStateOf(HardwareFocusController.IDLE_FOCUS)
    private var modalStack by mutableStateOf<List<LauncherModal>>(emptyList())
    private val activeModal: LauncherModal?
        get() = modalStack.lastOrNull()
    private var statusBanner by mutableStateOf<String?>(null)
    private val clearBannerRunnable = Runnable { statusBanner = null }
    private var nowTime by mutableStateOf(LocalDateTime.now())
    private var calendarState by mutableStateOf<CalendarState>(CalendarState.PermissionMissing)
    private var isAudioPlaying by mutableStateOf(false)
    private var isDefaultHome by mutableStateOf(false)
    private val settingsFlow = MutableStateFlow(LauncherSettings())
    private var frozenRecentPackages by mutableStateOf<List<String>>(emptyList())
    private var availableIconPacks by mutableStateOf<List<IconPackInfo>>(emptyList())
    private var availableAndroidWidgets by mutableStateOf<List<AvailableAndroidWidget>>(emptyList())

    private data class PendingWidgetBind(
        val appWidgetId: Int,
        val widget: AvailableAndroidWidget
    )
    private var pendingWidgetBind: PendingWidgetBind? = null

    private val calendarPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshCalendar() }

    private val defaultHomeRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultHome = appRepository.isDefaultHomeLauncher()
    }

    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pending = pendingWidgetBind ?: return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            continueAfterWidgetBind(pending)
        } else {
            widgetHostController.deleteWidgetId(pending.appWidgetId)
            pendingWidgetBind = null
        }
    }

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
        widgetHostController = AndroidWidgetHostController(applicationContext)

        buildMultiViewLayout()
        setContentView(rootContainer)

        // Apply per-View e-ink modes
        epdController.setQualityMode(widgetDeckView)
        epdController.setQualityMode(thumbZoneView)

        appRepository.start()
        lifecycleScope.launch {
            launcherPrefs.settings.collect { settings ->
                settingsFlow.value = settings
                if (frozenRecentPackages.isEmpty() && settings.recentPackages.isNotEmpty()) {
                    frozenRecentPackages = settings.recentPackages
                }
                appRepository.setIgnoreLeadingThe(settings.ignoreLeadingThe)
                applyHandednessOrder(settings.leftHanded)
            }
        }
        bindComposeHosts()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    modalStack.isNotEmpty() -> popModal()
                    showingWidgetSwitcher -> showingWidgetSwitcher = false
                    activeRailKey != RailResolver.HOME_KEY -> {
                        activeRailKey = RailResolver.HOME_KEY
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
        isDefaultHome = appRepository.isDefaultHomeLauncher()
        frozenRecentPackages = settingsFlow.value.recentPackages
        availableIconPacks = IconPackManager.discoverIconPacks(applicationContext)
        widgetHostController.startListening()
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

    override fun onResume() {
        super.onResume()
        isDefaultHome = appRepository.isDefaultHomeLauncher()
    }

    override fun onStop() {
        super.onStop()
        widgetHostController.stopListening()
        if (timeReceiverRegistered) {
            unregisterReceiver(timeTickReceiver)
            timeReceiverRegistered = false
        }
        // Keep pending widget bind/configure intact while external picker/config activity is open
        if (pendingWidgetBind == null) {
            showingWidgetSwitcher = false
            activeRailKey = RailResolver.HOME_KEY
            focusIndex = HardwareFocusController.IDLE_FOCUS
            closeModal()
        }
    }

    @Deprecated("Required by AppWidgetHost.startAppWidgetConfigureActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONFIGURE_WIDGET) {
            val pending = pendingWidgetBind ?: return
            pendingWidgetBind = null
            if (resultCode == Activity.RESULT_OK) {
                commitBoundWidget(pending)
            } else {
                widgetHostController.deleteWidgetId(pending.appWidgetId)
            }
        }
    }

    private fun startAddAndroidWidget(widget: AvailableAndroidWidget) {
        val appWidgetId = widgetHostController.allocateWidgetId()
        val pending = PendingWidgetBind(appWidgetId, widget)
        pendingWidgetBind = pending

        if (widgetHostController.tryBindDirectly(appWidgetId, widget.providerInfo)) {
            continueAfterWidgetBind(pending)
        } else {
            val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, widget.providerInfo.provider)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, widget.providerInfo.profile)
            }
            bindWidgetLauncher.launch(bindIntent)
        }
    }

    private fun continueAfterWidgetBind(pending: PendingWidgetBind) {
        val info = widgetHostController.getBoundInfo(pending.appWidgetId) ?: pending.widget.providerInfo
        if (info.configure != null) {
            runCatching {
                widgetHostController.appWidgetHost.startAppWidgetConfigureActivityForResult(
                    this,
                    pending.appWidgetId,
                    0,
                    REQUEST_CONFIGURE_WIDGET,
                    null
                )
            }.onFailure {
                // If configure activity fails to start, still commit widget if bound
                pendingWidgetBind = null
                commitBoundWidget(pending)
            }
        } else {
            pendingWidgetBind = null
            commitBoundWidget(pending)
        }
    }

    private fun commitBoundWidget(pending: PendingWidgetBind) {
        val slot = WidgetSlot.AppWidget(
            appWidgetId = pending.appWidgetId,
            label = pending.widget.shortTabLabel,
            renderMode = WidgetRenderMode.ORIGINAL,
            providerPackage = pending.widget.providerInfo.provider.packageName
        )
        val newIndex = settingsFlow.value.widgetSlots.size
        lifecycleScope.launch {
            launcherPrefs.addWidgetSlot(slot)
        }
        activeWidgetIndex = newIndex
        showingWidgetSwitcher = false
        popModal()
        if (modalStack.isEmpty()) {
            showBanner("Added ${pending.widget.appLabel} widget")
        }
    }

    private fun removeWidgetSlot(slot: WidgetSlot) {
        if (slot is WidgetSlot.AppWidget) {
            widgetHostController.deleteWidgetId(slot.appWidgetId)
        }
        lifecycleScope.launch {
            launcherPrefs.removeWidgetSlot(slot.slotId)
        }
        val remaining = (settingsFlow.value.widgetSlots.size - 1).coerceAtLeast(0)
        if (activeWidgetIndex >= remaining) {
            activeWidgetIndex = (remaining - 1).coerceAtLeast(0)
        }
    }

    companion object {
        private const val REQUEST_CONFIGURE_WIDGET = 7401
    }

    override fun onDestroy() {
        appRepository.stop()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        activeRailKey = RailResolver.HOME_KEY
        focusIndex = HardwareFocusController.IDLE_FOCUS
        closeModal()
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

        widgetDeckView = ComposeView(this)
        widgetRailView = ComposeView(this)
        sectionDividerView = View(this).apply { setBackgroundColor(AndroidColor.BLACK) }
        thumbZoneView = ComposeView(this)
        thumbRailView = ComposeView(this)

        inkyLayout = InkyLayout(
            context = this,
            widgetDeck = widgetDeckView,
            widgetRail = widgetRailView,
            sectionDivider = sectionDividerView,
            thumbZone = thumbZoneView,
            thumbRail = thumbRailView,
            railWidthPx = dp(44),
            railGapPx = dp(8),
            sectionGapPx = dp(12),
            dividerThicknessPx = dp(1)
        ).apply {
            setBackgroundColor(AndroidColor.WHITE)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val outerH = dp(12)
        val outerV = dp(10)
        ViewCompat.setOnApplyWindowInsetsListener(inkyLayout) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                bars.left + outerH,
                bars.top + outerV,
                bars.right + outerH,
                bars.bottom + outerV
            )
            insets
        }

        modalOverlayView = ComposeView(this).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        rootContainer.addView(inkyLayout)
        rootContainer.addView(modalOverlayView)
    }

    private fun applyHandednessOrder(leftHanded: Boolean) {
        inkyLayout.leftHanded = leftHanded
    }

    private fun resolveFavoriteApps(allApps: List<AppEntry>, settings: LauncherSettings): List<AppEntry> {
        val favoriteSet = settings.pinnedPackages.toSet()
        if (favoriteSet.isEmpty()) return emptyList()
        return allApps
            .filter { it.packageName in favoriteSet }
            .distinctBy { it.componentKey }
            .sortedWith(compareBy<AppEntry> { it.bucketKey == "#" }.thenBy { it.sortKey }.thenBy { it.label })
    }

    private fun resolveRecentApps(allApps: List<AppEntry>): List<AppEntry> {
        val byPkg = allApps.associateBy { it.packageName }
        return frozenRecentPackages.mapNotNull { byPkg[it] }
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

    private fun openAppActions(entry: AppEntry) {
        showingWidgetSwitcher = false
        openRootModal(
            LauncherModal.AppActions(
                app = entry,
                canUninstall = appRepository.canUninstall(entry)
            )
        )
    }

    private fun openAppInfo(entry: AppEntry) {
        closeModal()
        if (!appRepository.openAppInfo(entry)) {
            showBanner("Unable to open app info for ${entry.label}")
        }
    }

    private fun uninstallApp(entry: AppEntry) {
        closeModal()
        if (!appRepository.canUninstall(entry)) {
            showBanner("Cannot uninstall ${entry.label}")
            return
        }
        val launched = runCatching {
            startActivity(appRepository.createUninstallIntent(entry))
            true
        }.getOrElse { false }
        if (!launched) {
            showBanner("Unable to uninstall ${entry.label}")
        }
    }

    private fun launchEntry(entry: AppEntry) {
        val isReading = entry.packageName in AppRepository.KNOWN_READING_PACKAGES
        lifecycleScope.launch {
            launcherPrefs.recordLaunch(entry.packageName, isReading)
        }
        appRepository.launch(entry)
    }

    private fun openDefaultHomePicker() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME) && !roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
            val launched = runCatching {
                defaultHomeRoleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                true
            }.getOrElse { false }
            if (launched) return
        }
        runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
    }

    private fun sendMediaKey(keyCode: Int) {
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        mainHandler.postDelayed({ isAudioPlaying = audioManager.isMusicActive }, 180L)
    }

    private fun bindComposeHosts() {
        widgetDeckView.setContent {
            InkyTheme {
                val allApps by appRepository.apps.collectAsState()
                val settings by settingsFlow.collectAsState()
                val byPkg = allApps.associateBy { it.packageName }
                val readingApps = allApps.filter { it.packageName in AppRepository.KNOWN_READING_PACKAGES }
                val lastReading = settings.lastReadingPackage?.let { byPkg[it] }

                WidgetDeck(
                    slots = settings.widgetSlots,
                    activeSlotIndex = activeWidgetIndex,
                    showingSwitcher = showingWidgetSwitcher,
                    now = nowTime,
                    calendarState = calendarState,
                    readingApps = readingApps,
                    lastReadingApp = lastReading,
                    isAudioPlaying = isAudioPlaying,
                    iconPackPackage = settings.iconPackPackage,
                    tasks = settings.tasks,
                    widgetHostController = widgetHostController,
                    onSelectSlotIndex = { idx ->
                        activeWidgetIndex = idx
                        showingWidgetSwitcher = false
                    },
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
                    onRemoveUnavailableWidget = { removeWidgetSlot(it) },
                    onOpenWidgetManager = {
                        showingWidgetSwitcher = false
                        toggleModal(LauncherModal.ManageWidgets)
                    }
                )
            }
        }

        widgetRailView.setContent {
            InkyTheme {
                val settings by settingsFlow.collectAsState()
                WidgetRail(
                    slots = settings.widgetSlots,
                    activeSlotIndex = activeWidgetIndex,
                    showingSwitcher = showingWidgetSwitcher,
                    isAudioPlaying = isAudioPlaying,
                    iconPackPackage = settings.iconPackPackage,
                    widgetHostController = widgetHostController,
                    onSelectSlotIndex = { idx ->
                        activeWidgetIndex = idx
                        showingWidgetSwitcher = false
                    },
                    onShowSwitcher = { open -> showingWidgetSwitcher = open },
                    onOpenSettings = {
                        showingWidgetSwitcher = false
                        isDefaultHome = appRepository.isDefaultHomeLauncher()
                        toggleModal(LauncherModal.Settings)
                    }
                )
            }
        }

        thumbZoneView.setContent {
            InkyTheme {
                val allApps by appRepository.apps.collectAsState()
                val settings by settingsFlow.collectAsState()
                val favorites = resolveFavoriteApps(allApps, settings)
                val recents = resolveRecentApps(allApps)
                val favoritePackages = settings.pinnedPackages.toSet()
                val letterApps = if (activeRailKey != RailResolver.HOME_KEY && activeRailKey != RailResolver.RECENT_KEY) {
                    allApps.filter { it.bucketKey == activeRailKey }
                } else emptyList()

                ThumbZone(
                    activeRailKey = activeRailKey,
                    favoriteApps = favorites,
                    recentApps = recents,
                    favoritePackages = favoritePackages,
                    letterApps = letterApps,
                    iconPackPackage = settings.iconPackPackage,
                    showAppIcons = settings.showAppIcons,
                    listFontSizeSp = settings.listFontSizeSp,
                    focusIndex = focusIndex,
                    statusBanner = statusBanner,
                    onLaunchApp = ::launchEntry,
                    onOpenAppActions = ::openAppActions,
                    onOpenFavoritesPicker = { toggleModal(LauncherModal.Favorites) }
                )
            }
        }

        thumbRailView.setContent {
            InkyTheme {
                val allApps by appRepository.apps.collectAsState()
                val settings by settingsFlow.collectAsState()
                val populated = allApps.map { it.bucketKey }.toSet()

                ThumbRail(
                    activeRailKey = activeRailKey,
                    populatedKeys = populated,
                    installedOnly = settings.installedOnlyRail,
                    onSelectKey = { resolved ->
                        closeModal()
                        activeRailKey = resolved
                        focusIndex = HardwareFocusController.IDLE_FOCUS
                    }
                )
            }
        }

        modalOverlayView.setContent {
            InkyTheme {
                val modal = activeModal
                val allApps by appRepository.apps.collectAsState()
                val settings by settingsFlow.collectAsState()
                val favoritePackages = settings.pinnedPackages.toSet()

                if (modal != null) {
                    ModalSheetOverlay(
                        modal = modal,
                        allApps = allApps,
                        favoritePackages = favoritePackages,
                        availableIconPacks = availableIconPacks,
                        availableAndroidWidgets = availableAndroidWidgets,
                        settings = settings,
                        isDefaultHome = isDefaultHome,
                        onNavigateBack = ::popModal,
                        onDismiss = { closeModal() },
                        onToggleFavorite = ::toggleFavorite,
                        onOpenAppInfo = ::openAppInfo,
                        onUninstallApp = ::uninstallApp,
                        onOpenFavoritesPicker = {
                            pushModal(LauncherModal.Favorites)
                        },
                        onOpenIconPackPicker = {
                            availableIconPacks = IconPackManager.discoverIconPacks(applicationContext)
                            pushModal(LauncherModal.IconPacks)
                        },
                        onSelectIconPack = { packPkg ->
                            IconPackManager.invalidatePack()
                            AppIconCache.clear()
                            lifecycleScope.launch {
                                launcherPrefs.setIconPackPackage(packPkg)
                            }
                            popModal()
                            if (modalStack.isEmpty()) {
                                val label = availableIconPacks.firstOrNull { it.packageName == packPkg }?.label ?: "System (Monochrome)"
                                showBanner("Icon pack: $label")
                            }
                        },
                        onOpenWidgetManager = {
                            pushModal(LauncherModal.ManageWidgets)
                        },
                        onOpenAddWidgetPicker = {
                            availableAndroidWidgets = widgetHostController.listInstalledWidgets()
                            pushModal(LauncherModal.AddWidget)
                        },
                        onAddBuiltInWidget = { kind ->
                            val newIdx = settingsFlow.value.widgetSlots.size
                            lifecycleScope.launch {
                                launcherPrefs.addWidgetSlot(WidgetSlot.BuiltIn(kind))
                            }
                            activeWidgetIndex = newIdx
                            popModal()
                            if (modalStack.isEmpty()) {
                                showBanner("Added ${kind.defaultLabel} widget")
                            }
                        },
                        onAddAndroidWidget = { widget ->
                            startAddAndroidWidget(widget)
                        },
                        onRemoveWidgetSlot = ::removeWidgetSlot,
                        onMoveWidgetSlot = { slotId, delta ->
                            lifecycleScope.launch { launcherPrefs.moveWidgetSlot(slotId, delta) }
                        },
                        onCycleWidgetRenderMode = { appWidgetId ->
                            lifecycleScope.launch { launcherPrefs.cycleWidgetRenderMode(appWidgetId) }
                        },
                        onSelectWidgetSlot = { idx ->
                            activeWidgetIndex = idx
                            closeModal()
                        },
                        onToggleInstalledOnly = { v -> lifecycleScope.launch { launcherPrefs.setInstalledOnlyRail(v) } },
                        onToggleLeftHanded = { v -> lifecycleScope.launch { launcherPrefs.setLeftHanded(v) } },
                        onToggleVolumeAudioRelease = { v -> lifecycleScope.launch { launcherPrefs.setReleaseVolumeOnAudio(v) } },
                        onToggleShowAppIcons = { v -> lifecycleScope.launch { launcherPrefs.setShowAppIcons(v) } },
                        onChangeFontSizeSp = { sp -> lifecycleScope.launch { launcherPrefs.setListFontSizeSp(sp) } },
                        onOpenDefaultHomePicker = ::openDefaultHomePicker
                    )
                }
            }
        }
    }

    private fun openRootModal(target: LauncherModal) {
        modalStack = LauncherModalStack.openRoot(target)
        modalOverlayView.visibility = View.VISIBLE
    }

    private fun toggleModal(target: LauncherModal) {
        modalStack = LauncherModalStack.toggleRoot(modalStack, target)
        modalOverlayView.visibility = if (modalStack.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun pushModal(target: LauncherModal) {
        modalStack = LauncherModalStack.push(modalStack, target)
        modalOverlayView.visibility = View.VISIBLE
    }

    private fun popModal() {
        modalStack = LauncherModalStack.pop(modalStack)
        modalOverlayView.visibility = if (modalStack.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun closeModal() {
        modalStack = emptyList()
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
                activeRailKey = RailResolver.HOME_KEY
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
        val favorites = resolveFavoriteApps(allApps, settings)
        val recents = resolveRecentApps(allApps)
        val letterCounts = allApps.groupingBy { it.bucketKey }.eachCount()

        val counts = buildMap {
            putAll(letterCounts)
            if (recents.isNotEmpty()) put(RailResolver.RECENT_KEY, recents.size)
            if (favorites.isNotEmpty()) put(RailResolver.HOME_KEY, favorites.size)
        }

        val result = HardwareFocusController.stepRail(
            currentKey = activeRailKey,
            currentFocus = focusIndex,
            populatedKeys = counts.keys,
            countForKey = { k -> counts[k] ?: 0 },
            delta = delta
        )
        activeRailKey = result.activeKey
        focusIndex = result.focusIndex
    }

    private fun launchFocusedApp() {
        if (focusIndex == HardwareFocusController.IDLE_FOCUS) return
        val allApps = appRepository.apps.value
        val settings = settingsFlow.value
        val target = when (activeRailKey) {
            RailResolver.HOME_KEY -> resolveFavoriteApps(allApps, settings).getOrNull(focusIndex)
            RailResolver.RECENT_KEY -> resolveRecentApps(allApps).getOrNull(focusIndex)
            else -> allApps.filter { it.bucketKey == activeRailKey }.getOrNull(focusIndex)
        }
        if (target != null) launchEntry(target)
    }
}

/**
 * Exact-measurement root ViewGroup hosting the unified "One Rail" Inky layout:
 * - Upper row: Borderless WidgetDeck canvas beside aligned WidgetRail (⚙ + widget icon circles)
 * - Clean hairline section rule spanning only the content column
 * - Lower row: ThumbZone app list beside aligned ThumbRail (A–Z, #, ↺, ★)
 */
private class InkyLayout(
    context: Context,
    private val widgetDeck: View,
    private val widgetRail: View,
    private val sectionDivider: View,
    private val thumbZone: View,
    private val thumbRail: View,
    private val railWidthPx: Int,
    private val railGapPx: Int,
    private val sectionGapPx: Int,
    private val dividerThicknessPx: Int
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
        addView(widgetRail)
        addView(sectionDivider)
        addView(thumbZone)
        addView(thumbRail)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalW = MeasureSpec.getSize(widthMeasureSpec)
        val totalH = MeasureSpec.getSize(heightMeasureSpec)
        val innerW = (totalW - paddingLeft - paddingRight).coerceAtLeast(0)
        val innerH = (totalH - paddingTop - paddingBottom).coerceAtLeast(0)

        val gapH = sectionGapPx.coerceAtMost(innerH)
        val availableH = (innerH - gapH).coerceAtLeast(0)
        val deckH = (availableH * 0.34f).toInt()
        val lowerH = (availableH - deckH).coerceAtLeast(0)

        val railW = railWidthPx.coerceAtMost(innerW)
        val gapW = railGapPx.coerceAtMost((innerW - railW).coerceAtLeast(0))
        val contentW = (innerW - railW - gapW).coerceAtLeast(0)

        widgetDeck.measure(
            MeasureSpec.makeMeasureSpec(contentW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(deckH, MeasureSpec.EXACTLY)
        )
        widgetRail.measure(
            MeasureSpec.makeMeasureSpec(railW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(deckH, MeasureSpec.EXACTLY)
        )
        sectionDivider.measure(
            MeasureSpec.makeMeasureSpec((contentW - (14 * resources.displayMetrics.density).toInt()).coerceAtLeast(0), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(dividerThicknessPx.coerceAtLeast(1), MeasureSpec.EXACTLY)
        )
        thumbZone.measure(
            MeasureSpec.makeMeasureSpec(contentW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(lowerH, MeasureSpec.EXACTLY)
        )
        thumbRail.measure(
            MeasureSpec.makeMeasureSpec(railW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(lowerH, MeasureSpec.EXACTLY)
        )

        setMeasuredDimension(totalW, totalH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val left = paddingLeft
        val top = paddingTop
        val innerW = (r - l - paddingLeft - paddingRight).coerceAtLeast(0)

        val deckH = widgetDeck.measuredHeight
        val lowerH = thumbZone.measuredHeight
        val deckBottom = top + deckH
        val dividerTop = deckBottom + (sectionGapPx / 2)
        val lowerTop = deckBottom + sectionGapPx
        val lowerBottom = lowerTop + lowerH
        val insetStart = (14 * resources.displayMetrics.density).toInt()

        if (leftHanded) {
            val railRight = left + thumbRail.measuredWidth
            val contentLeft = railRight + railGapPx
            val contentRight = left + innerW

            widgetRail.layout(left, top, railRight, deckBottom)
            widgetDeck.layout(contentLeft, top, contentRight, deckBottom)
            sectionDivider.layout(
                contentLeft + insetStart,
                dividerTop,
                contentLeft + insetStart + sectionDivider.measuredWidth,
                dividerTop + sectionDivider.measuredHeight
            )
            thumbRail.layout(left, lowerTop, railRight, lowerBottom)
            thumbZone.layout(contentLeft, lowerTop, contentRight, lowerBottom)
        } else {
            val contentRight = left + thumbZone.measuredWidth
            val railLeft = contentRight + railGapPx
            val railRight = left + innerW

            widgetDeck.layout(left, top, contentRight, deckBottom)
            widgetRail.layout(railLeft, top, railRight, deckBottom)
            sectionDivider.layout(
                left + insetStart,
                dividerTop,
                left + insetStart + sectionDivider.measuredWidth,
                dividerTop + sectionDivider.measuredHeight
            )
            thumbZone.layout(left, lowerTop, contentRight, lowerBottom)
            thumbRail.layout(railLeft, lowerTop, railRight, lowerBottom)
        }
    }
}
