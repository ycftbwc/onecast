package com.onecast.app.data.source.podcast

import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.CollectionItem
import com.onecast.app.core.model.MediaType
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

data class OpmlEntry(
    val title: String,
    val feedUrl: String,
)

object OpmlManager {
    fun parseOpml(xmlContent: String): List<OpmlEntry> {
        val doc = runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
            factory.newDocumentBuilder().parse(InputSource(StringReader(xmlContent.trim())))
        }.getOrNull() ?: return emptyList()

        val outlines = doc.getElementsByTagName("outline")
        val entries = mutableListOf<OpmlEntry>()
        val seen = hashSetOf<String>()
        for (i in 0 until outlines.length) {
            val el = outlines.item(i) as? Element ?: continue
            val url = el.getAttribute("xmlUrl").trim()
            if (url.isBlank() || !seen.add(url)) continue
            val title = el.getAttribute("text").ifBlank { el.getAttribute("title") }.ifBlank { url }
            entries.add(OpmlEntry(title = title.trim(), feedUrl = url))
        }
        return entries
    }

    fun exportOpml(collections: List<CollectionItem>): String {
        val podcasts = collections.filter { it.mediaType == MediaType.PODCAST && it.sourceUrl.isNotBlank() }
        val sb = StringBuilder()
        sb.appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
        sb.appendLine("<opml version=\"2.0\">")
        sb.appendLine("  <head><title>OneCast Subscriptions</title></head>")
        sb.appendLine("  <body>")
        for (show in podcasts) {
            val escTitle = escapeXml(show.title)
            val escUrl = escapeXml(show.sourceUrl)
            sb.appendLine("    <outline type=\"rss\" text=\"$escTitle\" title=\"$escTitle\" xmlUrl=\"$escUrl\" />")
        }
        sb.appendLine("  </body>")
        sb.appendLine("</opml>")
        return sb.toString()
    }

    fun exportM3u(items: List<AudioItem>): String {
        val sb = StringBuilder("#EXTM3U\n")
        for (item in items) {
            val secs = if (item.isLive) -1 else (item.durationMs / 1000L).toInt()
            sb.appendLine("#EXTINF:$secs,${item.artistOrAuthor} - ${item.title}")
            sb.appendLine(item.streamUrl)
        }
        return sb.toString()
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
