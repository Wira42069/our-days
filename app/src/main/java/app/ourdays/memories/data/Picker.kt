package app.ourdays.memories.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.random.Random

enum class Edition(val title: String, val tagline: String) {
    STORY("Story", "Full-screen cards with gentle motion"),
    SCRAPBOOK("Scrapbook", "Loose Polaroids you can toss & arrange"),
    THAT_DAY("That day", "One outing retold from first shot to last"),
    THEN_NOW("Then & now", "Slide across time between two moments"),
    GUESS("Guess when", "Remember which month it happened"),
    SCRATCH("Scratch card", "Rub off metallic foil to uncover a memory"),
    REEL("Montage", "Choreographed clips and photos on beat"),
    DARKROOM("Darkroom", "Shake the phone to develop a Polaroid"),
    POSTCARD("Postcard", "Flip in 3D to read & write secret notes"),
    COLOR_MATCH("Color twins", "Memories across time sharing one aura"),
    BRACKET("Keep one", "Head-to-head knockout for today's winner"),
    BOOTH("Photo booth", "4-cut strip with 3D tilt shimmer & share"),
    CONSTELLATION("Constellation", "3D star map with a comet story fly-through"),
    TIME_MACHINE("Time machine", "Spin the tactile chronometer through eras"),
    SPOTLIGHT("Spotlight", "Guide a warm lantern through fireflies"),
}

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

enum class FeedFilter(val label: String) {
    FOR_YOU("For You"),
    LOVED("Loved"),
    CLIPS("Clips"),
    NOTED("Noted"),
}

/** One vertical snap-page inside the TikTok-style Feed. */
sealed interface FeedEntry {
    val id: String
    val dyeMedia: Media

    data class Memory(override val id: String, val media: Media, val outingCount: Int) : FeedEntry {
        override val dyeMedia: Media get() = media
    }

    data class ColorTwin(override val id: String, val mood: ColorMood, val first: Media, val second: Media) : FeedEntry {
        override val dyeMedia: Media get() = first
    }

    data class ThenNowMini(override val id: String, val then: Media, val now: Media) : FeedEntry {
        override val dyeMedia: Media get() = now
    }

    data class ResurfacedNote(override val id: String, val media: Media, val note: String) : FeedEntry {
        override val dyeMedia: Media get() = media
    }

    data class FlashbackDuel(override val id: String, val first: Media, val second: Media) : FeedEntry {
        override val dyeMedia: Media get() = first
    }

    data class EraCollage(override val id: String, val dateLabel: String, val items: List<Media>) : FeedEntry {
        override val dyeMedia: Media get() = items.first()
    }
}

/** Chooses what to show. Free of Android code so it can be tested on its own. */
class Picker(
    private val today: LocalDate,
    private val pool: List<Media>,
    private val seen: Map<String, Long>,
    private val favourites: Set<String>,
    private val random: Random,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val notes: Map<String, String> = emptyMap(),
    private val hues: Map<String, HueInfo> = emptyMap(),
) {
    private val photos = pool.filter { !it.isVideo }.sortedBy { it.takenAt }
    private val dates = pool.associate { it.key to it.date(zone) }
    private val moods: Map<ColorMood, List<Media>> by lazy {
        photos.mapNotNull { p -> hues[p.key]?.let { ColorMood.classify(it) to p } }
            .groupBy({ it.first }, { it.second })
    }

    /** Unseen beats seen, long ago beats recent, and new arrivals, favourites and noted memories get a nudge. */
    private val scores: Map<String, Double> = pool.associate { m ->
        val last = seen[m.key]
        val freshness = if (last == null) 3.0 else ((today.toEpochDay() - last) / 45.0).coerceIn(0.0, 2.0)
        val ageDays = (today.atStartOfDay(zone).toInstant().toEpochMilli() - m.addedAt) / 86_400_000.0
        val arrival = if (last == null && ageDays < 10) 1.5 else 0.0
        val loved = if (m.key in favourites) 0.6 else 0.0
        val noted = if (m.key in notes) 0.4 else 0.0
        m.key to random.nextDouble() + freshness + arrival + loved + noted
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
            Edition.DARKROOM -> photos.isNotEmpty()
            Edition.POSTCARD -> photos.isNotEmpty()
            Edition.COLOR_MATCH -> moods.values.any { list -> list.size >= 3 }
            Edition.BRACKET -> photos.size >= 4
            Edition.BOOTH -> photos.size >= 4
            Edition.CONSTELLATION -> pool.size >= 6
            Edition.TIME_MACHINE -> pool.map { m -> YearMonth.from(date(m)) }.distinct().size >= 3
            Edition.SPOTLIGHT -> photos.isNotEmpty()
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
            Edition.DARKROOM -> Triple("Darkroom", "Shake the phone—or fan the print—to develop it.", best(photos, 3))
            Edition.POSTCARD -> postcard()
            Edition.COLOR_MATCH -> colorMatch()
            Edition.BRACKET -> bracket()
            Edition.BOOTH -> Triple("Photo booth", "Tilt to catch the shimmer. Share the strip.", booth())
            Edition.CONSTELLATION -> Triple("Constellation", "Tap any star, or send a comet along your story.", acrossTime(16))
            Edition.TIME_MACHINE -> Triple("Time machine", "Spin the dial to jump across your months.", timeMachine())
            Edition.SPOTLIGHT -> Triple("Spotlight", "Move the lantern to wake all three sparks.", best(photos, 3))
        }
        return Issue(today.toEpochDay(), turn, edition, headline, note, items)
    }

    /** Builds a full-day issue around a specific [anchor] memory (used by "That Day" jumps). */
    fun outingFor(anchor: Media): List<Media> {
        val sorted = pool.sortedBy { it.takenAt }
        val idx = sorted.indexOfFirst { it.key == anchor.key }
        if (idx < 0) return listOf(anchor)
        var start = idx
        while (start > 0 && sorted[start].takenAt - sorted[start - 1].takenAt < 8 * 3_600_000L) start--
        var end = idx
        while (end < sorted.lastIndex && sorted[end + 1].takenAt - sorted[end].takenAt < 8 * 3_600_000L) end++
        return sorted.subList(start, end + 1)
    }

    /** Builds a batch of vertical TikTok-style feed entries, weaving novel interludes into FOR_YOU. */
    fun feedEntries(filter: FeedFilter, batch: Int, count: Int = 24, excludeKeys: Set<String> = emptySet()): List<FeedEntry> {
        val filtered = when (filter) {
            FeedFilter.FOR_YOU -> pool
            FeedFilter.LOVED -> pool.filter { it.key in favourites }
            FeedFilter.CLIPS -> pool.filter { it.isVideo }
            FeedFilter.NOTED -> pool.filter { it.key in notes }
        }
        if (filtered.isEmpty()) return emptyList()

        val outingSizes = buildMap<String, Int> {
            outings().forEach { run -> run.forEach { put(it.key, run.size) } }
        }
        val freshFirst = filtered.filter { it.key !in excludeKeys }.ifEmpty { filtered }
        val ranked = freshFirst.map { it to (score(it) + random.nextDouble() * 1.4) }
            .sortedByDescending { it.second }
            .map { it.first }
        val memories = ranked.take(count).ifEmpty { filtered.shuffled(random).take(count) }

        val out = mutableListOf<FeedEntry>()
        var interludeCursor = batch * 3
        memories.forEachIndexed { idx, m ->
            out += FeedEntry.Memory("m-$batch-$idx-${m.key}", m, outingSizes[m.key] ?: 1)
            if (filter == FeedFilter.FOR_YOU && (idx + 1) % 5 == 0 && idx < memories.lastIndex) {
                nextInterlude(batch, interludeCursor++, m.key)?.let { out += it }
            }
        }
        return out
    }

    private fun nextInterlude(batch: Int, slot: Int, avoidKey: String): FeedEntry? {
        val candidates = listOf(0, 1, 2, 3, 4).let { order ->
            val shift = slot % order.size
            order.drop(shift) + order.take(shift)
        }
        for (kind in candidates) {
            val built: FeedEntry? = when (kind) {
                0 -> buildColorTwinInterlude(batch, slot, avoidKey)
                1 -> buildThenNowInterlude(batch, slot, avoidKey)
                2 -> buildResurfacedNoteInterlude(batch, slot, avoidKey)
                3 -> buildFlashbackDuelInterlude(batch, slot, avoidKey)
                else -> buildEraCollageInterlude(batch, slot, avoidKey)
            }
            if (built != null) return built
        }
        return null
    }

    private fun buildColorTwinInterlude(batch: Int, slot: Int, avoidKey: String): FeedEntry.ColorTwin? {
        val eligible = moods.entries.filter { it.value.size >= 2 }.shuffled(random)
        for ((mood, list) in eligible) {
            val sorted = list.filter { it.key != avoidKey }.sortedBy { it.takenAt }
            if (sorted.size < 2) continue
            val a = sorted.take((sorted.size + 1) / 2).random(random)
            val b = sorted.drop(sorted.size / 2).filter { it.key != a.key }.maxByOrNull { daysApart(a, it) } ?: continue
            return FeedEntry.ColorTwin("ct-$batch-$slot-${a.key}", mood, a, b)
        }
        return null
    }

    private fun buildThenNowInterlude(batch: Int, slot: Int, avoidKey: String): FeedEntry.ThenNowMini? {
        val pair = thenAndNow().chunked(2).firstOrNull { it.size == 2 && it[0].key != avoidKey && it[1].key != avoidKey }
            ?: return null
        return FeedEntry.ThenNowMini("tn-$batch-$slot-${pair[0].key}", pair[0], pair[1])
    }

    private fun buildResurfacedNoteInterlude(batch: Int, slot: Int, avoidKey: String): FeedEntry.ResurfacedNote? {
        val noted = pool.filter { it.key in notes && it.key != avoidKey }
        val chosen = noted.randomOrNull(random) ?: return null
        val text = notes[chosen.key] ?: return null
        return FeedEntry.ResurfacedNote("rn-$batch-$slot-${chosen.key}", chosen, text)
    }

    private fun buildFlashbackDuelInterlude(batch: Int, slot: Int, avoidKey: String): FeedEntry.FlashbackDuel? {
        val usable = photos.filter { it.key != avoidKey }
        if (usable.size < 2) return null
        val a = usable.random(random)
        val b = usable.filter { it.key != a.key && daysApart(a, it) >= 21 }.randomOrNull(random) ?: return null
        val ordered = if (random.nextBoolean()) a to b else b to a
        return FeedEntry.FlashbackDuel("fd-$batch-$slot-${a.key}-${b.key}", ordered.first, ordered.second)
    }

    private fun buildEraCollageInterlude(batch: Int, slot: Int, avoidKey: String): FeedEntry.EraCollage? {
        val outing = outings().filter { run -> run.size >= 3 && run.none { it.key == avoidKey } }.randomOrNull(random)
            ?: return null
        val picks = best(outing, 3).sortedBy { it.takenAt }
        return FeedEntry.EraCollage("ec-$batch-$slot-${picks.first().key}", Dates.long(date(picks.first())), picks)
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
        return thatDayIssue(outing)
    }

    fun thatDayIssue(outing: List<Media>): Triple<String, String, List<Media>> {
        val ordered = outing.sortedBy { it.takenAt }
        val first = ordered.first().date(zone)
        val clips = ordered.count { it.isVideo }
        val stills = ordered.size - clips
        val note = listOfNotNull(
            Dates.count(stills, "photo").takeIf { stills > 0 },
            Dates.count(clips, "video").takeIf { clips > 0 },
        ).joinToString(" and ")
        return Triple(Dates.long(first), "A ${Dates.weekday(first)}, in $note.", ordered)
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

    private fun postcard(): Triple<String, String, List<Media>> {
        val noted = photos.filter { it.key in notes }.sortedByDescending(::score).take(2)
        val rest = best(photos.filter { m -> noted.none { it.key == m.key } }, 5 - noted.size)
        val picks = (noted + rest).take(5)
        val subtitle = if (noted.isNotEmpty()) "Tap to flip. A note you left is waiting on the back."
        else "Tap to flip the card and leave a handwritten note."
        return Triple("Postcard", subtitle, picks)
    }

    private fun colorMatch(): Triple<String, String, List<Media>> {
        val eligible = moods.entries.filter { it.value.size >= 3 }
        if (eligible.isEmpty()) return Triple("Color twins", "Connected by palette.", best(photos, 6))
        val (mood, items) = eligible.maxBy { (_, list) ->
            list.sumOf(::score) / list.size + (list.size.coerceAtMost(12) * 0.15) + random.nextDouble() * 0.8
        }
        val picks = best(items, 6).sortedBy { it.takenAt }
        val span = if (picks.size >= 2) Dates.span(date(picks.first()), date(picks.last())) else ""
        val note = if (span.isNotEmpty()) "Connected by color across $span." else "Different moments, one shared hue."
        return Triple(mood.label, note, picks)
    }

    private fun bracket(): Triple<String, String, List<Media>> {
        val size = if (photos.size >= 8) 8 else 4
        val picks = best(photos, size).shuffled(random)
        return Triple("Keep one", "Tap the moment that hits harder today.", picks)
    }

    private fun booth(): List<Media> {
        val portraits = photos.filter { it.aspect <= 1.05f }
        val source = if (portraits.size >= 4) portraits else photos
        return best(source, 4).sortedBy { it.takenAt }
    }

    /** Picks up to 3 memories per distinct month (newest-weighted up to 24 months) for the Time Machine dial. */
    private fun timeMachine(): List<Media> {
        val byMonth = pool.groupBy { YearMonth.from(date(it)) }
            .entries.sortedBy { it.key }
        val pickedMonths = if (byMonth.size <= 18) byMonth else {
            (0 until 18).map { i -> byMonth[i * byMonth.size / 18] }
        }
        return pickedMonths.flatMap { (_, list) -> best(list, 3).sortedBy { it.takenAt } }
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
            if (together != null) {
                Dates.milestoneDays(together, today)?.let { days ->
                    return SpecialDay("%,d days together".format(java.util.Locale.ENGLISH, days), "Since ${Dates.long(together)}.")
                }
                Dates.monthlyAnniversary(together, today)?.let { months ->
                    return SpecialDay("${Dates.count(months, "month")} together", "Since ${Dates.long(together)}.")
                }
            }
            return null
        }

        /** The right month plus up to three wrong ones, in date order. */
        fun monthOptions(answer: YearMonth, all: List<YearMonth>, random: Random): List<YearMonth> =
            ((all.distinct() - answer).shuffled(random).take(3) + answer).sorted()
    }
}
