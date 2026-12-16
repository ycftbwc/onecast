package com.onecast.app.data.source.music

import com.onecast.app.core.model.ArtistDetail
import com.onecast.app.core.model.ArtistSummary
import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.AudioQuality
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.MediaType
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class ResolvedStream(
    val url: String,
    val mimeType: String,
    val bitrateKbps: Int,
    val userAgent: String,
    val loudnessDb: Float? = null,
    val durationMs: Long = 0L,
    val author: String = "",
    val channelId: String = "",
    val isHls: Boolean = false,
    val expiresAtMs: Long = System.currentTimeMillis() + 4L * 3600L * 1000L,
)

data class MusicBrowseResult(
    val tracks: List<AudioItem>,
    val collections: List<CollectionItem>,
    val artists: List<ArtistSummary> = emptyList(),
    val title: String = "",
    val subtitle: String = "",
    val author: String = "",
    val authorId: String = "",
    val artworkUrl: String = "",
)

object InnerTubeParser {
    private val MEDIA_JSON = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }
    private val YEAR_REGEX = Regex("^\\d{4}$")
    private val VIEWS_REGEX = Regex("^\\d[\\d.,]*\\s*[KMBkmb]?\\s*(plays|views|listeners|songs|tracks)$", RegexOption.IGNORE_CASE)
    private val NON_ARTIST_LABELS = setOf(
        "song", "video", "album", "single", "ep", "playlist", "podcast", "episode",
    )

    fun parseDurationTextToMs(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val parts = text.trim().split(":").mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    fun selectBestAudioFormat(
        playerJson: String,
        quality: AudioQuality,
        userAgent: String,
    ): ResolvedStream? = selectAudioFormatCandidates(playerJson, quality, userAgent).firstOrNull()

    fun selectAudioFormatCandidates(
        playerJson: String,
        quality: AudioQuality,
        userAgent: String,
    ): List<ResolvedStream> {
        val root = runCatching { MEDIA_JSON.parseToJsonElement(playerJson).jsonObject }.getOrNull() ?: return emptyList()
        val status = root["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
        if (status != null && status != "OK" && status != "LIVE_STREAM_OFFLINE") {
            return emptyList()
        }
        val streamingData = root["streamingData"]?.jsonObject ?: return emptyList()
        val expiresSec = streamingData["expiresInSeconds"]?.jsonPrimitive?.longOrNull ?: 14400L
        val expMs = System.currentTimeMillis() + (expiresSec - 120L).coerceAtLeast(300L) * 1000L
        val loudnessDb = root["playerConfig"]?.jsonObject
            ?.get("audioConfig")?.jsonObject
            ?.get("loudnessDb")?.jsonPrimitive?.floatOrNull
        val videoDetails = root["videoDetails"]?.jsonObject
        val videoDurationMs = videoDetails
            ?.get("lengthSeconds")?.jsonPrimitive?.longOrNull?.times(1000L) ?: 0L
        val rawAuthor = videoDetails?.get("author")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val author = rawAuthor.removeSuffix(" - Topic").trim()
        val channelId = videoDetails?.get("channelId")?.jsonPrimitive?.contentOrNull.orEmpty().trim()

        val adaptive = streamingData["adaptiveFormats"]?.jsonArray.orEmpty()
        val formats = streamingData["formats"]?.jsonArray.orEmpty()
        val candidates = (adaptive + formats).mapNotNull { el ->
            val obj = el.jsonObject
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!mime.startsWith("audio/")) return@mapNotNull null
            val bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 128_000
            val durMs = obj["approxDurationMs"]?.jsonPrimitive?.longOrNull ?: videoDurationMs
            Triple(url, mime, bitrate to durMs)
        }

        val maxBitsPerSec = quality.maxBitrateKbps * 1000
        val withinCap = candidates.filter { (_, _, pair) -> pair.first <= maxBitsPerSec + 16_000 }
        val overCap = candidates.filter { (_, _, pair) -> pair.first > maxBitsPerSec + 16_000 }

        val rankedDirect = (
            withinCap.sortedWith(
                compareByDescending<Triple<String, String, Pair<Int, Long>>> { it.third.first }
                    .thenByDescending { if (it.second.contains("webm", ignoreCase = true)) 1 else 0 },
            ) + overCap.sortedByDescending { it.third.first }
            ).map { chosen ->
            ResolvedStream(
                url = chosen.first,
                mimeType = chosen.second.substringBefore(";").trim(),
                bitrateKbps = (chosen.third.first / 1000).coerceAtLeast(32),
                userAgent = userAgent,
                loudnessDb = loudnessDb,
                durationMs = chosen.third.second,
                author = author,
                channelId = channelId,
                isHls = false,
                expiresAtMs = expMs,
            )
        }

        val hlsUrl = streamingData["hlsManifestUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val hlsList = if (hlsUrl != null) {
            listOf(
                ResolvedStream(
                    url = hlsUrl,
                    mimeType = "application/x-mpegURL",
                    bitrateKbps = 128,
                    userAgent = userAgent,
                    loudnessDb = loudnessDb,
                    durationMs = videoDurationMs,
                    author = author,
                    channelId = channelId,
                    isHls = true,
                    expiresAtMs = expMs,
                ),
            )
        } else {
            emptyList()
        }

        return rankedDirect + hlsList
    }

    fun parseNativeLikeCount(rawJson: String): String {
        val root = runCatching { MEDIA_JSON.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return ""
        var result = ""
        walkElements(root) { obj ->
            if (result.isNotBlank()) return@walkElements
            val likeVm = obj["segmentedLikeDislikeButtonViewModel"]?.jsonObject
                ?.get("likeButtonViewModel")?.jsonObject
                ?.get("likeButtonViewModel")?.jsonObject
                ?: obj["likeButtonViewModel"]?.jsonObject
            val title = likeVm
                ?.get("toggleButtonViewModel")?.jsonObject
                ?.get("toggleButtonViewModel")?.jsonObject
                ?.get("defaultButtonViewModel")?.jsonObject
                ?.get("buttonViewModel")?.jsonObject
                ?.get("title")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isNotBlank() && !title.equals("Like", ignoreCase = true) && title.any { it.isDigit() }) {
                result = title
            }
        }
        return result
    }

    fun parseSearchResponse(rawJson: String): MusicBrowseResult {
        val root = runCatching { MEDIA_JSON.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return MusicBrowseResult(emptyList(), emptyList())
        val tracks = mutableListOf<AudioItem>()
        val collections = mutableListOf<CollectionItem>()
        val artists = mutableListOf<ArtistSummary>()
        val seenTrackIds = hashSetOf<String>()
        val seenCollectionIds = hashSetOf<String>()
        val seenArtistIds = hashSetOf<String>()

        walkElements(root) { obj ->
            obj["musicCardShelfRenderer"]?.jsonObject?.let { card ->
                parseCardShelfArtist(card)?.let { artist ->
                    if (seenArtistIds.add(artist.id)) artists.add(artist)
                }
            }
            obj["musicResponsiveListItemRenderer"]?.jsonObject?.let { item ->
                parseResponsiveListItem(item)?.let { parsed ->
                    when (parsed) {
                        is ParsedItem.Track -> if (seenTrackIds.add(parsed.item.id)) tracks.add(parsed.item)
                        is ParsedItem.Col -> if (seenCollectionIds.add(parsed.item.id)) collections.add(parsed.item)
                        is ParsedItem.Artist -> if (seenArtistIds.add(parsed.item.id)) artists.add(parsed.item)
                    }
                }
            }
            obj["musicTwoRowItemRenderer"]?.jsonObject?.let { card ->
                parseTwoRowItem(card)?.let { parsed ->
                    when (parsed) {
                        is ParsedItem.Track -> if (seenTrackIds.add(parsed.item.id)) tracks.add(parsed.item)
                        is ParsedItem.Col -> if (seenCollectionIds.add(parsed.item.id)) collections.add(parsed.item)
                        is ParsedItem.Artist -> if (seenArtistIds.add(parsed.item.id)) artists.add(parsed.item)
                    }
                }
            }
        }
        return MusicBrowseResult(tracks = tracks, collections = collections, artists = artists)
    }

    fun parseBrowseDetailResponse(rawJson: String, collectionId: String): MusicBrowseResult {
        val root = runCatching { MEDIA_JSON.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return MusicBrowseResult(emptyList(), emptyList())
        val tracks = mutableListOf<AudioItem>()
        val collections = mutableListOf<CollectionItem>()
        val artists = mutableListOf<ArtistSummary>()
        val seen = hashSetOf<String>()
        val seenArtistIds = hashSetOf<String>()

        var headerTitle = ""
        var headerSubtitle = ""
        var headerArt = ""
        var headerAlbumArtist = ""
        var headerArtistId = ""
        var facepileOwner = ""

        walkElements(root) { obj ->
            obj["musicResponsiveHeaderRenderer"]?.jsonObject?.let { h ->
                headerTitle = extractRunsText(h["title"]).ifBlank { headerTitle }
                headerSubtitle = extractRunsText(h["subtitle"]).ifBlank { headerSubtitle }
                headerArt = extractBestThumb(h["thumbnail"]).ifBlank { headerArt }
                val strap = extractArtistFromRuns(h["straplineTextOne"]).let {
                    if (it.first.isNotBlank()) it else extractArtistFromRuns(h["subtitle"])
                }
                val owner = h["facepile"]?.jsonObject
                    ?.get("avatarStackViewModel")?.jsonObject
                    ?.get("text")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (owner.isNotBlank()) facepileOwner = owner
                if (strap.first.isNotBlank()) {
                    headerAlbumArtist = strap.first
                    if (strap.second.isNotBlank()) headerArtistId = strap.second
                } else {
                    val plainStrap = extractRunsText(h["straplineTextOne"]).trim()
                    if (plainStrap.isNotBlank()) {
                        headerAlbumArtist = plainStrap
                    }
                }
            }
            obj["musicDetailHeaderRenderer"]?.jsonObject?.let { h ->
                headerTitle = extractRunsText(h["title"]).ifBlank { headerTitle }
                headerSubtitle = extractRunsText(h["subtitle"]).ifBlank { headerSubtitle }
                headerArt = extractBestThumb(h["thumbnail"]).ifBlank { headerArt }
                val subArtist = extractArtistFromRuns(h["subtitle"])
                if (subArtist.first.isNotBlank()) {
                    headerAlbumArtist = subArtist.first
                    if (subArtist.second.isNotBlank()) headerArtistId = subArtist.second
                }
            }
        }

        // Only album artists become default track artists; playlist uploaders remain header-only.
        walkElements(root) { obj ->
            obj["musicResponsiveListItemRenderer"]?.jsonObject?.let { item ->
                val parsed = parseResponsiveListItem(
                    item = item,
                    defaultCollectionId = collectionId,
                    defaultCollectionTitle = headerTitle,
                    defaultArtistId = headerArtistId,
                    defaultArtistName = headerAlbumArtist,
                    fallbackArt = headerArt,
                )
                if (parsed is ParsedItem.Track && seen.add(parsed.item.id)) {
                    tracks.add(parsed.item)
                } else if (parsed is ParsedItem.Artist && seenArtistIds.add(parsed.item.id)) {
                    artists.add(parsed.item)
                }
            }
            obj["musicTwoRowItemRenderer"]?.jsonObject?.let { card ->
                when (val parsed = parseTwoRowItem(card)) {
                    is ParsedItem.Col -> collections.add(parsed.item)
                    is ParsedItem.Track -> if (seen.add(parsed.item.id)) tracks.add(parsed.item)
                    is ParsedItem.Artist -> if (seenArtistIds.add(parsed.item.id)) artists.add(parsed.item)
                    null -> Unit
                }
            }
        }
        return MusicBrowseResult(
            tracks = tracks,
            collections = collections,
            artists = artists,
            title = headerTitle,
            subtitle = headerSubtitle,
            author = headerAlbumArtist.ifBlank { facepileOwner },
            authorId = headerArtistId,
            artworkUrl = headerArt,
        )
    }

    fun parseArtistDetailResponse(
        rawJson: String,
        artistId: String,
        fallbackName: String = "",
    ): ArtistDetail {
        val root = runCatching { MEDIA_JSON.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return ArtistDetail(id = artistId, name = fallbackName)

        var artistName = fallbackName
        var artistSubtitle = ""
        var artistDescription = ""
        var artistArt = ""

        val topSongs = mutableListOf<AudioItem>()
        val albums = mutableListOf<CollectionItem>()
        val singles = mutableListOf<CollectionItem>()
        val relatedArtists = mutableListOf<ArtistSummary>()

        val seenSongs = hashSetOf<String>()
        val seenAlbums = hashSetOf<String>()
        val seenSingles = hashSetOf<String>()
        val seenRelated = hashSetOf<String>()

        walkElements(root) { obj ->
            val headerObj = obj["musicImmersiveHeaderRenderer"]?.jsonObject
                ?: obj["musicVisualHeaderRenderer"]?.jsonObject
                ?: obj["musicResponsiveHeaderRenderer"]?.jsonObject
            headerObj?.let { h ->
                artistName = extractRunsText(h["title"]).ifBlank { artistName }
                artistDescription = extractRunsText(h["description"]).ifBlank { artistDescription }
                val subText = extractRunsText(h["subscriptionButton"]?.jsonObject
                    ?.get("subscribeButtonRenderer")?.jsonObject
                    ?.get("longSubscriberCountText"))
                    .ifBlank {
                        extractRunsText(h["subscriptionButton"]?.jsonObject
                            ?.get("subscribeButtonRenderer")?.jsonObject
                            ?.get("subscriberCountText"))
                    }
                    .ifBlank { extractRunsText(h["subtitle"]) }
                if (subText.isNotBlank()) artistSubtitle = subText
                val thumb = extractBestThumb(h["thumbnail"]).ifBlank { extractBestThumb(h["foregroundThumbnail"]) }
                if (thumb.isNotBlank()) artistArt = upscaleThumb(thumb)
            }
        }

        walkElements(root) { obj ->
            obj["musicShelfRenderer"]?.jsonObject?.let { shelf ->
                shelf["contents"]?.jsonArray.orEmpty().forEach { el ->
                    el.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject?.let { row ->
                        val parsed = parseResponsiveListItem(
                            item = row,
                            defaultArtistId = artistId,
                            defaultArtistName = artistName,
                            fallbackArt = artistArt,
                        )
                        if (parsed is ParsedItem.Track && seenSongs.add(parsed.item.id)) {
                            topSongs.add(parsed.item)
                        }
                    }
                }
            }

            obj["musicCarouselShelfRenderer"]?.jsonObject?.let { carousel ->
                val shelfTitle = extractRunsText(
                    carousel["header"]?.jsonObject
                        ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
                        ?.get("title"),
                ).lowercase()
                carousel["contents"]?.jsonArray.orEmpty().forEach { el ->
                    val card = el.jsonObject["musicTwoRowItemRenderer"]?.jsonObject ?: return@forEach
                    when (val parsed = parseTwoRowItem(card)) {
                        is ParsedItem.Col -> {
                            val col = parsed.item.let {
                                if (it.author.isBlank()) it.copy(author = artistName) else it
                            }
                            if ("single" in shelfTitle || "ep" in shelfTitle) {
                                if (seenSingles.add(col.id)) singles.add(col)
                            } else if ("album" in shelfTitle) {
                                if (seenAlbums.add(col.id)) albums.add(col)
                            } else if (seenAlbums.add(col.id)) {
                                albums.add(col)
                            }
                        }
                        is ParsedItem.Artist -> {
                            val artSum = parsed.item
                            if (artSum.id != artistId && seenRelated.add(artSum.id)) {
                                relatedArtists.add(artSum)
                            }
                        }
                        is ParsedItem.Track -> {
                            if (seenSongs.add(parsed.item.id)) {
                                topSongs.add(parsed.item)
                            }
                        }
                        null -> Unit
                    }
                }
            }
        }

        return ArtistDetail(
            id = artistId,
            name = artistName.ifBlank { fallbackName.ifBlank { "Artist" } },
            subtitle = artistSubtitle,
            description = artistDescription,
            artworkUrl = artistArt,
            topSongs = topSongs.toImmutableList(),
            albums = albums.toImmutableList(),
            singles = singles.toImmutableList(),
            relatedArtists = relatedArtists.toImmutableList(),
        )
    }

    fun parseNextRadioResponse(rawJson: String): List<AudioItem> {
        val root = runCatching { MEDIA_JSON.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val tracks = mutableListOf<AudioItem>()
        val seen = hashSetOf<String>()
        walkElements(root) { obj ->
            obj["playlistPanelVideoRenderer"]?.jsonObject?.let { row ->
                val videoId = row["videoId"]?.jsonPrimitive?.contentOrNull ?: return@let
                if (!seen.add("yt_$videoId")) return@let
                val title = extractRunsText(row["title"]).ifBlank { "Track $videoId" }
                val bylineObj = row["longBylineText"] ?: row["shortBylineText"]
                val fromRuns = extractArtistFromRuns(bylineObj)
                val byline = extractRunsText(bylineObj)
                val artist = fromRuns.first.ifBlank {
                    byline.split("•", "·").firstOrNull()?.trim().orEmpty().ifBlank { "YouTube Music" }
                }
                val artistId = fromRuns.second.ifBlank { extractArtistBrowseId(bylineObj) }
                val durText = extractRunsText(row["lengthText"])
                val art = extractBestThumb(row["thumbnail"])
                tracks.add(
                    AudioItem(
                        id = "yt_$videoId",
                        mediaType = MediaType.MUSIC,
                        title = title,
                        subtitle = "$artist${if (durText.isNotBlank()) " · $durText" else ""}",
                        artistOrAuthor = artist,
                        artistId = artistId,
                        artworkUrl = upscaleThumb(art),
                        streamUrl = "onecast://yt/$videoId",
                        durationMs = parseDurationTextToMs(durText),
                        codec = "Opus",
                    ),
                )
            }
        }
        return tracks
    }

    fun parseSearchSuggestions(rawJson: String): List<String> {
        val root = runCatching { MEDIA_JSON.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val suggestions = mutableListOf<String>()
        walkElements(root) { obj ->
            obj["searchSuggestionRenderer"]?.jsonObject?.let { r ->
                val text = extractRunsText(r["suggestion"]).trim()
                if (text.isNotBlank()) suggestions.add(text)
            }
        }
        return suggestions.distinct()
    }

    private sealed interface ParsedItem {
        data class Track(val item: AudioItem) : ParsedItem
        data class Col(val item: CollectionItem) : ParsedItem
        data class Artist(val item: ArtistSummary) : ParsedItem
    }

    private fun parseCardShelfArtist(card: JsonObject): ArtistSummary? {
        val browseId = extractArtistBrowseId(card["title"])
            .ifBlank {
                card["onTap"]?.jsonObject
                    ?.get("browseEndpoint")?.jsonObject
                    ?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
            }
        if (!browseId.startsWith("UC")) return null
        val name = extractRunsText(card["title"]).trim()
        if (name.isBlank()) return null
        val subtitle = extractRunsText(card["subtitle"]).trim()
        val art = upscaleThumb(extractBestThumb(card["thumbnail"]))
        return ArtistSummary(
            id = browseId,
            name = name,
            subtitle = subtitle.ifBlank { "Artist" },
            artworkUrl = art,
        )
    }

    private fun parseResponsiveListItem(
        item: JsonObject,
        defaultCollectionId: String = "",
        defaultCollectionTitle: String = "",
        defaultArtistId: String = "",
        defaultArtistName: String = "",
        fallbackArt: String = "",
    ): ParsedItem? {
        val videoId = item["playlistItemData"]?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: item["overlay"]?.jsonObject
                ?.get("musicItemThumbnailOverlayRenderer")?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("musicPlayButtonRenderer")?.jsonObject
                ?.get("playNavigationEndpoint")?.jsonObject
                ?.get("watchEndpoint")?.jsonObject
                ?.get("videoId")?.jsonPrimitive?.contentOrNull

        val browseId = item["navigationEndpoint"]?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull

        val flexCols = item["flexColumns"]?.jsonArray.orEmpty()
        val titleTextObj = flexCols.getOrNull(0)?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")
        val title = extractRunsText(titleTextObj)
        if (title.isBlank()) return null

        val subTextObj1 = flexCols.getOrNull(1)?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")
        val subTextObj2 = flexCols.getOrNull(2)?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")

        val fixedTextObj = item["fixedColumns"]?.jsonArray?.getOrNull(0)?.jsonObject
            ?.get("musicResponsiveListItemFixedColumnRenderer")?.jsonObject
            ?.get("text")

        val subLine = extractRunsText(subTextObj1)
        val subParts = subLine.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
        val durationPart = subParts.lastOrNull { it.matches(Regex("\\d{1,2}:\\d{2}(:\\d{2})?")) }
            ?: extractRunsText(fixedTextObj).trim().takeIf { it.matches(Regex("\\d{1,2}:\\d{2}(:\\d{2})?")) }

        val artistFromRuns = extractArtistFromRuns(subTextObj1).let {
            if (it.first.isNotBlank()) it else extractArtistFromRuns(subTextObj2)
        }

        val parsedArtistFromText = subParts.firstOrNull { token ->
            val lower = token.lowercase()
            lower !in NON_ARTIST_LABELS &&
                !YEAR_REGEX.matches(token) &&
                !VIEWS_REGEX.matches(token) &&
                token != durationPart
        }.orEmpty()

        val artist = artistFromRuns.first
            .ifBlank { parsedArtistFromText }
            .ifBlank { defaultArtistName }
            .ifBlank { "YouTube Music" }

        val extractedArtistId = artistFromRuns.second
            .ifBlank { extractArtistBrowseId(subTextObj1) }
            .ifBlank { extractArtistBrowseId(subTextObj2) }
            .ifBlank { extractArtistBrowseId(titleTextObj) }
            .ifBlank { defaultArtistId }

        val art = upscaleThumb(extractBestThumb(item["thumbnail"]).ifBlank { fallbackArt })

        if (!videoId.isNullOrBlank()) {
            val durMs = parseDurationTextToMs(durationPart)
            return ParsedItem.Track(
                AudioItem(
                    id = "yt_$videoId",
                    mediaType = MediaType.MUSIC,
                    title = title,
                    subtitle = if (durationPart != null) "$artist · $durationPart" else artist,
                    artistOrAuthor = artist,
                    artistId = extractedArtistId,
                    collectionId = defaultCollectionId,
                    collectionTitle = defaultCollectionTitle,
                    artworkUrl = art,
                    streamUrl = "onecast://yt/$videoId",
                    durationMs = durMs,
                    codec = "Opus",
                ),
            )
        }

        if (!browseId.isNullOrBlank() && browseId.startsWith("UC")) {
            return ParsedItem.Artist(
                ArtistSummary(
                    id = browseId,
                    name = title,
                    subtitle = subLine.ifBlank { "Artist" },
                    artworkUrl = art,
                ),
            )
        }

        if (!browseId.isNullOrBlank() && (browseId.startsWith("MPREb_") || browseId.startsWith("VL") || browseId.startsWith("OLAK"))) {
            val colOwner = artistFromRuns.first.ifBlank { parsedArtistFromText }
            return ParsedItem.Col(
                CollectionItem(
                    id = "ytcol_$browseId",
                    mediaType = MediaType.MUSIC,
                    title = title,
                    subtitle = subLine.ifBlank { colOwner },
                    author = colOwner,
                    artworkUrl = art,
                    sourceUrl = browseId,
                ),
            )
        }
        return null
    }

    private fun parseTwoRowItem(card: JsonObject): ParsedItem? {
        val title = extractRunsText(card["title"]).trim()
        if (title.isBlank()) return null
        val subtitle = extractRunsText(card["subtitle"]).trim()
        val art = upscaleThumb(extractBestThumb(card["thumbnailRenderer"]))
        val nav = card["navigationEndpoint"]?.jsonObject
        val videoId = nav?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
        val browseId = nav?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
        val subArtist = extractArtistFromRuns(card["subtitle"])

        if (!videoId.isNullOrBlank()) {
            val artist = subArtist.first.ifBlank {
                subtitle.split("•", "·").firstOrNull()?.trim().orEmpty().ifBlank { "Music" }
            }
            return ParsedItem.Track(
                AudioItem(
                    id = "yt_$videoId",
                    mediaType = MediaType.MUSIC,
                    title = title,
                    subtitle = subtitle.ifBlank { artist },
                    artistOrAuthor = artist,
                    artistId = subArtist.second,
                    artworkUrl = art,
                    streamUrl = "onecast://yt/$videoId",
                    codec = "Opus",
                ),
            )
        }
        if (!browseId.isNullOrBlank() && browseId.startsWith("UC")) {
            return ParsedItem.Artist(
                ArtistSummary(
                    id = browseId,
                    name = title,
                    subtitle = subtitle.ifBlank { "Artist" },
                    artworkUrl = art,
                ),
            )
        }
        if (!browseId.isNullOrBlank()) {
            val colParts = subtitle.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
            val fallbackOwner = colParts.firstOrNull { token ->
                val lower = token.lowercase()
                lower !in NON_ARTIST_LABELS && !YEAR_REGEX.matches(token) && !VIEWS_REGEX.matches(token)
            }.orEmpty()
            return ParsedItem.Col(
                CollectionItem(
                    id = "ytcol_$browseId",
                    mediaType = MediaType.MUSIC,
                    title = title,
                    subtitle = subtitle.ifBlank { "Playlist / Album" },
                    author = subArtist.first.ifBlank { fallbackOwner },
                    artworkUrl = art,
                    sourceUrl = browseId,
                ),
            )
        }
        return null
    }

    private fun extractArtistFromRuns(el: JsonElement?): Pair<String, String> {
        val obj = el as? JsonObject ?: return "" to ""
        val runs = obj["runs"] as? JsonArray ?: return "" to ""
        val names = mutableListOf<String>()
        var firstId = ""
        for (runEl in runs) {
            val runObj = runEl as? JsonObject ?: continue
            val browse = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject ?: continue
            val browseId = browse["browseId"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val pageType = browse["browseEndpointContextSupportedConfigs"]?.jsonObject
                ?.get("browseEndpointContextMusicConfig")?.jsonObject
                ?.get("pageType")?.jsonPrimitive?.contentOrNull
            if (browseId.startsWith("UC") || pageType == "MUSIC_PAGE_TYPE_ARTIST") {
                val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (text.isNotBlank() && text !in names) {
                    names.add(text)
                    if (firstId.isBlank()) firstId = browseId
                }
            }
        }
        return if (names.isEmpty()) "" to "" else names.joinToString(", ") to firstId
    }

    private fun extractArtistBrowseId(el: JsonElement?): String {
        val obj = el as? JsonObject ?: return ""
        val runs = obj["runs"] as? JsonArray ?: return ""
        for (runEl in runs) {
            val runObj = runEl as? JsonObject ?: continue
            val browse = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject ?: continue
            val browseId = browse["browseId"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val pageType = browse["browseEndpointContextSupportedConfigs"]?.jsonObject
                ?.get("browseEndpointContextMusicConfig")?.jsonObject
                ?.get("pageType")?.jsonPrimitive?.contentOrNull
            if (browseId.startsWith("UC") || pageType == "MUSIC_PAGE_TYPE_ARTIST") {
                return browseId
            }
        }
        return ""
    }

    private fun walkElements(el: JsonElement, onObject: (JsonObject) -> Unit) {
        when (el) {
            is JsonObject -> {
                onObject(el)
                el.values.forEach { walkElements(it, onObject) }
            }
            is JsonArray -> el.forEach { walkElements(it, onObject) }
            is JsonPrimitive -> Unit
        }
    }

    private fun extractRunsText(el: JsonElement?): String {
        val obj = el as? JsonObject ?: return ""
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
    }

    private fun extractBestThumb(el: JsonElement?): String {
        val obj = el as? JsonObject ?: return ""
        val thumbs = obj["musicThumbnailRenderer"]?.jsonObject
            ?.get("thumbnail")?.jsonObject
            ?.get("thumbnails") as? JsonArray
            ?: obj["thumbnails"] as? JsonArray
            ?: return ""
        return thumbs.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    fun upscaleThumb(url: String): String {
        if (url.isBlank()) return ""
        return url.replace(Regex("=w\\d+-h\\d+[^&?]*"), "=w544-h544-l90-rj")
            .replace(Regex("=s\\d+[^&?]*"), "=s544-c")
    }
}
