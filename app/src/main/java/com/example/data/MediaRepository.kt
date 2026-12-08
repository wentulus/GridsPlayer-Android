package com.example.data

import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.example.model.FolderItem
import com.example.model.GridLayoutDef
import com.example.model.GridPane
import com.example.model.ListThumbSize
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
import com.example.model.SortOption
import com.example.model.SubTab
import com.example.model.SubViewSettings
import com.example.model.ThumbnailCardStyle
import com.example.model.ViewDisplayMode
import com.example.model.WaterfallPlayMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class MediaRepository(private val context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("gridsplayer_prefs", Context.MODE_PRIVATE)

    /** 已保存进度的媒体 uri，按最近写入排序，用于限制条目总数；懒加载时顺带清理旧版 hash key */
    private val progressUris: LinkedHashSet<String> by lazy {
        val uris = LinkedHashSet<String>()
        val editor = prefs.edit()
        prefs.all.keys.forEach { key ->
            if (!key.startsWith(KEY_PROGRESS_PREFIX)) return@forEach
            val value = key.removePrefix(KEY_PROGRESS_PREFIX)
            // 旧版本用 hashCode 作 key，无法还原 uri，迁移时直接删除
            if (value.matches(Regex("-?\\d+"))) {
                editor.remove(key)
            } else {
                uris.add(value)
            }
        }
        editor.apply()
        uris
    }

    companion object {
        private const val TAG = "MediaRepository"
        private const val KEY_PLAYLISTS = "playlists_json"
        private const val KEY_CUSTOM_GRIDS = "custom_grids_json"
        private const val KEY_FAVORITE_FOLDERS = "favorite_folders_set"
        private const val KEY_FAVORITE_TREES = "favorite_folder_trees"
        private const val KEY_FAVORITE_TREES_MIGRATED = "favorite_folder_trees_migrated"
        private const val KEY_STREAMS = "stream_list_json"
        private const val KEY_PROGRESS_PREFIX = "progress_"
        private const val KEY_CURRENT_THEME = "current_theme"
        private const val KEY_DISPLAY_MODE = "display_mode"
        private const val KEY_WATERFALL_PLAY_MODE = "waterfall_play_mode"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_THUMBNAIL_CARD_STYLE = "thumbnail_card_style"
        private const val KEY_FAVORITE_DISPLAY_MODE = "favorite_display_mode"
        private const val KEY_FAVORITE_SORT_OPTION = "favorite_sort_option"
        private const val KEY_VIDEO_FOLDER_SORT_OPTION = "video_folder_sort_option"
        private const val KEY_FAVORITE_GRID_COLUMNS = "favorite_grid_columns"
        private const val KEY_FAVORITE_CARD_STYLE = "favorite_card_style"
        private const val KEY_SKIP_DELETE_CONFIRMATION = "skip_delete_confirmation"
        /** 时长缓存上限：超出后整体清空，避免长期运行无限增长 */
        private const val MAX_DURATION_CACHE_ENTRIES = 4096
        /** 播放进度最多保留条数，超出后按最近写入淘汰 */
        private const val MAX_PROGRESS_ENTRIES = 500
    }

    fun isSkipDeleteConfirmation(): Boolean = prefs.getBoolean(KEY_SKIP_DELETE_CONFIRMATION, false)
    fun setSkipDeleteConfirmation(skip: Boolean) = prefs.edit().putBoolean(KEY_SKIP_DELETE_CONFIRMATION, skip).apply()

    // --- Per-Tab View & Sort Persistence ---
    fun getDisplayModeForTab(tab: NavigationTab): ViewDisplayMode {
        // 首次运行默认：音频为列表，其余（视频/图片）为网格
        val default = if (tab == NavigationTab.AUDIO) ViewDisplayMode.LIST else ViewDisplayMode.GRID
        val key = "display_mode_${tab.name}"
        val name = prefs.getString(key, default.name)
        return try {
            ViewDisplayMode.valueOf(name ?: default.name)
        } catch (_: Exception) {
            default
        }
    }

    fun setDisplayModeForTab(tab: NavigationTab, mode: ViewDisplayMode) {
        val key = "display_mode_${tab.name}"
        prefs.edit().putString(key, mode.name).apply()
    }

    fun getSortOptionForTab(tab: NavigationTab): SortOption {
        val key = "sort_option_${tab.name}"
        val name = prefs.getString(key, SortOption.DATE_DESC.name)
        return try {
            SortOption.valueOf(name ?: SortOption.DATE_DESC.name)
        } catch (_: Exception) {
            SortOption.DATE_DESC
        }
    }

    fun setSortOptionForTab(tab: NavigationTab, sort: SortOption) {
        val key = "sort_option_${tab.name}"
        prefs.edit().putString(key, sort.name).apply()
    }

    // --- 按「选项卡 + 子页」独立保存视图 / 排序 / 列数 / 媒体信息 ---
    fun getSubViewSettings(tab: NavigationTab, sub: SubTab): SubViewSettings {
        val def = SubViewSettings.defaultFor(tab)
        val prefix = "view_${tab.name}_${sub.name}"
        // 旧版本只按选项卡保存过设置，升级后作为初值沿用，避免用户配置突然重置
        val legacyDisplay = prefs.getString("display_mode_${tab.name}", null)
        val legacySort = prefs.getString("sort_option_${tab.name}", null)
        val display = try {
            ViewDisplayMode.valueOf(
                prefs.getString("${prefix}_display", legacyDisplay) ?: def.displayMode.name
            )
        } catch (_: Exception) {
            def.displayMode
        }
        val sort = try {
            SortOption.valueOf(
                prefs.getString("${prefix}_sort", legacySort) ?: def.sortOption.name
            )
        } catch (_: Exception) {
            def.sortOption
        }
        val columns = prefs.getInt(
            "${prefix}_columns",
            prefs.getInt(KEY_GRID_COLUMNS, def.gridColumns)
        ).coerceIn(3, 8)
        val showInfo = prefs.getBoolean(
            "${prefix}_show_info",
            prefs.getInt(KEY_THUMBNAIL_CARD_STYLE, ThumbnailCardStyle.THUMB_ONLY.ordinal) ==
                ThumbnailCardStyle.FULL_INFO.ordinal
        )
        val listThumb = try {
            ListThumbSize.valueOf(
                prefs.getString("${prefix}_list_thumb", ListThumbSize.HALF.name)
                    ?: ListThumbSize.HALF.name
            )
        } catch (_: Exception) {
            ListThumbSize.HALF
        }
        val listTier = prefs.getInt("${prefix}_list_tier", def.listTier).coerceIn(1, 6)
        val cropThumbnail = prefs.getBoolean("${prefix}_crop_thumbnail", true)
        return SubViewSettings(display, sort, columns, showInfo, listThumb, listTier, cropThumbnail)
    }

    fun setSubViewSettings(tab: NavigationTab, sub: SubTab, settings: SubViewSettings) {
        val prefix = "view_${tab.name}_${sub.name}"
        prefs.edit()
            .putString("${prefix}_display", settings.displayMode.name)
            .putString("${prefix}_sort", settings.sortOption.name)
            .putInt("${prefix}_columns", settings.gridColumns.coerceIn(3, 8))
            .putBoolean("${prefix}_show_info", settings.showMediaInfo)
            .putString("${prefix}_list_thumb", settings.listThumbSize.name)
            .putInt("${prefix}_list_tier", settings.listTier.coerceIn(1, 6))
            .putBoolean("${prefix}_crop_thumbnail", settings.cropThumbnail)
            .apply()
    }

    // --- Waterfall Play Mode ---
    fun getWaterfallPlayMode(): WaterfallPlayMode {
        val name = prefs.getString(KEY_WATERFALL_PLAY_MODE, WaterfallPlayMode.AUTO_NEXT.name)
        return try {
            WaterfallPlayMode.valueOf(name ?: WaterfallPlayMode.AUTO_NEXT.name)
        } catch (_: Exception) {
            WaterfallPlayMode.AUTO_NEXT
        }
    }
    fun setWaterfallPlayMode(mode: WaterfallPlayMode) {
        prefs.edit().putString(KEY_WATERFALL_PLAY_MODE, mode.name).apply()
    }

    // --- Columns & Card Style (双指缩放范围 1-6 列) ---
    fun getGridColumns(): Int = prefs.getInt(KEY_GRID_COLUMNS, 4).coerceIn(1, 6)
    fun setGridColumns(cols: Int) = prefs.edit().putInt(KEY_GRID_COLUMNS, cols.coerceIn(1, 6)).apply()

    fun getThumbnailCardStyle(): Int = prefs.getInt(KEY_THUMBNAIL_CARD_STYLE, ThumbnailCardStyle.THUMB_ONLY.ordinal)
    fun setThumbnailCardStyle(styleOrdinal: Int) = prefs.edit().putInt(KEY_THUMBNAIL_CARD_STYLE, styleOrdinal).apply()

    // --- 收藏文件夹内部媒体：独立的视图 / 排序 / 列数 / 信息显示 ---
    fun getFavoriteDisplayMode(): ViewDisplayMode {
        val name = prefs.getString(KEY_FAVORITE_DISPLAY_MODE, ViewDisplayMode.GRID.name)
        return try {
            ViewDisplayMode.valueOf(name ?: ViewDisplayMode.GRID.name)
        } catch (_: Exception) {
            ViewDisplayMode.GRID
        }
    }

    fun setFavoriteDisplayMode(mode: ViewDisplayMode) =
        prefs.edit().putString(KEY_FAVORITE_DISPLAY_MODE, mode.name).apply()

    fun getFavoriteSortOption(): SortOption {
        val name = prefs.getString(KEY_FAVORITE_SORT_OPTION, SortOption.DATE_DESC.name)
        return try {
            SortOption.valueOf(name ?: SortOption.DATE_DESC.name)
        } catch (_: Exception) {
            SortOption.DATE_DESC
        }
    }

    fun setFavoriteSortOption(sort: SortOption) =
        prefs.edit().putString(KEY_FAVORITE_SORT_OPTION, sort.name).apply()

    // --- 视频-文件夹库 文件夹详情：独立排序 ---
    fun getVideoFolderSortOption(): SortOption {
        val name = prefs.getString(KEY_VIDEO_FOLDER_SORT_OPTION, SortOption.DATE_DESC.name)
        return try {
            SortOption.valueOf(name ?: SortOption.DATE_DESC.name)
        } catch (_: Exception) {
            SortOption.DATE_DESC
        }
    }

    fun setVideoFolderSortOption(sort: SortOption) =
        prefs.edit().putString(KEY_VIDEO_FOLDER_SORT_OPTION, sort.name).apply()

    fun getFavoriteGridColumns(): Int = prefs.getInt(KEY_FAVORITE_GRID_COLUMNS, 4).coerceIn(1, 6)
    fun setFavoriteGridColumns(cols: Int) =
        prefs.edit().putInt(KEY_FAVORITE_GRID_COLUMNS, cols.coerceIn(1, 6)).apply()

    fun getFavoriteCardStyle(): Int = prefs.getInt(KEY_FAVORITE_CARD_STYLE, ThumbnailCardStyle.FULL_INFO.ordinal)
    fun setFavoriteCardStyle(styleOrdinal: Int) =
        prefs.edit().putInt(KEY_FAVORITE_CARD_STYLE, styleOrdinal).apply()

    // --- Media Queries ---
    suspend fun getVideos(): List<MediaItem> = withContext(Dispatchers.IO) {
        val list = mutableListOf<MediaItem>()

        val projection = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.MIME_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Video.Media.WIDTH)
            projection.add(MediaStore.Video.Media.HEIGHT)
        }

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        try {
            val query = context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection.toTypedArray(),
                null,
                null,
                sortOrder
            )

            query?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val widthCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cursor.getColumnIndex(MediaStore.Video.Media.WIDTH) else -1
                val heightCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT) else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val title = cursor.getString(titleCol) ?: cursor.getString(nameCol) ?: "Video $id"
                    val path = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                    val duration = cursor.getLong(durCol)
                    val size = cursor.getLong(sizeCol)
                    val date = cursor.getLong(dateCol) * 1000L
                    val mime = cursor.getString(mimeCol) ?: "video/mp4"

                    val width = if (widthCol != -1) cursor.getInt(widthCol) else 0
                    val height = if (heightCol != -1) cursor.getInt(heightCol) else 0
                    val ratio = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 16f / 9f

                    val file = File(path)

                    val parentFile = file.parentFile
                    val folderPath = parentFile?.absolutePath ?: "Internal"
                    val folderName = parentFile?.name ?: "Video"

                    list.add(
                        MediaItem(
                            id = "video_$id",
                            title = title,
                            uri = contentUri,
                            path = path,
                            durationMs = duration,
                            sizeBytes = size,
                            dateModified = date,
                            isVideo = true,
                            mimeType = mime,
                            folderPath = folderPath,
                            folderName = folderName,
                            isImageAnimation = false,
                            width = width,
                            height = height,
                            aspectRatio = ratio
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying videos", e)
        }

        list
    }

    suspend fun getAudio(): List<MediaItem> = withContext(Dispatchers.IO) {
        val list = mutableListOf<MediaItem>()

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.MIME_TYPE
        )
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
        try {
            val query = context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )

            query?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val title = cursor.getString(titleCol) ?: cursor.getString(nameCol) ?: "Audio $id"
                    val path = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                    val duration = cursor.getLong(durCol)
                    val size = cursor.getLong(sizeCol)
                    val date = cursor.getLong(dateCol) * 1000L
                    val artist = if (artistCol != -1) cursor.getString(artistCol) else null
                    val album = if (albumCol != -1) cursor.getString(albumCol) else null
                    val mime = cursor.getString(mimeCol) ?: "audio/mpeg"

                    val file = File(path)

                    val parentFile = file.parentFile
                    val folderPath = parentFile?.absolutePath ?: "Internal"
                    val folderName = parentFile?.name ?: "Audio"

                    list.add(
                        MediaItem(
                            id = "audio_$id",
                            title = title,
                            uri = contentUri,
                            path = path,
                            durationMs = duration,
                            sizeBytes = size,
                            dateModified = date,
                            isVideo = false,
                            artist = artist,
                            album = album,
                            mimeType = mime,
                            folderPath = folderPath,
                            folderName = folderName
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying audio", e)
        }

        list
    }

    fun groupIntoFolders(items: List<MediaItem>, isVideo: Boolean, isImage: Boolean = false): List<FolderItem> {
        val grouped = items.groupBy { it.folderPath }
        return grouped.map { (path, list) ->
            FolderItem(
                path = path,
                name = list.firstOrNull()?.folderName?.ifBlank { "默认目录" } ?: "默认目录",
                count = list.size,
                isVideo = isVideo,
                isImage = isImage
            )
        }.sortedByDescending { it.count }
    }

    /** 媒体库图片：GIF / 动态 WebP 标记为动图，缩略图与播放页按动图处理 */
    suspend fun getImages(): List<MediaItem> = withContext(Dispatchers.IO) {
        val list = mutableListOf<MediaItem>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.TITLE,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Images.Media.TITLE)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val title = cursor.getString(titleCol) ?: cursor.getString(nameCol) ?: "图片 $id"
                    val path = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                    val size = cursor.getLong(sizeCol)
                    val date = cursor.getLong(dateCol) * 1000L
                    val mime = cursor.getString(mimeCol) ?: "image/jpeg"
                    val width = if (widthCol != -1) cursor.getInt(widthCol) else 0
                    val height = if (heightCol != -1) cursor.getInt(heightCol) else 0
                    val ratio = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 1f
                    val lowerMime = mime.lowercase()
                    val animated = lowerMime == "image/gif" || lowerMime == "image/webp" || lowerMime == "image/apng"

                    val file = File(path)
                    val parentFile = file.parentFile

                    list.add(
                        MediaItem(
                            id = "img_$id",
                            title = title,
                            uri = contentUri,
                            path = path,
                            sizeBytes = size,
                            dateModified = date,
                            isVideo = false,
                            isImage = true,
                            mimeType = mime,
                            folderPath = parentFile?.absolutePath ?: "Internal",
                            folderName = parentFile?.name ?: "图片",
                            isImageAnimation = animated,
                            width = width,
                            height = height,
                            aspectRatio = ratio
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying images", e)
        }
        list
    }

    // --- Playlists Storage ---
    fun loadPlaylists(): List<Playlist> {
        val json = prefs.getString(KEY_PLAYLISTS, null)
        if (json.isNullOrBlank()) {
            val defaultPlaylists = listOf(
                Playlist(
                    id = PRESET_LIKE_ID,
                    name = PRESET_LIKE_NAME,
                    isVideo = true,
                    items = emptyList()
                ),
                Playlist(
                    id = PRESET_AB_ID,
                    name = PRESET_AB_NAME,
                    isVideo = true,
                    items = emptyList()
                ),
                Playlist(
                    id = PRESET_SPLIT_ID,
                    name = PRESET_SPLIT_NAME,
                    isVideo = true,
                    layoutId = null,
                    items = emptyList()
                )
            )
            savePlaylists(defaultPlaylists)
            return defaultPlaylists
        }

        return try {
            val array = JSONArray(json)
            val list = mutableListOf<Playlist>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.getString("id")
                val name = obj.getString("name")
                val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                val isVideo = obj.optBoolean("isVideo", true)
                val mediaKind = try {
                    MediaKind.valueOf(obj.optString("mediaKind", if (isVideo) MediaKind.VIDEO.name else MediaKind.AUDIO.name))
                } catch (_: Exception) {
                    if (isVideo) MediaKind.VIDEO else MediaKind.AUDIO
                }
                val layoutId = if (obj.has("layoutId") && !obj.isNull("layoutId")) obj.getString("layoutId") else null
                val itemsArray = obj.optJSONArray("items") ?: JSONArray()
                val items = mutableListOf<PlaylistItem>()
                for (j in 0 until itemsArray.length()) {
                    val itemObj = itemsArray.getJSONObject(j)
                    val itemLayoutId = if (itemObj.has("layoutId") && !itemObj.isNull("layoutId")) itemObj.getString("layoutId") else null
                    val slotUris = mutableListOf<String>()
                    val slotUrisArray = itemObj.optJSONArray("slotMediaUris")
                    if (slotUrisArray != null) {
                        for (k in 0 until slotUrisArray.length()) {
                            slotUris.add(slotUrisArray.getString(k))
                        }
                    }
                    val slotTitles = mutableListOf<String>()
                    val slotTitlesArray = itemObj.optJSONArray("slotMediaTitles")
                    if (slotTitlesArray != null) {
                        for (k in 0 until slotTitlesArray.length()) {
                            slotTitles.add(slotTitlesArray.getString(k))
                        }
                    }
                    val layoutPanes = mutableListOf<GridPane>()
                    val layoutPanesArray = itemObj.optJSONArray("layoutPanes")
                    if (layoutPanesArray != null) {
                        for (k in 0 until layoutPanesArray.length()) {
                            val paneObj = layoutPanesArray.optJSONObject(k) ?: continue
                            layoutPanes.add(
                                GridPane(
                                    id = "pane_$k",
                                    x = paneObj.optDouble("x", 0.0).toFloat(),
                                    y = paneObj.optDouble("y", 0.0).toFloat(),
                                    width = paneObj.optDouble("width", 1.0).toFloat(),
                                    height = paneObj.optDouble("height", 1.0).toFloat()
                                )
                            )
                        }
                    }

                    items.add(
                        PlaylistItem(
                            id = itemObj.getString("id"),
                            mediaId = itemObj.getString("mediaId"),
                            title = itemObj.getString("title"),
                            uri = itemObj.getString("uri"),
                            isVideo = itemObj.optBoolean("isVideo", true),
                            isImage = itemObj.optBoolean("isImage", false),
                            durationMs = itemObj.optLong("durationMs", 0L),
                            loopA = if (itemObj.has("loopA") && !itemObj.isNull("loopA")) itemObj.getLong("loopA") else null,
                            loopB = if (itemObj.has("loopB") && !itemObj.isNull("loopB")) itemObj.getLong("loopB") else null,
                            layoutId = itemLayoutId,
                            slotMediaUris = slotUris,
                            slotMediaTitles = slotTitles,
                            layoutPanes = layoutPanes,
                            layoutCropToFill = itemObj.optBoolean("layoutCropToFill", false)
                        )
                    )
                }
                list.add(
                    Playlist(
                        id = id,
                        name = name,
                        createdAt = createdAt,
                        isVideo = isVideo,
                        mediaKind = mediaKind,
                        items = items,
                        layoutId = layoutId
                    )
                )
            }
            // 清理历史版本遗留在“3-分屏列表”中的预置条目，只移除预置项，保留用户自行添加的内容
            var removedPreset = false
            val cleaned = list.map { pl ->
                if (pl.id == "pl_default_split") {
                    val remaining = pl.items.filterNot { it.id == "pli_split_default_1" }
                    if (remaining.size != pl.items.size) {
                        removedPreset = true
                        pl.copy(items = remaining)
                    } else {
                        pl
                    }
                } else {
                    pl
                }
            }
            // 统一三个预设列表：固定 id、规范名称，缺失时补建，避免重复预设
            val normalized = ensurePresetPlaylists(cleaned)
            if (removedPreset || normalized != cleaned) savePlaylists(normalized)
            normalized
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing playlists", e)
            emptyList()
        }
    }

    /**
     * 保证「喜欢 / a-b循环片段 / 分屏列表」三个预设存在且名称规范。
     * 早期版本没有固定 id、且名称带数字前缀，按 id 或旧名称识别后就地合并，避免重复预设。
     */
    private fun ensurePresetPlaylists(source: List<Playlist>): List<Playlist> {
        data class PresetDef(val id: String, val name: String)
        val defs = listOf(
            PresetDef(PRESET_LIKE_ID, PRESET_LIKE_NAME),
            PresetDef(PRESET_AB_ID, PRESET_AB_NAME),
            PresetDef(PRESET_SPLIT_ID, PRESET_SPLIT_NAME)
        )
        val result = source.toMutableList()
        for (def in defs) {
            val oldNames = setOf(def.name, "1-${def.name}", "2-${def.name}", "3-${def.name}")
            val byId = result.indexOfFirst { it.id == def.id }
            if (byId >= 0) {
                // 同名的旧列表并入该预设，防止出现两个同名预设；
                // 已存在固定 id 时保留用户重命名后的名称，不再强制改回预设名
                val dupIndices = result.indices.filter { i ->
                    i != byId && result[i].name in oldNames
                }
                if (dupIndices.isNotEmpty()) {
                    var merged = result[byId]
                    for (i in dupIndices) {
                        merged = merged.copy(items = merged.items + result[i].items)
                    }
                    result[byId] = merged
                    for (i in dupIndices.sortedDescending()) result.removeAt(i)
                }
            } else {
                val legacyIndex = result.indexOfFirst { it.name in oldNames }
                if (legacyIndex >= 0) {
                    result[legacyIndex] = result[legacyIndex].copy(id = def.id, name = def.name)
                } else {
                    result.add(
                        Playlist(
                            id = def.id,
                            name = def.name,
                            isVideo = true,
                            mediaKind = MediaKind.VIDEO,
                            items = emptyList()
                        )
                    )
                }
            }
        }
        return result
    }

    fun savePlaylists(playlists: List<Playlist>) {
        val array = JSONArray()
        for (pl in playlists) {
            val obj = JSONObject().apply {
                put("id", pl.id)
                put("name", pl.name)
                put("createdAt", pl.createdAt)
                put("isVideo", pl.isVideo)
                put("mediaKind", pl.mediaKind.name)
                if (pl.layoutId != null) put("layoutId", pl.layoutId)
                val itemsArray = JSONArray()
                for (item in pl.items) {
                    val itemObj = JSONObject().apply {
                        put("id", item.id)
                        put("mediaId", item.mediaId)
                        put("title", item.title)
                        put("uri", item.uri)
                        put("isVideo", item.isVideo)
                        put("isImage", item.isImage)
                        put("durationMs", item.durationMs)
                        if (item.loopA != null) put("loopA", item.loopA)
                        if (item.loopB != null) put("loopB", item.loopB)
                        if (item.layoutId != null) put("layoutId", item.layoutId)
                        if (item.slotMediaUris.isNotEmpty()) {
                            val urisArray = JSONArray()
                            item.slotMediaUris.forEach { urisArray.put(it) }
                            put("slotMediaUris", urisArray)
                        }
                        if (item.slotMediaTitles.isNotEmpty()) {
                            val titlesArray = JSONArray()
                            item.slotMediaTitles.forEach { titlesArray.put(it) }
                            put("slotMediaTitles", titlesArray)
                        }
                        if (item.layoutPanes.isNotEmpty()) {
                            val panesArray = JSONArray()
                            item.layoutPanes.forEach { pane ->
                                panesArray.put(JSONObject().apply {
                                    put("x", pane.x.toDouble())
                                    put("y", pane.y.toDouble())
                                    put("width", pane.width.toDouble())
                                    put("height", pane.height.toDouble())
                                })
                            }
                            put("layoutPanes", panesArray)
                            put("layoutCropToFill", item.layoutCropToFill)
                        }
                    }
                    itemsArray.put(itemObj)
                }
                put("items", itemsArray)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_PLAYLISTS, array.toString()).apply()
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        val playlists = loadPlaylists().toMutableList()
        val index = playlists.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            playlists[index] = playlists[index].copy(name = newName)
            savePlaylists(playlists)
        }
    }

    fun removeItemFromPlaylist(playlistId: String, itemId: String) {
        val playlists = loadPlaylists().toMutableList()
        val index = playlists.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            val updatedItems = playlists[index].items.filter { it.id != itemId }
            playlists[index] = playlists[index].copy(items = updatedItems)
            savePlaylists(playlists)
        }
    }

    // --- Custom Grids Storage ---
    fun loadCustomGrids(): List<GridLayoutDef> {
        val json = prefs.getString(KEY_CUSTOM_GRIDS, null) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            val list = mutableListOf<GridLayoutDef>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.getString("id")
                val name = obj.getString("name")
                val category = obj.optString("category", "GENERAL")
                val panes = if (obj.has("panes")) {
                    parseGridPanes(obj.getJSONArray("panes"))
                } else {
                    // 兼容旧版 rows/cells 结构
                    legacyRowsToPanes(obj.getJSONArray("rows"))
                }
                if (panes.isNotEmpty()) {
                    list.add(GridLayoutDef(id = id, name = name, isCustom = true, category = category, panes = panes))
                }
            }
            list
        } catch (e: Exception) {
            Log.e(TAG, "Error loading custom grids", e)
            emptyList()
        }
    }

    fun saveCustomGrids(grids: List<GridLayoutDef>) {
        val array = JSONArray()
        for (g in grids) {
            val obj = JSONObject().apply {
                put("id", g.id)
                put("name", g.name)
                put("category", g.category)
                val panesArray = JSONArray()
                for (p in g.panes) {
                    val paneObj = JSONObject().apply {
                        put("id", p.id)
                        put("x", p.x.toDouble())
                        put("y", p.y.toDouble())
                        put("width", p.width.toDouble())
                        put("height", p.height.toDouble())
                    }
                    panesArray.put(paneObj)
                }
                put("panes", panesArray)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_CUSTOM_GRIDS, array.toString()).apply()
    }

    private fun parseGridPanes(panesArray: JSONArray): List<GridPane> {
        val panes = mutableListOf<GridPane>()
        for (i in 0 until panesArray.length()) {
            val obj = panesArray.getJSONObject(i)
            panes.add(
                GridPane(
                    id = obj.getString("id"),
                    x = obj.optDouble("x", 0.0).toFloat(),
                    y = obj.optDouble("y", 0.0).toFloat(),
                    width = obj.optDouble("width", 1.0).toFloat(),
                    height = obj.optDouble("height", 1.0).toFloat()
                )
            )
        }
        return panes
    }

    /** 旧版“行 + 单元格权重”结构转换为矩形窗口 */
    private fun legacyRowsToPanes(rowsArray: JSONArray): List<GridPane> {
        data class LegacyRow(val weight: Float, val cells: List<Pair<String, Float>>)

        val rows = mutableListOf<LegacyRow>()
        for (r in 0 until rowsArray.length()) {
            val rowObj = rowsArray.getJSONObject(r)
            val rowWeight = rowObj.optDouble("weight", 1.0).toFloat().coerceAtLeast(0.01f)
            val cellsArray = rowObj.getJSONArray("cells")
            val cells = mutableListOf<Pair<String, Float>>()
            for (c in 0 until cellsArray.length()) {
                val cellObj = cellsArray.getJSONObject(c)
                cells.add(
                    cellObj.getString("id") to
                        cellObj.optDouble("weight", 1.0).toFloat().coerceAtLeast(0.01f)
                )
            }
            if (cells.isNotEmpty()) rows.add(LegacyRow(rowWeight, cells))
        }
        val totalRowWeight = rows.sumOf { it.weight.toDouble() }.toFloat()
        if (rows.isEmpty() || totalRowWeight <= 0f) return emptyList()

        val panes = mutableListOf<GridPane>()
        var y = 0f
        for (row in rows) {
            val height = row.weight / totalRowWeight
            val cellWeightSum = row.cells.sumOf { it.second.toDouble() }.toFloat()
            var x = 0f
            for ((cellId, cellWeight) in row.cells) {
                val width = if (cellWeightSum > 0f) cellWeight / cellWeightSum else 1f / row.cells.size
                panes.add(GridPane(cellId, x, y, width, height))
                x += width
            }
            y += height
        }
        return panes
    }

    // --- Favorite Folders (SAF 目录树) ---
    /** 一次性清空历史收藏记录，收藏从空白重新开始 */
    fun clearLegacyFavoritesOnce() {
        if (prefs.getBoolean(KEY_FAVORITE_TREES_MIGRATED, false)) return
        prefs.edit()
            .remove(KEY_FAVORITE_FOLDERS)
            .putBoolean(KEY_FAVORITE_TREES_MIGRATED, true)
            .apply()
    }

    data class FavoriteTree(val uri: String, val name: String, val kind: MediaKind)

    fun getFavoriteTrees(): List<FavoriteTree> {
        val raw = prefs.getString(KEY_FAVORITE_TREES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<FavoriteTree>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val uri = obj.optString("uri")
                if (uri.isBlank()) continue
                val name = obj.optString("name", "文件夹")
                val kindRaw = obj.optString("kind", "")
                if (kindRaw.isBlank()) {
                    // 旧数据没有类型：按媒体类型分发到三个选项卡
                    MediaKind.entries.forEach { k ->
                        if (result.none { it.uri == uri && it.kind == k }) {
                            result.add(FavoriteTree(uri, name, k))
                        }
                    }
                } else {
                    val kind = try {
                        MediaKind.valueOf(kindRaw)
                    } catch (_: Exception) {
                        MediaKind.VIDEO
                    }
                    if (result.none { it.uri == uri && it.kind == kind }) {
                        result.add(FavoriteTree(uri, name, kind))
                    }
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addFavoriteTree(uri: String, name: String, kind: MediaKind) {
        val current = getFavoriteTrees().filterNot { it.uri == uri && it.kind == kind } +
            FavoriteTree(uri, name, kind)
        saveFavoriteTrees(current)
    }

    fun removeFavoriteTree(uri: String, kind: MediaKind) {
        saveFavoriteTrees(getFavoriteTrees().filterNot { it.uri == uri && it.kind == kind })
    }

    private fun saveFavoriteTrees(list: List<FavoriteTree>) {
        val array = JSONArray()
        list.forEach { tree ->
            array.put(JSONObject().put("uri", tree.uri).put("name", tree.name).put("kind", tree.kind.name))
        }
        prefs.edit().putString(KEY_FAVORITE_TREES, array.toString()).apply()
    }

    data class TreeFolderLoad(val items: List<MediaItem>, val hasMore: Boolean)

    /** 按需读取 SAF 目录树中指定类型的媒体：限制递归深度与总条目数，避免大目录卡死 */
    suspend fun loadTreeFolder(
        treeUriString: String,
        maxItems: Int,
        kind: MediaKind,
        maxDepth: Int = 4,
        maxEntries: Int = 4000
    ): TreeFolderLoad = withContext(Dispatchers.IO) {
        val treeUri = try {
            Uri.parse(treeUriString)
        } catch (_: Exception) {
            return@withContext TreeFolderLoad(emptyList(), false)
        }
        val resolver = context.contentResolver
        val rootId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            return@withContext TreeFolderLoad(emptyList(), false)
        }
        val rootName = queryDocumentDisplayName(treeUri, rootId) ?: "文件夹"

        data class Node(val docId: String, val depth: Int, val folderName: String)

        val queue = ArrayDeque<Node>()
        queue.add(Node(rootId, 0, rootName))
        val collected = mutableListOf<MediaItem>()
        var visited = 0
        var hasMore = false

        while (queue.isNotEmpty()) {
            if (collected.size >= maxItems || visited >= maxEntries) {
                hasMore = true
                break
            }
            val node = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, node.docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            try {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        visited++
                        if (collected.size >= maxItems || visited >= maxEntries) {
                            hasMore = true
                            break
                        }
                        val docId = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        val mime = cursor.getString(2) ?: ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (node.depth + 1 <= maxDepth) {
                                queue.add(Node(docId, node.depth + 1, name))
                            } else {
                                hasMore = true
                            }
                        } else {
                            val wanted = when (kind) {
                                MediaKind.VIDEO -> mime.startsWith("video/") || isVideoName(name)
                                MediaKind.AUDIO -> mime.startsWith("audio/")
                                MediaKind.IMAGE -> mime.startsWith("image/")
                            }
                            if (wanted) {
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                val size = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                                val modified = if (cursor.isNull(4)) 0L else cursor.getLong(4)
                                val lowerName = name.lowercase()
                                collected.add(
                                    MediaItem(
                                        id = docUri.toString(),
                                        title = name,
                                        uri = docUri.toString(),
                                        path = "",
                                        sizeBytes = size,
                                        dateModified = modified * 1000L,
                                        isVideo = kind == MediaKind.VIDEO,
                                        isImage = kind == MediaKind.IMAGE,
                                        isImageAnimation = kind == MediaKind.IMAGE &&
                                            (lowerName.endsWith(".gif") ||
                                                lowerName.endsWith(".webp") ||
                                                lowerName.endsWith(".apng")),
                                        mimeType = mime,
                                        folderPath = treeUriString,
                                        folderName = node.folderName
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // 跳过无权限或已失效的目录
            }
        }
        TreeFolderLoad(collected, hasMore)
    }

    // SAF 目录项不含时长字段，缓存解析结果，避免重复读取
    private val durationCache = ConcurrentHashMap<String, Long>()

    /** 读取媒体时长（毫秒），失败返回 0；结果会缓存 */
    suspend fun resolveDurationMs(uriString: String): Long = withContext(Dispatchers.IO) {
        durationCache[uriString]?.let { return@withContext it }
        val ms = try {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(uriString))
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            } finally {
                retriever.release()
            }
        } catch (_: Exception) {
            0L
        }
        if (durationCache.size >= MAX_DURATION_CACHE_ENTRIES) {
            durationCache.clear()
        }
        durationCache[uriString] = ms
        ms
    }

    fun getTreeDisplayName(treeUriString: String): String {
        return try {
            val treeUri = Uri.parse(treeUriString)
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            queryDocumentDisplayName(treeUri, rootId) ?: "文件夹"
        } catch (_: Exception) {
            "文件夹"
        }
    }

    private fun queryDocumentDisplayName(treeUri: Uri, docId: String): String? {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return try {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (_: Exception) {
            null
        }
    }

    private fun isVideoName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".webm") ||
            lower.endsWith(".avi") || lower.endsWith(".mov") || lower.endsWith(".flv") ||
            lower.endsWith(".3gp") || lower.endsWith(".ts")
    }

    // --- Streams ---
    fun getStreams(): List<MediaItem> {
        val raw = prefs.getString(KEY_STREAMS, null)
        if (raw == null) {
            val presets = defaultStreams()
            saveStreams(presets)
            return presets
        }
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val url = obj.optString("url")
                if (url.isBlank()) return@mapNotNull null
                MediaItem(
                    id = "stream:$url",
                    title = obj.optString("title").ifBlank { url },
                    uri = url,
                    path = "",
                    isVideo = true
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** 各协议各预置一个公开测试源；HTTP 使用已加入明文白名单的域名 */
    private fun defaultStreams(): List<MediaItem> = listOf(
        MediaItem(
            id = "stream:https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            title = "HLS 测试源 (m3u8)",
            uri = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            path = "",
            isVideo = true
        ),
        MediaItem(
            id = "stream:https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd",
            title = "DASH 测试源 (mpd)",
            uri = "https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd",
            path = "",
            isVideo = true
        ),
        MediaItem(
            id = "stream:rtsp://wowzaec2demo.streamlock.net/vod/mp4:BigBuckBunny_115k.mov",
            title = "RTSP 测试源",
            uri = "rtsp://wowzaec2demo.streamlock.net/vod/mp4:BigBuckBunny_115k.mov",
            path = "",
            isVideo = true
        ),
        MediaItem(
            id = "stream:http://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            title = "HTTP 测试源",
            uri = "http://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            path = "",
            isVideo = true
        )
    )

    private fun saveStreams(streams: List<MediaItem>) {
        val array = JSONArray()
        streams.forEach {
            array.put(JSONObject().put("url", it.uri).put("title", it.title))
        }
        prefs.edit().putString(KEY_STREAMS, array.toString()).apply()
    }

    fun addStream(url: String, title: String) {
        val current = getStreams().filterNot { it.uri == url }
        saveStreams(current + MediaItem(id = "stream:$url", title = title, uri = url, path = "", isVideo = true))
    }

    fun removeStream(url: String) {
        saveStreams(getStreams().filterNot { it.uri == url })
    }

    // --- Playback Progress ---
    fun saveProgress(uri: String, progressMs: Long) {
        // 直接用 uri 作为 key：hashCode 可能冲突导致不同视频共用进度
        prefs.edit().putLong(KEY_PROGRESS_PREFIX + uri, progressMs).apply()
        synchronized(progressUris) {
            progressUris.remove(uri)
            progressUris.add(uri)
            if (progressUris.size > MAX_PROGRESS_ENTRIES) {
                val editor = prefs.edit()
                while (progressUris.size > MAX_PROGRESS_ENTRIES) {
                    val oldest = progressUris.first()
                    progressUris.remove(oldest)
                    editor.remove(KEY_PROGRESS_PREFIX + oldest)
                }
                editor.apply()
            }
        }
    }

    /** 删除某个媒体的播放进度（瀑布流退出时清理会话进度） */
    fun clearProgress(uri: String) {
        prefs.edit().remove(KEY_PROGRESS_PREFIX + uri).apply()
        synchronized(progressUris) { progressUris.remove(uri) }
    }

    fun getProgress(uri: String): Long {
        return prefs.getLong(KEY_PROGRESS_PREFIX + uri, 0L)
    }

    // --- Theme Preference ---
    fun getThemeIndex(): Int {
        return prefs.getInt(KEY_CURRENT_THEME, 0)
    }

    fun setThemeIndex(index: Int) {
        prefs.edit().putInt(KEY_CURRENT_THEME, index).apply()
    }

    // --- Display Mode Preference ---
    fun getDisplayModeIndex(): Int {
        return prefs.getInt(KEY_DISPLAY_MODE, 0)
    }

    fun setDisplayModeIndex(index: Int) {
        prefs.edit().putInt(KEY_DISPLAY_MODE, index).apply()
    }
}
