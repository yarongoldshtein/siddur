package com.yarongoldshtein.siddur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Checked against the Hebcal calendar (hebcal.com) for the same places and days,
 * to within a minute. Hebcal uses slightly different coordinates for each city.
 */
class ZmanimTest {
    private val jerusalem = CITIES.first { it.name == "ירושלים" }
    private val telAviv = CITIES.first { it.name == "תל אביב" }

    private fun assertNear(expected: String, actual: ZonedDateTime?, what: String) {
        val e = LocalTime.parse(expected)
        val a = actual!!.toLocalTime()
        val diff = Duration.between(e, a).abs()
        assertTrue("$what: expected $expected, got $a", diff <= Duration.ofSeconds(90))
    }

    private fun check(place: Place, date: LocalDate, expected: Map<String, String>) {
        val z = DayZmanim(place, date)
        assertNear(expected.getValue("alos"), z.alos, "alos")
        assertNear(expected.getValue("misheyakir"), z.misheyakir, "misheyakir")
        assertNear(expected.getValue("sunrise"), z.sunrise, "sunrise")
        assertNear(expected.getValue("shmaGra"), z.shmaGra, "shma GRA")
        assertNear(expected.getValue("shmaMga"), z.shmaMga, "shma MGA")
        assertNear(expected.getValue("tefilaGra"), z.tefilaGra, "tefila GRA")
        assertNear(expected.getValue("chatzos"), z.chatzos, "chatzos")
        assertNear(expected.getValue("minchaGedola"), z.minchaGedola, "mincha gedola")
        assertNear(expected.getValue("minchaKetana"), z.minchaKetana, "mincha ketana")
        assertNear(expected.getValue("plag"), z.plag, "plag")
        assertNear(expected.getValue("sunset"), z.sunset, "sunset")
        assertNear(expected.getValue("tzeis"), z.tzeis, "tzeis")
    }

    @Test
    fun jerusalemWinter() = check(
        jerusalem, LocalDate.of(2026, 12, 7),
        mapOf(
            "alos" to "05:08", "misheyakir" to "05:31", "sunrise" to "06:26", "shmaGra" to "08:58", "shmaMga" to "08:19",
            "tefilaGra" to "09:49", "chatzos" to "11:30", "minchaGedola" to "11:56", "minchaKetana" to "14:28",
            "plag" to "15:32", "sunset" to "16:35", "tzeis" to "17:15",
        ),
    )

    @Test
    fun jerusalemSummer() = check(
        jerusalem, LocalDate.of(2027, 6, 21),
        mapOf(
            "alos" to "04:06", "misheyakir" to "04:34", "sunrise" to "05:34", "shmaGra" to "09:07", "shmaMga" to "08:24",
            "tefilaGra" to "10:19", "chatzos" to "12:41", "minchaGedola" to "13:16", "minchaKetana" to "16:50",
            "plag" to "18:19", "sunset" to "19:48", "tzeis" to "20:30",
        ),
    )

    @Test
    fun telAvivWinter() = check(
        telAviv, LocalDate.of(2026, 12, 7),
        mapOf(
            "alos" to "05:11", "misheyakir" to "05:34", "sunrise" to "06:28", "shmaGra" to "09:00", "shmaMga" to "08:21",
            "tefilaGra" to "09:51", "chatzos" to "11:32", "minchaGedola" to "11:58", "minchaKetana" to "14:30",
            "plag" to "15:33", "sunset" to "16:36", "tzeis" to "17:16",
        ),
    )

    @Test
    fun timesAreInOrder() {
        val times = DayZmanim(jerusalem, LocalDate.of(2027, 3, 1)).list.mapNotNull { it.time }
        assertEquals(14, times.size)
        // Shma by the MGA comes before the GRA, and so does tefila; otherwise the list runs in time order.
        val sorted = times.sorted()
        assertEquals(times.first(), sorted.first())
        assertEquals(times.last(), sorted.last())
    }

    @Test
    fun serviceByTimeOfDay() {
        val date = LocalDate.of(2026, 12, 7)
        val z = DayZmanim(jerusalem, date)
        fun at(h: Int, m: Int) = z.serviceAt(ZonedDateTime.of(date, LocalTime.of(h, m), jerusalem.zone))
        assertEquals(Service.ARVIT, at(4, 0))
        assertEquals(Service.SHACHARIT, at(7, 0))
        assertEquals(Service.MINCHA, at(13, 0))
        assertEquals(Service.ARVIT, at(18, 0))
    }

    @Test
    fun countdownText() {
        val now = ZonedDateTime.of(LocalDate.of(2026, 12, 7), LocalTime.of(8, 0), jerusalem.zone)
        assertEquals("בעוד 42 דקות", countdown(now, now.plusMinutes(41).plusSeconds(30)))
        assertEquals("בעוד 2:05 שעות", countdown(now, now.plusMinutes(124).plusSeconds(10)))
    }

    @Test
    fun jerusalemIsDetected() {
        assertTrue(jerusalem.isJerusalem)
        assertTrue(!telAviv.isJerusalem)
        assertEquals(31.78, roundCoordinate(31.7767), 0.0)
    }
}
