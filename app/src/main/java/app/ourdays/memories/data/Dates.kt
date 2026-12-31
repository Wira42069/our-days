package app.ourdays.memories.data

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object Dates {
    private val whatsApp = Regex("""^(?:IMG|VID)-(\d{4})(\d{2})(\d{2})-WA\d+""")
    private val stamped = Regex("""(?<!\d)((?:19|20)\d{2})[-_.]?(\d{2})[-_.]?(\d{2})(?:[-_ .T]?(?:at )?(\d{2})[-_.:]?(\d{2})[-_.:]?(\d{2}))?""")
    private val epoch = Regex("""(?<!\d)(1[0-9]{12})(?!\d)""")

    /**
     * Works out when something was taken. WhatsApp strips the camera date, so its file name wins;
     * otherwise the gallery's camera date, then any date in the name, then the date inside the file,
     * then the older of the file dates. Android leaves the camera date out when the photo has no time
     * zone and was copied from another phone, which is why [insideFile] is needed.
     */
    fun takenAt(name: String, cameraMs: Long, addedMs: Long, modifiedMs: Long, zone: ZoneId, insideFile: () -> Long = { 0 }): Long {
        fromWhatsApp(name, zone)?.let { return it }
        if (cameraMs > 0) return cameraMs
        fromName(name, zone)?.let { return it }
        insideFile().let { if (it > 0) return it }
        return listOf(addedMs, modifiedMs).filter { it > 0 }.minOrNull() ?: 0L
    }

    private fun fromWhatsApp(name: String, zone: ZoneId): Long? {
        val m = whatsApp.find(name) ?: return null
        val (y, mo, d) = m.destructured
        return millis(y, mo, d, "12", "00", "00", zone)
    }

    fun fromName(name: String, zone: ZoneId): Long? {
        stamped.find(name)?.let { m ->
            val (y, mo, d, h, mi, s) = m.destructured
            millis(y, mo, d, h.ifEmpty { "12" }, mi.ifEmpty { "00" }, s.ifEmpty { "00" }, zone)?.let { return it }
            millis(y, mo, d, "12", "00", "00", zone)?.let { return it }
        }
        return epoch.find(name)?.value?.toLong()
    }

    /** Reads the "2024:03:12 18:42:05" form cameras write. */
    fun fromExif(text: String?, zone: ZoneId): Long {
        val p = text?.trim()?.split(':', ' ') ?: return 0
        return if (p.size < 6) 0 else millis(p[0], p[1], p[2], p[3], p[4], p[5].take(2), zone) ?: 0
    }

    private fun millis(y: String, mo: String, d: String, h: String, mi: String, s: String, zone: ZoneId): Long? = try {
        val at = LocalDateTime.of(y.toInt(), mo.toInt(), d.toInt(), h.toInt(), mi.toInt(), s.toInt())
        at.atZone(zone).toInstant().toEpochMilli().takeIf { at.year >= 1990 && !at.toLocalDate().isAfter(LocalDate.now(zone).plusDays(1)) }
    } catch (_: DateTimeException) {
        null
    } catch (_: NumberFormatException) {
        null
    }

    fun ago(date: LocalDate, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(date, today)
        val gap = Period.between(date, today)
        return when {
            days <= 0 -> "Today"
            days == 1L -> "Yesterday"
            days < 14 -> "$days days ago"
            gap.toTotalMonths() < 2 -> "${days / 7} weeks ago"
            else -> "${span(date, today)} ago"
        }
    }

    /** "3 months", "1 year", "2 years and 4 months". */
    fun span(from: LocalDate, to: LocalDate): String {
        val months = Period.between(from, to).toTotalMonths().toInt()
        if (months < 1) return count(ChronoUnit.DAYS.between(from, to).toInt(), "day")
        val years = months / 12
        val rest = months % 12
        return listOfNotNull(
            count(years, "year").takeIf { years > 0 },
            count(rest, "month").takeIf { rest > 0 },
        ).joinToString(" and ")
    }

    fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"

    /** The date the way a film camera burns it into the corner. */
    fun stamp(date: LocalDate): String = "${date.dayOfMonth} ${date.monthValue} '%02d".format(Locale.ROOT, date.year % 100)

    fun long(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH))
    fun shortDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
    fun month(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
    fun weekday(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))

    /** Poetic time of day. Exactly noon is skipped because WhatsApp date-only photos default to 12:00. */
    fun timeOfDayLabel(dt: LocalDateTime): String? {
        if (dt.hour == 12 && dt.minute == 0 && dt.second == 0) return null
        return when (dt.hour) {
            in 5..7 -> "Early morning"
            in 8..11 -> "Morning"
            in 12..15 -> "Afternoon"
            in 16..18 -> "Golden hour"
            in 19..21 -> "Evening"
            else -> "Late night"
        }
    }

    /** Inclusive day count since [from] (day 1 on [from] itself), or 0 if [today] is before [from]. */
    fun daysTogether(from: LocalDate, today: LocalDate): Long {
        val diff = ChronoUnit.DAYS.between(from, today)
        return if (diff < 0) 0L else diff + 1L
    }

    /** Returns the milestone day count (100, 200, 300, 500, 1000, 1500...) if [today] hits one. */
    fun milestoneDays(together: LocalDate, today: LocalDate): Long? {
        val days = ChronoUnit.DAYS.between(together, today)
        if (days <= 0) return null
        return when {
            days in setOf(100L, 200L, 300L, 500L) -> days
            days >= 1000L && days % 500L == 0L -> days
            else -> null
        }
    }

    /** Returns 1..11 when [today] is a first-year monthly anniversary of [together]. */
    fun monthlyAnniversary(together: LocalDate, today: LocalDate): Int? {
        if (!today.isAfter(together)) return null
        for (m in 1..11) {
            if (together.plusMonths(m.toLong()) == today) return m
        }
        return null
    }

    /** True when [today] is the yearly return of [date], counting 29 February as 28 in short years. */
    fun isAnniversary(date: LocalDate, today: LocalDate): Boolean =
        today.year > date.year && date.plusYears((today.year - date.year).toLong()) == today
}
