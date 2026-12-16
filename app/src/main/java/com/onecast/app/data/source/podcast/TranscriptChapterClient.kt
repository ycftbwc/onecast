package com.onecast.app.data.source.podcast

import com.onecast.app.core.model.Chapter
import com.onecast.app.core.model.TranscriptCue
import com.onecast.app.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
internal data class JsonChaptersDoc(val chapters: List<JsonChapterDto> = emptyList())

@Serializable
internal data class JsonChapterDto(
    val startTime: Double = 0.0,
    val title: String = "",
    val img: String = "",
    val url: String = "",
)

@Serializable
internal data class JsonTranscriptDoc(val segments: List<JsonSegmentDto> = emptyList())

@Serializable
internal data class JsonSegmentDto(
    val startTime: Double = 0.0,
    val endTime: Double = 0.0,
    val body: String = "",
    val speaker: String = "",
)

object TranscriptParser {
    fun parseJsonChapters(raw: String): List<Chapter> {
        val doc = runCatching { NetworkModule.json.decodeFromString<JsonChaptersDoc>(raw) }.getOrNull() ?: return emptyList()
        return doc.chapters.mapIndexed { idx, ch ->
            val nextStart = doc.chapters.getOrNull(idx + 1)?.startTime?.times(1000.0)?.toLong() ?: 0L
            Chapter(
                title = ch.title.ifBlank { "Chapter ${idx + 1}" },
                startMs = (ch.startTime * 1000.0).toLong(),
                endMs = nextStart,
                imageUrl = ch.img,
                url = ch.url,
            )
        }
    }

    fun parseTranscript(raw: String): List<TranscriptCue> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) {
            val doc = runCatching { NetworkModule.json.decodeFromString<JsonTranscriptDoc>(trimmed) }.getOrNull()
            if (doc != null && doc.segments.isNotEmpty()) {
                return doc.segments.map {
                    TranscriptCue(
                        startMs = (it.startTime * 1000.0).toLong(),
                        endMs = (it.endTime * 1000.0).toLong(),
                        text = it.body.trim(),
                        speaker = it.speaker.trim(),
                    )
                }.filter { it.text.isNotBlank() }
            }
        }
        return parseSrtOrVtt(trimmed)
    }

    private fun parseSrtOrVtt(text: String): List<TranscriptCue> {
        val timeRegex = Regex("(\\d{1,2}:)?(\\d{2}):(\\d{2})[.,](\\d{3})\\s*-->\\s*(\\d{1,2}:)?(\\d{2}):(\\d{2})[.,](\\d{3})")
        val cues = mutableListOf<TranscriptCue>()
        val lines = text.lines()
        var i = 0
        while (i < lines.size) {
            val match = timeRegex.find(lines[i])
            if (match != null) {
                val startMs = toMs(match.groupValues[1], match.groupValues[2], match.groupValues[3], match.groupValues[4])
                val endMs = toMs(match.groupValues[5], match.groupValues[6], match.groupValues[7], match.groupValues[8])
                i++
                val bodyLines = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotBlank()) {
                    bodyLines.add(lines[i].replace(Regex("<[^>]+>"), "").trim())
                    i++
                }
                val joined = bodyLines.joinToString(" ").trim()
                if (joined.isNotBlank()) {
                    cues.add(TranscriptCue(startMs = startMs, endMs = endMs, text = joined))
                }
            }
            i++
        }
        return cues
    }

    private fun toMs(hStr: String, mStr: String, sStr: String, msStr: String): Long {
        val h = hStr.trimEnd(':').toLongOrNull() ?: 0L
        val m = mStr.toLongOrNull() ?: 0L
        val s = sStr.toLongOrNull() ?: 0L
        val ms = msStr.toLongOrNull() ?: 0L
        return ((h * 3600L + m * 60L + s) * 1000L) + ms
    }
}

class TranscriptChapterClient(private val httpClient: OkHttpClient) {
    suspend fun fetchChapters(url: String): List<Chapter> = withContext(Dispatchers.IO) {
        val raw = getText(url) ?: return@withContext emptyList()
        TranscriptParser.parseJsonChapters(raw)
    }

    suspend fun fetchTranscript(url: String): List<TranscriptCue> = withContext(Dispatchers.IO) {
        val raw = getText(url) ?: return@withContext emptyList()
        TranscriptParser.parseTranscript(raw)
    }

    private fun getText(url: String): String? = runCatching {
        httpClient.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }.getOrNull()
}
