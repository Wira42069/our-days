package app.ourdays.memories.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.random.Random

enum class Edition { STORY, SCRAPBOOK, THAT_DAY, THEN_NOW, GUESS, SCRATCH, REEL }

/** Everything the Today screen needs for one day. */
data class Issue(
    val day: Long,
    val turn: Int,
    val edition: Edition,
    val headline: String,
    val note: String,
    val items: List<Media>,
) {
    val id: String get() = "$day-$turn"
}

data class SpecialDay(val headline: String, val note: String)

/** Chooses what to show. Free of Android code so it can be tested on its own. */
class Picker(
    private val today: LocalDate,
    private val pool: List<Media>,
    private val seen: Map<String, Long>,
    private val favourites: Set<String>,
    private val random: Random,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val photos = pool.filter { !it.isVideo }.sortedBy { it.takenAt }
    private val dates = pool.associate { it.key to it.date(zone) }

    /** Unseen beats seen, long ago beats recent, and new arrivals and favourites get a nudge. */
    private val scores: Map<String, Double> = pool.associate { m ->
        val last = seen[m.key]
        val freshness = if (last == null) 3.0 else ((today.toEpochDay() - last) / 45.0).coerceIn(0.0, 2.0)
        val ageDays = (today.atStartOfDay(zone).toInstant().toEpochMilli() - m.addedAt) / 86_400_000.0
        val arrival = if (last == null && ageDays < 10) 1.5 else 0.0
        val loved = if (m.key in favourites) 0.6 else 0.0
        m.key to random.nextDouble() + freshness + arrival + loved
    }

    private fun score(m: Media) = scores.getValue(m.key)
    private fun date(m: Media) = dates.getValue(m.key)

    fun feasible(): List<Edition> = Edition.entries.filter {
        when (it) {
            Edition.STORY -> pool.isNotEmpty()
            Edition.SCRAPBOOK -> pool.size >= 4
            Edition.THAT_DAY -> outings().isNotEmpty()
            Edition.THEN_NOW -> photos.size >= 2 && daysApart(photos.first(), photos.last()) >= 60
            Edition.GUESS -> photos.map { p -> YearMonth.from(date(p)) }.distinct().size >= 4
            Edition.SCRATCH -> photos.isNotEmpty()
            Edition.REEL -> pool.size >= 5
        }
    }

    /** [recent] is newest first. The last one used is never repeated if anything else is possible. */
    fun chooseEdition(recent: List<Edition>): Edition {
        val options = feasible().let { all -> if (all.size > 1) all - setOfNotNull(recent.firstOrNull()) else all }
        val rested = options.shuffled(random).sortedByDescending { recent.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }
        return rested.take((rested.size + 1) / 2).random(random)
    }

    fun issue(edition: Edition, turn: Int, special: SpecialDay? = null): Issue {
        val (headline, note, items) = if (special != null) {
            Triple(special.headline, special.note, acrossTime(14))
        } else when (edition) {
            Edition.STORY -> story()
            Edition.SCRAPBOOK -> Triple("Scrapbook", "Move the prints around. Tap one to open it.", best(pool, 6))
            Edition.THAT_DAY -> thatDay()
            Edition.THEN_NOW -> Triple("Then and now", "Drag the line across.", thenAndNow())
            Edition.GUESS -> Triple("Guess when", "Which month was this?", best(photos, 5).shuffled(random))
            Edition.SCRATCH -> Triple("Scratch card", "Rub the foil to see what's under it.", best(photos, 3))
            Edition.REEL -> reel()
        }
        return Issue(today.toEpochDay(), turn, edition, headline, note, items)
    }

    private fun story(): Triple<String, String, List<Media>> {
        fun around(day: LocalDate, days: Long) = pool.filter { abs(ChronoUnit.DAYS.between(day, date(it))) <= days }
        fun fresh(list: List<Media>) = list.count { m -> seen[m.key]?.let { today.toEpochDay() - it > 21 } ?: true } >= 3

        val years = (1L..40L).map { it to around(today.minusYears(it), 3) }.filter { fresh(it.second) }
        if (years.isNotEmpty()) {
            val (n, items) = years.random(random)
            return Triple("${Dates.count(n.toInt(), "year")} ago this week", "", best(items, 8).sortedBy { it.takenAt })
        }
        val months = (1L..11L).map { it to around(today.minusMonths(it), 3) }.filter { fresh(it.second) }
        if (months.isNotEmpty() && random.nextDouble() < 0.6) {
            val (n, items) = months.random(random)
            return Triple("${Dates.count(n.toInt(), "month")} ago", "", best(items, 8).sortedBy { it.takenAt })
        }
        return Triple("From all over", "", best(pool, 8).sortedBy { it.takenAt })
    }

    private fun thatDay(): Triple<String, String, List<Media>> {
        val outing = outings().maxBy { o -> o.sumOf(::score) / o.size + random.nextDouble() * 0.5 }
            .sortedByDescending(::score).take(40).sortedBy { it.takenAt }
        val first = date(outing.first())
        val clips = outing.count { it.isVideo }
        val stills = outing.size - clips
        val note = listOfNotNull(
            Dates.count(stills, "photo").takeIf { stills > 0 },
            Dates.count(clips, "video").takeIf { clips > 0 },
        ).joinToString(" and ")
        return Triple(Dates.long(first), "A ${Dates.weekday(first)}, in $note.", outing)
    }

    /** Runs of at least three pictures with no gap longer than eight hours. */
    private fun outings(): List<List<Media>> {
        val runs = mutableListOf<MutableList<Media>>()
        pool.sortedBy { it.takenAt }.forEach { m ->
            val run = runs.lastOrNull()
            if (run != null && m.takenAt - run.last().takenAt < 8 * 3_600_000L) run += m else runs += mutableListOf(m)
        }
        return runs.filter { it.size >= 3 }
    }

    private fun thenAndNow(): List<Media> {
        val used = mutableSetOf<String>()
        val pairs = mutableListOf<Media>()
        repeat(3) {
            val then = photos.filter { it.key !in used && daysApart(it, photos.last()) >= 60 }
                .maxByOrNull { score(it) - photos.indexOf(it) * 2.0 / photos.size } ?: return@repeat
            val now = photos.filter { it.key !in used && it.key != then.key && it.takenAt > then.takenAt && daysApart(then, it) >= 60 }
                .maxByOrNull { score(it) + (if ((it.aspect < 1) == (then.aspect < 1)) 1.0 else 0.0) + photos.indexOf(it) * 2.0 / photos.size }
                ?: return@repeat
            used += then.key
            used += now.key
            pairs += then
            pairs += now
        }
        return pairs
    }

    private fun reel(): Triple<String, String, List<Media>> {
        val clips = best(pool.filter { it.isVideo }, 5)
        val stills = best(photos, 14 - clips.size)
        return Triple("The reel", "", (clips + stills).shuffled(random))
    }

    /** One pick from each stretch of the whole history, oldest first. */
    private fun acrossTime(n: Int): List<Media> {
        val sorted = pool.sortedBy { it.takenAt }
        if (sorted.size <= n) return sorted
        return (0 until n).map { i -> sorted.subList(i * sorted.size / n, (i + 1) * sorted.size / n).maxBy(::score) }
    }

    fun widgetSet(n: Int): List<Media> = best(photos, n).shuffled(random)

    /** Highest scores, skipping near-identical burst shots while there is anything else to choose. */
    private fun best(from: List<Media>, n: Int): List<Media> {
        val ranked = from.sortedByDescending(::score)
        val chosen = mutableListOf<Media>()
        for (m in ranked) {
            if (chosen.size == n) break
            if (chosen.none { abs(it.takenAt - m.takenAt) < 90_000 }) chosen += m
        }
        for (m in ranked) {
            if (chosen.size == n) break
            if (m !in chosen) chosen += m
        }
        return chosen
    }

    private fun daysApart(a: Media, b: Media) = abs(ChronoUnit.DAYS.between(date(a), date(b)))

    companion object {
        fun special(today: LocalDate, name: String, birthday: LocalDate?, together: LocalDate?): SpecialDay? {
            if (birthday != null && birthday.monthValue == today.monthValue && birthday.dayOfMonth == today.dayOfMonth) {
                return SpecialDay("Happy birthday${if (name.isBlank()) "" else ", $name"}", "It's her day.")
            }
            if (together != null && Dates.isAnniversary(together, today)) {
                return SpecialDay("${Dates.count(today.year - together.year, "year")} together", "Since ${Dates.long(together)}.")
            }
            return null
        }

        /** The right month plus up to three wrong ones, in date order. */
        fun monthOptions(answer: YearMonth, all: List<YearMonth>, random: Random): List<YearMonth> =
            ((all.distinct() - answer).shuffled(random).take(3) + answer).sorted()
    }
}
