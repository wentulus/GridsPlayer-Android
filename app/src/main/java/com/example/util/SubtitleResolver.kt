package com.example.util

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.media3.common.C
import androidx.media3.common.MediaItem.SubtitleConfiguration
import androidx.media3.common.MimeTypes
import com.example.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * 收藏文件夹（SAF 目录）视频的外挂字幕解析：
 * 在同目录查找同名、常见后缀的字幕文件，探测编码并转成 UTF-8 后交给播放器。
 * 任何失败都静默返回 null，不影响正常播放。
 */
object SubtitleResolver {

    private val SUBTITLE_EXTENSIONS = listOf("srt", "vtt", "ass", "ssa", "sub")

    suspend fun resolve(context: Context, media: MediaItem): SubtitleConfiguration? =
        withContext(Dispatchers.IO) {
            try {
                // 仅处理 SAF 目录中的视频：媒体库条目的 folderPath 是本地路径，不参与字幕检测
                val fileUri = Uri.parse(media.uri)
                if (fileUri.scheme?.lowercase() != "content") return@withContext null
                if (!media.folderPath.startsWith("content://")) return@withContext null
                val treeUri = Uri.parse(media.folderPath)

                val docId = DocumentsContract.getDocumentId(fileUri)
                var parentId = docId.substringBeforeLast('/', missingDelimiterValue = "")
                if (parentId.isEmpty()) parentId = DocumentsContract.getTreeDocumentId(treeUri)

                val subtitleDoc = findSubtitleDocument(context, treeUri, parentId, media.title)
                    ?: return@withContext null
                val subtitleUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, subtitleDoc.first)

                val raw = context.contentResolver.openInputStream(subtitleUri)?.use { it.readBytes() }
                    ?: return@withContext null
                if (raw.isEmpty()) return@withContext null

                val text = decodeToUtf8(raw)
                if (text.isBlank()) return@withContext null

                val extension = subtitleDoc.second.substringAfterLast('.', "").lowercase()
                val mimeType = subtitleMimeType(extension) ?: return@withContext null

                // 转换后的字幕写入缓存，播放器直接读取 UTF-8 文件，避免中文乱码
                val dir = File(context.cacheDir, "subtitles").apply { mkdirs() }
                val cacheFile = File(dir, "${Integer.toHexString(media.uri.hashCode())}.$extension")
                cacheFile.writeBytes(text.toByteArray(Charsets.UTF_8))

                SubtitleConfiguration.Builder(Uri.fromFile(cacheFile))
                    .setMimeType(mimeType)
                    .setLanguage("zh")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            } catch (_: Exception) {
                null
            }
        }

    /** 同目录中按文件名排序取第一条同名、后缀为常见字幕格式的文件，返回 (documentId, 文件名) */
    private fun findSubtitleDocument(
        context: Context,
        treeUri: Uri,
        parentId: String,
        videoTitle: String
    ): Pair<String, String>? {
        val baseName = videoTitle.substringBeforeLast('.', videoTitle).lowercase()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val candidates = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val docId = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val mime = cursor.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val extension = name.substringAfterLast('.', "").lowercase()
                if (extension !in SUBTITLE_EXTENSIONS) continue
                if (name.substringBeforeLast('.', name).lowercase() != baseName) continue
                candidates.add(docId to name)
            }
        }
        return candidates.sortedBy { it.second.lowercase() }.firstOrNull()
    }

    private fun subtitleMimeType(extension: String): String? = when (extension) {
        "srt" -> MimeTypes.APPLICATION_SUBRIP
        "vtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        // .sub 常见为 MicroDVD，Media3 无对应解析器，按静默降级处理
        else -> null
    }

    /** BOM 优先；否则严格 UTF-8，失败后回退 GBK/GB18030 等中文编码 */
    private fun decodeToUtf8(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16LE"))
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE"))
        }
        val buffer = ByteBuffer.wrap(bytes)
        for (charsetName in listOf("UTF-8", "GBK", "GB18030", "Big5")) {
            try {
                val decoder = Charset.forName(charsetName).newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                return decoder.decode(buffer.duplicate()).toString().removePrefix("\uFEFF")
            } catch (_: Exception) {
                // 尝试下一个编码
            }
        }
        return String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
    }
}
