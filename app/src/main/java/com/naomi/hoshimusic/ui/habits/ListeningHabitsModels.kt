package com.naomi.hoshimusic.ui.habits

import androidx.compose.runtime.Immutable
import com.naomi.hoshimusic.data.db.ListeningHistoryEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal enum class HabitsRange(val label: String, val days: Int) {
    ONE_DAY("1 Hari", 1),
    SEVEN_DAYS("7 Hari", 7),
    THIRTY_DAYS("30 Hari", 30)
}

internal enum class HabitsTab(val label: String) {
    ACTIVITY("Aktivitas"),
    TASTE("Selera & Artis")
}

@Immutable
internal data class HabitsBarEntry(
    val label: String,
    val minutes: Int,
    val detailNote: String = ""
)

@Immutable
internal data class HabitsArtistStat(
    val name: String,
    val playCount: Int,
    val durationLabel: String,
    val progress: Float
)

@Immutable
internal data class HabitsSnapshot(
    val peakWindowLabel: String,
    val totalDurationLabel: String,
    val totalPlaysLabel: String,
    val averagePerDayLabel: String,
    val chartTitle: String,
    val bars: List<HabitsBarEntry>,
    val topArtists: List<HabitsArtistStat>,
    val isEmpty: Boolean
)

internal object ListeningHabitsAggregator {

    private const val DAY_MS = 86_400_000L

    fun buildSnapshots(
        events: List<ListeningHistoryEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): Map<HabitsRange, HabitsSnapshot> {
        return HabitsRange.entries.associateWith { range ->
            buildForRange(events, range, nowMs)
        }
    }

    private fun buildForRange(
        allEvents: List<ListeningHistoryEntity>,
        range: HabitsRange,
        nowMs: Long
    ): HabitsSnapshot {
        val startMs = when (range) {
            HabitsRange.ONE_DAY -> startOfDayMs(nowMs)
            HabitsRange.SEVEN_DAYS -> startOfDayMs(nowMs - 6L * DAY_MS)
            HabitsRange.THIRTY_DAYS -> startOfDayMs(nowMs - 29L * DAY_MS)
        }
        val events = allEvents.filter { it.playedAtMs >= startMs }

        if (events.isEmpty()) {
            return HabitsSnapshot(
                peakWindowLabel = "Belum ada aktivitas",
                totalDurationLabel = "0m",
                totalPlaysLabel = "0×",
                averagePerDayLabel = "0m/hr",
                chartTitle = when (range) {
                    HabitsRange.ONE_DAY -> "Waktu Lagu Diputar Hari Ini"
                    HabitsRange.SEVEN_DAYS -> "Durasi Harian (Menit)"
                    HabitsRange.THIRTY_DAYS -> "Durasi Mingguan (Menit)"
                },
                bars = emptyList(),
                topArtists = emptyList(),
                isEmpty = true
            )
        }

        val totalMs = events.sumOf { it.durationMs.coerceAtLeast(0L) }
        val avgMsPerDay = totalMs / range.days.coerceAtLeast(1)

        // Peak 2-hour window
        val hourCounts = IntArray(24)
        val cal = Calendar.getInstance()
        events.forEach { ev ->
            cal.timeInMillis = ev.playedAtMs
            val h = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            hourCounts[h] += 1
        }
        var bestStartHour = 0
        var bestPairSum = -1
        for (h in 0..22) {
            val sum = hourCounts[h] + hourCounts[h + 1]
            if (sum > bestPairSum) {
                bestPairSum = sum
                bestStartHour = h
            }
        }
        val peakWindowLabel = String.format(
            Locale.US,
            "Paling aktif pukul %02d:00–%02d:00",
            bestStartHour,
            (bestStartHour + 2).coerceAtMost(24)
        )

        val bars = when (range) {
            HabitsRange.ONE_DAY -> buildOneDayTimestampBars(events)
            HabitsRange.SEVEN_DAYS -> buildSevenDayBars(events, nowMs)
            HabitsRange.THIRTY_DAYS -> buildThirtyDayWeeklyBars(events, nowMs)
        }

        val artistGroups = events
            .groupBy { it.artist.ifBlank { "Artis Tidak Diketahui" } }
            .map { (artist, list) ->
                val artistMs = list.sumOf { it.durationMs.coerceAtLeast(0L) }
                Triple(artist, list.size, artistMs)
            }
            .sortedByDescending { it.third }
            .take(4)

        val maxArtistMs = (artistGroups.maxOfOrNull { it.third } ?: 1L).coerceAtLeast(1L)
        val topArtists = artistGroups.map { (name, count, ms) ->
            HabitsArtistStat(
                name = name,
                playCount = count,
                durationLabel = formatCompactDuration(ms),
                progress = (ms.toFloat() / maxArtistMs.toFloat()).coerceIn(0.08f, 1f)
            )
        }

        return HabitsSnapshot(
            peakWindowLabel = peakWindowLabel,
            totalDurationLabel = formatCompactDuration(totalMs),
            totalPlaysLabel = "${events.size}×",
            averagePerDayLabel = "${formatCompactDuration(avgMsPerDay)}/hr",
            chartTitle = when (range) {
                HabitsRange.ONE_DAY -> "Waktu Lagu Diputar Hari Ini"
                HabitsRange.SEVEN_DAYS -> "Durasi Harian (Menit)"
                HabitsRange.THIRTY_DAYS -> "Durasi Mingguan (Menit)"
            },
            bars = bars,
            topArtists = topArtists,
            isEmpty = false
        )
    }

    private fun buildOneDayTimestampBars(events: List<ListeningHistoryEntity>): List<HabitsBarEntry> {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return events.takeLast(8).map { ev ->
            val mins = ((ev.durationMs / 60_000.0).roundToInt()).coerceAtLeast(1)
            val ts = timeFmt.format(Date(ev.playedAtMs))
            val title = ev.title.ifBlank { "Lagu" }
            HabitsBarEntry(
                label = ts,
                minutes = mins,
                detailNote = "$ts • $title ($mins mnt)"
            )
        }
    }

    private fun buildSevenDayBars(events: List<ListeningHistoryEntity>, nowMs: Long): List<HabitsBarEntry> {
        val dayFmt = SimpleDateFormat("EEE", Locale("id", "ID"))
        val todayStart = startOfDayMs(nowMs)
        return (6 downTo 0).map { offset ->
            val dayStart = todayStart - offset * DAY_MS
            val dayEnd = dayStart + DAY_MS
            val totalMin = (events.filter { it.playedAtMs in dayStart until dayEnd }
                .sumOf { it.durationMs } / 60_000L).toInt()
            HabitsBarEntry(
                label = dayFmt.format(Date(dayStart)).take(3),
                minutes = totalMin
            )
        }
    }

    private fun buildThirtyDayWeeklyBars(events: List<ListeningHistoryEntity>, nowMs: Long): List<HabitsBarEntry> {
        val start30 = startOfDayMs(nowMs - 29L * DAY_MS)
        val weekSpanMs = 7L * DAY_MS + (DAY_MS / 2L) // ~7.5 days per bucket across 4 buckets
        return (0 until 4).map { idx ->
            val bStart = start30 + idx * weekSpanMs
            val bEnd = if (idx == 3) nowMs + 1L else bStart + weekSpanMs
            val totalMin = (events.filter { it.playedAtMs in bStart until bEnd }
                .sumOf { it.durationMs } / 60_000L).toInt()
            HabitsBarEntry(
                label = "Mgg ${idx + 1}",
                minutes = totalMin
            )
        }
    }

    private fun startOfDayMs(timeMs: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timeMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun formatCompactDuration(ms: Long): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0 && mins > 0 -> "${hours}j ${mins}m"
            hours > 0 -> "${hours}j"
            else -> "${mins}m"
        }
    }
}
