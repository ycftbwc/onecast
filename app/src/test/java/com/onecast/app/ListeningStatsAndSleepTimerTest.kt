package com.onecast.app

import com.onecast.app.core.model.HistoryEntry
import com.onecast.app.core.model.MediaType
import com.onecast.app.data.repository.StatsCalculator
import com.onecast.app.playback.SleepFadeCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningStatsAndSleepTimerTest {

    @Test
    fun `calculates weekly duration, breakdown, and daily streak`() {
        val dayMs = 24L * 3600L * 1000L
        val now = 1_765_886_400_000L
        val entries = listOf(
            HistoryEntry(1, "a", "Song", "Art", MediaType.MUSIC, "", now, 180_000L),
            HistoryEntry(2, "b", "Pod", "Show", MediaType.PODCAST, "", now - dayMs, 600_000L),
            HistoryEntry(3, "c", "Book", "Author", MediaType.AUDIOBOOK, "", now - 2 * dayMs, 900_000L),
        )
        val stats = StatsCalculator.computeStats(entries, nowMs = now)
        assertEquals(1_680_000L, stats.weekDurationMs)
        assertEquals(3, stats.streakDays)
        assertEquals(180_000L, stats.byTypeMs[MediaType.MUSIC])
        assertEquals(600_000L, stats.byTypeMs[MediaType.PODCAST])
    }

    @Test
    fun `sleep timer fade curve smoothly ramps down inside 15s window`() {
        assertEquals(1.0f, SleepFadeCurve.computeVolume(20_000L), 0.001f)
        assertTrue(SleepFadeCurve.computeVolume(7_500L) in 0.45f..0.55f)
        assertEquals(0.0f, SleepFadeCurve.computeVolume(0L), 0.001f)
    }
}
