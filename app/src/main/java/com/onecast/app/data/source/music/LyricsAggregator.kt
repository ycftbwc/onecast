package com.onecast.app.data.source.music

import com.onecast.app.core.model.AudioItem
import com.onecast.app.core.model.LyricsResult
import com.onecast.app.core.util.DiagnosticLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class LyricsAggregator internal constructor(
    private val apiClient: OkHttpClient,
    private val tiers: List<List<LyricsProvider>>,
) {
    constructor(baseHttpClient: OkHttpClient) : this(
        apiClient = baseHttpClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .build(),
        tiers = emptyList(),
    )

    private val activeTiers: List<List<LyricsProvider>> = tiers.ifEmpty {
        listOf(
            // Tier 1: Fastest, highest-accuracy synced community & official sources
            listOf(
                UnisonLyricsProvider(apiClient),
                YouTubeMusicLyricsProvider(apiClient),
                LrclibLyricsProvider(apiClient),
                BiniLyricsProvider(apiClient),
            ),
            // Tier 2: High-quality TTML / Apple Music / videoId-matched sources
            listOf(
                BetterLyricsProvider(apiClient),
                LrcRedLyricsProvider(apiClient),
                AppleMusicLyricsProvider(apiClient),
                SimpMusicLyricsProvider(apiClient),
            ),
            // Tier 3: ISRC & secondary rich-sync catalogs
            listOf(
                RmmRevivalLyricsProvider(apiClient),
                LyricifyLyricsProvider(apiClient),
                MusixmatchLyricsProvider(apiClient),
                AmllLyricsProvider(apiClient),
            ),
            // Tier 4: Huge East-Asian & international catalogs
            listOf(
                NetEaseLyricsProvider(apiClient),
                QqLyricsProvider(apiClient),
                KuGouLyricsProvider(apiClient),
                PetitLyricsProvider(apiClient),
            ),
            // Tier 5: Static hub, geo-dependent & plain last-resort scraper
            listOf(
                LunaBeatLyricsProvider(apiClient),
                SodaLunaLyricsProvider(apiClient),
                GeniusLyricsProvider(apiClient),
            ),
        )
    }

    val orderedProviderNames: List<String> = activeTiers.flatten().map { it.displayName }

    private data class ProviderHealth(
        val consecutiveFailures: Int = 0,
        val cooldownUntilMs: Long = 0L,
    )

    private val healthMap = ConcurrentHashMap<String, ProviderHealth>()

    companion object {
        private const val COOLDOWN_THRESHOLD = 3
        private const val COOLDOWN_MS = 5 * 60_000L
        private const val TIER_PROVIDER_TIMEOUT_MS = 8_500L
    }

    private fun isCooledDown(providerId: String): Boolean =
        (healthMap[providerId]?.cooldownUntilMs ?: 0L) > System.currentTimeMillis()

    private fun recordOutcome(providerId: String, threwError: Boolean) {
        if (!threwError) {
            healthMap.remove(providerId)
            return
        }
        val prev = healthMap[providerId] ?: ProviderHealth()
        val fails = prev.consecutiveFailures + 1
        val until = if (fails >= COOLDOWN_THRESHOLD) System.currentTimeMillis() + COOLDOWN_MS else 0L
        healthMap[providerId] = ProviderHealth(fails, until)
    }

    suspend fun fetchLyrics(
        item: AudioItem,
        excludeProviders: Set<String> = emptySet(),
    ): LyricsResult? = withContext(Dispatchers.IO) {
        val query = TrackLyricsQuery.from(item)
        if (query.cleanTitle.isBlank()) return@withContext null
        val ctx = LyricsLookupContext(apiClient)
        val explicitInstrumental = LyricsTrackMatcher.isExplicitInstrumentalQuery(query)

        var bestPlainFallback: LyricsResult? = null
        var bestInstrumentalFallback: LyricsResult? = null

        for ((tierIdx, tier) in activeTiers.withIndex()) {
            val runnable = tier.filter { provider ->
                if (provider.displayName in excludeProviders || provider.id in excludeProviders) return@filter false
                if (isCooledDown(provider.id)) return@filter false
                // Skip Genius plain-text scraping when a higher-priority plain fallback already exists.
                if (provider.id == "genius" && bestPlainFallback != null) return@filter false
                true
            }
            if (runnable.isEmpty()) continue

            val tierResults = coroutineScope {
                runnable.map { provider ->
                    async {
                        val startedAt = System.currentTimeMillis()
                        var threw = false
                        val res = try {
                            withTimeoutOrNull(TIER_PROVIDER_TIMEOUT_MS) {
                                provider.fetch(query, ctx)
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            threw = true
                            DiagnosticLog.log("Lyrics", "${provider.displayName} error: ${e.message}")
                            null
                        }
                        recordOutcome(provider.id, threw)
                        val elapsed = System.currentTimeMillis() - startedAt
                        if (res != null) {
                            DiagnosticLog.log(
                                "Lyrics",
                                "T${tierIdx + 1} ${provider.displayName} hit (synced=${res.syncedLines.isNotEmpty()}, inst=${res.isInstrumental}, ${elapsed}ms)",
                            )
                        }
                        provider to res
                    }
                }.awaitAll()
            }

            // Inspect strictly in declared priority order within the tier.
            for ((provider, raw) in tierResults) {
                val res = raw ?: continue
                when {
                    res.isInstrumental -> {
                        if (explicitInstrumental) {
                            return@withContext res
                        }
                        if (bestInstrumentalFallback == null) {
                            bestInstrumentalFallback = res
                        }
                    }
                    res.syncedLines.isNotEmpty() -> {
                        DiagnosticLog.log("Lyrics", "Selected ${provider.displayName} (synced, ${res.syncedLines.size} lines) for '${query.cleanTitle}'")
                        return@withContext res
                    }
                    res.plainText.isNotBlank() && bestPlainFallback == null -> {
                        bestPlainFallback = res
                    }
                }
            }
        }

        val chosen = bestPlainFallback ?: bestInstrumentalFallback
        if (chosen != null) {
            DiagnosticLog.log("Lyrics", "Selected fallback ${chosen.source} (inst=${chosen.isInstrumental}) for '${query.cleanTitle}'")
        } else {
            DiagnosticLog.log("Lyrics", "No lyrics matched for '${query.cleanTitle}' by '${query.primaryArtist}'")
        }
        chosen
    }
}
