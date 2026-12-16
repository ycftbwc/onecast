package com.onecast.app.data.source.radio

data class ParsedStreamEntry(
    val title: String,
    val streamUrl: String,
)

object PlaylistParser {
    fun parse(content: String, fallbackTitle: String = "Radio Stream"): List<ParsedStreamEntry> {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return emptyList()
        return when {
            trimmed.startsWith("[playlist]", ignoreCase = true) -> parsePls(trimmed, fallbackTitle)
            trimmed.contains("<asx", ignoreCase = true) -> parseAsx(trimmed, fallbackTitle)
            trimmed.contains("<playlist", ignoreCase = true) && trimmed.contains("<location>", ignoreCase = true) ->
                parseXspf(trimmed, fallbackTitle)
            else -> parseM3u(trimmed, fallbackTitle)
        }
    }

    private fun parseM3u(text: String, fallbackTitle: String): List<ParsedStreamEntry> {
        val entries = mutableListOf<ParsedStreamEntry>()
        var nextTitle = fallbackTitle
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val afterComma = line.substringAfter(",", "").trim()
                if (afterComma.isNotBlank()) nextTitle = afterComma
            } else if (!line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
                entries.add(ParsedStreamEntry(title = nextTitle, streamUrl = line))
                nextTitle = fallbackTitle
            }
        }
        return entries
    }

    private fun parsePls(text: String, fallbackTitle: String): List<ParsedStreamEntry> {
        val files = linkedMapOf<String, String>()
        val titles = linkedMapOf<String, String>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue
            val key = line.substring(0, eqIdx).trim()
            val value = line.substring(eqIdx + 1).trim()
            when {
                key.startsWith("File", ignoreCase = true) ->
                    files[key.substring(4)] = value
                key.startsWith("Title", ignoreCase = true) ->
                    titles[key.substring(5)] = value
            }
        }
        return files.entries
            .filter { it.value.startsWith("http://") || it.value.startsWith("https://") }
            .map { (idx, url) ->
                ParsedStreamEntry(
                    title = titles[idx]?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                    streamUrl = url,
                )
            }
    }

    private fun parseAsx(text: String, fallbackTitle: String): List<ParsedStreamEntry> {
        val regex = Regex("<ref[^>]+href=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        return regex.findAll(text).mapNotNull { m ->
            val url = m.groupValues[1].trim()
            if (url.startsWith("http://") || url.startsWith("https://")) {
                ParsedStreamEntry(title = fallbackTitle, streamUrl = url)
            } else null
        }.toList()
    }

    private fun parseXspf(text: String, fallbackTitle: String): List<ParsedStreamEntry> {
        val locRegex = Regex("<location>([^<]+)</location>", RegexOption.IGNORE_CASE)
        return locRegex.findAll(text).mapNotNull { m ->
            val url = m.groupValues[1].trim()
            if (url.startsWith("http://") || url.startsWith("https://")) {
                ParsedStreamEntry(title = fallbackTitle, streamUrl = url)
            } else null
        }.toList()
    }
}
