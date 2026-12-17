package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class DayRulesTest {
    private val start = LocalDate.of(2026, 9, 1)

    /** The first weekday from September 2026 whose Hebrew calendar matches [test]. */
    private fun firstDay(test: (JewishCalendar) -> Boolean): LocalDate =
        generateSequence(start) { it.plusDays(1) }.take(800)
            .first { it.dayOfWeek != DayOfWeek.SATURDAY && test(JewishCalendar(it).apply { setInIsrael(true) }) }

    private fun flags(date: LocalDate, service: Service = Service.SHACHARIT, inIsrael: Boolean = true, jerusalem: Boolean = false) =
        DayRules(date, service, inIsrael, jerusalem).flags

    @Test
    fun ordinaryTuesday() {
        val day = firstDay { it.dayOfWeek == 3 && !it.isRoshChodesh && !it.isChanukah && !it.isTaanis && !it.isAseresYemeiTeshuva && it.jewishMonth == JewishDate.CHESHVAN }
        val f = flags(day)
        assertTrue("TACHANUN" in f)
        assertTrue("LAMNATZEACH" in f)
        assertTrue("DOW3" in f)
        listOf("RC", "YAALEH", "HALLEL", "MUSSAF", "TORAH", "MON_THU", "AVINU_MALKEINU", "ALHANISSIM").forEach { assertFalse(it, it in f) }
    }

    @Test
    fun mondayHasTorahReading() {
        val day = firstDay { it.dayOfWeek == 2 && !it.isRoshChodesh && it.jewishMonth == JewishDate.CHESHVAN && it.jewishDayOfMonth > 2 }
        val f = flags(day)
        assertTrue("MON_THU" in f)
        assertTrue("TORAH" in f)
        assertFalse("TORAH" in flags(day, Service.MINCHA))
    }

    @Test
    fun roshChodeshDuringChanukah() {
        val day = firstDay { it.isRoshChodesh && it.isChanukah }
        val f = flags(day)
        listOf("RC", "YAALEH", "CHANUKAH", "ALHANISSIM", "HALLEL", "HALLEL_SHALEM", "MUSSAF", "TORAH").forEach { assertTrue(it, it in f) }
        assertFalse("TACHANUN" in f)
        assertFalse("LAMNATZEACH" in f)
    }

    @Test
    fun ordinaryRoshChodeshHasHalfHallel() {
        val day = firstDay { it.isRoshChodesh && it.jewishMonth == JewishDate.SHEVAT }
        val f = flags(day)
        assertTrue("HALLEL" in f)
        assertFalse("HALLEL_SHALEM" in f)
        assertTrue("MUSSAF" in f)
        assertFalse("MUSSAF" in flags(day, Service.MINCHA))
        assertFalse("HALLEL" in flags(day, Service.MINCHA))
    }

    @Test
    fun tenDaysOfRepentance() {
        val day = firstDay { it.isAseresYemeiTeshuva && !it.isYomTov && !it.isTaanis && it.jewishDayOfMonth in 4..8 && it.dayOfWeek != 6 }
        val f = flags(day)
        assertTrue("AYT" in f)
        assertTrue("AVINU_MALKEINU" in f)
        assertFalse("AVINU_MALKEINU" in flags(day, Service.ARVIT))
    }

    @Test
    fun tenthOfTevet() {
        val day = firstDay { it.jewishMonth == JewishDate.TEVES && it.jewishDayOfMonth == 10 }
        val f = flags(day)
        listOf("FAST", "TORAH", "AVINU_MALKEINU", "TACHANUN").forEach { assertTrue(it, it in f) }
        assertTrue("FAST" in flags(day, Service.MINCHA))
    }

    @Test
    fun tishaBav() {
        val day = firstDay { it.isTishaBav }
        val f = flags(day)
        assertTrue("TISHA_BAV" in f)
        assertTrue("FAST" in f)
        assertFalse("TACHANUN" in f)
        assertFalse("AVINU_MALKEINU" in f)
        assertFalse("LAMNATZEACH" in f)
    }

    @Test
    fun rainPrayerStartsOnTheSeventhOfCheshvanInIsrael() {
        val seventh = hebrew(5787, JewishDate.CHESHVAN, 7)
        assertTrue("TAL_UMATAR" in flags(seventh, Service.ARVIT))
        assertFalse("TAL_UMATAR" in flags(seventh.minusDays(1), Service.ARVIT))
        assertTrue("BERACHA" in flags(seventh.minusDays(1)))
        // Outside Israel it starts in December.
        assertFalse("TAL_UMATAR" in flags(seventh, Service.ARVIT, inIsrael = false))
    }

    @Test
    fun seasons() {
        assertTrue("MASHIV" in flags(hebrew(5787, JewishDate.KISLEV, 20)))
        assertFalse("MORID_TAL" in flags(hebrew(5787, JewishDate.KISLEV, 20)))
        assertTrue("MORID_TAL" in flags(hebrew(5787, JewishDate.TAMMUZ, 5)))
        assertFalse("MASHIV" in flags(hebrew(5787, JewishDate.TAMMUZ, 5)))
    }

    @Test
    fun purimIsOneDayLaterInJerusalem() {
        // 5787 is a leap year, so Purim is in Adar II.
        val fourteenth = hebrew(5787, JewishDate.ADAR_II, 14)
        val fifteenth = hebrew(5787, JewishDate.ADAR_II, 15)
        assertTrue("PURIM" in flags(fourteenth))
        assertFalse("PURIM" in flags(fifteenth))
        assertTrue("PURIM" in flags(fifteenth, jerusalem = true))
        assertFalse("PURIM" in flags(fourteenth, jerusalem = true))
        // No Lamnatzeach on either day, in either place.
        assertFalse("LAMNATZEACH" in flags(fifteenth))
    }

    @Test
    fun omerAndSaturdayNight() {
        val sixteenthOfNissan = hebrew(5787, JewishDate.NISSAN, 16)
        val f = flags(sixteenthOfNissan, Service.ARVIT)
        assertTrue("OMER" in f && "OMER1" in f)
        assertTrue("OMER33" in flags(hebrew(5787, JewishDate.IYAR, 18), Service.ARVIT))
        assertFalse("OMER" in flags(sixteenthOfNissan, Service.SHACHARIT))

        val sunday = next(LocalDate.of(2027, 1, 1), DayOfWeek.SUNDAY)
        assertTrue("MOTZASH" in flags(sunday, Service.ARVIT))
        assertTrue("HAVDALAH" in flags(sunday, Service.ARVIT))
        assertFalse("MOTZASH" in flags(sunday.plusDays(1), Service.ARVIT))
    }

    @Test
    fun songOfTheDayAndElul() {
        val wednesday = next(LocalDate.of(2027, 1, 1), DayOfWeek.WEDNESDAY)
        assertTrue("DOW4" in flags(wednesday))
        assertTrue("ELUL" in flags(firstDay { it.jewishMonth == JewishDate.ELUL }))
        assertFalse("ELUL" in flags(hebrew(5787, JewishDate.KISLEV, 20)))
    }

    @Test
    fun shabbatIsNotAWeekday() {
        val saturday = next(LocalDate.of(2027, 1, 1), DayOfWeek.SATURDAY)
        assertTrue(DayRules(saturday, Service.SHACHARIT).isShabbatOrYomTov)
        // Friday night's Arvit is already Shabbat.
        val fridayNight = DayRules.prayerDate(Service.ARVIT, saturday.minusDays(1), LocalTime.of(20, 0))
        assertTrue(DayRules(fridayNight, Service.ARVIT).isShabbatOrYomTov)
    }

    @Test
    fun arvitBelongsToTheNextHebrewDay() {
        val today = LocalDate.of(2027, 1, 12)
        assertEquals(today.plusDays(1), DayRules.prayerDate(Service.ARVIT, today, LocalTime.of(19, 30)))
        assertEquals(today, DayRules.prayerDate(Service.ARVIT, today, LocalTime.of(0, 30)))
        assertEquals(today, DayRules.prayerDate(Service.MINCHA, today, LocalTime.of(16, 0)))
        assertEquals(today, DayRules.prayerDate(Service.SHACHARIT, today, LocalTime.of(7, 0)))
    }

    @Test
    fun conditions() {
        val rules = DayRules(hebrew(5787, JewishDate.KISLEV, 20), Service.SHACHARIT)
        assertTrue(rules.isOn(null))
        assertTrue(rules.isOn("MASHIV"))
        assertFalse(rules.isOn("!MASHIV"))
        assertFalse(rules.isOn("MASHIV&RC"))
        assertEquals("חורף", rules.label("MASHIV"))
        assertEquals(null, rules.label("!AYT"))
        assertEquals("יום רביעי", rules.label("DOW4"))
    }

    @Test
    fun theHebrewDateChangesAtSunset() {
        val zone = java.time.ZoneId.of("Asia/Jerusalem")
        val sunset = java.time.ZonedDateTime.of(2026, 12, 8, 16, 34, 0, 0, zone)
        val before = sunset.minusMinutes(1)
        val after = sunset.plusMinutes(1)
        assertEquals(LocalDate.of(2026, 12, 8), DayRules.hebrewDay(before, sunset))
        assertEquals(LocalDate.of(2026, 12, 9), DayRules.hebrewDay(after, sunset))
        assertEquals(LocalDate.of(2026, 12, 9), DayRules.hebrewDay(sunset, sunset))
        assertEquals("no sunset (polar day)", LocalDate.of(2026, 12, 8), DayRules.hebrewDay(after, null))
        assertTrue(DayRules.hebrewDateAt(before, sunset, true).startsWith("יום שלישי, כ"))
        val evening = DayRules.hebrewDateAt(after, sunset, true)
        assertTrue(evening, evening.startsWith("ליל רביעי, כ"))
        assertEquals(DayRules(LocalDate.of(2026, 12, 9), Service.SHACHARIT).hebrewDate().removePrefix("יום "), evening.removePrefix("ליל "))
    }
}
