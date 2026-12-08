package com.example.model

data class MediaItem(
    val id: String,
    val title: String,
    val uri: String,
    val path: String = "",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val dateModified: Long = 0L,
    val isVideo: Boolean = true,
    val artist: String? = null,
    val album: String? = null,
    val mimeType: String? = null,
    val folderPath: String = "",
    val folderName: String = "",
    val loopA: Long? = null,
    val loopB: Long? = null,
    val isImageAnimation: Boolean = false, // webp, gif, apng
    val isImage: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val aspectRatio: Float = 16f / 9f
)

enum class MediaKind {
    VIDEO,
    AUDIO,
    IMAGE
}

/** 媒体类型：图片 > 视频 > 音频 */
val MediaItem.mediaKind: MediaKind
    get() = when {
        isImage -> MediaKind.IMAGE
        isVideo -> MediaKind.VIDEO
        else -> MediaKind.AUDIO
    }

data class FolderItem(
    val path: String,
    val name: String,
    val count: Int,
    val isVideo: Boolean,
    val isImage: Boolean = false
)

/** 「收藏」标签页中按文件夹库形式展示的用户添加目录（SAF 目录树） */
data class BrowseLibraryFolder(
    val treeUri: String,
    val name: String,
    val kind: MediaKind = MediaKind.VIDEO,
    val items: List<MediaItem> = emptyList(),
    val isLoading: Boolean = true,
    val hasMore: Boolean = false
)

data class Playlist(
    val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isVideo: Boolean = true,
    val mediaKind: MediaKind = if (isVideo) MediaKind.VIDEO else MediaKind.AUDIO,
    val items: List<PlaylistItem> = emptyList(),
    val layoutId: String? = null // 保存网格布局信息
)

data class PlaylistItem(
    val id: String,
    val mediaId: String,
    val title: String,
    val uri: String,
    val isVideo: Boolean,
    val isImage: Boolean = false,
    val durationMs: Long,
    val loopA: Long? = null,
    val loopB: Long? = null,
    val layoutId: String? = null,
    val slotMediaUris: List<String> = emptyList(),
    val slotMediaTitles: List<String> = emptyList(),
    // 保存时的布局几何快照：恢复时优先按快照重建，避免依赖可能已不存在的布局 id
    val layoutPanes: List<GridPane> = emptyList(),
    val layoutCropToFill: Boolean = false
)

enum class SortOption {
    NAME_ASC,
    NAME_DESC,
    DATE_DESC,
    DATE_ASC,
    DURATION_DESC,
    DURATION_ASC
}

enum class ViewDisplayMode {
    GRID,
    LIST
}

enum class ThumbnailCardStyle {
    FULL_INFO,   // 模式1：显示缩略图 + 标题 + 大小 + 文件夹
    THUMB_ONLY   // 模式2：只显示缩略图和时长，隐藏文件名、大小、文件夹等
}

enum class WaterfallPlayMode {
    AUTO_NEXT,    // 1-播放完当前的自动下一个
    LOOP_CURRENT  // 2-循环播放当前文件直到上下划动切换
}

enum class NavigationTab {
    VIDEO,
    IMAGES,
    AUDIO,
    BROWSE,
    GRID
}

enum class SubTab {
    FILES,
    FOLDERS
}

// 全局播放列表预设（固定 id，避免重复创建同名预设）
const val PRESET_LIKE_ID = "pl_default_like"
const val PRESET_AB_ID = "pl_default_ab"
const val PRESET_SPLIT_ID = "pl_default_split"
const val PRESET_LIKE_NAME = "喜欢"
const val PRESET_AB_NAME = "a-b循环片段"
const val PRESET_SPLIT_NAME = "分屏列表"

/**
 * 列表模式缩略图三档：
 * LARGE 与网格最少列（2 列）时的单元格边长一致，MEDIUM / SMALL 边长依次减半。
 * 默认 SMALL，保持原有列表观感。
 */
enum class ListThumbSize {
    HALF,
    QUARTER
}

/**
 * 单个「选项卡 + 子页」的视图设置。
 * 视频 / 图片 / 音频三个选项卡之间互不影响；同一选项卡下的
 * 媒体库（FILES）、文件夹库（FOLDERS，含 SAF 收藏文件夹与本地文件夹）
 * 各自独立保存，共 3 × 2 = 6 组。
 * 播放列表已收敛为独立全局页，不再参与这组视图设置。
 */
data class SubViewSettings(
    val displayMode: ViewDisplayMode,
    val sortOption: SortOption,
    val gridColumns: Int,
    val showMediaInfo: Boolean,
    val listThumbSize: ListThumbSize = ListThumbSize.HALF,
    val listTier: Int = 1,
    /** 网格模式缩略图裁切：开启后居中裁成正方形铺满格子，默认开启 */
    val cropThumbnail: Boolean = true
) {
    companion object {
        /** 全新安装时的默认值：视频/图片网格+隐藏信息+4列；音频与串流为列表，音频列表默认第 4 档 */
        fun defaultFor(tab: NavigationTab): SubViewSettings {
            val display = when (tab) {
                NavigationTab.AUDIO, NavigationTab.BROWSE -> ViewDisplayMode.LIST
                else -> ViewDisplayMode.GRID
            }
            val sort = if (tab == NavigationTab.BROWSE) SortOption.NAME_ASC else SortOption.DATE_DESC
            return SubViewSettings(
                displayMode = display,
                sortOption = sort,
                gridColumns = 4,
                showMediaInfo = false,
                listTier = if (tab == NavigationTab.AUDIO) 4 else 1
            )
        }
    }
}

/** 视图设置存储键：选项卡 + 子页，二者共同决定一组独立设置 */
fun subViewSettingsKey(tab: NavigationTab, sub: SubTab): String = "${tab.name}_${sub.name}"

enum class BrowseGroup {
    FAVORITES,   // 收藏
    STREAMS      // 串流
}
