package com.onecast.app.data.source.music

import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.LyricsResult
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

data class TrackLyricsQuery(
    val title: String,
    val cleanTitle: String,
    val artist: String,
    val primaryArtist: String,
    val artists: List<String>,
    val album: String,
    val durationSec: Int,
    val videoId: String?,
) {
    val hasRealArtist: Boolean
        get() = primaryArtist.isNotBlank()

    companion object {
        private val PLACEHOLDER_ARTISTS = setOf(
            "youtube music",
            "unknown",
            "unknown artist",
            "music",
            "various artists",
        )
        private val ARTIST_SPLIT_REGEX = Regex("\\s*(?:&|,|feat\\.?|ft\\.?|×|和|\\s+/\\s+)\\s*", RegexOption.IGNORE_CASE)

        fun from(item: AudioItem): TrackLyricsQuery {
            val rawTitle = item.title.trim()
            val cleanedArtist = item.artistOrAuthor
                .trim()
                .removeSuffix(" - Topic")
                .removeSuffix(" – Topic")
                .trim()
                .let { if (it.lowercase(Locale.ROOT) in PLACEHOLDER_ARTISTS) "" else it }
            val artists = cleanedArtist.split(ARTIST_SPLIT_REGEX)
                .map { it.trim() }
                .filter { it.isNotEmpty() && it.lowercase(Locale.ROOT) !in PLACEHOLDER_ARTISTS }
                .distinct()
            val primary = artists.firstOrNull().orEmpty()
            val cleanTitle = LyricsTrackMatcher.stripVideoNoise(rawTitle, primary)
            val videoId = when {
                item.streamUrl.startsWith("onecast://yt/") ->
                    item.streamUrl.removePrefix("onecast://yt/").substringBefore("?").substringBefore("&").takeIf { it.isNotBlank() }
                item.id.startsWith("yt_") ->
                    item.id.removePrefix("yt_").takeIf { it.isNotBlank() }
                else -> null
            }
            val album = item.collectionTitle.trim()
                .takeIf { it.isNotEmpty() && !it.startsWith("playlist", ignoreCase = true) }
                .orEmpty()
            return TrackLyricsQuery(
                title = rawTitle,
                cleanTitle = cleanTitle,
                artist = cleanedArtist,
                primaryArtist = primary,
                artists = artists,
                album = album,
                durationSec = (item.durationMs / 1000L).toInt().coerceAtLeast(0),
                videoId = videoId,
            )
        }
    }
}

object LyricsTrackMatcher {
    const val MIN_MATCH_SCORE = 6

    private val LATIN_COMBINING_MARKS = Regex("[\\u0300-\\u036f]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val BRACKET_NOISE_REGEX = Regex(
        "\\s*[\\(\\[]\\s*(?:official(?:\\s+(?:music|lyric|audio|hd|4k))?\\s*(?:video|audio|mv|visualizer)?|" +
            "lyric(?:s)?\\s*(?:video)?|visualizer|music\\s*video|m/v|mv|hd|4k|hq|" +
            "remaster(?:ed)?(?:\\s+\\d{4})?|explicit|clean|topic|vevo|full\\s+song|" +
            "with\\s+lyrics|color\\s+coded|prod\\.?[^)\\]]*|feat\\.?[^)\\]]*|ft\\.?[^)\\]]*)\\s*[\\)\\]]",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_FEAT_REGEX = Regex("\\s+(?:feat|ft)\\.?\\s+.*$", RegexOption.IGNORE_CASE)
    private val TRAILING_PIPE_REGEX = Regex("\\s*\\|.*$")
    private val TRAILING_DASH_NOISE_REGEX = Regex("\\s+[-–—]\\s+(?:official|lyric|audio|music\\s+video|visualizer).*$", RegexOption.IGNORE_CASE)
    private val ARTIST_SPLIT_REGEX = Regex("\\s*(?:&|,|feat\\.?|ft\\.?|×|和|\\s+/\\s+)\\s*", RegexOption.IGNORE_CASE)

    private val VARIANT_PATTERNS: List<Pair<String, Regex>> = listOf(
        "remix" to Regex("\\bremix\\b", RegexOption.IGNORE_CASE),
        "acoustic" to Regex("\\bacoustic\\b", RegexOption.IGNORE_CASE),
        "live" to Regex("\\blive\\b", RegexOption.IGNORE_CASE),
        "instrumental" to Regex("\\b(?:instrumental|karaoke|off[\\s-]?vocal|inst\\.?)\\b", RegexOption.IGNORE_CASE),
        "sped_up" to Regex("\\b(?:sped[\\s-]?up|speed[\\s-]?up)\\b", RegexOption.IGNORE_CASE),
        "slowed" to Regex("\\bslowed\\b", RegexOption.IGNORE_CASE),
        "nightcore" to Regex("\\bnightcore\\b", RegexOption.IGNORE_CASE),
        "cover" to Regex("\\bcover\\b", RegexOption.IGNORE_CASE),
        "tribute" to Regex("\\btribute\\b", RegexOption.IGNORE_CASE),
        "demo" to Regex("\\bdemo\\b", RegexOption.IGNORE_CASE),
        "extended" to Regex("\\bextended\\b", RegexOption.IGNORE_CASE),
        "mashup" to Regex("\\bmashup\\b", RegexOption.IGNORE_CASE),
        "medley" to Regex("\\bmedley\\b", RegexOption.IGNORE_CASE),
        "parody" to Regex("\\bparody\\b", RegexOption.IGNORE_CASE),
        "8d" to Regex("\\b8d\\b", RegexOption.IGNORE_CASE),
        "lofi" to Regex("\\blo-?fi\\b", RegexOption.IGNORE_CASE),
        "unplugged" to Regex("\\bunplugged\\b", RegexOption.IGNORE_CASE),
        "reverb" to Regex("\\breverb\\b", RegexOption.IGNORE_CASE),
    )
    private val STRICT_MISSING_TAGS = setOf("remix", "instrumental", "parody", "mashup", "medley")
    private val EXPLICIT_INSTRUMENTAL_TAGS = setOf("instrumental")

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val nfkc = Normalizer.normalize(raw.trim(), Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        // Only strip Latin combining diacritics (U+0300..U+036F) so Japanese dakuten/handakuten stay intact.
        val stripped = Normalizer.normalize(nfkc, Normalizer.Form.NFD)
            .replace(LATIN_COMBINING_MARKS, "")
            .let { Normalizer.normalize(it, Normalizer.Form.NFKC) }
        val sb = StringBuilder(stripped.length)
        for (c in stripped) {
            val ch = if (c in '\uFF01'..'\uFF5E') (c.code - 0xFEE0).toChar() else c
            if (ch == '·' || ch == '•' || ch == '・') continue
            sb.append(ch)
        }
        return sb.toString().replace(MULTI_SPACE_REGEX, " ").trim()
    }

    fun stripVideoNoise(rawTitle: String, rawArtist: String = ""): String {
        var s = rawTitle.trim()
        if (rawArtist.isNotBlank()) {
            for (sep in listOf(" - ", " – ", " — ")) {
                val prefix = "$rawArtist$sep"
                if (s.startsWith(prefix, ignoreCase = true) && s.length > prefix.length) {
                    s = s.substring(prefix.length).trim()
                    break
                }
            }
        }
        s = s.replace(TRAILING_PIPE_REGEX, "")
            .replace(TRAILING_DASH_NOISE_REGEX, "")
            .replace(BRACKET_NOISE_REGEX, "")
            .replace(TRAILING_FEAT_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return s.ifBlank { rawTitle.trim() }
    }

    fun extractVariantTags(text: String): Set<String> {
        if (text.isBlank()) return emptySet()
        val norm = normalize(text)
        val tags = mutableSetOf<String>()
        for ((tag, regex) in VARIANT_PATTERNS) {
            if (regex.containsMatchIn(norm)) tags.add(tag)
        }
        if ("纯音乐" in norm || "伴奏" in norm) tags.add("instrumental")
        if ("翻唱" in norm) tags.add("cover")
        return tags
    }

    fun isExplicitInstrumentalQuery(query: TrackLyricsQuery): Boolean =
        extractVariantTags(query.title).any { it in EXPLICIT_INSTRUMENTAL_TAGS }

    fun scoreCandidate(
        query: TrackLyricsQuery,
        candTitle: String,
        candArtist: String,
        candDurationSec: Int = 0,
        candAlbum: String = "",
    ): Int {
        val qTitleNorm = normalize(query.cleanTitle)
        val qRawNorm = normalize(query.title)
        val cClean = stripVideoNoise(candTitle, candArtist)
        val cTitleNorm = normalize(cClean)
        val cRawNorm = normalize(candTitle)
        if (qTitleNorm.isEmpty() || cTitleNorm.isEmpty()) return -1

        // Variant mismatch protection (e.g. never match Remix/Acoustic/Karaoke for original track).
        val queryTags = extractVariantTags(query.title)
        val candTags = extractVariantTags(candTitle)
        if ((candTags - queryTags).isNotEmpty()) return -1
        if (((queryTags - candTags) intersect STRICT_MISSING_TAGS).isNotEmpty()) return -1

        val titleScore = when {
            cTitleNorm == qTitleNorm || cRawNorm == qRawNorm || cTitleNorm == qRawNorm -> 8
            containsEither(cTitleNorm, qTitleNorm) -> 5
            else -> {
                val jac = jaccard(cTitleNorm, qTitleNorm)
                if (jac >= 0.5) 4 + (jac * 3).toInt() else return -1
            }
        }

        // Duration tolerance gate.
        val durScore = if (query.durationSec > 0 && candDurationSec > 0) {
            val delta = abs(candDurationSec - query.durationSec)
            val maxAllowed = maxOf(15, query.durationSec / 12)
            if (delta > maxAllowed) return -1
            when {
                delta <= 2 -> 4
                delta <= 5 -> 3
                delta <= 10 -> 1
                else -> 0
            }
        } else {
            0
        }

        // Artist overlap gate (with narrow cross-script soft pass when title + duration align).
        val artistScore = if (query.hasRealArtist && candArtist.isNotBlank()) {
            val qArtists = query.artists.map { normalize(it) }.filter { it.isNotEmpty() }
            val cArtists = candArtist.split(ARTIST_SPLIT_REGEX).map { normalize(it) }.filter { it.isNotEmpty() }
                .ifEmpty { listOf(normalize(candArtist)).filter { it.isNotEmpty() } }
            val exactPrimary = qArtists.isNotEmpty() && cArtists.any { it == qArtists[0] }
            val anyOverlap = exactPrimary || qArtists.any { qa ->
                cArtists.any { ca ->
                    ca == qa || containsEither(ca, qa) || jaccard(ca, qa) >= 0.5
                }
            } || containsEither(normalize(candArtist), normalize(query.artist))
            when {
                exactPrimary -> 6
                anyOverlap -> 5
                isCrossScript(normalize(query.artist), normalize(candArtist)) &&
                    titleScore >= 5 &&
                    (query.durationSec <= 0 || candDurationSec <= 0 || abs(candDurationSec - query.durationSec) <= 5) -> 1
                else -> return -1
            }
        } else {
            0
        }

        val albumScore = if (query.album.isNotBlank() && candAlbum.isNotBlank()) {
            val qa = normalize(query.album)
            val ca = normalize(candAlbum)
            if (qa.isNotEmpty() && ca.isNotEmpty() && (qa == ca || containsEither(qa, ca))) 1 else 0
        } else {
            0
        }

        return titleScore + durScore + artistScore + albumScore
    }

    fun validateLyrics(
        result: LyricsResult,
        query: TrackLyricsQuery,
        bodyDurationMs: Long = 0L,
    ): LyricsResult? {
        if (result.isInstrumental) {
            return result.copy(
                syncedLines = emptyList(),
                plainText = result.plainText.ifBlank { "Instrumental" },
                isInstrumental = true,
            )
        }

        if (result.syncedLines.isEmpty() && LrcParser.isInstrumentalText(result.plainText)) {
            return result.copy(syncedLines = emptyList(), isInstrumental = true)
        }

        if (result.syncedLines.isNotEmpty()) {
            val realLines = result.syncedLines.filter { it.text.isNotBlank() && it.text != "♪" }
            if (realLines.size <= 3 && realLines.isNotEmpty() && realLines.all { LrcParser.isInstrumentalText(it.text) }) {
                return result.copy(syncedLines = emptyList(), plainText = realLines.joinToString("\n") { it.text }, isInstrumental = true)
            }
            if (realLines.size < 2) {
                val plainLines = result.plainText.lineSequence().count { it.isNotBlank() }
                return if (plainLines >= 2) result.copy(syncedLines = emptyList()) else null
            }
            val distinctTimestamps = result.syncedLines.map { it.timeMs }.distinct().size
            if (distinctTimestamps < 2) {
                // Downgrade fake-synced lyrics (all lines at same timestamp) to plain text.
                val plain = result.plainText.ifBlank { realLines.joinToString("\n") { it.text } }
                return result.copy(syncedLines = emptyList(), plainText = plain)
            }
            if (query.durationSec > 0) {
                val queryMs = query.durationSec * 1000L
                val maxAllowedDiff = maxOf(15_000L, queryMs / 10L)
                if (bodyDurationMs > 0L && abs(bodyDurationMs - queryMs) > maxAllowedDiff) {
                    return null
                }
                val lastTimeMs = result.syncedLines.maxOf { it.timeMs }
                if (lastTimeMs > queryMs + 30_000L) {
                    return null
                }
            }
            return result
        }

        val plainLineCount = result.plainText.lineSequence().count { it.isNotBlank() }
        return if (plainLineCount >= 2) result else null
    }

    private fun containsEither(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (!a.contains(b) && !b.contains(a)) return false
        val shorter = if (a.length <= b.length) a else b
        val longer = if (a.length <= b.length) b else a
        val firstCjk = isCjkOrKanaOrHangul(shorter[0])
        return when {
            !firstCjk && shorter.length < 4 -> longer.length <= shorter.length + 6
            firstCjk && shorter.length < 2 -> longer.length <= shorter.length + 4
            else -> true
        }
    }

    private fun jaccard(a: String, b: String): Double {
        val ta = tokenize(a)
        val tb = tokenize(b)
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        val inter = ta.count { it in tb }
        val union = ta.size + tb.size - inter
        return if (union == 0) 0.0 else inter.toDouble() / union.toDouble()
    }

    private fun tokenize(s: String): Set<String> {
        val out = linkedSetOf<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            if (Character.isLetterOrDigit(cp)) {
                cur.appendCodePoint(cp)
            } else if (cur.isNotEmpty()) {
                out.add(cur.toString())
                cur.setLength(0)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private fun isCrossScript(a: String, b: String): Boolean {
        val aLatin = a.any { it in 'a'..'z' } && a.none { isNonLatinScript(it) }
        val bLatin = b.any { it in 'a'..'z' } && b.none { isNonLatinScript(it) }
        val aNonLatin = a.any { isNonLatinScript(it) }
        val bNonLatin = b.any { isNonLatinScript(it) }
        return (aLatin && bNonLatin) || (bLatin && aNonLatin)
    }

    private fun isNonLatinScript(c: Char): Boolean =
        isCjkOrKanaOrHangul(c) || c in '\u0400'..'\u04FF' || c in '\u0600'..'\u06FF' || c in '\u0590'..'\u05FF'

    private fun isCjkOrKanaOrHangul(c: Char): Boolean =
        c in '\u3040'..'\u30FF' || c in '\u4E00'..'\u9FFF' || c in '\uAC00'..'\uD7AF'
}
