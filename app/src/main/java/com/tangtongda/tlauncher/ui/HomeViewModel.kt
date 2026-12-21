package com.tangtongda.tlauncher.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tangtongda.tlauncher.data.AppInfo
import com.tangtongda.tlauncher.data.AppRepository
import com.tangtongda.tlauncher.data.Backdrop
import com.tangtongda.tlauncher.data.SystemShortcut
import com.tangtongda.tlauncher.data.ACTION_STOCK_HOME
import com.tangtongda.tlauncher.data.BackdropRepository
import com.tangtongda.tlauncher.data.GENERAL_KEY
import com.tangtongda.tlauncher.data.MediaItem
import com.tangtongda.tlauncher.data.MediaRepository
import com.tangtongda.tlauncher.data.MediaVolume
import com.tangtongda.tlauncher.data.Weather
import com.tangtongda.tlauncher.data.WeatherRepository
import com.tangtongda.tlauncher.data.defaultShortcuts
import com.tangtongda.tlauncher.data.AppStoreRepository
import com.tangtongda.tlauncher.data.CatalogApp
import com.tangtongda.tlauncher.data.StoreState
import com.tangtongda.tlauncher.data.StoreSource
import com.tangtongda.tlauncher.data.appCatalog
import com.tangtongda.tlauncher.data.OPEN_SHELF_PACKAGE
import com.tangtongda.tlauncher.data.openShelf
import com.tangtongda.tlauncher.data.networkAvailable
import com.tangtongda.tlauncher.data.isFolderCandidate
import com.tangtongda.tlauncher.data.tvBrand
import com.tangtongda.tlauncher.data.TvBrand
import com.tangtongda.tlauncher.data.HdmiInput
import com.tangtongda.tlauncher.data.HdmiRepository
import com.tangtongda.tlauncher.BuildConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = AppRepository(app)

    /** null = still loading */
    val apps: StateFlow<List<AppInfo>?> = repo.observeApps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Built-in tiles. "设置" is always ours (Tandroid's settings); the TV's own Settings app is
     * kept off the grid instead (see [homeApps]) and reached through the gear at the top right.
     */
    val shortcuts: StateFlow<List<SystemShortcut>> = apps
        .map {
            defaultShortcuts.filter { shortcut ->
                when (shortcut.id) {
                    "stock_home" -> repo.hasStockHome // only when there is an original home to go back to
                    else -> true
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, defaultShortcuts)

    // ---------- HDMI ----------

    private val hdmiRepo = HdmiRepository(app)
    private val hdmiPrefs = com.tangtongda.tlauncher.data.HdmiPrefs(app)
    private val _hdmiPrompt = MutableStateFlow<HdmiInput?>(null)

    /** "HDMI 2 已连接，要切换过去吗？" — shown while non-null. */
    val hdmiPrompt: StateFlow<HdmiInput?> = _hdmiPrompt.asStateFlow()
    private var hdmiExpiry: Job? = null
    private var lastHdmi: Pair<String, Long>? = null

    init {
        viewModelScope.launch {
            hdmiRepo.connections().collect { input ->
                // Turned off in 设置, or "不再提示" for this input.
                if (!hdmiPrefs.enabled || input.id in hdmiPrefs.ignored) return@collect
                // Plugging in can fire several events in a row: ask once per input per 10 s.
                val now = System.currentTimeMillis()
                val last = lastHdmi
                if (last != null && last.first == input.id && now - last.second < 10_000) return@collect
                lastHdmi = input.id to now
                showHdmiPrompt(input)
            }
        }
        // Emulator has no HDMI: with debug.demoApps=true, fake a prompt shortly after start.
        if (BuildConfig.DEBUG && BuildConfig.DEMO_APPS) {
            viewModelScope.launch {
                // A different input on each launch, to see every icon.
                val prefs = getApplication<Application>().getSharedPreferences("debug", Context.MODE_PRIVATE)
                val n = prefs.getInt("fake_hdmi", 0)
                prefs.edit().putInt("fake_hdmi", n + 1).apply()
                delay(8_000)
                showHdmiPrompt(
                    when (n % 5) {
                        0 -> HdmiInput("debug.fake.hdmi2", "HDMI 2（模拟）")
                        1 -> HdmiInput("debug.fake.hdmi3", "PlayStation 5（模拟）")
                        2 -> HdmiInput("debug.fake.hdmi4", "Xbox Series X（模拟）")
                        3 -> HdmiInput("debug.fake.hdmi1", "MacBook Pro（模拟）")
                        else -> HdmiInput("debug.fake.hdmi1", "Windows 电脑（模拟）")
                    },
                )
            }
        }
    }

    private fun showHdmiPrompt(input: HdmiInput) {
        _hdmiPrompt.value = input
        // Don't leave a stale question around (e.g. it arrived while another app was in front).
        hdmiExpiry?.cancel()
        hdmiExpiry = viewModelScope.launch {
            delay(30_000)
            if (_hdmiPrompt.value == input) _hdmiPrompt.value = null
        }
    }

    fun dismissHdmi() {
        _hdmiPrompt.value = null
    }

    /** "不再提示": never ask about this input again (undo in 设置 → HDMI 接入提示). */
    fun ignoreHdmi() {
        val input = _hdmiPrompt.value ?: return
        _hdmiPrompt.value = null
        hdmiPrefs.ignore(input.id)
    }

    // ---------- 控制中心 ----------

    /** Network up or not, for the control centre's 网络 tile. */
    val networkOnline: StateFlow<Boolean> get() = online

    fun hdmiPorts() = hdmiRepo.ports()

    fun switchToInput(input: HdmiInput) {
        if (!hdmiRepo.switchTo(input)) repo.launchLiveTv()
    }

    fun openSystem(action: String) = repo.launchSystem(action)

    // ---------- 最近使用 ----------

    private fun serviceOn() = DefaultHome.serviceEnabled(getApplication<Application>())

    fun recentsSource() = com.tangtongda.tlauncher.data.RecentApps.source(getApplication<Application>(), serviceOn())

    /** Recently used apps (installed, launchable, not us), most recent first. */
    fun recentApps(): List<AppInfo> {
        val all = apps.value.orEmpty().associateBy { it.packageName }
        return com.tangtongda.tlauncher.data.RecentApps.packages(getApplication<Application>(), serviceOn())
            .mapNotNull { all[it] }
    }

    fun closeRecent(app: AppInfo) = com.tangtongda.tlauncher.data.RecentApps.close(getApplication<Application>(), app.packageName)

    fun closeAllRecents(list: List<AppInfo>) = list.forEach { closeRecent(it) }

    fun switchToHdmi() {
        val input = _hdmiPrompt.value ?: return
        _hdmiPrompt.value = null
        if (!hdmiRepo.switchTo(input)) repo.launchLiveTv() // fall back to the TV app's own input screen
    }

    // ---------- 系统应用 folder ----------

    private val folderPrefs = app.getSharedPreferences("system_folder", Context.MODE_PRIVATE)
    private val _folderIn = MutableStateFlow(folderPrefs.getStringSet("in", emptySet()).orEmpty().toSet())
    private val _folderOut = MutableStateFlow(folderPrefs.getStringSet("out", emptySet()).orEmpty().toSet())

    /** "SONY", "Hisense", "TCL"… and its logo, shown on the folder tile. */
    val brand: TvBrand = tvBrand(app)

    /** Pre-installed extras (plus anything the user moved in), minus what the user moved out. */
    val folderApps: StateFlow<List<AppInfo>> = combine(apps, _folderIn, _folderOut) { list, moveIn, moveOut ->
        list.orEmpty().filter { a ->
            a.packageName in moveIn || (a.packageName !in moveOut && isFolderCandidate(a, repo.settingsPackage))
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * What the home grid shows: everything except the folder's contents and the system Settings
     * app (the gear opens it; the "设置" tile is ours). null = still loading.
     */
    val homeApps: StateFlow<List<AppInfo>?> = combine(apps, folderApps) { list, folder ->
        val hidden = folder.mapTo(HashSet()) { it.packageName }
        val settingsPkg = repo.settingsPackage
        list?.filter { it.packageName !in hidden && it.packageName != settingsPkg }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setInFolder(app: AppInfo, inFolder: Boolean) {
        val pkg = app.packageName
        _folderIn.value = if (inFolder) _folderIn.value + pkg else _folderIn.value - pkg
        _folderOut.value = if (inFolder) _folderOut.value - pkg else _folderOut.value + pkg
        folderPrefs.edit().putStringSet("in", _folderIn.value).putStringSet("out", _folderOut.value).apply()
    }

    private val backdropRepo = BackdropRepository(app)

    /** Internet up? The launcher starts at boot, usually before the network: re-fetch when it comes up. */
    private val online: StateFlow<Boolean> = app.networkAvailable()
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /**
     * Hero images per package name, resolved per app (own feed → its TMDB streaming service →
     * TMDB trending for video apps → what's hot in films, TV and music). [GENERAL_KEY] holds that
     * last list for the built-in tiles. Only with no network do tiles fall back to banner / tint.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val backdrops: StateFlow<Map<String, List<Backdrop>>> = combine(
        apps.filterNotNull(),
        // Re-check every 3 min: cheap (results are cached 2 h), and apps that got nothing are retried.
        flow { while (true) { emit(Unit); delay(3 * 60 * 1000L) } },
        online.onEach { if (it) backdropRepo.forgetEmpty() },
    ) { list, _, _ -> list }
        .mapLatest { list ->
            coroutineScope {
                val general = async { GENERAL_KEY to backdropRepo.general() }
                (list.map { app -> async { app.packageName to backdropRepo.forApp(app) } } + general)
                    .awaitAll()
                    .filter { it.second.isNotEmpty() }
                    .toMap()
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val prefs = app.getSharedPreferences("home", Context.MODE_PRIVATE)
    private val _order = MutableStateFlow(
        prefs.getString(KEY_ORDER, null).orEmpty().split('\n').filter { it.isNotBlank() },
    )

    /** User's tile order (tile keys like "app:<package>" / "sys:<id>"); empty = default order. */
    val order: StateFlow<List<String>> = _order.asStateFlow()

    fun saveOrder(keys: List<String>) {
        _order.value = keys
        prefs.edit().putString(KEY_ORDER, keys.joinToString("\n")).apply()
    }

    fun launch(app: AppInfo) {
        repo.launch(app.packageName)
    }

    // ---------- 天气 ----------

    private val weatherRepo = WeatherRepository(app)

    /** Current weather for the nav bar, refreshed every 30 min (keeps the last value on failure). */
    private var lastWeather: Weather? = null

    private val weatherPrefs = app.getSharedPreferences("weather", Context.MODE_PRIVATE)
    private val _weatherCity = MutableStateFlow(weatherPrefs.getString("city", null))

    /** City picked on the TV; null = automatic (IP location / local.properties). */
    val weatherCity: StateFlow<String?> = _weatherCity.asStateFlow()

    fun setWeatherCity(city: String?) {
        if (city == _weatherCity.value) return
        weatherPrefs.edit().putString("city", city).apply()
        lastWeather = null // don't keep showing the old city while the new one loads
        _weatherCity.value = city
    }

    /** Current weather, refreshed every 30 min; retried every minute while it fails, and as soon as the network is back. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val weather: StateFlow<Weather?> = combine(online.filter { it }, _weatherCity) { _, city -> city }
        .flatMapLatest { city ->
            flow {
                while (true) {
                    val w = weatherRepo.load(city)
                    if (w != null) lastWeather = w
                    emit(lastWeather)
                    delay(if (w == null) 60_000L else 30 * 60 * 1000L)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // ---------- 媒体库 ----------

    private val mediaRepo = MediaRepository(app)

    /** Runtime permissions to request for the media library. */
    val mediaPermissions: Array<String> get() = mediaRepo.permissions

    private val _mediaPermission = MutableStateFlow(mediaRepo.hasPermission())
    val mediaPermission: StateFlow<Boolean> = _mediaPermission.asStateFlow()

    /** Drives and their media; re-reads on plug/unplug and when the media scanner finishes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val media: StateFlow<List<MediaVolume>> = _mediaPermission
        .flatMapLatest { granted -> if (granted) mediaRepo.observe() else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onMediaPermissionResult() {
        _mediaPermission.value = mediaRepo.hasPermission()
    }

    fun openMedia(item: MediaItem) {
        mediaRepo.open(item)
    }

    fun uninstall(app: AppInfo) = repo.uninstall(app.packageName)

    fun openAppInfo(app: AppInfo) = repo.openAppInfo(app.packageName)

    fun openSettings() = repo.launchSystem(android.provider.Settings.ACTION_SETTINGS)

    fun openLiveTv() {
        repo.launchLiveTv()
    }

    fun launchShortcut(shortcut: SystemShortcut) {
        if (shortcut.action == ACTION_STOCK_HOME) repo.launchStockHome() else repo.launchSystem(shortcut.action)
    }

    // ---------- 开放市场 ----------

    private val store = AppStoreRepository(app)

    init {
        // Downloaded APKs: drop each one once its app shows up as installed, and stale ones.
        viewModelScope.launch {
            apps.filterNotNull().collect { installed ->
                store.cleanDownloads(
                    (appCatalog + openShelf).filter { c ->
                        installed.any { c.detect.containsMatchIn(it.packageName) || c.detect.containsMatchIn(it.label) }
                    }.map { it.id },
                )
            }
        }
    }

    /** The market's apps. Installed ones stay in the list (see [catalogInstalled]): OK opens them. */
    val catalog: List<CatalogApp> = appCatalog.filter { it.source !is StoreSource.PlayStore || store.hasPlayStore }

    /** Catalog id → package name, for the catalog apps that are installed. */
    val catalogInstalled: StateFlow<Map<String, String>> = apps
        .map { list ->
            val installed = list.orEmpty()
            catalog.mapNotNull { c ->
                installed.firstOrNull { c.detect.containsMatchIn(it.packageName) || c.detect.containsMatchIn(it.label) }
                    ?.let { c.id to it.packageName }
            }.toMap()
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** OK on a market card: opens the app when it's installed, installs it otherwise. */
    fun openOrInstallCatalog(item: CatalogApp) {
        val pkg = catalogInstalled.value[item.id]
        if (pkg == null || !repo.launch(pkg)) installCatalog(item)
    }

    private val _storeState = MutableStateFlow<Map<String, StoreState>>(emptyMap())
    val storeState: StateFlow<Map<String, StoreState>> = _storeState.asStateFlow()

    /** One short line for the card: our own messages as they are, anything else (HTTP, DNS, TLS…) as 连接失败. */
    private fun shortError(e: Throwable): String =
        e.message?.takeIf { m -> m.length <= 10 && m.any { it.code in 0x4E00..0x9FFF } } ?: "连接失败"

    private fun setStore(id: String, state: StoreState) {
        _storeState.value = _storeState.value + (id to state)
    }

    /** The app whose install is waiting for "install unknown apps" to be allowed in system settings. */
    private var awaitingPermission: CatalogApp? = null

    /** Back on screen: if that permission has been granted meanwhile, carry on with the install. */
    fun onResume() {
        val item = awaitingPermission ?: return
        if (!store.canInstall()) return
        awaitingPermission = null
        setStore(item.id, StoreState.Idle)
        installCatalog(item)
    }

    /** Bundled copy first, otherwise the latest GitHub release; then the system installer. */
    fun installCatalog(item: CatalogApp) {
        val current = _storeState.value[item.id]
        if (current is StoreState.Resolving || current is StoreState.Downloading || current is StoreState.Installing) return
        (item.source as? StoreSource.PlayStore)?.let { play ->
            if (!store.openPlayStore(play.packageName)) setStore(item.id, StoreState.Failed("打不开 Google Play"))
            return
        }
        if (!store.canInstall()) {
            setStore(item.id, StoreState.NeedsPermission)
            awaitingPermission = item
            store.openInstallPermission() // user allows once, comes back, presses again
            return
        }
        viewModelScope.launch {
            runCatching {
                val file = if (store.hasBundled(item)) {
                    setStore(item.id, StoreState.Installing)
                    store.extractBundled(item)
                } else {
                    // Official source first; on any failure, our mirror (if the app has one).
                    var lastError: Throwable? = null
                    var downloaded: java.io.File? = null
                    for (source in listOfNotNull(item.source, item.fallback)) {
                        try {
                            setStore(item.id, StoreState.Resolving)
                            val (url, sha) = store.resolve(item, source)
                            // Direct or through a GitHub file proxy (see githubProxies): whichever
                            // answers, fastest first.
                            val candidates = store.reachable(com.tangtongda.tlauncher.data.downloadCandidates(url))
                            if (candidates.isEmpty()) error("连接失败")
                            for (candidate in candidates) {
                                try {
                                    val f = store.download(item, candidate) { p, bytes -> setStore(item.id, StoreState.Downloading(p, bytes)) }
                                    if (!store.verify(f, sha)) error("安装包校验失败")
                                    if (!store.fitsDevice(f)) {
                                        // e.g. BBLL's official build is 32-bit only: no point
                                        // trying proxies for the same file, go to the next source.
                                        lastError = IllegalStateException("不支持本机 CPU")
                                        break
                                    }
                                    downloaded = f
                                    break
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    lastError = e
                                }
                            }
                            if (downloaded != null) break
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            lastError = e
                        }
                    }
                    downloaded ?: throw (lastError ?: IllegalStateException("下载失败"))
                }
                setStore(item.id, StoreState.Installing)
                store.install(file)
                delay(1500)
                setStore(item.id, StoreState.Idle) // installer is on screen; the card reads 已安装 once it's done
            }.onFailure { setStore(item.id, StoreState.Failed(shortError(it))) }
        }
    }

    // ---------- Open Shelf ----------

    /** Set while Open Shelf is being installed for 应用 → Open Shelf, so it opens once it's there. */
    private val _openShelfPending = MutableStateFlow(false)
    val openShelfPending: StateFlow<Boolean> = _openShelfPending.asStateFlow()

    val openShelfInstalled: StateFlow<Boolean> = apps
        .map { list -> list.orEmpty().any { it.packageName == OPEN_SHELF_PACKAGE } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Opens Open Shelf; when it isn't installed yet, installs the author's latest release first. */
    fun openShelf() {
        if (repo.launch(OPEN_SHELF_PACKAGE)) return
        _openShelfPending.value = true
        installCatalog(openShelf)
    }

    /**
     * Called when we're back on screen with an install pending (the system installer has closed).
     * Opens Open Shelf if it has just been installed. "Just": the installer's own 打开 button may
     * have been used instead, and coming home from there much later must not open it again.
     */
    fun finishOpenShelf() {
        val pm = getApplication<Application>().packageManager
        val installedAt = runCatching { pm.getPackageInfo(OPEN_SHELF_PACKAGE, 0).lastUpdateTime }.getOrNull() ?: return
        _openShelfPending.value = false
        if (System.currentTimeMillis() - installedAt < 60_000) repo.launch(OPEN_SHELF_PACKAGE)
    }

    private companion object {
        const val KEY_ORDER = "tile_order"
    }
}
