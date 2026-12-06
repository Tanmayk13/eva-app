package com.pendantmom.app.service

import com.pendantmom.app.data.local.entity.MeetingEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DetectedDeadline(
    val text: String,
    val deadlineAtMillis: Long,
    val deadlineLabel: String
)

object DeadlineExtractor {
    private val cueRegex = Regex(
        "\\b(deadline|due|before|by|until|submit|ship|deliver|finalize|complete|send)\\b",
        RegexOption.IGNORE_CASE
    )
    private val timeRegex = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b", RegexOption.IGNORE_CASE)
    private val inUnitsRegex = Regex("\\b(?:within|in)\\s+(\\d+)\\s+(hour|hours|hr|hrs|day|days)\\b", RegexOption.IGNORE_CASE)

    private val weekdays = listOf(
        Calendar.SUNDAY to "sunday",
        Calendar.MONDAY to "monday",
        Calendar.TUESDAY to "tuesday",
        Calendar.WEDNESDAY to "wednesday",
        Calendar.THURSDAY to "thursday",
        Calendar.FRIDAY to "friday",
        Calendar.SATURDAY to "saturday"
    )

    fun extract(meeting: MeetingEntity): List<DetectedDeadline> {
        val candidates = buildList {
            addAll(meeting.actionItems)
            addAll(meeting.decisionsMade)
            addAll(meeting.keyDiscussionPoints)
            addAll(meeting.transcript.split('\n', '.', '!', '?'))
        }

        val seen = mutableSetOf<String>()
        val results = mutableListOf<DetectedDeadline>()
        val now = System.currentTimeMillis()

        for (raw in candidates) {
            val cleaned = raw.replace(Regex("^[A-Za-z]+\\s*\\([^)]+\\):\\s*"), "").trim()
            if (cleaned.length < 10 || !cueRegex.containsMatchIn(cleaned)) continue

            val (deadlineMs, label) = inferTimestamp(cleaned, meeting.timestampMillis.takeIf { it > 0 } ?: now)
                ?: continue

            val norm = cleaned.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "").take(36)
            if (!seen.add(norm)) continue

            results.add(DetectedDeadline(cleaned, deadlineMs, label))
        }
        return results
    }

    private fun parseHour(text: String): Int {
        val m = timeRegex.find(text) ?: return 17
        var hr = m.groupValues[1].toIntOrNull() ?: 17
        val amPm = m.groupValues[3].lowercase(Locale.US)
        if (amPm == "pm" && hr < 12) hr += 12
        if (amPm == "am" && hr == 12) hr = 0
        return hr
    }

    private fun formatShort(ms: Long): String {
        val fmt = SimpleDateFormat("EEE, MMM d, h:mm a", Locale.getDefault())
        return fmt.format(Date(ms))
    }

    private fun inferTimestamp(sentence: String, baseMillis: Long): Pair<Long, String>? {
        val lower = sentence.lowercase(Locale.US)
        val hour = parseHour(sentence)
        val now = System.currentTimeMillis()

        if (Regex("\\b(today|tonight|eod|end of day)\\b").containsMatchIn(lower)) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, maxOf(hour, 18))
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }
            val target = if (cal.timeInMillis <= now) now + 3 * 3_600_000L else cal.timeInMillis
            return target to formatShort(target)
        }

        if (Regex("\\btomorrow\\b").containsMatchIn(lower)) {
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }
            return cal.timeInMillis to formatShort(cal.timeInMillis)
        }

        inUnitsRegex.find(lower)?.let { match ->
            val qty = (match.groupValues[1].toLongOrNull() ?: 1L).coerceAtLeast(1L)
            val unit = match.groupValues[2]
            val mult = if (unit.startsWith("h")) 3_600_000L else 86_400_000L
            val target = maxOf(now + 900_000L, baseMillis + qty * mult)
            return target to formatShort(target)
        }

        for ((calDay, dayName) in weekdays) {
            val forceNext = Regex("\\bnext\\s+$dayName\\b").containsMatchIn(lower)
            val plain = Regex("\\b(?:by|before|on|this)?\\s*$dayName\\b").containsMatchIn(lower)
            if (forceNext || plain) {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                }
                var diff = (calDay - cal.get(Calendar.DAY_OF_WEEK) + 7) % 7
                if (diff == 0 && (forceNext || cal.timeInMillis <= now)) diff = 7
                else if (forceNext && diff < 7) diff += 7
                cal.add(Calendar.DAY_OF_YEAR, diff)
                return cal.timeInMillis to formatShort(cal.timeInMillis)
            }
        }

        if (Regex("\\b(deadline|due date|due by)\\b").containsMatchIn(lower)) {
            val target = now + 24 * 3_600_000L
            return target to formatShort(target)
        }

        return null
    }
}
