package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/**
 * 图片 / 动图渲染（ImageDecoder + AnimatedImageDrawable，API 28+；低版本 BitmapFactory 回退）。
 *
 * 生命周期：随 Compose 组合销毁（滚动出屏、页面离开）时停止动画并释放对 Drawable 的引用，
 * 避免多个 GIF / 动态 WebP 同时解码占用内存。
 */
@Composable
fun AnimatedImageView(
    uriString: String,
    path: String? = null,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // 按实际容器尺寸决定解码目标，避免网格小格也按屏幕级分辨率解出大位图
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val densityMetrics = context.resources.displayMetrics
        val screenLongest = densityMetrics.widthPixels.coerceAtLeast(densityMetrics.heightPixels)
        val containerLongest = maxOf(constraints.maxWidth, constraints.maxHeight)
        val targetLongest = minOf(
            containerLongest.coerceAtLeast(1),
            screenLongest,
            MAX_DECODE_DIMENSION
        ).coerceAtLeast(MIN_DECODE_DIMENSION)

        AnimatedImageContent(
            uriString = uriString,
            path = path,
            contentDescription = contentDescription,
            contentScale = contentScale,
            targetLongestPx = targetLongest
        )
    }
}

/** 解码目标边长上限：超过屏幕/容器所需的部分不再保留，显著降低单张图片占用 */
private const val MAX_DECODE_DIMENSION = 1920
private const val MIN_DECODE_DIMENSION = 256

@Composable
private fun AnimatedImageContent(
    uriString: String,
    path: String?,
    contentDescription: String?,
    contentScale: ContentScale,
    targetLongestPx: Int
) {
    val context = LocalContext.current
    var drawable by remember(uriString) { mutableStateOf<Drawable?>(null) }

    LaunchedEffect(uriString, path, targetLongestPx) {
        drawable = withContext(Dispatchers.IO) {
            decodeImage(context, uriString, path, targetLongestPx)
        }
    }

    DisposableEffect(uriString, targetLongestPx) {
        onDispose {
            (drawable as? AnimatedImageDrawable)?.stop()
            drawable = null
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = when (contentScale) {
                    ContentScale.Crop -> ImageView.ScaleType.CENTER_CROP
                    ContentScale.FillBounds -> ImageView.ScaleType.FIT_XY
                    ContentScale.None -> ImageView.ScaleType.CENTER
                    else -> ImageView.ScaleType.FIT_CENTER
                }
                setContentDescription(contentDescription)
            }
        },
        update = { view ->
            view.setImageDrawable(drawable)
            (drawable as? AnimatedImageDrawable)?.let {
                if (!it.isRunning) it.start()
                it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            }
        }
    )
}

private fun decodeImage(context: Context, uriString: String, path: String?, targetLongestPx: Int): Drawable? {
    val maxDimension = targetLongestPx.coerceAtLeast(MIN_DECODE_DIMENSION)
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoderSource = if (uriString.startsWith("content://") || uriString.startsWith("file://")) {
                ImageDecoder.createSource(context.contentResolver, Uri.parse(uriString))
            } else {
                ImageDecoder.createSource(File(uriString.ifBlank { path ?: "" }))
            }
            // GIF 帧延时为 0/极小值时，AnimatedImageDrawable 会按 VSync 连续推进，表现为“播放飞快”。
            // 这里在解码前把过小的帧延时的 GIF 数据做一次规范化（不改其它格式与帧数据）。
            val gifBytes = if (uriString.startsWith("http")) null else readIfGif(context, uriString, path)
            val normalizedGif = gifBytes?.let { normalizeGifFrameDelays(it) }
            val source = if (normalizedGif != null) {
                ImageDecoder.createSource(java.nio.ByteBuffer.wrap(normalizedGif))
            } else {
                decoderSource
            }
            ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val longest = maxOf(w, h)
                if (longest > maxDimension) {
                    val scale = maxDimension.toFloat() / longest
                    decoder.setTargetSize(
                        (w * scale).toInt().coerceAtLeast(1),
                        (h * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val source = openStream(context, uriString, path) ?: return null
            val bytes = try {
                source.use { it.readBytes() }
            } catch (_: Throwable) {
                return null
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDimension) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp: Bitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            bmp?.let { android.graphics.drawable.BitmapDrawable(context.resources, it) }
        }
    } catch (_: Throwable) {
        null
    }
}

private fun openStream(context: Context, uriString: String, path: String?): InputStream? {
    return try {
        when {
            uriString.startsWith("content://") -> context.contentResolver.openInputStream(Uri.parse(uriString))
            uriString.startsWith("file://") -> context.contentResolver.openInputStream(Uri.parse(uriString))
            uriString.startsWith("http://") || uriString.startsWith("https://") -> null
            else -> {
                val file = File(uriString.ifBlank { path ?: "" })
                if (file.exists()) file.inputStream() else null
            }
        }
    } catch (_: Throwable) {
        null
    }
}

/** GIF 中低于该值（单位：1/100 秒）的帧延时视为异常，按 [GIF_MIN_FRAME_DELAY_CS] 修正 */
private const val GIF_ABNORMAL_DELAY_CS = 3

/** 异常帧延时统一修正后的值：5 = 50ms，约 20fps，避免 0 延时按 VSync 连播 */
private const val GIF_MIN_FRAME_DELAY_CS = 5

/**
 * 仅当文件头是 GIF87a/GIF89a 时返回完整字节，避免为普通 JPG/PNG 额外读取整份数据。
 */
private fun readIfGif(context: Context, uriString: String, path: String?): ByteArray? {
    val stream = openStream(context, uriString, path) ?: return null
    return try {
        stream.use { input ->
            val head = ByteArray(16)
            var filled = 0
            while (filled < head.size) {
                val read = input.read(head, filled, head.size - filled)
                if (read <= 0) break
                filled += read
            }
            if (filled < 6) return null
            val isGif = head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() && head[2] == 'F'.code.toByte()
            if (!isGif) return null
            val rest = input.readBytes()
            val all = ByteArray(filled + rest.size)
            System.arraycopy(head, 0, all, 0, filled)
            System.arraycopy(rest, 0, all, filled, rest.size)
            all
        }
    } catch (_: Throwable) {
        null
    }
}

/**
 * 规范化 GIF 帧延时：把 0/1/2 厘秒的异常延时改成 5 厘秒，其他帧延时与图像数据保持不变。
 * 返回 null 表示无需修改（包含失败与结构异常，调用方继续走原始解码路径）。
 */
private fun normalizeGifFrameDelays(source: ByteArray): ByteArray? {
    if (source.size < 13) return null
    if (source[0] != 'G'.code.toByte() || source[1] != 'I'.code.toByte() || source[2] != 'F'.code.toByte()) return null

    // 直接复用调用方传入的字节数组（GIF 数据在解码后即丢弃），避免整份再拷贝一份
    val data = source
    var changed = false
    var pos = 13 // 6 字节文件头 + 7 字节逻辑屏幕描述符
    val screenPacked = data[10].toInt() and 0xFF
    if (screenPacked and 0x80 != 0) {
        pos += 3 * (1 shl ((screenPacked and 0x07) + 1))
    }

    while (pos < data.size) {
        when (data[pos].toInt() and 0xFF) {
            0x3B -> break // Trailer
            0x21 -> { // 扩展块
                if (pos + 1 >= data.size) break
                val label = data[pos + 1].toInt() and 0xFF
                pos += 2
                if (label == 0xF9) { // Graphic Control Extension
                    if (pos + 1 >= data.size) break
                    val blockSize = data[pos].toInt() and 0xFF
                    if (blockSize >= 3 && pos + 3 < data.size) {
                        val delay = (data[pos + 2].toInt() and 0xFF) or ((data[pos + 3].toInt() and 0xFF) shl 8)
                        if (delay < GIF_ABNORMAL_DELAY_CS) {
                            data[pos + 2] = GIF_MIN_FRAME_DELAY_CS.toByte()
                            data[pos + 3] = 0
                            changed = true
                        }
                    }
                    pos += 1 + blockSize
                    if (pos < data.size && (data[pos].toInt() and 0xFF) == 0) pos++ // Block Terminator
                } else {
                    pos = skipGifSubBlocks(data, pos)
                }
            }
            0x2C -> { // 图像描述符
                if (pos + 10 > data.size) break
                val imagePacked = data[pos + 9].toInt() and 0xFF
                pos += 10
                if (imagePacked and 0x80 != 0) {
                    pos += 3 * (1 shl ((imagePacked and 0x07) + 1))
                }
                if (pos >= data.size) break
                pos += 1 // LZW Minimum Code Size
                pos = skipGifSubBlocks(data, pos)
            }
            else -> break
        }
    }
    return if (changed) data else null
}

private fun skipGifSubBlocks(data: ByteArray, start: Int): Int {
    var p = start
    while (p < data.size) {
        val size = data[p].toInt() and 0xFF
        p += 1
        if (size == 0) break
        p += size
    }
    return p.coerceAtMost(data.size)
}
