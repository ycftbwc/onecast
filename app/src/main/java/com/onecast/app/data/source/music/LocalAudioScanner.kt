package com.onecast.app.data.source.music

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object LocalAudioMetadataFilter {
    private val UNKNOWN_TOKENS = setOf(
        "",
        "<unknown>",
        "unknown",
        "unknown artist",
        "unknown album",
        "none",
        "null",
        "local artist",
    )

    private val JUNK_PATH_SEGMENTS = listOf(
        "/recordings",
        "/callrecordings",
        "/call recording",
        "/voice",
        "/whatsapp",
        "/telegram",
        "/signal",
        "/viber",
        "/notifications",
        "/alarms",
        "/ringtones",
        "/android/data",
        "/android/obb",
        "/dcim",
        "/movies",
        "/cache",
        "voice recorder",
        "soundrecorder",
        "sound_recorder",
        "call_rec",
        "audiorecorder",
    )

    private val GENERIC_ALBUMS = setOf(
        "download",
        "downloads",
        "music",
        "recordings",
        "whatsapp audio",
        "sound_recorder",
        "audiorecorder",
    )

    fun cleanTag(value: String?): String {
        val trimmed = value?.trim().orEmpty()
        return if (trimmed.lowercase() in UNKNOWN_TOKENS) "" else trimmed
    }

    fun cleanAlbum(album: String?): String {
        val cleaned = cleanTag(album)
        return if (cleaned.lowercase() in GENERIC_ALBUMS) "" else cleaned
    }

    fun isJunkPath(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val normalized = path.replace('\\', '/').lowercase()
        return JUNK_PATH_SEGMENTS.any { normalized.contains(it) }
    }

    fun isValidMetadata(
        title: String?,
        artist: String?,
        album: String?,
        path: String?,
    ): Boolean {
        if (isJunkPath(path)) return false
        val validTitle = cleanTag(title).isNotEmpty()
        val validArtist = cleanTag(artist).isNotEmpty()
        // Require real title + real artist tag so untagged memos/clips are excluded.
        return validTitle && validArtist
    }
}

class LocalAudioScanner(private val context: Context) {

    suspend fun scanDeviceAndFolders(folderUris: List<String>): List<AudioItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<AudioItem>()
        val seenUris = hashSetOf<String>()

        runCatching {
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.MIME_TYPE,
            )
            val selection = "${MediaStore.Audio.Media.DURATION} > 5000 AND " +
                "${MediaStore.Audio.Media.IS_ALARM} = 0 AND " +
                "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND " +
                "${MediaStore.Audio.Media.IS_RINGTONE} = 0"

            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id).toString()
                    if (!seenUris.add(contentUri)) continue
                    val rawTitle = cursor.getString(titleCol)
                    val rawArtist = cursor.getString(artistCol)
                    val rawAlbum = cursor.getString(albumCol)
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null

                    if (!LocalAudioMetadataFilter.isValidMetadata(rawTitle, rawArtist, rawAlbum, path)) {
                        continue
                    }

                    val title = LocalAudioMetadataFilter.cleanTag(rawTitle)
                    val artist = LocalAudioMetadataFilter.cleanTag(rawArtist)
                    val album = LocalAudioMetadataFilter.cleanAlbum(rawAlbum)
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""

                    val classifiedType = classifyPath(path, durationMs)
                    val artUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId,
                    ).toString()

                    results.add(
                        AudioItem(
                            id = "local_$id",
                            mediaType = classifiedType,
                            title = title,
                            subtitle = if (album.isNotBlank()) "$artist · $album" else artist,
                            artistOrAuthor = artist,
                            collectionTitle = album,
                            artworkUrl = artUri,
                            streamUrl = contentUri,
                            durationMs = durationMs,
                            codec = mime.substringAfter("/").uppercase(),
                            isDownloaded = true,
                            localFilePath = path ?: contentUri,
                        ),
                    )
                }
            }
        }

        for (treeStr in folderUris) {
            runCatching {
                val treeUri = Uri.parse(treeStr)
                val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return@runCatching
                scanDocumentTree(rootDoc, results, seenUris, depth = 0)
            }
        }

        results
    }

    private fun scanDocumentTree(
        dir: DocumentFile,
        out: MutableList<AudioItem>,
        seen: MutableSet<String>,
        depth: Int,
    ) {
        if (depth > 3) return
        val audioExts = setOf("mp3", "flac", "m4a", "m4b", "ogg", "opus", "wav", "aac")
        for (child in dir.listFiles()) {
            if (child.isDirectory) {
                scanDocumentTree(child, out, seen, depth + 1)
            } else if (child.isFile) {
                val name = child.name ?: continue
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in audioExts && child.type?.startsWith("audio/") != true) continue
                val uriStr = child.uri.toString()
                if (!seen.add(uriStr)) continue
                val parentName = dir.name.orEmpty()

                val retriever = MediaMetadataRetriever()
                var rawTitle: String? = null
                var rawArtist: String? = null
                var rawAlbum: String? = null
                var durationMs = 0L
                try {
                    retriever.setDataSource(context, child.uri)
                    rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    rawAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                } catch (_: Exception) {
                    continue
                } finally {
                    runCatching { retriever.release() }
                }

                if (!LocalAudioMetadataFilter.isValidMetadata(rawTitle, rawArtist, rawAlbum, parentName)) {
                    continue
                }

                val title = LocalAudioMetadataFilter.cleanTag(rawTitle)
                val artist = LocalAudioMetadataFilter.cleanTag(rawArtist)
                val album = LocalAudioMetadataFilter.cleanAlbum(rawAlbum)
                val inferredType = classifyPath(parentName, durationMs)
                out.add(
                    AudioItem(
                        id = "saf_${uriStr.hashCode()}",
                        mediaType = inferredType,
                        title = title,
                        subtitle = if (album.isNotBlank()) "$artist · $album" else artist,
                        artistOrAuthor = artist,
                        collectionTitle = album,
                        artworkUrl = "",
                        streamUrl = uriStr,
                        durationMs = durationMs,
                        codec = ext.uppercase(),
                        isDownloaded = true,
                        localFilePath = uriStr,
                    ),
                )
            }
        }
    }

    fun findSidecarLrc(localPath: String?): String? {
        if (localPath.isNullOrBlank() || localPath.startsWith("content://")) return null
        val file = File(localPath)
        val lrcFile = File(file.parentFile, "${file.nameWithoutExtension}.lrc")
        return if (lrcFile.exists() && lrcFile.canRead()) {
            runCatching { lrcFile.readText() }.getOrNull()
        } else {
            null
        }
    }

    private fun classifyPath(path: String?, durationMs: Long): MediaType {
        val lower = path?.lowercase().orEmpty()
        return when {
            "audiobook" in lower || lower.endsWith(".m4b") -> MediaType.AUDIOBOOK
            "podcast" in lower -> MediaType.PODCAST
            durationMs > 20 * 60 * 1000L -> MediaType.AUDIOBOOK
            else -> MediaType.LOCAL
        }
    }
}
