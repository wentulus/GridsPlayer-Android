package com.example.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object VideoTrimmer {
    private const val TAG = "VideoTrimmer"
    private const val DEFAULT_BUFFER_SIZE = 1024 * 1024

    sealed class TrimResult {
        data class Success(val outputPath: String, val outputUri: Uri?) : TrimResult()
        data class Error(val message: String) : TrimResult()
        data object Cancelled : TrimResult()
    }

    /** 取消标记：导出为单任务，由 ViewModel 保证同一时间只有一次导出 */
    @Volatile
    private var cancelRequested = false

    fun requestCancel() {
        cancelRequested = true
    }

    suspend fun trimVideoSource(
        context: Context,
        sourceUriString: String,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit = {}
    ): TrimResult = withContext(Dispatchers.IO) {
        cancelRequested = false
        if (endMs <= startMs) {
            return@withContext TrimResult.Error("结束时间必须大于开始时间")
        }

        val (baseName, ext, isAudioOnly) = getSourceFileInfo(context, sourceUriString)
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val targetDisplayName = "${baseName}_clip_${timeStamp}.${ext}"

        val outputDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val tempFile = File(outputDir, targetDisplayName)

        var result: TrimResult = if (isAudioOnly) {
            // 音频按原格式（.mp3 / .wav / .m4a / .aac / .flac）专用无损/同格式剪辑
            tryAudioOriginalFormatTrim(context, sourceUriString, startMs, endMs, tempFile, ext, onProgress)
        } else {
            tryDirectTrim(context, sourceUriString, startMs, endMs, tempFile, false, onProgress)
        }

        if (result is TrimResult.Cancelled) {
            tempFile.delete()
            return@withContext result
        }

        if (result !is TrimResult.Success && isAudioOnly) {
            Log.w(TAG, "Audio original format trim failed, falling back to MediaCodec AAC re-encoding...")
            result = tryAudioCodecTrim(context, sourceUriString, startMs, endMs, tempFile, onProgress)
        }

        if (result is TrimResult.Success) {
            // 保存至源文件所在目录或系统 MediaStore，并同步给系统媒体服务注册
            val finalUri = saveToSourceDirectory(context, sourceUriString, tempFile, targetDisplayName, isAudioOnly, ext)
            // 无论写入成功与否都清理缓存临时文件，避免多次导出持续占用空间
            tempFile.delete()
            if (finalUri != null) {
                TrimResult.Success(finalUri.toString(), finalUri)
            } else {
                TrimResult.Error("导出文件写入源目录失败，请检查存储权限")
            }
        } else {
            // 剪辑失败时也清理可能残留的半成品
            tempFile.delete()
            result
        }
    }

    /** 音频专用的原格式导出（MP3 无损 Frame 写入 / WAV 自动加 RIFF 头 / M4A MediaMuxer） */
    private fun tryAudioOriginalFormatTrim(
        context: Context,
        sourceUriString: String,
        startMs: Long,
        endMs: Long,
        tempFile: File,
        ext: String,
        onProgress: (Float) -> Unit
    ): TrimResult {
        val lowerExt = ext.lowercase()
        return when (lowerExt) {
            "mp3" -> trimMp3Direct(context, sourceUriString, startMs, endMs, tempFile, onProgress)
            "wav" -> trimWavDirect(context, sourceUriString, startMs, endMs, tempFile, onProgress)
            else -> tryDirectTrim(context, sourceUriString, startMs, endMs, tempFile, true, onProgress)
        }
    }

    /** MP3 无损直转：提取 startUs 至 endUs 的原始 MP3 帧，按原格式导出为 .mp3 */
    private fun trimMp3Direct(
        context: Context,
        sourceUriString: String,
        startMs: Long,
        endMs: Long,
        tempFile: File,
        onProgress: (Float) -> Unit
    ): TrimResult {
        var extractor: MediaExtractor? = null
        var fos: FileOutputStream? = null

        try {
            extractor = MediaExtractor()
            val uri = Uri.parse(sourceUriString)
            if (sourceUriString.startsWith("content://")) {
                context.contentResolver.openFileDescriptor(uri, "r")?.use {
                    extractor.setDataSource(it.fileDescriptor)
                }
            } else {
                extractor.setDataSource(sourceUriString)
            }

            var audioTrackIndex = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    break
                }
            }

            if (audioTrackIndex < 0) {
                return TrimResult.Error("未找到音频轨道")
            }

            extractor.selectTrack(audioTrackIndex)
            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            val totalUs = (endUs - startUs).coerceAtLeast(1L)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            fos = FileOutputStream(tempFile)
            val buffer = ByteBuffer.allocateDirect(DEFAULT_BUFFER_SIZE)

            while (true) {
                if (cancelRequested) return TrimResult.Cancelled
                val trackIndex = extractor.sampleTrackIndex
                if (trackIndex < 0) break

                val sampleTime = extractor.sampleTime
                if (sampleTime > endUs) break

                if (sampleTime >= startUs) {
                    buffer.clear()
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize > 0) {
                        val bytes = ByteArray(sampleSize)
                        buffer.get(bytes)
                        fos.write(bytes)
                        val progress = ((sampleTime - startUs).toFloat() / totalUs).coerceIn(0f, 1f)
                        onProgress(progress)
                    }
                }

                if (!extractor.advance()) break
            }

            fos.flush()
            return TrimResult.Success(tempFile.absolutePath, Uri.fromFile(tempFile))
        } catch (e: Exception) {
            Log.e(TAG, "MP3 direct trim failed: ${e.localizedMessage}", e)
            return TrimResult.Error(e.localizedMessage ?: "MP3 直转剪辑失败")
        } finally {
            try { fos?.close() } catch (_: Exception) {}
            try { extractor?.release() } catch (_: Exception) {}
        }
    }

    /** WAV 解码与 RIFF 头封装：导出为标准的无损 .wav 文件 */
    private fun trimWavDirect(
        context: Context,
        sourceUriString: String,
        startMs: Long,
        endMs: Long,
        tempFile: File,
        onProgress: (Float) -> Unit
    ): TrimResult {
        var extractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var raf: RandomAccessFile? = null

        try {
            extractor = MediaExtractor()
            val uri = Uri.parse(sourceUriString)
            if (sourceUriString.startsWith("content://")) {
                context.contentResolver.openFileDescriptor(uri, "r")?.use {
                    extractor.setDataSource(it.fileDescriptor)
                }
            } else {
                extractor.setDataSource(sourceUriString)
            }

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = format
                    break
                }
            }

            if (audioTrackIndex < 0 || inputFormat == null) {
                return TrimResult.Error("未找到音频轨道")
            }

            extractor.selectTrack(audioTrackIndex)
            val sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: ""

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            raf = RandomAccessFile(tempFile, "rw")
            // 预留 44 字节 RIFF WAV 头部
            writeWavHeader(raf, 0, sampleRate, channelCount, 16)

            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            val totalUs = (endUs - startUs).coerceAtLeast(1L)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val bufferInfo = MediaCodec.BufferInfo()
            var totalAudioBytes = 0L
            var sawInputEOS = false
            var sawOutputEOS = false

            while (!sawOutputEOS) {
                if (cancelRequested) return TrimResult.Cancelled
                if (!sawInputEOS) {
                    val inputBufIndex = decoder.dequeueInputBuffer(10_000)
                    if (inputBufIndex >= 0) {
                        val inputBuf = decoder.getInputBuffer(inputBufIndex)
                        if (inputBuf != null) {
                            val sampleTime = extractor.sampleTime
                            if (sampleTime > endUs || sampleTime < 0) {
                                decoder.queueInputBuffer(inputBufIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEOS = true
                            } else {
                                val sampleSize = extractor.readSampleData(inputBuf, 0)
                                if (sampleSize < 0) {
                                    decoder.queueInputBuffer(inputBufIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEOS = true
                                } else {
                                    decoder.queueInputBuffer(inputBufIndex, 0, sampleSize, sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }
                }

                val decStatus = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
                if (decStatus >= 0) {
                    val pcmBuf = decoder.getOutputBuffer(decStatus)
                    if (bufferInfo.size > 0 && pcmBuf != null && bufferInfo.presentationTimeUs >= startUs) {
                        val bytes = ByteArray(bufferInfo.size)
                        pcmBuf.position(bufferInfo.offset)
                        pcmBuf.get(bytes)
                        raf.write(bytes)
                        totalAudioBytes += bufferInfo.size
                        val progress = ((bufferInfo.presentationTimeUs - startUs).toFloat() / totalUs).coerceIn(0f, 1f)
                        onProgress(progress)
                    }
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        sawOutputEOS = true
                    }
                    decoder.releaseOutputBuffer(decStatus, false)
                }
            }

            // 更新 44 字节 RIFF WAV 标头里的文件总长度与 PCM 数据长度
            raf.seek(0)
            writeWavHeader(raf, totalAudioBytes.toInt(), sampleRate, channelCount, 16)

            return TrimResult.Success(tempFile.absolutePath, Uri.fromFile(tempFile))
        } catch (e: Exception) {
            Log.e(TAG, "WAV direct trim failed: ${e.localizedMessage}", e)
            return TrimResult.Error(e.localizedMessage ?: "WAV 剪辑失败")
        } finally {
            try { decoder?.stop(); decoder?.release() } catch (_: Exception) {}
            try { raf?.close() } catch (_: Exception) {}
            try { extractor?.release() } catch (_: Exception) {}
        }
    }

    private fun writeWavHeader(
        raf: RandomAccessFile,
        pcmDataSize: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val header = ByteArray(44)

        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()

        val fileSize = pcmDataSize + 36
        header[4] = (fileSize and 0xff).toByte()
        header[5] = (fileSize shr 8 and 0xff).toByte()
        header[6] = (fileSize shr 16 and 0xff).toByte()
        header[7] = (fileSize shr 24 and 0xff).toByte()

        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()

        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()

        header[16] = 16 // Subchunk1Size (16 for PCM)
        header[17] = 0
        header[18] = 0
        header[19] = 0

        header[20] = 1 // AudioFormat (1 for PCM)
        header[21] = 0

        header[22] = channels.toByte()
        header[23] = 0

        header[24] = (sampleRate and 0xff).toByte()
        header[25] = (sampleRate shr 8 and 0xff).toByte()
        header[26] = (sampleRate shr 16 and 0xff).toByte()
        header[27] = (sampleRate shr 24 and 0xff).toByte()

        header[28] = (byteRate and 0xff).toByte()
        header[29] = (byteRate shr 8 and 0xff).toByte()
        header[30] = (byteRate shr 16 and 0xff).toByte()
        header[31] = (byteRate shr 24 and 0xff).toByte()

        header[32] = blockAlign.toByte()
        header[33] = 0

        header[34] = bitsPerSample.toByte()
        header[35] = 0

        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()

        header[40] = (pcmDataSize and 0xff).toByte()
        header[41] = (pcmDataSize shr 8 and 0xff).toByte()
        header[42] = (pcmDataSize shr 16 and 0xff).toByte()
        header[43] = (pcmDataSize shr 24 and 0xff).toByte()

        raf.write(header)
    }

    private fun tryDirectTrim(
        context: Context,
        sourceUriString: String,
        startMs: Long,
        endMs: Long,
        tempFile: File,
        isAudioOnly: Boolean,
        onProgress: (Float) -> Unit
    ): TrimResult {
        var extractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null

        try {
            extractor = MediaExtractor()
            val uri = Uri.parse(sourceUriString)
            if (sourceUriString.startsWith("http://") || sourceUriString.startsWith("https://")) {
                extractor.setDataSource(sourceUriString)
            } else if (sourceUriString.startsWith("content://")) {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: return TrimResult.Error("无法打开源文件")
                pfd.use {
                    extractor.setDataSource(it.fileDescriptor)
                }
            } else {
                extractor.setDataSource(sourceUriString)
            }

            val trackCount = extractor.trackCount
            if (trackCount == 0) {
                return TrimResult.Error("源文件未包含可用音视频轨道")
            }

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val indexMap = HashMap<Int, Int>()

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    val dstIndex = muxer.addTrack(format)
                    indexMap[i] = dstIndex
                }
            }

            if (indexMap.isEmpty()) {
                return TrimResult.Error("源视频中未发现有效的视频或音频轨道")
            }

            muxer.start()

            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            val totalDurationUs = (endUs - startUs).coerceAtLeast(1L)

            val buffer = ByteBuffer.allocateDirect(DEFAULT_BUFFER_SIZE)
            val bufferInfo = MediaCodec.BufferInfo()

            for (trackIndex in indexMap.keys) {
                extractor.selectTrack(trackIndex)
            }

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val firstPtsMap = HashMap<Int, Long>()
            val lastPtsMap = HashMap<Int, Long>()

            while (true) {
                if (cancelRequested) return TrimResult.Cancelled
                val trackIndex = extractor.sampleTrackIndex
                if (trackIndex < 0) break

                val sampleTime = extractor.sampleTime
                if (sampleTime > endUs) {
                    if (indexMap.size == 1 || isAudioOnly) break
                    extractor.advance()
                    continue
                }

                if (sampleTime >= startUs) {
                    val dstTrack = indexMap[trackIndex]
                    if (dstTrack != null) {
                        buffer.clear()
                        val sampleSize = extractor.readSampleData(buffer, 0)
                        if (sampleSize > 0) {
                            val firstPts = firstPtsMap.getOrPut(trackIndex) { sampleTime }
                            val lastPts = lastPtsMap.getOrDefault(trackIndex, -1L)
                            var ptsUs = sampleTime - firstPts
                            if (ptsUs <= lastPts) {
                                ptsUs = lastPts + 1000L
                            }
                            lastPtsMap[trackIndex] = ptsUs

                            bufferInfo.offset = 0
                            bufferInfo.size = sampleSize
                            bufferInfo.presentationTimeUs = ptsUs
                            bufferInfo.flags = extractor.sampleFlags
                            muxer.writeSampleData(dstTrack, buffer, bufferInfo)

                            val progress = ((sampleTime - startUs).toFloat() / totalDurationUs).coerceIn(0f, 1f)
                            onProgress(progress)
                        }
                    }
                }

                if (!extractor.advance()) break
            }

            muxer.stop()
            muxer.release()
            muxer = null
            extractor.release()
            extractor = null

            return TrimResult.Success(tempFile.absolutePath, Uri.fromFile(tempFile))
        } catch (e: Exception) {
            Log.e(TAG, "Direct trim failed: ${e.localizedMessage}", e)
            try {
                muxer?.release()
                extractor?.release()
            } catch (_: Exception) {}
            return TrimResult.Error(e.localizedMessage ?: "直转剪辑失败")
        }
    }

    /** 音频重编码 fallback：使用 MediaCodec 将音频解码为 PCM 并重编码为 AAC MP4 */
    private fun tryAudioCodecTrim(
        context: Context,
        sourceUriString: String,
        startMs: Long,
        endMs: Long,
        tempFile: File,
        onProgress: (Float) -> Unit
    ): TrimResult {
        var extractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            extractor = MediaExtractor()
            val uri = Uri.parse(sourceUriString)
            if (sourceUriString.startsWith("content://")) {
                context.contentResolver.openFileDescriptor(uri, "r")?.use {
                    extractor.setDataSource(it.fileDescriptor)
                }
            } else {
                extractor.setDataSource(sourceUriString)
            }

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = format
                    break
                }
            }

            if (audioTrackIndex < 0 || inputFormat == null) {
                return TrimResult.Error("未找到可解码音频轨")
            }

            extractor.selectTrack(audioTrackIndex)
            val sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: ""

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            val encodeFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, 128000)
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(encodeFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var audioTrackMuxerIndex = -1
            var muxerStarted = false

            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            val totalUs = (endUs - startUs).coerceAtLeast(1L)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val bufferInfo = MediaCodec.BufferInfo()
            val encBufferInfo = MediaCodec.BufferInfo()
            var sawInputEOS = false
            var sawDecoderEOS = false
            var sawEncoderEOS = false
            var lastPtsUs = -1L

            while (!sawEncoderEOS) {
                if (cancelRequested) return TrimResult.Cancelled
                if (!sawInputEOS) {
                    val inputBufIndex = decoder.dequeueInputBuffer(10_000)
                    if (inputBufIndex >= 0) {
                        val inputBuf = decoder.getInputBuffer(inputBufIndex)
                        if (inputBuf != null) {
                            val sampleTime = extractor.sampleTime
                            if (sampleTime > endUs || sampleTime < 0) {
                                decoder.queueInputBuffer(inputBufIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEOS = true
                            } else {
                                val sampleSize = extractor.readSampleData(inputBuf, 0)
                                if (sampleSize < 0) {
                                    decoder.queueInputBuffer(inputBufIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEOS = true
                                } else {
                                    decoder.queueInputBuffer(inputBufIndex, 0, sampleSize, sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }
                }

                if (!sawDecoderEOS) {
                    val decStatus = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    if (decStatus >= 0) {
                        val pcmBuf = decoder.getOutputBuffer(decStatus)
                        val isEOS = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        if (bufferInfo.size > 0 && pcmBuf != null && bufferInfo.presentationTimeUs >= startUs) {
                            val encInputIndex = encoder.dequeueInputBuffer(10_000)
                            if (encInputIndex >= 0) {
                                val encInputBuf = encoder.getInputBuffer(encInputIndex)
                                if (encInputBuf != null) {
                                    encInputBuf.clear()
                                    pcmBuf.position(bufferInfo.offset)
                                    pcmBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    encInputBuf.put(pcmBuf)
                                    var pts = bufferInfo.presentationTimeUs - startUs
                                    if (pts <= lastPtsUs) pts = lastPtsUs + 1000L
                                    lastPtsUs = pts
                                    encoder.queueInputBuffer(
                                        encInputIndex, 0, bufferInfo.size, pts,
                                        if (isEOS) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                                    )
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(decStatus, false)
                        if (isEOS) sawDecoderEOS = true
                    }
                }

                var encStatus = encoder.dequeueOutputBuffer(encBufferInfo, 10_000)
                while (encStatus >= 0 || encStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (encStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            audioTrackMuxerIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else {
                        val encBuf = encoder.getOutputBuffer(encStatus)
                        if (encBuf != null && encBufferInfo.size > 0 && muxerStarted) {
                            encBuf.position(encBufferInfo.offset)
                            encBuf.limit(encBufferInfo.offset + encBufferInfo.size)
                            muxer.writeSampleData(audioTrackMuxerIndex, encBuf, encBufferInfo)
                            val progress = (encBufferInfo.presentationTimeUs.toFloat() / totalUs).coerceIn(0f, 1f)
                            onProgress(progress)
                        }
                        if ((encBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawEncoderEOS = true
                            encoder.releaseOutputBuffer(encStatus, false)
                            break
                        }
                        encoder.releaseOutputBuffer(encStatus, false)
                    }
                    encStatus = encoder.dequeueOutputBuffer(encBufferInfo, 0)
                }
            }

            return TrimResult.Success(tempFile.absolutePath, Uri.fromFile(tempFile))
        } catch (e: Exception) {
            Log.e(TAG, "Audio Codec Trim failed: ${e.localizedMessage}", e)
            return TrimResult.Error(e.localizedMessage ?: "音频重编码导出失败")
        } finally {
            try { decoder?.stop(); decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop(); encoder?.release() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor?.release() } catch (_: Exception) {}
        }
    }

    /** 提取源文件 DisplayName, 扩展名及音频/视频类型 */
    private fun getSourceFileInfo(context: Context, sourceUriString: String): Triple<String, String, Boolean> {
        var name = "media"
        var ext = "mp4"
        var isAudioOnly = false

        try {
            val uri = Uri.parse(sourceUriString)
            if (sourceUriString.startsWith("content://")) {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: ""
                isAudioOnly = mime.startsWith("audio/")

                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex >= 0) {
                            val displayName = cursor.getString(nameIndex)
                            if (!displayName.isNullOrBlank()) {
                                name = displayName.substringBeforeLast('.', displayName)
                                ext = displayName.substringAfterLast('.', if (isAudioOnly) "mp3" else "mp4")
                            }
                        }
                    }
                }
            } else {
                val file = File(sourceUriString)
                val fileName = file.name
                if (fileName.isNotBlank()) {
                    name = fileName.substringBeforeLast('.', fileName)
                    ext = fileName.substringAfterLast('.', "mp4")
                }
                val lowerExt = ext.lowercase()
                isAudioOnly = lowerExt in listOf("mp3", "m4a", "flac", "wav", "aac", "ogg", "wma", "opus")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed getting source file info", e)
        }

        if (name.isBlank()) name = "media"
        if (ext.isBlank()) ext = if (isAudioOnly) "mp3" else "mp4"
        return Triple(name, ext, isAudioOnly)
    }

    /** 将导出的剪辑保存放入源文件所在的文件夹（SAF / 本地目录 / MediaStore 相对路径） */
    private fun saveToSourceDirectory(
        context: Context,
        sourceUriString: String,
        tempFile: File,
        targetDisplayName: String,
        isAudioOnly: Boolean,
        ext: String
    ): Uri? {
        val resolver = context.contentResolver
        val sourceUri = Uri.parse(sourceUriString)

        // 1. 若源文件可以通过 MediaStore 查询到绝对路径 DATA 列，直接写回同级真实文件夹
        var realParentDir: File? = null
        if (sourceUriString.startsWith("content://")) {
            try {
                resolver.query(sourceUri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (dataIdx >= 0) {
                            val path = cursor.getString(dataIdx)
                            if (!path.isNullOrBlank()) {
                                realParentDir = File(path).parentFile
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed getting DATA column from content uri", e)
            }
        } else {
            realParentDir = File(sourceUriString).parentFile
        }

        if (realParentDir != null && realParentDir.exists() && realParentDir.canWrite()) {
            try {
                val localTargetFile = File(realParentDir, targetDisplayName)
                FileInputStream(tempFile).use { input ->
                    FileOutputStream(localTargetFile).use { output ->
                        input.copyTo(output)
                    }
                }
                val mimeType = getMimeTypeFromExt(ext, isAudioOnly)
                // 异步通知媒体库扫描；调用方会延迟刷新列表，避免等待扫描阻塞导出结果
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(localTargetFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
                return Uri.fromFile(localTargetFile)
            } catch (e: Exception) {
                Log.w(TAG, "Failed direct file copy to local parent dir, fallbacking to MediaStore insert", e)
            }
        }

        // 2. 若源文件为 SAF (content://.../tree/... 或 document/...)，优先直接写入同级 SAF 文件夹
        if (sourceUriString.startsWith("content://")) {
            try {
                if (DocumentsContract.isTreeUri(sourceUri) || sourceUriString.contains("/tree/") || sourceUriString.contains("/document/")) {
                    val docId = try { DocumentsContract.getDocumentId(sourceUri) } catch (_: Exception) { null }
                    val parentDocId = docId?.substringBeforeLast('/', missingDelimiterValue = "")?.ifEmpty { null }
                    val treeUri = if (DocumentsContract.isTreeUri(sourceUri)) sourceUri else DocumentsContract.buildTreeDocumentUri(sourceUri.authority, docId ?: "")

                    val targetParent = parentDocId ?: DocumentsContract.getTreeDocumentId(treeUri)
                    val mimeType = getMimeTypeFromExt(ext, isAudioOnly)
                    val createdDocUri = DocumentsContract.createDocument(
                        resolver,
                        DocumentsContract.buildDocumentUriUsingTree(treeUri, targetParent),
                        mimeType,
                        targetDisplayName
                    )

                    if (createdDocUri != null) {
                        resolver.openOutputStream(createdDocUri)?.use { out ->
                            FileInputStream(tempFile).use { input -> input.copyTo(out) }
                        }
                        return createdDocUri
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to save into SAF folder directly, falling back to MediaStore", e)
            }
        }

        // 3. MediaStore 写入：保持与源文件一致的 RELATIVE_PATH
        return saveToMediaStore(context, tempFile, targetDisplayName, isAudioOnly, ext, sourceUri)
    }

    private fun saveToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        isAudioOnly: Boolean,
        ext: String,
        sourceUri: Uri?
    ): Uri? {
        return try {
            val resolver = context.contentResolver
            var relativePath: String? = null

            // 尝试查询源文件的 RELATIVE_PATH 保持同目录
            if (sourceUri != null && sourceUri.scheme == "content") {
                try {
                    resolver.query(sourceUri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val relIndex = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                            if (relIndex >= 0) {
                                relativePath = cursor.getString(relIndex)
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            val defaultDir = if (isAudioOnly) Environment.DIRECTORY_MUSIC + "/gridsplayer" else Environment.DIRECTORY_MOVIES + "/gridsplayer"
            val targetDir = relativePath ?: defaultDir
            val mimeType = getMimeTypeFromExt(ext, isAudioOnly)
            val contentUri = if (isAudioOnly) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, targetDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(contentUri, contentValues)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }
                uri
            } else {
                // 插入失败不能伪装成功，交给上层提示用户
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving to MediaStore", e)
            null
        }
    }

    private fun getMimeTypeFromExt(ext: String, isAudioOnly: Boolean): String = when (ext.lowercase()) {
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "m4a", "aac" -> "audio/mp4"
        "flac" -> "audio/flac"
        "ogg" -> "audio/ogg"
        else -> if (isAudioOnly) "audio/*" else "video/mp4"
    }
}
