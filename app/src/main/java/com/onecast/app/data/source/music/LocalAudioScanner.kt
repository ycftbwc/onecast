package com.onecast.app.data.source.music

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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
            context.contentResolver.query(
                collection,
                projection,
                "${MediaStore.Audio.Media.DURATION} > 5000",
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
                    val title = cursor.getString(titleCol).orEmpty().ifBlank { "Audio $id" }
                    val artist = cursor.getString(artistCol).orEmpty().ifBlank { "Local Artist" }
                    val album = cursor.getString(albumCol).orEmpty()
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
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
                val inferredType = classifyPath(parentName, 0L)
                out.add(
                    AudioItem(
                        id = "saf_${uriStr.hashCode()}",
                        mediaType = inferredType,
                        title = name.substringBeforeLast('.'),
                        subtitle = parentName.ifBlank { "Local Folder" },
                        artistOrAuthor = parentName.ifBlank { "Local" },
                        artworkUrl = "",
                        streamUrl = uriStr,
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
