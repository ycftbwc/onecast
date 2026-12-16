package com.onecast.app.data.source.podcast

import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.Chapter
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.MediaType
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

object XmlHelper {
    private val DOCTYPE_REGEX = Regex("<!DOCTYPE[^>]*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun parseSafe(rawXml: String): Document? = runCatching {
        val cleaned = rawXml.trim().removePrefix("\uFEFF").replace(DOCTYPE_REGEX, "")
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { isExpandEntityReferences = false }
        }
        factory.newDocumentBuilder().parse(InputSource(StringReader(cleaned)))
    }.getOrNull()
}

data class ParsedPodcastFeed(
    val show: CollectionItem,
    val episodes: List<AudioItem>,
    val embeddedChaptersByEpisodeId: Map<String, List<Chapter>>,
)

object RssPodcastParser {

    fun parseDurationToMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val clean = raw.trim()
        clean.toLongOrNull()?.let { return it * 1000L }
        val parts = clean.split(":").mapNotNull { it.trim().toDoubleOrNull() }
        return when (parts.size) {
            2 -> ((parts[0] * 60.0 + parts[1]) * 1000.0).toLong()
            3 -> ((parts[0] * 3600.0 + parts[1] * 60.0 + parts[2]) * 1000.0).toLong()
            else -> 0L
        }
    }

    fun parseFeed(xmlContent: String, feedUrl: String): ParsedPodcastFeed? {
        val doc = XmlHelper.parseSafe(xmlContent) ?: return null

        val root = doc.documentElement ?: return null
        val channel = childElement(root, "channel") ?: root
        val isAtom = root.tagName.equals("feed", ignoreCase = true)

        val showTitle = childText(channel, "title").ifBlank { "Podcast Feed" }
        val showAuthor = childText(channel, "itunes:author")
            .ifBlank { childText(channel, "author") }
            .ifBlank { "Podcast" }
        val showDesc = childText(channel, "description")
            .ifBlank { childText(channel, "itunes:summary") }
            .ifBlank { childText(channel, "subtitle") }
        val showArt = childAttr(channel, "itunes:image", "href")
            .ifBlank { childText(childElement(channel, "image"), "url") }
            .ifBlank { childText(channel, "logo") }

        val collectionId = "pod_${feedUrl.hashCode()}"
        val episodeElements = childElements(channel, if (isAtom) "entry" else "item")
        val episodes = mutableListOf<AudioItem>()
        val chaptersMap = mutableMapOf<String, List<Chapter>>()

        episodeElements.forEachIndexed { idx, itemEl ->
            val title = childText(itemEl, "title").ifBlank { "Episode ${idx + 1}" }
            val guid = childText(itemEl, "guid").ifBlank { childText(itemEl, "id") }
            val enclosureEl = childElement(itemEl, "enclosure")
                ?: childElements(itemEl, "link").firstOrNull {
                    it.getAttribute("rel").equals("enclosure", ignoreCase = true) ||
                        it.getAttribute("type").startsWith("audio/", ignoreCase = true)
                }
            val streamUrl = enclosureEl?.getAttribute("url").orEmpty()
                .ifBlank { enclosureEl?.getAttribute("href").orEmpty() }
            if (streamUrl.isBlank()) return@forEachIndexed

            val epId = "ep_${(guid.ifBlank { streamUrl }).hashCode()}"
            val durationMs = parseDurationToMs(childText(itemEl, "itunes:duration"))
            val epArt = childAttr(itemEl, "itunes:image", "href").ifBlank { showArt }
            val desc = childText(itemEl, "content:encoded")
                .ifBlank { childText(itemEl, "description") }
                .ifBlank { childText(itemEl, "itunes:summary") }
                .ifBlank { childText(itemEl, "summary") }
            val pubDateMs = parsePubDate(childText(itemEl, "pubDate").ifBlank { childText(itemEl, "published") })
            val chaptersUrl = childAttr(itemEl, "podcast:chapters", "url").takeIf { it.isNotBlank() }
            val transcriptUrl = childAttr(itemEl, "podcast:transcript", "url").takeIf { it.isNotBlank() }

            val pscContainer = childElement(itemEl, "psc:chapters")
            if (pscContainer != null) {
                val pscChapters = childElements(pscContainer, "psc:chapter").mapNotNull { ch ->
                    val chTitle = ch.getAttribute("title").trim()
                    val startMs = parseDurationToMs(ch.getAttribute("start"))
                    if (chTitle.isBlank()) null else Chapter(
                        title = chTitle,
                        startMs = startMs,
                        imageUrl = ch.getAttribute("image"),
                        url = ch.getAttribute("href"),
                    )
                }
                if (pscChapters.isNotEmpty()) {
                    chaptersMap[epId] = pscChapters
                }
            }

            episodes.add(
                AudioItem(
                    id = epId,
                    mediaType = MediaType.PODCAST,
                    title = title,
                    subtitle = "$showTitle${if (durationMs > 0) " · ${formatCompactDuration(durationMs)}" else ""}",
                    artistOrAuthor = showAuthor,
                    collectionId = collectionId,
                    collectionTitle = showTitle,
                    artworkUrl = epArt,
                    streamUrl = streamUrl,
                    durationMs = durationMs,
                    description = desc,
                    publishedAtMs = pubDateMs,
                    chapterIndex = idx,
                    chaptersUrl = chaptersUrl,
                    transcriptUrl = transcriptUrl,
                ),
            )
        }

        val show = CollectionItem(
            id = collectionId,
            mediaType = MediaType.PODCAST,
            title = showTitle,
            subtitle = "$showAuthor · ${episodes.size} episodes",
            author = showAuthor,
            artworkUrl = showArt,
            sourceUrl = feedUrl,
            itemCount = episodes.size,
            description = showDesc,
            totalDurationMs = episodes.sumOf { it.durationMs },
        )
        return ParsedPodcastFeed(show = show, episodes = episodes, embeddedChaptersByEpisodeId = chaptersMap)
    }

    private fun parsePubDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss z",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
        )
        for (p in patterns) {
            runCatching {
                return SimpleDateFormat(p, Locale.US).parse(raw.trim())?.time ?: 0L
            }
        }
        return 0L
    }

    private fun formatCompactDuration(ms: Long): String {
        val mins = (ms / 60000L).coerceAtLeast(1L)
        return if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m"
    }

    private fun childElement(parent: Element?, name: String): Element? {
        if (parent == null) return null
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName.equals(name, ignoreCase = true)) {
                return n
            }
        }
        return null
    }

    private fun childElements(parent: Element?, name: String): List<Element> {
        if (parent == null) return emptyList()
        val list = mutableListOf<Element>()
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName.equals(name, ignoreCase = true)) {
                list.add(n)
            }
        }
        return list
    }

    private fun childText(parent: Element?, name: String): String =
        childElement(parent, name)?.textContent?.trim().orEmpty()

    private fun childAttr(parent: Element?, name: String, attr: String): String =
        childElement(parent, name)?.getAttribute(attr)?.trim().orEmpty()
}
