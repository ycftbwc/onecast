package com.onecast.app.data.source.podcast

data class TimestampJump(
    val label: String,
    val positionMs: Long,
)

data class FormattedShowNotes(
    val cleanText: String,
    val timestamps: List<TimestampJump>,
)

object ShowNotesFormatter {
    private val TIMESTAMP_REGEX = Regex("\\b(\\d{1,2}:)?(\\d{1,2}):(\\d{2})\\b")

    fun format(rawHtmlOrText: String): FormattedShowNotes {
        if (rawHtmlOrText.isBlank()) return FormattedShowNotes("", emptyList())
        val withNewlines = rawHtmlOrText
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("</li>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<li[^>]*>", RegexOption.IGNORE_CASE), "• ")
        val stripped = withNewlines
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

        val jumps = TIMESTAMP_REGEX.findAll(stripped).mapNotNull { m ->
            val hours = m.groupValues[1].trimEnd(':').toLongOrNull() ?: 0L
            val mins = m.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            val secs = m.groupValues[3].toLongOrNull() ?: return@mapNotNull null
            if (mins >= 60 || secs >= 60) return@mapNotNull null
            val ms = ((hours * 3600L) + (mins * 60L) + secs) * 1000L
            TimestampJump(label = m.value, positionMs = ms)
        }.distinctBy { it.positionMs }.toList()

        return FormattedShowNotes(cleanText = stripped, timestamps = jumps)
    }
}
