package app.ourdays.memories

import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Edition
import app.ourdays.memories.data.Media
import app.ourdays.memories.data.Picker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.random.Random

class PickerTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val today = LocalDate.of(2026, 12, 24)
    private fun ms(at: LocalDateTime) = at.atZone(zone).toInstant().toEpochMilli()

    private fun media(id: Int, at: LocalDateTime, video: Boolean = false) =
        Media(id.toLong(), "Her/$id", video, ms(at), ms(LocalDateTime.of(2026, 1, 1, 0, 0)), 3000, 4000, 0, 1)

    /** Four pictures on one afternoon every 11 days for two years. */
    private val pool = (0 until 66).flatMap { d ->
        val day = LocalDate.of(2024, 12, 20).plusDays(d * 11L)
        (0 until 4).map { i -> media(d * 4 + i, day.atTime(15, i * 10), video = i == 3) }
    }

    private fun picker(seed: Int, seen: Map<String, Long> = emptyMap(), from: List<Media> = pool, day: LocalDate = today) =
        Picker(day, from, seen, emptySet(), Random(seed), zone)

    @Test fun `every edition has something to show`() {
        assertEquals(Edition.entries.toList(), picker(1).feasible())
        Edition.entries.forEach { e -> repeat(30) { seed ->
            val items = picker(seed).issue(e, 0).items
            assertTrue("$e", items.isNotEmpty())
            assertEquals("$e repeats an item", items.size, items.distinct().size)
        } }
    }

    @Test fun `never the same edition twice running and all seven come up`() {
        var recent = emptyList<Edition>()
        val used = mutableSetOf<Edition>()
        repeat(200) { seed ->
            val next = picker(seed).chooseEdition(recent)
            assertNotEquals(recent.firstOrNull(), next)
            recent = listOf(next) + recent
            used += next
        }
        assertEquals(Edition.entries.toSet(), used)
    }

    @Test fun `unseen pictures come first`() {
        val seen = pool.drop(20).associate { it.key to today.toEpochDay() - 1 }
        val fresh = pool.take(20).map { it.key }.toSet()
        assertTrue(picker(3, seen).issue(Edition.SCRAPBOOK, 0).items.all { it.key in fresh })
    }

    @Test fun `one photo is enough`() {
        val one = listOf(media(1, today.minusDays(3).atTime(9, 0)))
        val p = picker(1, from = one)
        repeat(20) { assertEquals(1, p.issue(p.chooseEdition(emptyList()), 0).items.size) }
    }

    @Test fun `one video is enough`() {
        val one = listOf(media(1, today.minusDays(3).atTime(9, 0), video = true))
        assertEquals(listOf(Edition.STORY), picker(1, from = one).feasible())
    }

    @Test fun `then and now pairs run old to new and are far apart`() = repeat(40) { seed ->
        val items = picker(seed).issue(Edition.THEN_NOW, 0).items
        assertEquals(0, items.size % 2)
        items.chunked(2).forEach { (a, b) -> assertTrue(b.takenAt - a.takenAt >= 59 * 86_400_000L) }
    }

    @Test fun `story finds this week in an earlier year`() {
        assertEquals("2 years ago this week", picker(1, from = pool.filter { it.date(zone).year == 2024 }, day = LocalDate.of(2026, 12, 21)).issue(Edition.STORY, 0).headline)
    }

    @Test fun `special days`() {
        assertEquals("Happy birthday, Ana", Picker.special(today, "Ana", LocalDate.of(2001, 12, 24), null)?.headline)
        assertEquals("2 years together", Picker.special(today, "", null, LocalDate.of(2024, 12, 24))?.headline)
        assertNull(Picker.special(today, "", null, today))
        assertTrue(Dates.isAnniversary(LocalDate.of(2024, 2, 29), LocalDate.of(2025, 2, 28)))
    }

    @Test fun `month options hold the answer once`() {
        val all = (1..9).map { YearMonth.of(2025, it) }
        val options = Picker.monthOptions(all[3], all, Random(2))
        assertEquals(4, options.distinct().size)
        assertTrue(all[3] in options)
    }

    @Test fun `dates from file names`() {
        fun date(name: String, camera: Long = 0) =
            java.time.Instant.ofEpochMilli(Dates.takenAt(name, camera, ms(today.atStartOfDay()), 0, zone)).atZone(zone).toLocalDate()
        val march = LocalDate.of(2024, 3, 12)
        assertEquals(march, date("IMG-20240312-WA0001.jpg", camera = ms(today.atStartOfDay())))
        assertEquals(march, date("20240312_184205.jpg"))
        assertEquals(march, date("Screenshot_2024-03-12-18-42-05.png"))
        assertEquals(march, date("WhatsApp Image 2024-03-12 at 18.42.05.jpeg"))
        assertEquals(march, date("FB_IMG_${ms(march.atTime(9, 0))}.jpg"))
        assertEquals(today, date("DSC_99999999.jpg"))
        assertEquals(LocalDate.of(2023, 5, 1), date("20240312.jpg", camera = ms(LocalDateTime.of(2023, 5, 1, 9, 0))))
    }

    @Test fun `dates from inside the file are the last resort before file dates`() {
        val inside = Dates.fromExif("2024:03:12 18:42:05", zone)
        assertEquals(ms(LocalDateTime.of(2024, 3, 12, 18, 42, 5)), inside)
        assertEquals(0L, Dates.fromExif("0000:00:00 00:00:00", zone))
        assertEquals(0L, Dates.fromExif("    :  :     :  :  ", zone))
        assertEquals(0L, Dates.fromExif(null, zone))
        assertEquals(inside, Dates.takenAt("holiday.jpg", 0, ms(today.atStartOfDay()), 0, zone) { inside })
    }

    @Test fun `wording of time gaps`() {
        assertEquals("Yesterday", Dates.ago(today.minusDays(1), today))
        assertEquals("3 weeks ago", Dates.ago(today.minusDays(21), today))
        assertEquals("1 year and 4 months ago", Dates.ago(today.minusMonths(16), today))
        assertEquals("1 year ago", Dates.ago(today.minusYears(1), today))
        assertEquals("12 3 '24", Dates.stamp(LocalDate.of(2024, 3, 12)))
    }
}
