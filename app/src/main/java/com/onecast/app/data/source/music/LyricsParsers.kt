package com.onecast.app.data.source.music

import com.onecast.app.core.model.LyricsLine
import com.onecast.app.data.source.podcast.XmlHelper
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.InflaterInputStream

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")
    private val OFFSET_REGEX = Regex("^\\[offset:([+-]?\\d+)\\]$", RegexOption.IGNORE_CASE)
    private val META_TAG_REGEX = Regex("^\\[(?:ti|ar|al|by|re|ve|length|au|id|lr|sign|total|hash):.*\\]$", RegexOption.IGNORE_CASE)
    private val ENHANCED_WORD_TAG_REGEX = Regex("<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>")
    private val BLANK_RUN_REGEX = Regex("\\n{3,}")
    private val EXACT_INSTRUMENTAL_SET = setOf(
        "instrumental",
        "instrumental track",
        "instrumental version",
        "[instrumental]",
        "(instrumental)",
        "no lyrics",
        "music only",
        "♪",
        "♫",
    )

    fun parse(lrcContent: String?): List<LyricsLine> {
        if (lrcContent.isNullOrBlank()) return emptyList()
        var offsetMs = 0L
        val normalized = lrcContent.replace("\r\n", "\n").replace('\r', '\n')
        for (rawLine in normalized.lineSequence()) {
            val trimmed = rawLine.trim()
            OFFSET_REGEX.matchEntire(trimmed)?.let { m ->
                offsetMs = m.groupValues[1].toLongOrNull() ?: 0L
            }
        }

        val result = mutableListOf<LyricsLine>()
        for (rawLine in normalized.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (OFFSET_REGEX.matches(trimmed) || META_TAG_REGEX.matches(trimmed)) continue
            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) continue
            val text = SpecialLyricsParsers.decodeHtmlEntities(
                trimmed
                    .replace(TIMESTAMP_REGEX, "")
                    .replace(ENHANCED_WORD_TAG_REGEX, ""),
            ).trim()
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> fracRaw.toLong() * 100L
                    2 -> fracRaw.toLong() * 10L
                    else -> fracRaw.take(3).toLong()
                }
                val totalMs = ((min * 60L + sec) * 1000L + ms - offsetMs).coerceAtLeast(0L)
                result.add(LyricsLine(timeMs = totalMs, text = text.ifBlank { "♪" }))
            }
        }
        return result.sortedBy { it.timeMs }
    }

    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long, offsetMs: Long = 0L): Int {
        if (lines.isEmpty()) return -1
        val adjusted = positionMs + offsetMs
        var lo = 0
        var hi = lines.lastIndex
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= adjusted) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    fun serializeToLrc(lines: List<LyricsLine>): String = lines.joinToString("\n") { line ->
        val totalSec = (line.timeMs / 1000L).coerceAtLeast(0L)
        val cs = ((line.timeMs % 1000L) / 10L).coerceAtLeast(0L)
        "[%02d:%02d.%02d]%s".format(Locale.ROOT, totalSec / 60L, totalSec % 60L, cs, line.text)
    }

    fun parsePlain(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val decoded = SpecialLyricsParsers.decodeHtmlEntities(text)
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        return decoded.lines()
            .joinToString("\n") { it.trimEnd() }
            .replace(BLANK_RUN_REGEX, "\n\n")
            .trim()
    }

    fun isInstrumentalText(text: String?): Boolean {
        val clean = text.orEmpty().trim().lowercase(Locale.ROOT)
        if (clean.isEmpty() || clean.length > 90) return false
        if (clean in EXACT_INSTRUMENTAL_SET) return true
        return clean.contains("纯音乐") ||
            clean.contains("没有填词") ||
            clean.contains("no lyrics for this instrumental")
    }
}

object TtmlParser {
    data class ParsedTtml(
        val lines: List<LyricsLine>,
        val bodyDurationMs: Long = 0L,
    )

    private val EXCLUDED_ROLES = setOf("x-translation", "x-roman")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun parse(ttmlXml: String): ParsedTtml {
        if (ttmlXml.isBlank()) return ParsedTtml(emptyList())
        val doc = XmlHelper.parseSafe(ttmlXml) ?: return ParsedTtml(emptyList())
        val root = doc.documentElement ?: return ParsedTtml(emptyList())

        var bodyDurationMs = 0L
        val lines = mutableListOf<LyricsLine>()

        fun walk(node: Node) {
            if (node.nodeType != Node.ELEMENT_NODE) return
            val el = node as Element
            val tag = localTagName(el)
            if (tag == "head" || tag == "metadata") return
            if (tag == "body") {
                val durAttr = el.getAttribute("dur")
                if (durAttr.isNotBlank()) {
                    bodyDurationMs = parseTtmlTimeMs(durAttr) ?: 0L
                }
            }
            if (tag == "p") {
                val role = getRole(el)
                if (role in EXCLUDED_ROLES) return
                val beginAttr = el.getAttribute("begin").trim()
                val beginMs = if (beginAttr.isNotEmpty()) parseTtmlTimeMs(beginAttr) else null
                if (beginMs != null) {
                    val sb = StringBuilder()
                    collectText(el, sb)
                    val clean = SpecialLyricsParsers.decodeHtmlEntities(sb.toString())
                        .replace(MULTI_SPACE_REGEX, " ")
                        .trim()
                    if (clean.isNotEmpty()) {
                        lines.add(LyricsLine(timeMs = beginMs, text = clean))
                    }
                }
                return
            }
            val children = el.childNodes
            for (i in 0 until children.length) {
                walk(children.item(i))
            }
        }

        walk(root)
        return ParsedTtml(lines = lines.sortedBy { it.timeMs }, bodyDurationMs = bodyDurationMs)
    }

    private fun collectText(node: Node, out: StringBuilder) {
        val children = node.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            when (child.nodeType) {
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> out.append(child.nodeValue.orEmpty())
                Node.ELEMENT_NODE -> {
                    val el = child as Element
                    val role = getRole(el)
                    if (role in EXCLUDED_ROLES) continue
                    val tag = localTagName(el)
                    if (tag == "br") {
                        out.append(' ')
                    } else {
                        collectText(el, out)
                    }
                }
            }
        }
    }

    private fun localTagName(el: Element): String =
        el.tagName.substringAfter(':').lowercase(Locale.ROOT)

    private fun getRole(el: Element): String =
        el.getAttribute("ttm:role").ifBlank { el.getAttribute("role") }.trim().lowercase(Locale.ROOT)

    fun parseTtmlTimeMs(raw: String): Long? {
        val s = raw.trim().replace(',', '.').lowercase(Locale.ROOT)
        if (s.isEmpty()) return null
        if (s.endsWith("ms")) {
            return s.removeSuffix("ms").toDoubleOrNull()?.toLong()?.coerceAtLeast(0L)
        }
        if (s.endsWith("s")) {
            return s.removeSuffix("s").toDoubleOrNull()?.let { (it * 1000.0).toLong().coerceAtLeast(0L) }
        }
        if (s.endsWith("m")) {
            return s.removeSuffix("m").toDoubleOrNull()?.let { (it * 60_000.0).toLong().coerceAtLeast(0L) }
        }
        if (s.endsWith("h")) {
            return s.removeSuffix("h").toDoubleOrNull()?.let { (it * 3_600_000.0).toLong().coerceAtLeast(0L) }
        }
        val parts = s.split(":")
        return when (parts.size) {
            1 -> parts[0].toDoubleOrNull()?.let { (it * 1000.0).toLong().coerceAtLeast(0L) }
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val sec = parts[1].toDoubleOrNull() ?: return null
                ((m * 60.0 + sec) * 1000.0).toLong().coerceAtLeast(0L)
            }
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val sec = parts[2].toDoubleOrNull() ?: return null
                ((h * 3600.0 + m * 60.0 + sec) * 1000.0).toLong().coerceAtLeast(0L)
            }
            else -> null
        }
    }
}

object SpecialLyricsParsers {
    private val LYRICIFY_LINE_REGEX = Regex("^\\[(\\d+),(\\d+)\\](.*)$")
    private val LYRICIFY_WORD_REGEX = Regex("([^(]+)\\((\\d+),(\\d+)\\)")
    private val YRC_WORD_TAG_REGEX = Regex("\\(\\d+,\\d+,\\d+\\)")
    private val KRC_WORD_TAG_REGEX = Regex("<\\d+,\\d+,\\d+>")
    private val KRC_OFFSET_REGEX = Regex("^\\[offset:([+-]?\\d+)\\]$", RegexOption.IGNORE_CASE)
    private val KRC_KEY = byteArrayOf(
        64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45,
        206.toByte(), 210.toByte(), 110, 105,
    )

    private const val LSY_KEY_SWITCH_FLAG_OFF = 0x19
    private const val LSY_PROTECTION_ID_OFF = 0x1a
    private const val LSY_LINE_COUNT_OFF = 0x38
    private const val LSY_LINE_LENGTH_OFF = 0x42
    private const val LSY_PAYLOAD_START = 0xcc
    private const val LSY_MAX_LINES = 10_000
    private const val LSY_WRAP_CS = 65_536L

    private val GENIUS_CONTAINER_REGEX = Regex(
        "<div[^>]*data-lyrics-container=[\"']true[\"'][^>]*>",
        RegexOption.IGNORE_CASE,
    )
    private val HTML_TAG_REGEX = Regex("<(/?)([a-zA-Z0-9]+)([^>]*)>")
    private val EXCLUDED_ATTR_REGEX = Regex("data-exclude-from-selection=[\"']true[\"']", RegexOption.IGNORE_CASE)
    private val VOID_HTML_TAGS = setOf("br", "hr", "img", "input", "meta", "link", "source", "area", "base", "col", "embed", "param", "track", "wbr")
    private val BLOCK_BREAK_TAGS = setOf("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "li")
    private val NUMERIC_HEX_ENTITY = Regex("&#[xX]([0-9a-fA-F]+);")
    private val NUMERIC_DEC_ENTITY = Regex("&#(\\d+);")
    private val BLANK_RUN_REGEX = Regex("\\n{3,}")

    fun parseLyricify(text: String, offsetMs: Int = 0): List<LyricsLine> {
        if (text.isBlank()) return emptyList()
        val isSyllableHeader = text.contains("[type:LyricifySyllable]", ignoreCase = true)
        if (isSyllableHeader) {
            parseLyricifySyllable(text, offsetMs).takeIf { it.isNotEmpty() }?.let { return it }
        }
        parseLyricifyLines(text, offsetMs).takeIf { it.isNotEmpty() }?.let { return it }
        return parseLyricifySyllable(text, offsetMs)
    }

    private fun parseLyricifyLines(text: String, offsetMs: Int): List<LyricsLine> {
        val out = mutableListOf<LyricsLine>()
        for (raw in text.replace("\r\n", "\n").lineSequence()) {
            val line = raw.trim()
            val m = LYRICIFY_LINE_REGEX.matchEntire(line) ?: continue
            val startMs = ((m.groupValues[1].toLongOrNull() ?: continue) + offsetMs).coerceAtLeast(0L)
            val body = decodeHtmlEntities(m.groupValues[3]).trim()
            if (body.isNotEmpty()) {
                out.add(LyricsLine(timeMs = startMs, text = body))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    private fun parseLyricifySyllable(text: String, offsetMs: Int): List<LyricsLine> {
        val out = mutableListOf<LyricsLine>()
        for (raw in text.replace("\r\n", "\n").lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("[type:", ignoreCase = true)) continue
            val body = if (line.startsWith("[")) {
                val close = line.indexOf(']')
                if (close > 0) line.substring(close + 1) else line
            } else {
                line
            }
            val matches = LYRICIFY_WORD_REGEX.findAll(body).toList()
            if (matches.isEmpty()) continue
            val firstStart = matches.first().groupValues[2].toLongOrNull() ?: continue
            val joined = matches.joinToString("") { decodeHtmlEntities(it.groupValues[1]) }.trim()
            if (joined.isNotEmpty()) {
                out.add(LyricsLine(timeMs = (firstStart + offsetMs).coerceAtLeast(0L), text = joined))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    fun parseYrc(yrc: String): List<LyricsLine> {
        if (yrc.isBlank()) return emptyList()
        val out = mutableListOf<LyricsLine>()
        for (raw in yrc.replace("\r\n", "\n").lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("{")) continue
            val m = LYRICIFY_LINE_REGEX.matchEntire(line) ?: continue
            val startMs = m.groupValues[1].toLongOrNull() ?: continue
            val text = decodeHtmlEntities(m.groupValues[3].replace(YRC_WORD_TAG_REGEX, "")).trim()
            if (text.isNotEmpty()) {
                out.add(LyricsLine(timeMs = startMs.coerceAtLeast(0L), text = text))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    fun parseKrc(rawBytes: ByteArray): List<LyricsLine> {
        if (rawBytes.size <= 4) return emptyList()
        if (rawBytes[0] != 'k'.code.toByte() ||
            rawBytes[1] != 'r'.code.toByte() ||
            rawBytes[2] != 'c'.code.toByte() ||
            rawBytes[3] != '1'.code.toByte()
        ) {
            return emptyList()
        }
        val xored = ByteArray(rawBytes.size - 4)
        for (i in xored.indices) {
            xored[i] = (rawBytes[i + 4].toInt() xor KRC_KEY[i % KRC_KEY.size].toInt()).toByte()
        }
        val inflated = runCatching {
            InflaterInputStream(xored.inputStream()).use { input ->
                input.readBytes().toString(StandardCharsets.UTF_8)
            }
        }.getOrNull() ?: return emptyList()

        val normalized = inflated.replace("\r\n", "\n").replace('\r', '\n')
        var offsetMs = 0L
        for (raw in normalized.lineSequence()) {
            KRC_OFFSET_REGEX.matchEntire(raw.trim())?.let { m ->
                offsetMs = m.groupValues[1].toLongOrNull() ?: 0L
            }
        }
        val out = mutableListOf<LyricsLine>()
        for (raw in normalized.lineSequence()) {
            val line = raw.trim()
            val m = LYRICIFY_LINE_REGEX.matchEntire(line) ?: continue
            val startMs = ((m.groupValues[1].toLongOrNull() ?: continue) - offsetMs).coerceAtLeast(0L)
            val text = decodeHtmlEntities(m.groupValues[3].replace(KRC_WORD_TAG_REGEX, "")).trim()
            if (text.isNotEmpty()) {
                out.add(LyricsLine(timeMs = startMs, text = text))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    fun parsePetitLyricsWsy(wsyXml: String): List<LyricsLine> {
        if (wsyXml.isBlank()) return emptyList()
        val doc = XmlHelper.parseSafe(wsyXml) ?: return emptyList()
        val lineNodes = doc.getElementsByTagName("line")
        val out = mutableListOf<LyricsLine>()
        for (i in 0 until lineNodes.length) {
            val lineEl = lineNodes.item(i) as? Element ?: continue
            val wordNodes = lineEl.getElementsByTagName("word")
            var earliestMs = Long.MAX_VALUE
            val sb = StringBuilder()
            for (j in 0 until wordNodes.length) {
                val wordEl = wordNodes.item(j) as? Element ?: continue
                val startRaw = firstChildText(wordEl, "starttime")
                val wordStr = firstChildText(wordEl, "wordstring")
                val ms = startRaw.trim().toLongOrNull()
                if (ms != null && ms >= 0L && ms < earliestMs) {
                    earliestMs = ms
                }
                sb.append(wordStr)
            }
            val text = decodeHtmlEntities(sb.toString()).trim()
            if (text.isNotEmpty() && earliestMs != Long.MAX_VALUE) {
                out.add(LyricsLine(timeMs = earliestMs, text = text))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    private fun firstChildText(el: Element, tagName: String): String {
        val list = el.getElementsByTagName(tagName)
        return if (list.length > 0) list.item(0).textContent.orEmpty() else ""
    }

    fun parsePetitLyricsLsy(lsyBytes: ByteArray, plainText: String): List<LyricsLine> {
        if (lsyBytes.size < LSY_PAYLOAD_START || plainText.isBlank()) return emptyList()
        val buf = ByteBuffer.wrap(lsyBytes).order(ByteOrder.LITTLE_ENDIAN)
        val lineCount = buf.getInt(LSY_LINE_COUNT_OFF)
        if (lineCount <= 0 || lineCount > LSY_MAX_LINES) return emptyList()
        if (lsyBytes.size < LSY_PAYLOAD_START + 2 * lineCount) return emptyList()

        val lineLength = buf.getShort(LSY_LINE_LENGTH_OFF).toInt() and 0xFFFF
        if (lineLength > 0 && lsyBytes.size != LSY_PAYLOAD_START + 2 * lineCount + lineLength * lineCount) {
            return emptyList()
        }

        val switchFlag = lsyBytes[LSY_KEY_SWITCH_FLAG_OFF].toInt() != 0
        val protectionId = buf.getShort(LSY_PROTECTION_ID_OFF).toInt() and 0xFFFF
        val key = deriveLsyKey(protectionId, switchFlag)

        val timingsCs = LongArray(lineCount)
        var wraps = 0L
        var prev = 0
        for (i in 0 until lineCount) {
            val cs = (buf.getShort(LSY_PAYLOAD_START + 2 * i).toInt() and 0xFFFF) xor key
            if (i > 0 && cs < prev) wraps++
            prev = cs
            timingsCs[i] = cs.toLong() + wraps * LSY_WRAP_CS
        }

        val rows = plainText.replace("\r\n", "\n").replace('\r', '\n').split("\n")
        var count = rows.size
        if (count != lineCount) {
            while (count > 0 && rows[count - 1].isBlank()) count--
        }
        if (count != lineCount) return emptyList()

        val out = mutableListOf<LyricsLine>()
        for (i in 0 until count) {
            val text = decodeHtmlEntities(
                rows[i].replace('\u2005', ' ').replace('\u3000', ' ').replace('\u00A0', ' '),
            ).trim()
            if (text.isNotEmpty()) {
                out.add(LyricsLine(timeMs = timingsCs[i] * 10L, text = text))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    internal fun deriveLsyKey(protectionId: Int, switchFlag: Boolean): Int {
        if (!switchFlag) return protectionId
        return (protectionId and 0x0003) or
            ((protectionId and 0x000c) shl 2) or
            ((protectionId and 0x0030) shr 2) or
            ((protectionId and 0x00c0) shl 2) or
            ((protectionId and 0x0300) shr 2) or
            ((protectionId and 0x0c00) shl 2) or
            ((protectionId and 0x3000) shr 2) or
            (protectionId and 0xc000)
    }

    fun parseGeniusHtml(html: String): String {
        if (html.isBlank()) return ""
        val sections = mutableListOf<String>()
        for (match in GENIUS_CONTAINER_REGEX.findAll(html)) {
            val startIdx = match.range.last + 1
            val out = StringBuilder()
            var pos = startIdx
            var divDepth = 1
            var excludeDepth = 0

            while (pos < html.length && divDepth > 0) {
                val tagMatch = HTML_TAG_REGEX.find(html, pos) ?: break
                if (excludeDepth == 0 && tagMatch.range.first > pos) {
                    out.append(html, pos, tagMatch.range.first)
                }
                val isClose = tagMatch.groupValues[1] == "/"
                val tagName = tagMatch.groupValues[2].lowercase(Locale.ROOT)
                val attrs = tagMatch.groupValues[3]
                val isSelfClosing = attrs.trimEnd().endsWith("/") || tagName in VOID_HTML_TAGS

                if (tagName == "br") {
                    if (excludeDepth == 0) out.append('\n')
                } else if (!isSelfClosing) {
                    if (!isClose) {
                        if (tagName == "div") divDepth++
                        if (excludeDepth > 0) {
                            excludeDepth++
                        } else if (EXCLUDED_ATTR_REGEX.containsMatchIn(attrs)) {
                            excludeDepth = 1
                        }
                    } else {
                        if (excludeDepth > 0) {
                            excludeDepth--
                        } else if (tagName in BLOCK_BREAK_TAGS) {
                            out.append('\n')
                        }
                        if (tagName == "div") divDepth--
                    }
                }
                pos = tagMatch.range.last + 1
            }

            val cleaned = decodeHtmlEntities(out.toString())
                .replace("\r\n", "\n")
                .lines()
                .joinToString("\n") { it.trim() }
                .replace(BLANK_RUN_REGEX, "\n\n")
                .trim()
            if (cleaned.isNotEmpty()) {
                sections.add(cleaned)
            }
        }
        return sections.joinToString("\n\n").trim()
    }

    fun decodeHtmlEntities(s: String): String {
        if ('&' !in s) return s
        var out = s
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&rsquo;", "’")
            .replace("&lsquo;", "‘")
            .replace("&rdquo;", "”")
            .replace("&ldquo;", "“")
        if ("&#" in out) {
            out = NUMERIC_HEX_ENTITY.replace(out) { m ->
                val cp = m.groupValues[1].toIntOrNull(16) ?: return@replace m.value
                if (Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
            }
            out = NUMERIC_DEC_ENTITY.replace(out) { m ->
                val cp = m.groupValues[1].toIntOrNull(10) ?: return@replace m.value
                if (Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
            }
        }
        return out
    }
}
