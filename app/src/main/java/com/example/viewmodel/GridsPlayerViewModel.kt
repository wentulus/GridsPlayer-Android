package com.example.viewmodel

import android.app.Application
import android.app.RecoverableSecurityException
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MediaRepository
import com.example.model.AppThemeMode
import com.example.model.DisplayMode
import com.example.model.BrowseGroup
import com.example.model.BrowseLibraryFolder
import com.example.model.FolderItem
import com.example.model.GridLayoutDef
import com.example.model.MediaItem
import com.example.model.MediaKind
import com.example.model.NavigationTab
import com.example.model.PRESET_AB_ID
import com.example.model.PRESET_AB_NAME
import com.example.model.PRESET_LIKE_ID
import com.example.model.PRESET_LIKE_NAME
import com.example.model.PRESET_SPLIT_ID
import com.example.model.PRESET_SPLIT_NAME
import com.example.model.Playlist
import com.example.model.PlaylistItem
import com.example.model.PresetGridLayouts
import com.example.model.SortOption
import com.example.model.SubTab
import com.example.model.SubViewSettings
import com.example.model.ThumbnailCardStyle
import com.example.model.ViewDisplayMode
import com.example.model.WaterfallPlayMode
import com.example.model.mediaKind
import com.example.model.subViewSettingsKey
import com.example.ui.components.formatDuration
import com.example.util.VideoTrimmer
import com.example.util.showAppToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.sqrt

private const val INITIAL_FOLDER_ITEMS = 200
private const val MORE_FOLDER_ITEMS = 400

/** 子标签横向划动的连续链顺序，与底部导航一致 */
private val CHAIN_TABS = listOf(
    NavigationTab.VIDEO,
    NavigationTab.IMAGES,
    NavigationTab.AUDIO,
    NavigationTab.BROWSE,
    NavigationTab.GRID
)

data class GridsPlayerUiState(
    val currentTab: NavigationTab = NavigationTab.VIDEO,
    val videoSubTab: SubTab = SubTab.FILES,
    val imageSubTab: SubTab = SubTab.FILES,
    val audioSubTab: SubTab = SubTab.FILES,
    val browseGroup: BrowseGroup = BrowseGroup.FAVORITES,
    val gridSubTab: Int = 0, // 0 = 竖屏, 1 = 横屏
    // 「选项卡 + 子页」独立视图设置：视频/图片/音频互不影响，各子页也各自独立
    val viewSettings: Map<String, SubViewSettings> = emptyMap(),
    val browseLibraryFolders: List<BrowseLibraryFolder> = emptyList(),
    val openedBrowseFolder: BrowseLibraryFolder? = null,
    val waterfallPlayMode: WaterfallPlayMode = WaterfallPlayMode.AUTO_NEXT,
    val videos: List<MediaItem> = emptyList(),
    val images: List<MediaItem> = emptyList(),
    val audios: List<MediaItem> = emptyList(),
    val streams: List<MediaItem> = emptyList(),
    val videoFolders: List<FolderItem> = emptyList(),
    val imageFolders: List<FolderItem> = emptyList(),
    val audioFolders: List<FolderItem> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val customGrids: List<GridLayoutDef> = emptyList(),
    val selectedFolder: FolderItem? = null,
    val selectedPlaylist: Playlist? = null,
    val isSelectionMode: Boolean = false,
    val selectedMediaIds: Set<String> = emptySet(),
    val showGridPickerForSelection: Boolean = false,
    // Playback state
    val isPlayingState: Boolean = false,
    val hasActivePlayback: Boolean = false,
    val isWaterfallMode: Boolean = false,
    val isImageWaterfall: Boolean = false,
    val waterfallInitialIndex: Int = 0,
    val waterfallMediaList: List<MediaItem> = emptyList(),
    val activeGridLayout: GridLayoutDef = PresetGridLayouts.Single,
    val activeMediaSlots: List<MediaItem?> = emptyList(),
    /** 网格播放时被单格全屏放大的窗口下标；null 表示正常网格布局 */
    val focusedSlotIndex: Int? = null,
    // 打开播放时所在页面/文件夹的媒体列表，用于上下滑动切换时保持同一来源
    val playbackQueue: List<MediaItem> = emptyList(),
    val replaceSlotIndex: Int? = null,
    val slotSwapSourceIndex: Int? = null,
    val isSelectingVideoForSlot: Boolean = false,
    val slotTargetForNewVideo: Int? = null,
    val resetSlotsTrigger: Int = 0,
    val isSyncedControls: Boolean = false,
    val syncVolume: Float = 1.0f,
    val syncBrightness: Float = 1.0f,
    val syncSpeed: Float = 1.0f,
    // Sleep timer
    val sleepTimerMinutes: Int = 0,
    // Trimming & Export
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val currentTheme: AppThemeMode = AppThemeMode.SKY_BLUE,
    val displayMode: DisplayMode = DisplayMode.DAY,
    val showDeleteConfirmDialog: Boolean = false,
    val showPlayerDeleteDialog: Boolean = false,
    val playerDeleteTargetMedia: MediaItem? = null,
    val playerDeleteSlotIndex: Int = 0
) {
    /** 当前选项卡下正在显示的子页 */
    val currentSubTab: SubTab
        get() = when (currentTab) {
            NavigationTab.VIDEO -> videoSubTab
            NavigationTab.IMAGES -> imageSubTab
            NavigationTab.AUDIO -> audioSubTab
            else -> SubTab.FILES
        }

    /** 当前「选项卡 + 子页」的独立视图设置 */
    val currentSubViewSettings: SubViewSettings
        get() = viewSettings[subViewSettingsKey(currentTab, currentSubTab)]
            ?: SubViewSettings.defaultFor(currentTab)

    val currentDisplayMode: ViewDisplayMode
        get() = currentSubViewSettings.displayMode

    val currentSortOption: SortOption
        get() = currentSubViewSettings.sortOption

    val currentThumbnailCardStyle: ThumbnailCardStyle
        get() = if (currentSubViewSettings.showMediaInfo) {
            ThumbnailCardStyle.FULL_INFO
        } else {
            ThumbnailCardStyle.THUMB_ONLY
        }

    val currentGridColumns: Int
        get() = currentSubViewSettings.gridColumns

    /** 网格模式缩略图是否裁切为正方形；默认关闭 */
    val currentThumbnailCrop: Boolean
        get() = currentSubViewSettings.cropThumbnail
}

class GridsPlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MediaRepository(application)
    private var sleepTimerJob: Job? = null
    private var initialLoadJob: Job? = null
    private var loadGeneration = 0

    // 瀑布流会话中已写入进度的媒体（最多保留「当前 + 上一个」）
    private val waterfallProgressUris = mutableListOf<String>()
    private var waterfallSessionActive = false

    // 首帧前同步读取已保存主题与显示模式，避免启动时先渲染默认值再跳变
    private val _uiState = MutableStateFlow(
        GridsPlayerUiState(
            currentTheme = AppThemeMode.entries.getOrElse(repository.getThemeIndex()) { AppThemeMode.SKY_BLUE },
            displayMode = DisplayMode.entries.getOrElse(repository.getDisplayModeIndex()) { DisplayMode.DAY }
        )
    )
    val uiState: StateFlow<GridsPlayerUiState> = _uiState.asStateFlow()

    // 待系统确认的 MediaStore 删除请求
    private val _pendingDeleteIntent = MutableStateFlow<IntentSender?>(null)
    val pendingDeleteIntent: StateFlow<IntentSender?> = _pendingDeleteIntent.asStateFlow()

    private data class PendingDeleteRequest(
        val items: List<MediaItem>,
        val isSelectionDelete: Boolean,
        val slotIndex: Int,
        val replaceSlotWithNext: Boolean
    )

    private var pendingDelete: PendingDeleteRequest? = null

    // 已选媒体，等待用户在网格选择页确认布局后播放
    private var pendingGridPlayItems: List<MediaItem> = emptyList()

    // 收藏页「添加文件夹」请求（由 Activity 拉起 SAF 目录选择器）
    private val _addFavoriteTreeRequest = MutableStateFlow(false)
    val addFavoriteTreeRequest: StateFlow<Boolean> = _addFavoriteTreeRequest.asStateFlow()

    // 本次添加文件夹对应的媒体类型（视频 / 音频 / 图片）
    private var pendingAddFolderKind: MediaKind = MediaKind.VIDEO

    init {
        loadInitialData()
    }

    fun loadInitialData() {
        // 重新加载时取消上一次，避免多次刷新并发交错、旧结果覆盖新结果
        initialLoadJob?.cancel()
        initialLoadJob = viewModelScope.launch {
            val generation = ++loadGeneration
            // Preference / JSON / 全库分组都放到 IO，避免启动与刷新时占用主线程
            withContext(Dispatchers.IO) {
            val theme = AppThemeMode.entries.getOrElse(repository.getThemeIndex()) { AppThemeMode.SKY_BLUE }
            val displayMode = DisplayMode.entries.getOrElse(repository.getDisplayModeIndex()) { DisplayMode.DAY }
            val waterfallMode = repository.getWaterfallPlayMode()
            // 读取「选项卡 + 子页」的独立视图设置
            val loadedViewSettings = buildMap {
                listOf(NavigationTab.VIDEO, NavigationTab.IMAGES, NavigationTab.AUDIO).forEach { tab ->
                    SubTab.entries.forEach { sub ->
                        put(subViewSettingsKey(tab, sub), repository.getSubViewSettings(tab, sub))
                    }
                }
                put(
                    subViewSettingsKey(NavigationTab.BROWSE, SubTab.FILES),
                    repository.getSubViewSettings(NavigationTab.BROWSE, SubTab.FILES)
                )
            }

            val vids = repository.getVideos()
            val imgs = repository.getImages()
            val auds = repository.getAudio()
            val streams = repository.getStreams()
            val vFolders = repository.groupIntoFolders(vids, true)
            val iFolders = repository.groupIntoFolders(imgs, false, isImage = true)
            val aFolders = repository.groupIntoFolders(auds, false)
            val pls = repository.loadPlaylists()
            val customGrids = repository.loadCustomGrids()
            repository.clearLegacyFavoritesOnce()
            val favoriteFolders = repository.getFavoriteTrees().map { tree ->
                BrowseLibraryFolder(treeUri = tree.uri, name = tree.name, kind = tree.kind)
            }

            _uiState.update {
                if (generation != loadGeneration) return@update it
                it.copy(
                    videos = vids,
                    images = imgs,
                    audios = auds,
                    streams = streams,
                    videoFolders = vFolders,
                    imageFolders = iFolders,
                    audioFolders = aFolders,
                    playlists = pls,
                    customGrids = customGrids,
                    browseLibraryFolders = favoriteFolders,
                    currentTheme = theme,
                    displayMode = displayMode,
                    openedBrowseFolder = null,
                    waterfallPlayMode = waterfallMode,
                    viewSettings = loadedViewSettings
                )
            }
            if (generation == loadGeneration) favoriteFolders.forEach { loadFavoriteFolderContents(it.treeUri, it.kind, INITIAL_FOLDER_ITEMS) }
            }
        }
    }

    /** 全量刷新：仅用于应用进入（含权限授予后的首次加载）与顶栏「刷新媒体库」 */
    fun refreshMedia(showToast: Boolean = true) {
        loadInitialData()
        if (showToast) {
            Toast.makeText(getApplication(), "媒体库已刷新", Toast.LENGTH_SHORT).show()
        }
    }

    /** 只重查一种媒体类型及其文件夹分组，不动其它列表与 SAF 目录 */
    private fun refreshMediaKind(kind: MediaKind, showToast: Boolean = false) {
        viewModelScope.launch {
            when (kind) {
                MediaKind.VIDEO -> {
                    val vids = withContext(Dispatchers.IO) {
                        val list = repository.getVideos()
                        list to repository.groupIntoFolders(list, true)
                    }
                    _uiState.update {
                        it.copy(videos = vids.first, videoFolders = vids.second)
                    }
                }
                MediaKind.IMAGE -> {
                    val imgs = withContext(Dispatchers.IO) {
                        val list = repository.getImages()
                        list to repository.groupIntoFolders(list, false, isImage = true)
                    }
                    _uiState.update {
                        it.copy(images = imgs.first, imageFolders = imgs.second)
                    }
                }
                MediaKind.AUDIO -> {
                    val auds = withContext(Dispatchers.IO) {
                        val list = repository.getAudio()
                        list to repository.groupIntoFolders(list, false)
                    }
                    _uiState.update {
                        it.copy(audios = auds.first, audioFolders = auds.second)
                    }
                }
            }
            if (showToast) {
                Toast.makeText(getApplication(), "媒体库已刷新", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun refreshVideos(showToast: Boolean = false) = refreshMediaKind(MediaKind.VIDEO, showToast)

    fun refreshImages(showToast: Boolean = false) = refreshMediaKind(MediaKind.IMAGE, showToast)

    fun refreshAudios(showToast: Boolean = false) = refreshMediaKind(MediaKind.AUDIO, showToast)

    /** 按被删文件的类型只刷新对应列表 */
    private fun refreshKindsOf(items: List<MediaItem>) {
        items.map { it.mediaKind }.distinct().forEach { refreshMediaKind(it) }
    }

    // --- Favorite Folders ---
    fun requestAddFavoriteFolder(kind: MediaKind = MediaKind.VIDEO) {
        pendingAddFolderKind = kind
        _addFavoriteTreeRequest.value = true
    }

    fun consumeAddFavoriteTreeRequest() {
        _addFavoriteTreeRequest.value = false
    }

    fun onFavoriteTreePicked(uri: Uri?) {
        _addFavoriteTreeRequest.value = false
        if (uri == null) {
            showAppToast(getApplication(), "未选择目录")
            return
        }
        val kind = pendingAddFolderKind
        val invalidReason = invalidFavoriteTreeReason(uri)
        if (invalidReason != null) {
            showAppToast(getApplication(), invalidReason, Toast.LENGTH_LONG)
            return
        }
        // 同时申请读+写持久权限：写入权限决定能否在应用内删除目录内的文件；
        // 某些只读提供方（如部分网盘/只读目录）会拒绝写权限，此时降级为只读并继续添加。
        try {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {
            try {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                showAppToast(getApplication(), "该目录仅授予读取权限，内部文件无法在应用内删除", Toast.LENGTH_LONG)
            } catch (_: Exception) {
                showAppToast(getApplication(), "无法获取该目录的持久访问权限，请重新选择")
                return
            }
        }
        viewModelScope.launch {
            val name = repository.getTreeDisplayName(uri.toString())
            repository.addFavoriteTree(uri.toString(), name, kind)
            val folder = BrowseLibraryFolder(treeUri = uri.toString(), name = name, kind = kind)
            _uiState.update { state ->
                if (state.browseLibraryFolders.any { it.treeUri == folder.treeUri && it.kind == kind }) state
                else state.copy(browseLibraryFolders = state.browseLibraryFolders + folder)
            }
            loadFavoriteFolderContents(folder.treeUri, kind, INITIAL_FOLDER_ITEMS)
            showAppToast(getApplication(), "已添加文件夹：$name")
        }
    }

    fun removeFavoriteFolder(treeUri: String, kind: MediaKind) {
        repository.removeFavoriteTree(treeUri, kind)
        val stillUsed = repository.getFavoriteTrees().any { it.uri == treeUri }
        if (!stillUsed) {
            try {
                getApplication<Application>().contentResolver.releasePersistableUriPermission(
                    Uri.parse(treeUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
                // 权限已释放或文件管理器不支持持久化权限
            }
        }
        _uiState.update { state ->
            state.copy(
                browseLibraryFolders = state.browseLibraryFolders.filterNot { it.treeUri == treeUri && it.kind == kind },
                openedBrowseFolder = state.openedBrowseFolder?.takeUnless {
                    it.treeUri == treeUri && it.kind == kind
                }
            )
        }
        showAppToast(getApplication(), "已从收藏中移除")
    }

    /** Android 11+ 禁止选择存储根目录与系统受限目录，给出明确提示 */
    private fun invalidFavoriteTreeReason(uri: Uri): String? {
        val docId = try {
            DocumentsContract.getTreeDocumentId(uri)
        } catch (_: Exception) {
            return "无法读取所选目录，请重新选择"
        }
        val normalized = docId.replace('\\', '/').trimEnd('/').lowercase()
        val path = normalized.substringAfter(':', "").trim('/')
        val blocked = normalized.endsWith(":") || path.isEmpty() ||
            path == "download" || path == "downloads" ||
            path == "android/data" || path.startsWith("android/data/") ||
            path == "android/obb" || path.startsWith("android/obb/")
        return if (blocked) {
            "无法添加存储根目录、Download、Android/data 或 Android/obb，请进入其下的具体子目录后再添加"
        } else {
            null
        }
    }

    private fun loadFavoriteFolderContents(treeUri: String, kind: MediaKind, maxItems: Int) {
        viewModelScope.launch {
            val result = repository.loadTreeFolder(treeUri, maxItems, kind)
            _uiState.update { state ->
                val folders = state.browseLibraryFolders.map {
                    if (it.treeUri == treeUri && it.kind == kind) {
                        it.copy(items = result.items, isLoading = false, hasMore = result.hasMore)
                    } else {
                        it
                    }
                }
                val opened = state.openedBrowseFolder?.let { current ->
                    if (current.treeUri == treeUri && current.kind == kind) {
                        folders.firstOrNull { it.treeUri == treeUri && it.kind == kind } ?: current
                    } else {
                        current
                    }
                }
                state.copy(browseLibraryFolders = folders, openedBrowseFolder = opened)
            }
            if (kind != MediaKind.IMAGE) {
                resolveFavoriteDurations(treeUri, kind, result.items)
            }
        }
    }

    /**
     * SAF 查询结果不含时长字段，异步补齐收藏文件夹内的音视频时长，
     * 使卡片呈现与「视频 / 音频 - 文件夹库」一致。
     */
    private fun resolveFavoriteDurations(treeUri: String, kind: MediaKind, items: List<MediaItem>) {
        viewModelScope.launch {
            val knownIds = _uiState.value.browseLibraryFolders
                .firstOrNull { it.treeUri == treeUri && it.kind == kind }
                ?.items
                .orEmpty()
                .filter { it.durationMs > 0 }
                .map { it.id }
                .toHashSet()
            val resolved = LinkedHashMap<String, Long>()
            var processed = 0
            for (item in items) {
                if (item.durationMs > 0 || item.id in knownIds || resolved.containsKey(item.id)) continue
                val ms = repository.resolveDurationMs(item.uri)
                if (ms > 0) resolved[item.id] = ms
                processed++
                if (processed % 8 == 0 && resolved.isNotEmpty()) {
                    applyFavoriteDurations(treeUri, kind, resolved.toMap())
                }
            }
            if (resolved.isNotEmpty()) applyFavoriteDurations(treeUri, kind, resolved.toMap())
        }
    }

    private fun applyFavoriteDurations(treeUri: String, kind: MediaKind, durations: Map<String, Long>) {
        if (durations.isEmpty()) return
        _uiState.update { state ->
            val folders = state.browseLibraryFolders.map { folder ->
                if (folder.treeUri != treeUri || folder.kind != kind) {
                    folder
                } else {
                    folder.copy(items = folder.items.map { item ->
                        val duration = durations[item.id]
                        if (duration != null && item.durationMs <= 0) item.copy(durationMs = duration) else item
                    })
                }
            }
            val opened = state.openedBrowseFolder?.let { current ->
                if (current.treeUri == treeUri && current.kind == kind) {
                    folders.firstOrNull { it.treeUri == treeUri && it.kind == kind } ?: current
                } else {
                    current
                }
            }
            state.copy(browseLibraryFolders = folders, openedBrowseFolder = opened)
        }
    }

    fun openBrowseFolder(folder: BrowseLibraryFolder) {
        val current = _uiState.value.browseLibraryFolders
            .firstOrNull { it.treeUri == folder.treeUri && it.kind == folder.kind } ?: folder
        _uiState.update {
            it.copy(openedBrowseFolder = current, selectedMediaIds = emptySet(), isSelectionMode = false)
        }
        if (current.items.isEmpty() && current.isLoading) {
            loadFavoriteFolderContents(current.treeUri, current.kind, INITIAL_FOLDER_ITEMS)
        }
    }

    fun loadMoreOpenedFolder() {
        val folder = _uiState.value.openedBrowseFolder ?: return
        if (!folder.hasMore || folder.isLoading) return
        loadFavoriteFolderContents(folder.treeUri, folder.kind, folder.items.size + MORE_FOLDER_ITEMS)
    }

    fun closeBrowseFolder() {
        _uiState.update { it.copy(openedBrowseFolder = null) }
    }

    // --- Thumbnail Style Toggle（仅作用于当前选项卡 + 子页） ---
    fun toggleThumbnailCardStyle() {
        val state = _uiState.value
        val tab = state.currentTab
        val sub = state.currentSubTab
        val current = state.currentSubViewSettings
        val next = current.copy(showMediaInfo = !current.showMediaInfo)
        repository.setSubViewSettings(tab, sub, next)
        _uiState.update {
            it.copy(viewSettings = it.viewSettings + (subViewSettingsKey(tab, sub) to next))
        }
        showAppToast(getApplication(), if (next.showMediaInfo) "媒体信息：已显示" else "媒体信息：已隐藏")
    }

    // --- View Mode & Sort Persistence（按当前选项卡 + 子页独立保存） ---
    fun setViewSettingsForCurrentTab(
        displayMode: ViewDisplayMode,
        sortOption: SortOption,
        showMediaInfo: Boolean,
        cropThumbnail: Boolean = false
    ) {
        val state = _uiState.value
        val tab = state.currentTab
        val sub = state.currentSubTab
        val previous = state.currentSubViewSettings
        val next = previous.copy(
            displayMode = displayMode,
            sortOption = sortOption,
            showMediaInfo = if (displayMode == ViewDisplayMode.GRID) showMediaInfo else true,
            // 裁切仅在网格模式下生效；列表模式沿用原值
            cropThumbnail = if (displayMode == ViewDisplayMode.GRID) cropThumbnail
            else previous.cropThumbnail,
            // 从网格切换到列表时，缩略图档位统一回到第 4 档
            listTier = if (
                previous.displayMode == ViewDisplayMode.GRID && displayMode == ViewDisplayMode.LIST
            ) 4 else previous.listTier
        )
        repository.setSubViewSettings(tab, sub, next)
        _uiState.update {
            it.copy(viewSettings = it.viewSettings + (subViewSettingsKey(tab, sub) to next))
        }
        Toast.makeText(getApplication(), "视图与排序设置已更新", Toast.LENGTH_SHORT).show()
    }

    // --- Waterfall Play Mode ---
    fun setWaterfallPlayMode(mode: WaterfallPlayMode) {
        repository.setWaterfallPlayMode(mode)
        _uiState.update { it.copy(waterfallPlayMode = mode) }
    }

    // --- Navigation & Tabs ---
    fun selectTab(tab: NavigationTab) {
        // 每个选项卡各自记住上次停留的子页，仅清理临时浏览状态
        _uiState.update {
            it.copy(
                currentTab = tab,
                openedBrowseFolder = null,
                selectedFolder = null,
                selectedPlaylist = null,
                isSelectionMode = false,
                selectedMediaIds = emptySet()
            )
        }
    }

    /** 在同一个主选项卡下的多个子页之间循环切换（不跨主选项卡） */
    fun switchTabInChain(forward: Boolean) {
        _uiState.update { state ->
            when (state.currentTab) {
                NavigationTab.VIDEO -> {
                    val nextSub = if (state.videoSubTab == SubTab.FILES) SubTab.FOLDERS else SubTab.FILES
                    state.copy(videoSubTab = nextSub, openedBrowseFolder = null, selectedFolder = null)
                }
                NavigationTab.IMAGES -> {
                    val nextSub = if (state.imageSubTab == SubTab.FILES) SubTab.FOLDERS else SubTab.FILES
                    state.copy(imageSubTab = nextSub, openedBrowseFolder = null, selectedFolder = null)
                }
                NavigationTab.AUDIO -> {
                    val nextSub = if (state.audioSubTab == SubTab.FILES) SubTab.FOLDERS else SubTab.FILES
                    state.copy(audioSubTab = nextSub, openedBrowseFolder = null, selectedFolder = null)
                }
                NavigationTab.BROWSE -> {
                    val groups = BrowseGroup.entries
                    val idx = groups.indexOf(state.browseGroup)
                    val nextIdx = if (forward) (idx + 1) % groups.size else (idx - 1 + groups.size) % groups.size
                    state.copy(browseGroup = groups[nextIdx], openedBrowseFolder = null, selectedFolder = null)
                }
                NavigationTab.GRID -> {
                    val nextSub = if (forward) (state.gridSubTab + 1) % 2 else (state.gridSubTab - 1 + 2) % 2
                    state.copy(gridSubTab = nextSub)
                }
            }
        }
    }

    fun selectVideoSubTab(subTab: SubTab) {
        _uiState.update { it.copy(videoSubTab = subTab, selectedFolder = null, selectedPlaylist = null) }
    }

    fun selectImageSubTab(subTab: SubTab) {
        // 切换图片子页时退出 SAF 收藏目录，保证内容源与当前子页绑定
        _uiState.update {
            it.copy(
                imageSubTab = subTab,
                selectedFolder = null,
                selectedPlaylist = null,
                openedBrowseFolder = if (subTab == SubTab.FOLDERS) it.openedBrowseFolder else null
            )
        }
    }

    fun selectAudioSubTab(subTab: SubTab) {
        _uiState.update { it.copy(audioSubTab = subTab, selectedFolder = null, selectedPlaylist = null) }
    }

    fun selectBrowseGroup(group: BrowseGroup) {
        _uiState.update { it.copy(browseGroup = group) }
    }

    fun selectGridSubTab(index: Int) {
        _uiState.update { it.copy(gridSubTab = index.coerceIn(0, 1)) }
    }

    // --- Pinch Zoom（作用于当前选项卡 + 子页）---
    // 网格：3–8 列；列表：1-6 档位。
    fun setZoomTier(targetTier: Int) {
        val state = _uiState.value
        val tab = state.currentTab
        val sub = state.currentSubTab
        val current = state.currentSubViewSettings

        val next = when (state.currentDisplayMode) {
            ViewDisplayMode.GRID -> {
                val newCols = targetTier.coerceIn(3, 8)
                if (newCols == current.gridColumns) return
                current.copy(gridColumns = newCols)
            }
            ViewDisplayMode.LIST -> {
                val newTier = targetTier.coerceIn(1, 6)
                if (newTier == current.listTier) return
                current.copy(listTier = newTier)
            }
        }

        repository.setSubViewSettings(tab, sub, next)
        _uiState.update {
            it.copy(viewSettings = it.viewSettings + (subViewSettingsKey(tab, sub) to next))
        }
    }

    fun adjustPinchZoom(direction: Float) {
        val state = _uiState.value
        val current = state.currentSubViewSettings

        val target = if (state.currentDisplayMode == ViewDisplayMode.GRID) {
            if (direction < 0f) current.gridColumns - 1 else current.gridColumns + 1
        } else {
            if (direction < 0f) current.listTier - 1 else current.listTier + 1
        }
        setZoomTier(target)
    }

    // --- Selection & Multi-Grid Playback ---
    fun toggleSelectionMode(enable: Boolean) {
        _uiState.update {
            it.copy(
                isSelectionMode = enable,
                selectedMediaIds = if (enable) it.selectedMediaIds else emptySet()
            )
        }
    }

    fun toggleMediaSelection(id: String) {
        val current = _uiState.value.selectedMediaIds.toMutableSet()
        if (current.contains(id)) {
            current.remove(id)
        } else {
            current.add(id)
        }
        val isNowSelecting = current.isNotEmpty()
        _uiState.update {
            it.copy(
                selectedMediaIds = current,
                isSelectionMode = isNowSelecting
            )
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedMediaIds = emptySet(), isSelectionMode = false) }
    }

    fun requestDeleteSelected() {
        if (_uiState.value.selectedMediaIds.isEmpty()) return
        // 直接拉起系统删除确认框，不再弹应用自己的确认弹窗
        deleteSelectedMedia(skipConfirm = false)
    }

    fun requestPlayerDelete(media: MediaItem, slotIndex: Int) {
        if (repository.isSkipDeleteConfirmation()) {
            executePlayerDelete(media, slotIndex, skipConfirm = false)
        } else {
            _uiState.update {
                it.copy(
                    showPlayerDeleteDialog = true,
                    playerDeleteTargetMedia = media,
                    playerDeleteSlotIndex = slotIndex
                )
            }
        }
    }

    fun dismissPlayerDeleteDialog() {
        _uiState.update {
            it.copy(
                showPlayerDeleteDialog = false,
                playerDeleteTargetMedia = null
            )
        }
    }

    fun executePlayerDelete(media: MediaItem, slotIndex: Int, skipConfirm: Boolean) {
        if (skipConfirm) {
            repository.setSkipDeleteConfirmation(true)
        }
        _uiState.update {
            it.copy(
                showPlayerDeleteDialog = false,
                playerDeleteTargetMedia = null
            )
        }
        launchSystemDelete(
            items = listOf(media),
            isSelectionDelete = false,
            slotIndex = slotIndex,
            replaceSlotWithNext = true
        )
    }

    fun deleteSelectedMedia(skipConfirm: Boolean) {
        if (skipConfirm) {
            repository.setSkipDeleteConfirmation(true)
        }
        val selectedIds = _uiState.value.selectedMediaIds
        if (selectedIds.isEmpty()) return

        val state = _uiState.value
        // 选中项可能来自 SAF 收藏文件夹（不在 MediaStore 列表中），需要一并纳入查找
        val safItems = state.browseLibraryFolders.flatMap { it.items } +
            state.openedBrowseFolder?.items.orEmpty()
        val allPossibleMedia = (state.videos + state.audios + state.images + safItems).distinctBy { it.id }
        val itemsToDelete = allPossibleMedia.filter { selectedIds.contains(it.id) }

        if (itemsToDelete.isEmpty()) {
            showAppToast(getApplication(), "未找到选中的媒体文件，请刷新后重试")
            return
        }
        launchSystemDelete(items = itemsToDelete, isSelectionDelete = true)
    }

    /** SAF（DocumentsContract）文档是否可删除：先尝试写权限，失败时给出明确提示 */
    private fun isSafDocumentUri(uriString: String): Boolean {
        return try {
            val uri = Uri.parse(uriString)
            uri.scheme == "content" &&
                uri.authority != MediaStore.AUTHORITY &&
                DocumentsContract.isDocumentUri(getApplication(), uri)
        } catch (_: Exception) {
            false
        }
    }

    private fun deleteSafDocuments(items: List<MediaItem>): Int {
        val resolver = getApplication<Application>().contentResolver
        var deleted = 0
        for (item in items) {
            try {
                if (DocumentsContract.deleteDocument(resolver, Uri.parse(item.uri))) deleted++
            } catch (_: Exception) {
                // 只读目录或提供方不支持删除，交给上层统一提示
            }
        }
        return deleted
    }

    private fun removeDeletedItemsFromState(items: List<MediaItem>) {
        val ids = items.map { it.id }.toSet()
        _uiState.update { state ->
            val folders = state.browseLibraryFolders.map { folder ->
                folder.copy(items = folder.items.filterNot { it.id in ids })
            }
            val opened = state.openedBrowseFolder?.let { current ->
                folders.firstOrNull { it.treeUri == current.treeUri && it.kind == current.kind }
                    ?: current.copy(items = current.items.filterNot { it.id in ids })
            }
            state.copy(browseLibraryFolders = folders, openedBrowseFolder = opened)
        }
    }

    /** 找出包含被删项的 SAF 目录，用于删除后只重查这些目录 */
    private fun favoriteFoldersContaining(items: List<MediaItem>): List<Triple<String, MediaKind, Int>> {
        if (items.isEmpty()) return emptyList()
        val ids = items.map { it.id }.toSet()
        val state = _uiState.value
        val result = LinkedHashMap<String, Triple<String, MediaKind, Int>>()
        state.browseLibraryFolders.forEach { folder ->
            if (folder.items.any { it.id in ids }) {
                val limit = maxOf(folder.items.size, INITIAL_FOLDER_ITEMS)
                result["${folder.kind}_${folder.treeUri}"] = Triple(folder.treeUri, folder.kind, limit)
            }
        }
        state.openedBrowseFolder?.let { opened ->
            if (opened.items.any { it.id in ids }) {
                val limit = maxOf(opened.items.size, INITIAL_FOLDER_ITEMS)
                result.putIfAbsent(
                    "${opened.kind}_${opened.treeUri}",
                    Triple(opened.treeUri, opened.kind, limit)
                )
            }
        }
        return result.values.toList()
    }

    private fun reloadFavoriteFolders(targets: List<Triple<String, MediaKind, Int>>) {
        targets.forEach { (treeUri, kind, limit) ->
            loadFavoriteFolderContents(treeUri, kind, limit)
        }
    }

    /**
     * 通过 MediaStore 发起删除请求（Android 11+ 由系统弹出授权确认框）。
     * 用户同意后由系统执行删除并回调 [onMediaDeleteResult]；取消或拒绝时文件保持不变。
     */
    private fun launchSystemDelete(
        items: List<MediaItem>,
        isSelectionDelete: Boolean,
        slotIndex: Int = -1,
        replaceSlotWithNext: Boolean = false
    ) {
        if (items.isEmpty()) {
            showAppToast(getApplication(), "未找到可删除的媒体文件")
            return
        }
        val context = getApplication<Application>()
        val resolver = context.contentResolver

        // SAF 文档不能走 MediaStore.createDeleteRequest，直接调用 DocumentsContract.deleteDocument；
        // 没有写权限时会失败，此时明确提示而不是静默无响应
        val safItems = items.filter { isSafDocumentUri(it.uri) }
        if (safItems.isNotEmpty()) {
            val storeItems = items.filterNot { isSafDocumentUri(it.uri) }
            // 删除会改变目录内容，先记下受影响的目录，删除后只重查这些目录
            val affectedFolders = favoriteFoldersContaining(safItems)
            viewModelScope.launch {
                val deleted = withContext(Dispatchers.IO) { deleteSafDocuments(safItems) }
                if (deleted == 0) {
                    showAppToast(
                        context,
                        "该文件夹只有读取权限，无法在应用内删除其中的文件，请在系统文件管理器中操作",
                        Toast.LENGTH_LONG
                    )
                }
                if (storeItems.isEmpty()) {
                    if (deleted > 0) {
                        finishDelete(
                            safItems,
                            isSelectionDelete,
                            slotIndex,
                            replaceSlotWithNext,
                            deleted,
                            refreshMediaLists = false
                        )
                        reloadFavoriteFolders(affectedFolders)
                    } else if (isSelectionDelete) {
                        clearSelection()
                    }
                } else {
                    if (deleted > 0) {
                        removeDeletedItemsFromState(safItems)
                        reloadFavoriteFolders(affectedFolders)
                    }
                    launchSystemDelete(storeItems, isSelectionDelete, slotIndex, replaceSlotWithNext)
                }
            }
            return
        }

        val uris = items.mapNotNull { item ->
            val uri = Uri.parse(item.uri)
            if (uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY) uri else null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uris.isNotEmpty()) {
            try {
                val intentSender = MediaStore.createDeleteRequest(resolver, uris).intentSender
                pendingDelete = PendingDeleteRequest(items, isSelectionDelete, slotIndex, replaceSlotWithNext)
                _pendingDeleteIntent.value = intentSender
            } catch (e: Exception) {
                e.printStackTrace()
                showAppToast(context, "无法发起系统删除请求: ${e.localizedMessage}")
            }
            return
        }

        // Android 10 及更低版本没有 createDeleteRequest，走直接删除；
        // Android 10 删除他人媒体会抛 RecoverableSecurityException，转为系统授权确认框
        val deletedItems = mutableListOf<MediaItem>()
        items.forEachIndexed { index, item ->
            val uri = Uri.parse(item.uri)
            try {
                if (resolver.delete(uri, null, null) > 0) deletedItems.add(item)
            } catch (e: Exception) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    e is RecoverableSecurityException
                ) {
                    // 已删除的部分先同步到界面，剩余文件交给系统确认
                    if (deletedItems.isNotEmpty()) {
                        finishDelete(
                            deletedItems,
                            isSelectionDelete,
                            slotIndex,
                            replaceSlotWithNext,
                            deletedItems.size
                        )
                    }
                    pendingDelete = PendingDeleteRequest(
                        items = items.subList(index, items.size).toList(),
                        isSelectionDelete = isSelectionDelete,
                        slotIndex = slotIndex,
                        replaceSlotWithNext = replaceSlotWithNext
                    )
                    _pendingDeleteIntent.value = e.userAction.actionIntent.intentSender
                    return
                }
                // 单个文件失败不影响其余文件
            }
        }
        if (deletedItems.isNotEmpty()) {
            finishDelete(deletedItems, isSelectionDelete, slotIndex, replaceSlotWithNext, deletedItems.size)
        } else {
            showAppToast(
                context,
                "删除失败：应用没有存储写权限，请在系统设置中授予后重试",
                Toast.LENGTH_LONG
            )
        }
    }

    /** 系统删除确认框返回结果，granted 为 true 表示用户已同意且系统完成删除 */
    fun onMediaDeleteResult(granted: Boolean) {
        val request = pendingDelete
        pendingDelete = null
        _pendingDeleteIntent.value = null
        if (request == null || !granted) return
        finishDelete(
            request.items,
            request.isSelectionDelete,
            request.slotIndex,
            request.replaceSlotWithNext,
            request.items.size
        )
    }

    /** 系统确认框已拉起，清空待启动标记，避免界面重建后重复弹窗 */
    fun onDeleteIntentLaunched() {
        _pendingDeleteIntent.value = null
    }

    private fun finishDelete(
        items: List<MediaItem>,
        isSelectionDelete: Boolean,
        slotIndex: Int,
        replaceSlotWithNext: Boolean,
        deletedCount: Int,
        refreshMediaLists: Boolean = true
    ) {
        if (isSelectionDelete) {
            _uiState.update {
                it.copy(
                    selectedMediaIds = emptySet(),
                    isSelectionMode = false
                )
            }
            showAppToast(getApplication(), "已从存储中删除 $deletedCount 个文件")
            if (refreshMediaLists) refreshKindsOf(items)
            return
        }

        val deletedIds = items.map { it.id }.toSet()
        val currentSlots = _uiState.value.activeMediaSlots.toMutableList()
        if (slotIndex in currentSlots.indices) {
            if (replaceSlotWithNext) {
                val deletedMedia = items.firstOrNull()
                val fullQueue = slotPlaybackQueue(deletedMedia)
                // 以被删项在队列中的位置为起点向后找“下一个”，找不到时再回到队列开头
                val startIndex = if (deletedMedia != null) {
                    fullQueue.indexOfFirst { it.id == deletedMedia.id }
                } else {
                    -1
                }
                val orderedQueue = if (startIndex >= 0) {
                    fullQueue.drop(startIndex + 1) + fullQueue.take(startIndex + 1)
                } else {
                    fullQueue
                }
                currentSlots[slotIndex] = orderedQueue.firstOrNull { it.id !in deletedIds }
            } else {
                currentSlots[slotIndex] = null
            }
        }

        _uiState.update {
            it.copy(
                activeMediaSlots = currentSlots,
                focusedSlotIndex = it.focusedSlotIndex?.takeIf { index ->
                    index != slotIndex || currentSlots.getOrNull(index) != null
                }
            )
        }
        if (currentSlots.filterNotNull().isEmpty()) {
            exitPlayback()
        }
        showAppToast(
            getApplication(),
            if (replaceSlotWithNext) "已删除视频并自动播放下一个" else "已删除并移除视频"
        )
        if (refreshMediaLists) refreshKindsOf(items)
    }

    /** 网格选择页读取待播放媒体的宽高比，用于自动模式计算布局 */
    fun pendingGridPlayAspectRatios(): List<Float> = pendingGridPlayItems.map { it.aspectRatio }

    fun requestGridPlayForSelection() {
        val selectedIds = _uiState.value.selectedMediaIds
        if (selectedIds.isEmpty()) return

        val selectedItems = getCurrentMediaList().filter { selectedIds.contains(it.id) }
        if (selectedItems.isEmpty()) {
            // 避免 SAF 目录等来源未进入当前列表时点击完全无反应
            showAppToast(getApplication(), "未找到所选媒体，请刷新后重试")
            return
        }

        // 先弹出应用内网格选择页，由用户确定布局后再播放
        pendingGridPlayItems = selectedItems
        _uiState.update { it.copy(showGridPickerForSelection = true) }
    }

    /** 用户在网格选择页确认布局后开始播放：多则截断，少则留空 */
    fun confirmGridPlaySelection(layout: GridLayoutDef) {
        val items = pendingGridPlayItems
        pendingGridPlayItems = emptyList()
        _uiState.update { it.copy(showGridPickerForSelection = false) }
        if (items.isEmpty()) return
        clearSelection()
        startGridPlayback(layout, items)
    }

    /** 长按收藏文件夹：对该文件夹内与目录类型一致的媒体弹出网格布局选择 */
    fun requestGridPlayForFolder(folder: BrowseLibraryFolder) {
        val items = sortMediaItems(
            folder.items.filter { item ->
                when (folder.kind) {
                    MediaKind.VIDEO -> item.isVideo
                    MediaKind.AUDIO -> !item.isVideo && !item.isImage
                    MediaKind.IMAGE -> item.isImage
                }
            },
            _uiState.value.currentSortOption
        )
        if (items.isEmpty()) {
            showAppToast(
                getApplication(),
                if (folder.isLoading) "文件夹内容加载中，请稍候" else "该文件夹内没有可播放的媒体"
            )
            return
        }
        pendingGridPlayItems = items
        _uiState.update { it.copy(showGridPickerForSelection = true) }
    }

    fun dismissGridPicker() {
        pendingGridPlayItems = emptyList()
        _uiState.update { it.copy(showGridPickerForSelection = false) }
    }

    // --- Streams ---
    fun addStream(url: String, title: String) {
        val scheme = try {
            Uri.parse(url).scheme?.lowercase()
        } catch (_: Exception) {
            null
        }
        if (scheme !in setOf("http", "https", "rtsp", "rtsps")) {
            showAppToast(getApplication(), "链接需以 http(s):// 或 rtsp(s):// 开头")
            return
        }
        if (scheme == "http") {
            val host = Uri.parse(url).host?.lowercase().orEmpty()
            val cleartextAllowed = host == "localhost" || host == "127.0.0.1" ||
                host == "10.0.2.2" || host.endsWith(".local") ||
                host == "commondatastorage.googleapis.com"
            if (!cleartextAllowed) {
                showAppToast(
                    getApplication(),
                    "Android 9+ 已禁止明文 HTTP，请改用 HTTPS 或局域网 .local 主机",
                    Toast.LENGTH_LONG
                )
                return
            }
        }
        val finalTitle = title.ifBlank { url }
        repository.addStream(url, finalTitle)
        _uiState.update { it.copy(streams = repository.getStreams()) }
        showAppToast(getApplication(), "已添加串流：$finalTitle")
    }

    fun removeStream(url: String) {
        repository.removeStream(url)
        _uiState.update { it.copy(streams = repository.getStreams()) }
    }

    // --- Playlists ---
    fun createPlaylist(
        name: String,
        isVideo: Boolean = true,
        layoutId: String? = null,
        mediaKind: MediaKind? = null
    ) {
        val kind = mediaKind ?: if (isVideo) MediaKind.VIDEO else MediaKind.AUDIO
        val newPl = Playlist(
            id = "pl_${UUID.randomUUID()}",
            name = name,
            isVideo = kind == MediaKind.VIDEO,
            mediaKind = kind,
            layoutId = layoutId,
            items = emptyList()
        )
        val updated = _uiState.value.playlists + newPl
        repository.savePlaylists(updated)
        _uiState.update { it.copy(playlists = updated) }
        Toast.makeText(getApplication(), "播放列表已创建", Toast.LENGTH_SHORT).show()
    }

    fun renamePlaylist(id: String, newName: String) {
        repository.renamePlaylist(id, newName)
        val updated = repository.loadPlaylists()
        _uiState.update { it.copy(playlists = updated) }
        Toast.makeText(getApplication(), "播放列表已重命名", Toast.LENGTH_SHORT).show()
    }

    fun deletePlaylist(id: String) {
        val updated = _uiState.value.playlists.filter { it.id != id }
        repository.savePlaylists(updated)
        _uiState.update { it.copy(playlists = updated, selectedPlaylist = null) }
        Toast.makeText(getApplication(), "播放列表已删除", Toast.LENGTH_SHORT).show()
    }

    fun saveLoopToPlaylist(
        media: MediaItem,
        startMs: Long?,
        endMs: Long?,
        playlistName: String,
        playlistKind: MediaKind = media.mediaKind
    ) {
        val hasValidLoop = (startMs != null && endMs != null && endMs > startMs)
        val playlists = _uiState.value.playlists.toMutableList()
        // 完全按用户选择的列表保存；A-B 片段同样可存入任意列表
        var targetPl = playlists.find { it.name == playlistName && it.mediaKind == playlistKind }
            ?: playlists.find { it.name == playlistName }
        if (targetPl == null) {
            targetPl = Playlist(
                id = "pl_${UUID.randomUUID()}",
                name = playlistName,
                isVideo = playlistKind == MediaKind.VIDEO,
                mediaKind = playlistKind,
                items = emptyList()
            )
            playlists.add(targetPl)
        }

        val title = if (hasValidLoop) "${media.title} [${formatDuration(startMs!!)}-${formatDuration(endMs!!)}]" else media.title
        val newItem = PlaylistItem(
            id = "pli_${UUID.randomUUID()}",
            mediaId = media.id,
            title = title,
            uri = media.uri,
            isVideo = media.isVideo,
            isImage = media.isImage,
            durationMs = media.durationMs,
            loopA = if (hasValidLoop) startMs else null,
            loopB = if (hasValidLoop) endMs else null
        )

        val updatedItems = targetPl.items + newItem
        val updatedPl = targetPl.copy(items = updatedItems)
        val index = playlists.indexOfFirst { it.id == targetPl.id }
        if (index != -1) {
            playlists[index] = updatedPl
        }

        repository.savePlaylists(playlists)
        _uiState.update { it.copy(playlists = playlists) }
        Toast.makeText(
            getApplication(),
            if (hasValidLoop) "已将A-B片段保存至【${updatedPl.name}】" else "已保存至【${updatedPl.name}】",
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * 保存当前分屏记录到用户选择的列表。
     * 不再限定「分屏列表」；若输入的是预设名称则复用该预设，避免产生重复预设。
     */
    fun saveCurrentLayoutToPlaylist(playlistName: String) {
        val layout = _uiState.value.activeGridLayout
        val slots = _uiState.value.activeMediaSlots.filterNotNull()
        if (slots.isEmpty()) {
            Toast.makeText(getApplication(), "当前网格中无音视频内容", Toast.LENGTH_SHORT).show()
            return
        }

        val playlists = _uiState.value.playlists.toMutableList()
        var targetPl = playlists.find { it.name == playlistName }
            ?: playlists.find { it.id == presetIdForName(playlistName) }
        if (targetPl == null) {
            targetPl = Playlist(
                id = presetIdForName(playlistName) ?: "pl_${UUID.randomUUID()}",
                name = playlistName,
                isVideo = true,
                mediaKind = MediaKind.VIDEO,
                items = emptyList()
            )
            playlists.add(targetPl)
        }

        val layoutItem = PlaylistItem(
            id = "pli_layout_${UUID.randomUUID()}",
            mediaId = "layout_${layout.id}",
            title = "【分屏】${layout.name} (${slots.size}窗口)",
            uri = slots.firstOrNull()?.uri ?: "",
            isVideo = true,
            durationMs = 0L,
            loopA = null,
            loopB = null,
            layoutId = layout.id,
            slotMediaUris = slots.map { it.uri },
            slotMediaTitles = slots.map { it.title },
            // 布局几何快照：恢复时不再依赖布局 id 是否仍存在
            layoutPanes = layout.panes,
            layoutCropToFill = layout.cropToFill
        )

        val updatedItems = targetPl.items + layoutItem
        val updatedPl = targetPl.copy(items = updatedItems)
        val index = playlists.indexOfFirst { it.id == targetPl.id }
        if (index != -1) {
            playlists[index] = updatedPl
        }

        repository.savePlaylists(playlists)
        _uiState.update { it.copy(playlists = playlists) }
        Toast.makeText(getApplication(), "已将当前分屏记录保存至【${updatedPl.name}】", Toast.LENGTH_SHORT).show()
    }

    fun removeItemFromPlaylist(playlistId: String, itemId: String) {
        repository.removeItemFromPlaylist(playlistId, itemId)
        val updatedPlaylists = repository.loadPlaylists()
        val currentSelected = _uiState.value.selectedPlaylist
        val updatedSelected = if (currentSelected?.id == playlistId) {
            updatedPlaylists.find { it.id == playlistId }
        } else {
            currentSelected
        }
        _uiState.update {
            it.copy(
                playlists = updatedPlaylists,
                selectedPlaylist = updatedSelected
            )
        }
        Toast.makeText(getApplication(), "已从播放列表中移除", Toast.LENGTH_SHORT).show()
    }

    fun playPlaylistItem(item: PlaylistItem) {
        if (!item.layoutId.isNullOrBlank() || item.layoutPanes.isNotEmpty()) {
            val allMedia = _uiState.value.videos + _uiState.value.audios + _uiState.value.images
            val restoredSlots = item.slotMediaUris.map { uri ->
                allMedia.find { it.uri == uri } ?: MediaItem(
                    id = "restored_${UUID.randomUUID()}",
                    title = item.slotMediaTitles.getOrNull(item.slotMediaUris.indexOf(uri)) ?: "恢复媒体",
                    uri = uri,
                    isVideo = true
                )
            }
            // 优先用保存时的几何快照重建布局；其次按 id 查找；都找不到时按媒体数重建等分网格
            val matchedLayout = if (item.layoutPanes.isNotEmpty()) {
                GridLayoutDef(
                    id = item.layoutId ?: "playlist_${item.id}",
                    name = "分屏布局",
                    category = "GENERAL",
                    panes = item.layoutPanes,
                    cropToFill = item.layoutCropToFill
                )
            } else {
                PresetGridLayouts.findLayoutById(item.layoutId)
                    ?: _uiState.value.customGrids.find { it.id == item.layoutId }
                    ?: buildFallbackGridLayout(restoredSlots.size)
            }
            startGridPlayback(matchedLayout, restoredSlots)
        } else {
            startSinglePlayback(item.toMediaItem())
        }
    }

    /** 布局快照缺失且 id 无法解析时，按媒体数量重建等分网格，避免静默退化为单窗口 */
    private fun buildFallbackGridLayout(mediaCount: Int): GridLayoutDef {
        val count = mediaCount.coerceAtLeast(1)
        val columns = ceil(sqrt(count.toDouble())).toInt().coerceAtLeast(1)
        val rows = ((count + columns - 1) / columns).coerceAtLeast(1)
        return GridLayoutDef(
            id = "restored_${rows}x$columns",
            name = "分屏 ${rows}×$columns",
            category = "GENERAL",
            panes = PresetGridLayouts.uniformPanes(rows, columns)
        )
    }

    // --- Custom Grid Layouts ---
    fun saveCustomGrid(layout: GridLayoutDef) {
        val updated = _uiState.value.customGrids + layout
        repository.saveCustomGrids(updated)
        _uiState.update { it.copy(customGrids = updated) }
        Toast.makeText(getApplication(), "自定义网格布局【${layout.name}】已保存", Toast.LENGTH_SHORT).show()
    }

    fun deleteCustomGrid(id: String) {
        val updated = _uiState.value.customGrids.filter { it.id != id }
        repository.saveCustomGrids(updated)
        _uiState.update { it.copy(customGrids = updated) }
        Toast.makeText(getApplication(), "自定义网格已删除", Toast.LENGTH_SHORT).show()
    }

    // --- Playback Orchestration ---
    fun startSinglePlayback(media: MediaItem) {
        val state = _uiState.value
        // 正在为分屏窗口选择媒体时（加号或“替换”进入的选择流程），
        // 任意类型（视频/图片/音频）都只占用目标格子，不销毁现有网格
        if (state.isSelectingVideoForSlot && state.slotTargetForNewVideo != null) {
            assignMediaToSlot(state.slotTargetForNewVideo, media)
            return
        }
        if (media.isImage) {
            startWaterfallMode(media)
            return
        }
        startGridPlayback(PresetGridLayouts.Single, listOf(media))
    }

    /** 分屏选片流程中追加到目标窗口；浏览页在已有分屏时追加；否则单视频播放 */
    fun openOrAssignMedia(media: MediaItem) {
        val state = _uiState.value
        val target = state.slotTargetForNewVideo
        if (state.isSelectingVideoForSlot && target != null) {
            assignMediaToSlot(target, media)
            return
        }
        // 图片点击直接进入图片查看页（左右滑动切换，不自动翻页）
        if (media.isImage) {
            startWaterfallMode(media)
            return
        }
        // 收藏 / 串流页添加媒体时，若已有分屏则追加到空窗口，避免摧毁前面的分屏
        if (state.currentTab == NavigationTab.BROWSE && canAppendToActiveSplit(state)) {
            appendMediaToActiveSplit(media)
            return
        }
        startSinglePlayback(media)
    }

    private fun canAppendToActiveSplit(state: GridsPlayerUiState): Boolean =
        state.hasActivePlayback &&
            state.activeMediaSlots.size > 1 &&
            state.activeMediaSlots.any { it == null }

    private fun appendMediaToActiveSplit(media: MediaItem) {
        val slots = _uiState.value.activeMediaSlots.toMutableList()
        val emptyIndex = slots.indexOfFirst { it == null }
        if (emptyIndex < 0) {
            showAppToast(getApplication(), "当前分屏已满，请先移除一个窗口中的视频")
            return
        }
        slots[emptyIndex] = media
        _uiState.update {
            it.copy(
                activeMediaSlots = slots,
                focusedSlotIndex = null,
                hasActivePlayback = true,
                isPlayingState = true,
                playbackQueue = (it.playbackQueue + media).distinctBy { m -> m.id }
            )
        }
        showAppToast(getApplication(), "已将【${media.title}】追加到分屏窗口")
    }

    /** 播放中选择新的分屏布局：保留当前槽位中的媒体，按新布局重新排布 */
    fun applyGridLayout(layout: GridLayoutDef) {
        val current = _uiState.value.activeMediaSlots.filterNotNull()
        val slots = MutableList<MediaItem?>(layout.totalSlots) { null }
        for (i in 0 until minOf(layout.totalSlots, current.size)) {
            slots[i] = current[i]
        }
        _uiState.update {
            it.copy(
                isPlayingState = true,
                hasActivePlayback = true,
                isWaterfallMode = false,
                activeGridLayout = layout,
                activeMediaSlots = slots,
                focusedSlotIndex = null,
                replaceSlotIndex = null,
                slotSwapSourceIndex = null,
                isSelectingVideoForSlot = false
            )
        }
    }

    fun startGridPlayback(layout: GridLayoutDef, mediaList: List<MediaItem>) {
        // 离开瀑布流进入网格播放时清掉会话进度
        clearWaterfallProgressSession()
        val totalSlots = layout.totalSlots
        val slots = MutableList<MediaItem?>(totalSlots) { null }
        for (i in 0 until minOf(totalSlots, mediaList.size)) {
            slots[i] = mediaList[i]
        }
        val queue = buildPlaybackQueue(mediaList)

        _uiState.update {
            it.copy(
                isPlayingState = true,
                hasActivePlayback = true,
                isWaterfallMode = false,
                activeGridLayout = layout,
                activeMediaSlots = slots,
                focusedSlotIndex = null,
                playbackQueue = queue,
                replaceSlotIndex = null,
                slotSwapSourceIndex = null,
                isSelectingVideoForSlot = false,
                slotTargetForNewVideo = null
            )
        }
    }

    /** 记录打开播放时所在页面/文件夹的媒体，作为上下滑动切换的来源 */
    private fun buildPlaybackQueue(openedMedia: List<MediaItem>): List<MediaItem> {
        val state = _uiState.value
        val contextList = when {
            state.openedBrowseFolder != null ->
                sortMediaItems(state.openedBrowseFolder!!.items, state.currentSortOption)
            state.selectedPlaylist != null -> state.selectedPlaylist!!.items.map { it.toMediaItem() }
            state.selectedFolder != null -> {
                val folderPath = state.selectedFolder!!.path
                val option = state.currentSortOption
                val source = when (state.currentTab) {
                    NavigationTab.AUDIO -> state.audios
                    NavigationTab.IMAGES -> state.images
                    else -> state.videos
                }
                sortMediaItems(source.filter { it.folderPath == folderPath }, option)
            }
            state.currentTab == NavigationTab.BROWSE ->
                sortMediaItems(state.videos + state.audios, state.currentSortOption)
            state.currentTab == NavigationTab.AUDIO ->
                sortMediaItems(state.audios, state.currentSortOption)
            else -> getCurrentMediaList()
        }
        return (contextList + openedMedia).distinctBy { it.id }
    }

    fun startWaterfallMode(initialMedia: MediaItem? = null) {
        val state = _uiState.value
        // 进入瀑布流前清理上一次会话残留的进度
        clearWaterfallProgressSession()
        // 图片不复用音视频瀑布流：按当前数据源与当前排序进入图片查看页，手势翻页、不自动切换
        if (state.currentTab == NavigationTab.IMAGES) {
            val list = imageWaterfallSourceList(state)
            if (list.isEmpty()) {
                showAppToast(getApplication(), "当前页面无可用图片")
                return
            }
            val initialIdx = initialMedia
                ?.let { m -> list.indexOfFirst { it.id == m.id } }
                ?.coerceAtLeast(0)
                ?: 0
            _uiState.update {
                it.copy(
                    isPlayingState = true,
                    hasActivePlayback = true,
                    isWaterfallMode = false,
                    isImageWaterfall = true,
                    waterfallInitialIndex = initialIdx,
                    waterfallMediaList = list
                )
            }
            return
        }
        val list = when {
            state.openedBrowseFolder != null ->
                sortMediaItems(state.openedBrowseFolder.items.filter { it.isVideo }, state.currentSortOption)
            state.selectedFolder != null -> {
                val folderPath = state.selectedFolder.path
                sortMediaItems(state.videos.filter { it.folderPath == folderPath }, state.currentSortOption)
            }
            state.selectedPlaylist != null -> {
                state.selectedPlaylist.items.map { it.toMediaItem() }
            }
            state.currentTab == NavigationTab.VIDEO -> {
                getCurrentMediaList().filter { it.isVideo }
            }
            else -> {
                getCurrentMediaList().ifEmpty { sortMediaItems(state.videos, state.currentSortOption) }
            }
        }

        if (list.isEmpty()) {
            showAppToast(getApplication(), "当前页面无可用视频进行瀑布流播放")
            return
        }
        val initialIdx = if (initialMedia != null) list.indexOfFirst { it.id == initialMedia.id }.coerceAtLeast(0) else 0

        // 进入瀑布流只登记本次会话，不批量清零进度
        // 本次会话只保留当前与上一个的进度，退出时统一销毁
        // 只登记本次会话，不再对整条列表批量清零进度
        beginWaterfallProgressSession()

        _uiState.update {
            it.copy(
                isPlayingState = true,
                hasActivePlayback = true,
                isWaterfallMode = true,
                isImageWaterfall = false,
                waterfallInitialIndex = initialIdx,
                waterfallMediaList = list
            )
        }
    }

    fun startWaterfallForFolder(folder: FolderItem, kind: MediaKind) {
        val state = _uiState.value
        val items = when (kind) {
            MediaKind.VIDEO -> state.videos.filter { it.folderPath == folder.path }
            MediaKind.AUDIO -> state.audios.filter { it.folderPath == folder.path }
            MediaKind.IMAGE -> state.images.filter { it.folderPath == folder.path }
        }
        val sorted = sortMediaItems(items, state.currentSortOption)
        if (sorted.isEmpty()) {
            showAppToast(getApplication(), "文件夹内无可用媒体")
            return
        }
        startWaterfallWithList(sorted, isImage = (kind == MediaKind.IMAGE))
    }

    fun startWaterfallForSafFolder(folder: BrowseLibraryFolder) {
        val state = _uiState.value
        val sorted = sortMediaItems(folder.items, state.currentSortOption)
        if (sorted.isEmpty()) {
            showAppToast(getApplication(), "文件夹内无可用媒体")
            return
        }
        startWaterfallWithList(sorted, isImage = (folder.kind == MediaKind.IMAGE))
    }

    fun startWaterfallForPlaylist(playlist: Playlist) {
        val hasAbOrSplit = playlist.items.any {
            (it.loopA != null && it.loopB != null) || !it.layoutId.isNullOrBlank() || it.slotMediaUris.size > 1
        }
        if (hasAbOrSplit || playlist.items.isEmpty()) {
            showAppToast(getApplication(), "包含A-B循环或分屏条目，无法进行瀑布流播放")
            return
        }
        val mediaList = playlist.items.map { it.toMediaItem() }
        startWaterfallWithList(mediaList, isImage = (playlist.mediaKind == MediaKind.IMAGE))
    }

    private fun startWaterfallWithList(list: List<MediaItem>, isImage: Boolean) {
        clearWaterfallProgressSession()
        if (isImage) {
            _uiState.update {
                it.copy(
                    isPlayingState = true,
                    hasActivePlayback = true,
                    isWaterfallMode = false,
                    isImageWaterfall = true,
                    waterfallInitialIndex = 0,
                    waterfallMediaList = list
                )
            }
        } else {
            beginWaterfallProgressSession()
            _uiState.update {
                it.copy(
                    isPlayingState = true,
                    hasActivePlayback = true,
                    isWaterfallMode = true,
                    isImageWaterfall = false,
                    waterfallInitialIndex = 0,
                    waterfallMediaList = list
                )
            }
        }
    }

    fun isWaterfallAvailable(): Boolean {
        val state = _uiState.value
        return when (state.currentTab) {
            NavigationTab.VIDEO -> when (state.videoSubTab) {
                SubTab.FILES -> true
                SubTab.FOLDERS -> state.openedBrowseFolder != null || state.selectedFolder != null
            }
            NavigationTab.AUDIO -> when (state.audioSubTab) {
                SubTab.FILES -> true
                SubTab.FOLDERS -> state.openedBrowseFolder != null || state.selectedFolder != null
            }
            NavigationTab.IMAGES -> when (state.imageSubTab) {
                SubTab.FILES -> true
                SubTab.FOLDERS -> state.openedBrowseFolder != null || state.selectedFolder != null
            }
            NavigationTab.BROWSE -> state.browseGroup == BrowseGroup.STREAMS || state.openedBrowseFolder != null
            else -> false
        }
    }

    /** 图片查看页的数据源：按当前所在子页（收藏目录 / 媒体文件夹 / 播放列表 / 媒体库）与当前排序 */
    private fun imageWaterfallSourceList(state: GridsPlayerUiState): List<MediaItem> {
        val raw = when {
            state.openedBrowseFolder != null -> state.openedBrowseFolder.items
            state.selectedPlaylist != null -> state.selectedPlaylist.items.map { it.toMediaItem() }
            state.selectedFolder != null -> state.images.filter { it.folderPath == state.selectedFolder.path }
            else -> state.images
        }
        return sortMediaItems(raw.filter { it.isImage }, state.currentSortOption)
    }

    fun resumePlaybackScreen() {
        if (_uiState.value.hasActivePlayback) {
            _uiState.update { it.copy(isPlayingState = true) }
        } else {
            // If no active playback, start first video or single demo
            val first = _uiState.value.videos.firstOrNull()
            if (first != null) {
                startSinglePlayback(first)
            } else {
                Toast.makeText(getApplication(), "暂无正在播放的内容", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** 退出单格全屏，恢复原网格布局 */
    fun exitSlotFullscreen() {
        if (_uiState.value.focusedSlotIndex != null) {
            _uiState.update { it.copy(focusedSlotIndex = null) }
        }
    }

    fun exitPlayback() {
        // 退出播放（含瀑布流）：销毁本次会话写入的进度
        clearWaterfallProgressSession()
        _uiState.update {
            it.copy(
                isPlayingState = false,
                isWaterfallMode = false,
                isImageWaterfall = false,
                isSelectingVideoForSlot = false,
                slotTargetForNewVideo = null,
                focusedSlotIndex = null
            )
        }
    }

    // --- Multi-Grid Slot Manipulation ---
    /**
     * 点击网格中加号或者替换新视频
     */
    fun openVideoPickerForSlot(slotIndex: Int) {
        _uiState.update { state ->
            // 网格编辑页没有可选视频，回退到视频媒体库；其余页面保持原位
            val base = if (state.currentTab == NavigationTab.GRID) {
                state.copy(
                    currentTab = NavigationTab.VIDEO,
                    videoSubTab = SubTab.FILES,
                    selectedFolder = null,
                    selectedPlaylist = null
                )
            } else {
                state
            }
            base.copy(
                isSelectingVideoForSlot = true,
                slotTargetForNewVideo = slotIndex,
                isPlayingState = false
            )
        }
        showAppToast(getApplication(), "请在媒体库、收藏或串流中选择要加入窗口的媒体")
    }

    fun dismissVideoPickerForSlot() {
        _uiState.update {
            it.copy(
                isSelectingVideoForSlot = false,
                slotTargetForNewVideo = null
            )
        }
    }

    fun assignMediaToSlot(slotIndex: Int, media: MediaItem) {
        val currentSlots = _uiState.value.activeMediaSlots.toMutableList()
        while (currentSlots.size <= slotIndex) {
            currentSlots.add(null)
        }
        currentSlots[slotIndex] = media
        _uiState.update {
            it.copy(
                activeMediaSlots = currentSlots,
                isSelectingVideoForSlot = false,
                slotTargetForNewVideo = null,
                hasActivePlayback = true,
                isPlayingState = true
            )
        }
        Toast.makeText(getApplication(), "已将【${media.title}】加入分屏窗口", Toast.LENGTH_SHORT).show()
    }

    fun clearSlot(slotIndex: Int) {
        val currentSlots = _uiState.value.activeMediaSlots.toMutableList()
        if (slotIndex in currentSlots.indices) {
            currentSlots[slotIndex] = null
            _uiState.update {
                it.copy(
                    activeMediaSlots = currentSlots,
                    focusedSlotIndex = it.focusedSlotIndex?.takeIf { index -> index != slotIndex }
                )
            }
            Toast.makeText(getApplication(), "已移除该窗口音视频", Toast.LENGTH_SHORT).show()
        }
    }

    /** 在网格播放中把某个窗口切换为单格全屏，再次调用恢复原布局 */
    fun toggleSlotFullscreen(slotIndex: Int) {
        val state = _uiState.value
        if (state.activeMediaSlots.getOrNull(slotIndex) == null) return
        _uiState.update {
            it.copy(focusedSlotIndex = if (it.focusedSlotIndex == slotIndex) null else slotIndex)
        }
    }

    fun deleteMediaAndClearSlot(media: MediaItem, slotIndex: Int) {
        launchSystemDelete(
            items = listOf(media),
            isSelectionDelete = false,
            slotIndex = slotIndex,
            replaceSlotWithNext = false
        )
    }

    fun playNextInSlot(slotIndex: Int) {
        val currentSlots = _uiState.value.activeMediaSlots.toMutableList()
        if (slotIndex !in currentSlots.indices) return
        val currentMedia = currentSlots[slotIndex]
        val queue = slotPlaybackQueue(currentMedia)
        if (queue.isEmpty()) return
        val currentIndex = if (currentMedia != null) queue.indexOfFirst { it.id == currentMedia.id } else -1
        val nextIndex = if (currentIndex >= 0) (currentIndex + 1) % queue.size else 0
        val nextMedia = queue[nextIndex]
        currentSlots[slotIndex] = nextMedia
        _uiState.update { it.copy(activeMediaSlots = currentSlots) }
        showAppToast(getApplication(), if (nextMedia.isVideo) "下一个视频: ${nextMedia.title}" else "下一个音频: ${nextMedia.title}")
    }

    fun playPrevInSlot(slotIndex: Int) {
        val currentSlots = _uiState.value.activeMediaSlots.toMutableList()
        if (slotIndex !in currentSlots.indices) return
        val currentMedia = currentSlots[slotIndex]
        val queue = slotPlaybackQueue(currentMedia)
        if (queue.isEmpty()) return
        val currentIndex = if (currentMedia != null) queue.indexOfFirst { it.id == currentMedia.id } else -1
        val prevIndex = if (currentIndex <= 0) queue.size - 1 else currentIndex - 1
        val prevMedia = queue[prevIndex]
        currentSlots[slotIndex] = prevMedia
        _uiState.update { it.copy(activeMediaSlots = currentSlots) }
        showAppToast(getApplication(), if (prevMedia.isVideo) "上一个视频: ${prevMedia.title}" else "上一个音频: ${prevMedia.title}")
    }

    /** 取与当前媒体同类型的上下文播放队列（图片 / 视频 / 音频各自独立） */
    private fun slotPlaybackQueue(currentMedia: MediaItem?): List<MediaItem> {
        val state = _uiState.value
        val kind = currentMedia?.mediaKind ?: MediaKind.VIDEO
        val sameType = state.playbackQueue.filter { it.mediaKind == kind }
        if (sameType.isNotEmpty()) return sameType
        return when (kind) {
            MediaKind.IMAGE -> state.images
            MediaKind.AUDIO -> state.audios
            MediaKind.VIDEO -> state.videos
        }
    }

    fun setSlotSwapSource(slotIndex: Int?) {
        _uiState.update { it.copy(slotSwapSourceIndex = slotIndex) }
    }

    fun swapMediaSlots(fromIndex: Int, toIndex: Int) {
        val current = _uiState.value.activeMediaSlots.toMutableList()
        if (fromIndex in current.indices && toIndex in current.indices) {
            val temp = current[fromIndex]
            current[fromIndex] = current[toIndex]
            current[toIndex] = temp
            _uiState.update {
                it.copy(
                    activeMediaSlots = current,
                    slotSwapSourceIndex = null
                )
            }
            Toast.makeText(getApplication(), "窗口位置已交换", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleSyncControls() {
        val next = !_uiState.value.isSyncedControls
        _uiState.update { it.copy(isSyncedControls = next) }
        Toast.makeText(getApplication(), if (next) "多屏联动锁定已开启 (音量/亮度同步)" else "多屏联动锁定已关闭 (各视频独立调节)", Toast.LENGTH_SHORT).show()
    }

    fun setSyncVolume(volume: Float) {
        _uiState.update { it.copy(syncVolume = volume) }
    }

    fun setSyncBrightness(brightness: Float) {
        _uiState.update { it.copy(syncBrightness = brightness) }
    }

    // --- Sleep Timer ---
    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        _uiState.update { it.copy(sleepTimerMinutes = minutes) }
        if (minutes > 0) {
            Toast.makeText(getApplication(), "已设置 ${minutes} 分钟后定时退出播放", Toast.LENGTH_SHORT).show()
            sleepTimerJob = viewModelScope.launch {
                var remaining = minutes
                while (remaining > 0) {
                    delay(60000L)
                    remaining--
                    _uiState.update { it.copy(sleepTimerMinutes = remaining) }
                }
                exitPlayback()
                Toast.makeText(getApplication(), "定时时间已到，已自动停止播放", Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(getApplication(), "定时关闭已取消", Toast.LENGTH_SHORT).show()
        }
    }

    // --- Lossless Video/Audio Export via VideoTrimmer ---
    /** 取消正在进行的导出：由 VideoTrimmer 的循环检查取消标记后尽快退出 */
    fun cancelExport() {
        VideoTrimmer.requestCancel()
    }

    fun exportVideoClip(uri: String, startMs: Long, endMs: Long) {
        if (_uiState.value.isExporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, exportProgress = 0f) }
            val result = VideoTrimmer.trimVideoSource(
                context = getApplication(),
                sourceUriString = uri,
                startMs = startMs,
                endMs = endMs
            ) { progress ->
                _uiState.update { it.copy(exportProgress = progress) }
            }
            _uiState.update { it.copy(isExporting = false) }
            if (result is VideoTrimmer.TrimResult.Cancelled) {
                Toast.makeText(getApplication(), "已取消导出", Toast.LENGTH_SHORT).show()
                return@launch
            }
            if (result is VideoTrimmer.TrimResult.Success) {
                Toast.makeText(getApplication(), "A-B片段导出成功！已保存至源文件所在目录", Toast.LENGTH_LONG).show()
                // 根据导出的是视频还是音频，只刷新对应的媒体库
                val isAudio = _uiState.value.audios.any { it.uri == uri } ||
                    (!_uiState.value.videos.any { it.uri == uri } && (uri.lowercase().contains("audio") || uri.endsWith(".mp3", true) || uri.endsWith(".wav", true) || uri.endsWith(".m4a", true) || uri.endsWith(".flac", true)))
                // 成功提示立即展示；等 MediaStore 索引到新文件（约 3 秒）后再刷新列表
                delay(3_000)
                if (isAudio) {
                    refreshAudios()
                } else {
                    refreshVideos()
                }
                // 源文件位于 SAF 收藏目录时，MediaStore 刷新看不到新文件，需重新加载当前打开的目录
                val opened = _uiState.value.openedBrowseFolder
                if (opened != null) {
                    loadFavoriteFolderContents(
                        opened.treeUri,
                        opened.kind,
                        opened.items.size + MORE_FOLDER_ITEMS
                    )
                }
            } else {
                val message = (result as? VideoTrimmer.TrimResult.Error)?.message
                Toast.makeText(
                    getApplication(),
                    message ?: "片段导出失败，请检查文件格式或存储权限",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // --- UI Helper Queries & Back Handling ---
    /** 按排序选项整理媒体列表，供各页面与播放队列共用，保证顺序一致 */
    fun sortMediaItems(items: List<MediaItem>, option: SortOption): List<MediaItem> = when (option) {
        SortOption.NAME_ASC -> items.sortedBy { it.title.lowercase() }
        SortOption.NAME_DESC -> items.sortedByDescending { it.title.lowercase() }
        SortOption.DATE_DESC -> items.sortedByDescending { it.dateModified }
        SortOption.DATE_ASC -> items.sortedBy { it.dateModified }
        SortOption.DURATION_DESC -> items.sortedByDescending { it.durationMs }
        SortOption.DURATION_ASC -> items.sortedBy { it.durationMs }
    }

    fun getCurrentMediaList(): List<MediaItem> {
        val state = _uiState.value
        val rawList = when (state.currentTab) {
            // 视频/音频的「文件夹库」子页进入 SAF 收藏目录后，内容源切换为该目录，
            // 否则多选后的网格播放 / 删除会因列表里找不到 SAF 条目而无响应
            NavigationTab.VIDEO -> when {
                state.videoSubTab == SubTab.FOLDERS &&
                    state.openedBrowseFolder?.kind == MediaKind.VIDEO ->
                    state.openedBrowseFolder!!.items
                state.selectedFolder != null -> state.videos.filter { it.folderPath == state.selectedFolder!!.path }
                else -> state.videos
            }
            NavigationTab.IMAGES -> when {
                // 仅在「文件夹库」子页使用打开的 SAF 目录内容
                state.imageSubTab == SubTab.FOLDERS && state.openedBrowseFolder != null ->
                    state.openedBrowseFolder!!.items
                state.selectedPlaylist != null -> state.selectedPlaylist!!.items.map { it.toMediaItem() }
                state.selectedFolder != null -> state.images.filter { it.folderPath == state.selectedFolder!!.path }
                else -> state.images
            }
            NavigationTab.AUDIO -> when {
                state.audioSubTab == SubTab.FOLDERS &&
                    state.openedBrowseFolder?.kind == MediaKind.AUDIO ->
                    state.openedBrowseFolder!!.items
                state.selectedFolder != null -> state.audios.filter { it.folderPath == state.selectedFolder!!.path }
                else -> state.audios
            }
            NavigationTab.BROWSE -> when {
                state.openedBrowseFolder != null -> state.openedBrowseFolder!!.items
                state.browseGroup == BrowseGroup.STREAMS -> state.streams
                else -> state.videos + state.audios
            }
            NavigationTab.GRID -> state.videos
        }
        return sortMediaItems(rawList, state.currentSortOption)
    }

    fun openFolder(folder: FolderItem) {
        _uiState.update { it.copy(selectedFolder = folder) }
    }

    fun closeFolder() {
        _uiState.update { it.copy(selectedFolder = null) }
    }

    fun openPlaylist(playlist: Playlist) {
        _uiState.update { it.copy(selectedPlaylist = playlist) }
    }

    fun closePlaylist() {
        _uiState.update { it.copy(selectedPlaylist = null) }
    }

    fun setTheme(theme: AppThemeMode) {
        val index = AppThemeMode.entries.indexOf(theme)
        repository.setThemeIndex(index)
        _uiState.update { it.copy(currentTheme = theme) }
    }

    fun setDisplayMode(mode: DisplayMode) {
        val index = DisplayMode.entries.indexOf(mode)
        repository.setDisplayModeIndex(index)
        _uiState.update { it.copy(displayMode = mode) }
    }

    fun saveProgress(uri: String, pos: Long) {
        repository.saveProgress(uri, pos)
    }

    /**
     * 瀑布流专用的进度写入：只保留「正在播放」和「上一个」两条记录，
     * 翻页超出范围时立即删除更早的进度，避免整表读写。
     */
    fun saveWaterfallProgress(uri: String, pos: Long) {
        if (!waterfallSessionActive) return
        repository.saveProgress(uri, pos)
        waterfallProgressUris.remove(uri)
        waterfallProgressUris.add(uri)
        while (waterfallProgressUris.size > 2) {
            repository.clearProgress(waterfallProgressUris.removeAt(0))
        }
    }

    /** 进入瀑布流会话：不遍历整表读写进度，只记录本次会话写入的条目 */
    private fun beginWaterfallProgressSession() {
        clearWaterfallProgressSession()
        waterfallSessionActive = true
    }

    /** 退出瀑布流：销毁本次会话写入的播放进度 */
    private fun clearWaterfallProgressSession() {
        waterfallSessionActive = false
        waterfallProgressUris.forEach { repository.clearProgress(it) }
        waterfallProgressUris.clear()
    }

    fun getProgress(uri: String): Long {
        return repository.getProgress(uri)
    }

    fun handleBackPressed(): Boolean {
        val state = _uiState.value
        // 单格全屏时，返回键先恢复网格布局
        if (state.isPlayingState && state.focusedSlotIndex != null) {
            exitSlotFullscreen()
            return true
        }
        if (state.isPlayingState) {
            exitPlayback()
            return true
        }
        if (state.isSelectingVideoForSlot) {
            dismissVideoPickerForSlot()
            return true
        }
        if (state.isSelectionMode) {
            clearSelection()
            return true
        }
        if (state.selectedFolder != null) {
            closeFolder()
            return true
        }
        if (state.selectedPlaylist != null) {
            closePlaylist()
            return true
        }
        if (state.openedBrowseFolder != null) {
            closeBrowseFolder()
            return true
        }
        return false
    }
}

fun PlaylistItem.toMediaItem(): MediaItem {
    return MediaItem(
        id = mediaId,
        title = title,
        uri = uri,
        path = uri,
        durationMs = durationMs,
        isVideo = isVideo,
        isImage = isImage,
        loopA = loopA,
        loopB = loopB
    )
}

/** 预设列表名称 → 固定 id；普通名称返回 null */
private fun presetIdForName(name: String): String? = when (name) {
    PRESET_LIKE_NAME -> PRESET_LIKE_ID
    PRESET_AB_NAME -> PRESET_AB_ID
    PRESET_SPLIT_NAME -> PRESET_SPLIT_ID
    else -> null
}
