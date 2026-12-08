package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.system.Os
import android.system.OsConstants
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.min
import kotlin.math.roundToInt

object ThumbnailHelper {
    /** 缩略图目标尺寸上限：按 16:9 的卡片比例解码，避免整帧原分辨率 Bitmap 占用堆 */
    private const val THUMB_MAX_WIDTH = 480
    private const val THUMB_MAX_HEIGHT = 270

    /** 磁盘缩略图缓存：目录位于 cacheDir 下，按总大小做 LRU 淘汰 */
    private const val CACHE_VERSION = 1
    private const val DISK_CACHE_DIR = "video_thumbs"
    private const val DISK_CACHE_MAX_BYTES = 48L * 1024 * 1024

    /** 限制同时解码的帧数：快速滚动时避免大量全尺寸帧同时驻留内存 */
    private val decodeSemaphore = Semaphore(2)

    /** 缩略图加载/排队超时：超时后 UI 退出加载态并显示占位 */
    const val LOAD_TIMEOUT_MS = 8_000L

    /** 同一媒体同时只允许一个解码任务，其它请求等待同一结果 */
    private val inFlight = mutableMapOf<String, CompletableDeferred<Bitmap?>>()

    /** 磁盘读写串行化，避免并发写同一文件/淘汰时互相干扰 */
    private val diskMutex = Mutex()

    private val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSize = maxMemory / 8
    private val memoryCache = object : LruCache<String, Bitmap>(cacheSize) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return bitmap.byteCount / 1024
        }
    }

    suspend fun getVideoFrame(context: Context, uriString: String, path: String? = null): Bitmap? = withContext(Dispatchers.IO) {
        val mediaKey = buildMediaKey(uriString, path)
        if (mediaKey.isBlank()) return@withContext null

        synchronized(memoryCache) {
            memoryCache.get(mediaKey)
        }?.let { return@withContext it }

        // 同一 key 已在解码：直接等待它的结果，避免重复抽帧
        var waiter: CompletableDeferred<Bitmap?>? = null
        var owner: CompletableDeferred<Bitmap?>? = null
        synchronized(inFlight) {
            val running = inFlight[mediaKey]
            if (running != null) {
                waiter = running
            } else {
                val created = CompletableDeferred<Bitmap?>()
                owner = created
                inFlight[mediaKey] = created
            }
        }
        waiter?.let { return@withContext it.await() }

        var result: Bitmap? = null
        try {
            result = loadOrDecode(context, uriString, path, mediaKey)
        } finally {
            owner?.complete(result)
            synchronized(inFlight) {
                inFlight.remove(mediaKey)
            }
        }
        result
    }

    private suspend fun loadOrDecode(
        context: Context,
        uriString: String,
        path: String?,
        mediaKey: String
    ): Bitmap? {
        // 串流地址不联网取帧，直接交给占位图
        if (isRemoteStreamUri(uriString)) return null

        synchronized(memoryCache) {
            memoryCache.get(mediaKey)
        }?.let { return it }

        readDiskThumbnail(context, mediaKey)?.let {
            cacheInMemory(mediaKey, it)
            return it
        }

        // MediaStore 媒体优先走系统缩略图（系统侧有缓存），SAF 文档与本地文件才自行抽帧
        var bitmap: Bitmap? = if (isMediaStoreUri(uriString)) {
            loadSystemThumbnail(context, uriString)
        } else {
            null
        }

        if (bitmap == null) {
            // 排队也设上限：前面的任务卡住时不无限等待
            val acquired = withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                decodeSemaphore.acquire()
                true
            } ?: false
            if (!acquired) return null
            try {
                bitmap = runInterruptible(Dispatchers.IO) {
                    extractScaledFrame(context, uriString, path)
                }
            } finally {
                // 无论异常、取消还是超时，许可都在这里释放
                decodeSemaphore.release()
            }
        }

        if (bitmap != null) {
            cacheInMemory(mediaKey, bitmap)
            writeDiskThumbnail(context, mediaKey, bitmap)
        }
        return bitmap
    }

    private fun cacheInMemory(mediaKey: String, bitmap: Bitmap) {
        synchronized(memoryCache) {
            memoryCache.put(mediaKey, bitmap)
        }
    }

    /** MediaStore 的媒体 Uri 形如 content://media/external/... */
    private fun isMediaStoreUri(uriString: String): Boolean =
        uriString.startsWith("content://media/")

    /** Android 10+ 仅对 MediaStore 媒体使用系统缩略图 */
    private fun loadSystemThumbnail(context: Context, uriString: String): Bitmap? {
        if (!isMediaStoreUri(uriString) || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return try {
            context.contentResolver.loadThumbnail(
                Uri.parse(uriString),
                Size(THUMB_MAX_WIDTH, THUMB_MAX_HEIGHT),
                null
            )
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * 自行取帧（SAF 授权目录 / 本地文件 / 取不到系统缩略图时的回退）：
     * - 取时长 10% 附近最近的关键帧（OPTION_CLOSEST_SYNC），所有 API 版本一致；
     * - API 27+ 直接请求缩放后的帧；API 24–26 取整帧后立即缩放并回收原图。
     */
    private fun extractScaledFrame(context: Context, uriString: String, path: String?): Bitmap? {
        // SAF 文档：优先用 openFileDescriptor 拿 fd；不可用或不可 seek 时直接失败，
        // 不再回退到 setDataSource(context, uri)，避免提供方长时间阻塞
        if (isSafDocumentUri(uriString)) {
            return extractFromDocumentFd(context, uriString)
        }
        var retriever: MediaMetadataRetriever? = null
        return try {
            retriever = MediaMetadataRetriever()
            when {
                uriString.startsWith("content://") ->
                    retriever.setDataSource(context, Uri.parse(uriString))
                !path.isNullOrBlank() && File(path).exists() ->
                    retriever.setDataSource(path)
                else ->
                    retriever.setDataSource(context, Uri.parse(uriString))
            }
            decodeFrame(retriever)
        } catch (_: Throwable) {
            null
        } finally {
            try {
                retriever?.release()
            } catch (_: Throwable) {}
        }
    }

    /** SAF 文档（非 MediaStore 的 content Uri） */
    private fun isSafDocumentUri(uriString: String): Boolean =
        uriString.startsWith("content://") && !isMediaStoreUri(uriString)

    private fun isRemoteStreamUri(uriString: String): Boolean =
        uriString.startsWith("http://") || uriString.startsWith("https://")

    /**
     * 通过文件描述符取帧：不可 seek 的描述符（管道/部分云盘提供方）会让
     * MediaMetadataRetriever 长时间阻塞，这里先用 lseek 探测，失败即返回 null。
     */
    private fun extractFromDocumentFd(context: Context, uriString: String): Bitmap? {
        val descriptor = try {
            context.contentResolver.openFileDescriptor(Uri.parse(uriString), "r")
        } catch (_: Throwable) {
            null
        } ?: return null

        return descriptor.use { pfd ->
            val seekable = try {
                Os.lseek(pfd.fileDescriptor, 0L, OsConstants.SEEK_CUR) >= 0L
            } catch (_: Throwable) {
                false
            }
            if (!seekable) return@use null

            var retriever: MediaMetadataRetriever? = null
            try {
                retriever = MediaMetadataRetriever()
                retriever.setDataSource(pfd.fileDescriptor)
                decodeFrame(retriever)
            } catch (_: Throwable) {
                null
            } finally {
                try {
                    retriever?.release()
                } catch (_: Throwable) {}
            }
        }
    }

    private fun decodeFrame(retriever: MediaMetadataRetriever): Bitmap? {
        val durationMs = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?: 0L
        // 取时长 10% 附近最近的关键帧，所有 API 版本行为一致
        val targetUs = (durationMs * 1_000L / 10).coerceAtLeast(0L)

        val (targetWidth, targetHeight) = targetSize(retriever)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                targetUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                targetWidth,
                targetHeight
            )
        } else {
            val raw = retriever.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            raw?.let { scaleDown(it, targetWidth, targetHeight) }
        }
    }

    /** 按原始画面比例计算不超过 [THUMB_MAX_WIDTH]×[THUMB_MAX_HEIGHT] 的目标尺寸 */
    private fun targetSize(retriever: MediaMetadataRetriever): Pair<Int, Int> {
        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        if (width <= 0 || height <= 0) return THUMB_MAX_WIDTH to THUMB_MAX_HEIGHT
        val scale = min(
            min(THUMB_MAX_WIDTH.toFloat() / width, THUMB_MAX_HEIGHT.toFloat() / height),
            1f
        )
        if (scale >= 1f) return width to height
        return (width * scale).roundToInt().coerceAtLeast(1) to
            (height * scale).roundToInt().coerceAtLeast(1)
    }

    /** API 24–26 的回退路径：整帧解码后缩到目标尺寸，原图未被复用时立即回收 */
    private fun scaleDown(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        if (source.width <= targetWidth && source.height <= targetHeight) return source
        val scaled = Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
        if (scaled !== source) {
            source.recycle()
        }
        return scaled
    }

    /**
     * 缓存 key = 版本 + 媒体标识（Uri，缺省用本地路径）+ 文件签名（长度/修改时间）。
     * 文件被替换时签名变化会自然失效；SAF/内容 Uri 无本地签名时仅按 Uri 命中。
     */
    private fun buildMediaKey(uriString: String, path: String?): String {
        val identity = uriString.ifBlank { path.orEmpty() }
        if (identity.isBlank()) return ""
        val stamp = try {
            val file = path?.takeIf { it.isNotBlank() }?.let { File(it) }
            if (file != null && file.isFile) "${file.length()}_${file.lastModified()}" else ""
        } catch (_: Throwable) {
            ""
        }
        return "$CACHE_VERSION|$identity|$stamp"
    }

    private fun diskFile(context: Context, mediaKey: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(mediaKey.toByteArray())
        val hexDigits = "0123456789abcdef"
        val name = buildString {
            digest.forEach { byte ->
                val value = byte.toInt() and 0xFF
                append(hexDigits[value ushr 4])
                append(hexDigits[value and 0x0F])
            }
            append(".jpg")
        }
        return File(File(context.cacheDir, DISK_CACHE_DIR), name)
    }

    private suspend fun readDiskThumbnail(context: Context, mediaKey: String): Bitmap? = diskMutex.withLock {
        val file = diskFile(context, mediaKey)
        if (!file.isFile || file.length() == 0L) return@withLock null
        val bitmap = try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Throwable) {
            null
        }
        if (bitmap == null) {
            file.delete()
        } else {
            // 命中后刷新时间戳，构成磁盘 LRU
            file.setLastModified(System.currentTimeMillis())
        }
        bitmap
    }

    private suspend fun writeDiskThumbnail(context: Context, mediaKey: String, bitmap: Bitmap) = diskMutex.withLock {
        val dir = File(context.cacheDir, DISK_CACHE_DIR).apply { mkdirs() }
        val target = diskFile(context, mediaKey)
        val temp = File(dir, target.name + ".tmp")
        try {
            FileOutputStream(temp).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (_: Throwable) {
            temp.delete()
            return@withLock
        }
        trimDiskCache(dir)
    }

    /** 超过容量上限时按最后修改时间从旧到新删除，回落到上限的 80% */
    private fun trimDiskCache(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= DISK_CACHE_MAX_BYTES) return
        val targetBytes = (DISK_CACHE_MAX_BYTES * 8 / 10)
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (total <= targetBytes) return@forEach
            val length = file.length()
            if (file.delete()) total -= length
        }
    }
}

@Composable
fun VideoThumbnailView(
    uriString: String,
    path: String? = null,
    isVideo: Boolean,
    isImageAnimation: Boolean = false,
    isImage: Boolean = false,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    modifier: Modifier = Modifier,
    imageRequestSizePx: Int? = null
) {
    val context = LocalContext.current
    var bitmap by remember(uriString) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(uriString) { mutableStateOf(isVideo && !isImageAnimation) }

    if (isImage || isImageAnimation) {
        // 请求实例按素材与解码尺寸记忆：尺寸连续变化的重组不会重建请求，
        // 避免 Coil 反复取消并重新解码导致缩略图迟迟出不来
        val imageRequest = remember(uriString, path, context, imageRequestSizePx) {
            ImageRequest.Builder(context)
                .data(uriString.ifBlank { path })
                .crossfade(true)
                .apply { if (imageRequestSizePx != null) size(imageRequestSizePx) }
                .build()
        }
        // 静态图片 / GIF / 动态 WebP 统一由 Coil 加载；滚动出屏或离开页面时随组合销毁自动释放
        AsyncImage(
            model = imageRequest,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier.fillMaxSize()
        )
    } else if (isVideo) {
        LaunchedEffect(uriString, path) {
            isLoading = true
            val bmp = try {
                withTimeoutOrNull(ThumbnailHelper.LOAD_TIMEOUT_MS) {
                    ThumbnailHelper.getVideoFrame(context, uriString, path)
                }
            } catch (_: Throwable) {
                null
            }
            bitmap = bmp
            // 成功、失败、超时都退出加载态，回退到占位图标
            isLoading = false
        }

        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(Color(0xFF1E2430)),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    } else {
        // Audio fallback
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF161F2E)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Audiotrack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(32.dp)
            )
        }
    }
}
