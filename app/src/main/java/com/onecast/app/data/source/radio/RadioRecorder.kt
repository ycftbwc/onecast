package com.onecast.app.data.source.radio

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecordingStatus(
    val isRecording: Boolean = false,
    val stationTitle: String = "",
    val icyTrackTitle: String = "",
    val elapsedMs: Long = 0L,
    val bytesWritten: Long = 0L,
    val outputPath: String? = null,
)

class RadioRecorder(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recordingJob: Job? = null

    private val _status = MutableStateFlow(RecordingStatus())
    val status: StateFlow<RecordingStatus> = _status.asStateFlow()

    fun startRecording(station: AudioItem, onCompleted: suspend (AudioItem) -> Unit) {
        stopRecording()
        recordingJob = scope.launch {
            val dir = File(context.filesDir, "recordings").apply { mkdirs() }
            val safeName = station.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val ext = when {
                station.codec.contains("AAC", ignoreCase = true) -> "aac"
                station.codec.contains("OGG", ignoreCase = true) || station.codec.contains("OPUS", ignoreCase = true) -> "ogg"
                else -> "mp3"
            }
            val outFile = File(dir, "${safeName}_${stamp}.$ext")
            val startedAt = System.currentTimeMillis()
            _status.value = RecordingStatus(
                isRecording = true,
                stationTitle = station.title,
                outputPath = outFile.absolutePath,
            )

            var totalWritten = 0L
            runCatching {
                val req = Request.Builder()
                    .url(station.streamUrl)
                    .header("Icy-MetaData", "1")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val metaInt = resp.header("icy-metaint")?.toIntOrNull() ?: 0
                    val bodyStream = resp.body?.byteStream() ?: return@use
                    FileOutputStream(outFile).use { fos ->
                        if (metaInt > 0) {
                            totalWritten = copyStrippingIcyMetadata(bodyStream, fos, metaInt, startedAt, station.title, outFile.absolutePath)
                        } else {
                            val buf = ByteArray(8192)
                            while (recordingJob?.isActive == true) {
                                val read = bodyStream.read(buf)
                                if (read <= 0) break
                                fos.write(buf, 0, read)
                                totalWritten += read
                                _status.value = _status.value.copy(
                                    elapsedMs = System.currentTimeMillis() - startedAt,
                                    bytesWritten = totalWritten,
                                )
                            }
                        }
                    }
                }
            }

            val elapsed = System.currentTimeMillis() - startedAt
            _status.value = RecordingStatus(isRecording = false)
            if (outFile.exists() && totalWritten > 4096L) {
                val mimeType = when (ext) {
                    "aac" -> "audio/aac"
                    "ogg" -> "audio/ogg"
                    else -> "audio/mpeg"
                }
                val exportedUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    exportToPublicRecordings(outFile, station.title, mimeType)
                } else {
                    null
                }
                val finalStreamUrl = exportedUri ?: outFile.toURI().toString()
                val finalPathLabel = if (exportedUri != null) {
                    outFile.delete()
                    "Music/OneCast/Recordings/${outFile.name}"
                } else {
                    outFile.absolutePath
                }
                val recordedItem = AudioItem(
                    id = "rec_${outFile.name.hashCode()}",
                    mediaType = MediaType.RECORDING,
                    title = "${station.title} ($stamp)",
                    subtitle = "Saved in ${if (exportedUri != null) "Music/OneCast/Recordings" else "App storage"} · ${totalWritten / 1024} KB",
                    artistOrAuthor = station.title,
                    artworkUrl = station.artworkUrl,
                    streamUrl = finalStreamUrl,
                    durationMs = elapsed,
                    codec = ext.uppercase(),
                    isDownloaded = true,
                    localFilePath = finalPathLabel,
                    publishedAtMs = startedAt,
                )
                onCompleted(recordedItem)
            } else {
                outFile.delete()
            }
        }
    }

    fun stopRecording() {
        recordingJob?.cancel()
        recordingJob = null
        _status.value = RecordingStatus(isRecording = false)
    }

    private fun exportToPublicRecordings(
        sourceFile: File,
        stationTitle: String,
        mimeType: String,
    ): String? = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@runCatching null
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, sourceFile.name)
            put(MediaStore.Audio.Media.TITLE, "$stationTitle recording")
            put(MediaStore.Audio.Media.ARTIST, stationTitle)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/OneCast/Recordings")
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
        resolver.openOutputStream(uri)?.use { out ->
            sourceFile.inputStream().use { input -> input.copyTo(out) }
        } ?: return@runCatching null
        values.clear()
        values.put(MediaStore.Audio.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri.toString()
    }.getOrNull()

    private fun copyStrippingIcyMetadata(
        input: InputStream,
        output: FileOutputStream,
        metaInt: Int,
        startedAt: Long,
        stationTitle: String,
        outPath: String,
    ): Long {
        var total = 0L
        val chunk = ByteArray(metaInt)
        while (recordingJob?.isActive == true) {
            var offset = 0
            while (offset < metaInt) {
                val n = input.read(chunk, offset, metaInt - offset)
                if (n <= 0) return total
                offset += n
            }
            output.write(chunk, 0, offset)
            total += offset

            val metaLenByte = input.read()
            if (metaLenByte < 0) return total
            val metaLen = metaLenByte * 16
            if (metaLen > 0) {
                val metaBuf = ByteArray(metaLen)
                var mOff = 0
                while (mOff < metaLen) {
                    val m = input.read(metaBuf, mOff, metaLen - mOff)
                    if (m <= 0) return total
                    mOff += m
                }
                val metaStr = String(metaBuf, Charsets.UTF_8).trimEnd('\u0000')
                val streamTitle = Regex("StreamTitle='([^']*)'").find(metaStr)?.groupValues?.get(1).orEmpty()
                _status.value = RecordingStatus(
                    isRecording = true,
                    stationTitle = stationTitle,
                    icyTrackTitle = streamTitle,
                    elapsedMs = System.currentTimeMillis() - startedAt,
                    bytesWritten = total,
                    outputPath = outPath,
                )
            } else {
                _status.value = _status.value.copy(
                    elapsedMs = System.currentTimeMillis() - startedAt,
                    bytesWritten = total,
                )
            }
        }
        return total
    }
}
