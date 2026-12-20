package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** The short line in place of a passage left out today, and why it is left out. */
class SkippedTest {
    /** The Hebrew date in the first year from 5787 on in which it is not on Shabbat (nor, for Mincha, on Friday). */
    private fun day(month: Int, dayOfMonth: Int, mincha: Boolean = false): LocalDate = (5787..5800)
        .map { year -> hebrew(year, if (month == JewishDate.ADAR && JewishDate(year, JewishDate.TISHREI, 1).isJewishLeapYear) JewishDate.ADAR_II else month, dayOfMonth) }
        .first { it.dayOfWeek != DayOfWeek.SATURDAY && !(mincha && it.dayOfWeek == DayOfWeek.FRIDAY) }

    private fun reason(date: LocalDate, service: Service = Service.SHACHARIT, inIsrael: Boolean = true) =
        DayRules(date, service, inIsrael).skipReason

    private fun skipped(c: PrayerContent) = c.rows.filterIsInstance<Row.Skipped>().map { it.text }

    @Test
    fun reasons() {
        assertEquals("ראש חודש", reason(day(JewishDate.SHEVAT, 1)))
        assertEquals("חנוכה", reason(day(JewishDate.KISLEV, 27)))
        assertEquals("ראש חודש וחנוכה", reason(day(JewishDate.TEVES, 1)))
        assertEquals("ט״ו בשבט", reason(day(JewishDate.SHEVAT, 15)))
        assertEquals("פורים", reason(day(JewishDate.ADAR, 14)))
        assertEquals("שושן פורים", reason(day(JewishDate.ADAR, 15)))
        assertEquals("חודש ניסן", reason(day(JewishDate.NISSAN, 8)))
        assertEquals("ערב פסח", reason(day(JewishDate.NISSAN, 14)))
        assertEquals("חול המועד פסח", reason(day(JewishDate.NISSAN, 17)))
        assertEquals("פסח שני", reason(day(JewishDate.IYAR, 14)))
        assertEquals("ל״ג בעומר", reason(day(JewishDate.IYAR, 18)))
        assertEquals("מראש חודש סיוון עד י״ב בו", reason(day(JewishDate.SIVAN, 10)))
        assertEquals("מראש חודש סיוון עד י״ג בו", reason(day(JewishDate.SIVAN, 13), inIsrael = false))
        assertEquals("תשעה באב", reason(day(JewishDate.AV, 9)))
        assertEquals("ט״ו באב", reason(day(JewishDate.AV, 15)))
        assertEquals("ערב יום כיפור", reason(day(JewishDate.TISHREI, 9)))
        assertEquals("בין יום כיפור לסוכות", reason(day(JewishDate.TISHREI, 12)))
        assertEquals("חול המועד סוכות", reason(day(JewishDate.TISHREI, 17)))
        assertEquals("אסרו חג", reason(day(JewishDate.TISHREI, 23)))
    }

    @Test
    fun minchaReasons() {
        val friday = next(hebrew(5787, JewishDate.CHESHVAN, 10), DayOfWeek.FRIDAY)
        assertEquals("ערב שבת", reason(friday, Service.MINCHA))
        assertEquals("ערב ראש חודש", reason(day(JewishDate.TEVES, 29, mincha = true), Service.MINCHA))
        assertEquals("ערב חנוכה", reason(day(JewishDate.KISLEV, 24, mincha = true), Service.MINCHA))
        assertEquals("ערב פורים", reason(day(JewishDate.ADAR, 13, mincha = true), Service.MINCHA))
        assertEquals("ערב ל״ג בעומר", reason(day(JewishDate.IYAR, 17, mincha = true), Service.MINCHA))
        assertEquals("ערב ראש השנה", reason(day(JewishDate.ELUL, 29, mincha = true), Service.MINCHA))
        assertEquals("ראש חודש", reason(day(JewishDate.SHEVAT, 1, mincha = true), Service.MINCHA))
    }

    /** Every weekday without Tachanun over a few years has a reason of its own, in Israel and outside it. */
    @Test
    fun everyDayWithoutTachanunHasItsReason() {
        for (inIsrael in listOf(true, false)) {
            generateSequence(LocalDate.of(2026, 9, 1)) { it.plusDays(1) }.take(365 * 4)
                .filter { it.dayOfWeek != DayOfWeek.SATURDAY }
                .forEach { date ->
                    for (service in listOf(Service.SHACHARIT, Service.MINCHA)) {
                        val rules = DayRules(date, service, inIsrael)
                        if ("TACHANUN" !in rules.flags) assertNotEquals("$date $service $inIsrael", "יום שאין אומרים בו תחנון", rules.skipReason)
                    }
                }
        }
    }

    @Test
    fun homeScreenSaysWhy() {
        assertTrue("אין אומרים תחנון: ראש חודש" in DayRules(day(JewishDate.SHEVAT, 1), Service.SHACHARIT).notes())
    }

    @Test
    fun roshChodeshShacharit() {
        val rc = day(JewishDate.SHEVAT, 1)
        for (nusach in Nusach.entries) {
            val lines = skipped(content(Service.SHACHARIT, rc, nusach = nusach))
            assertEquals("$nusach $lines", 1, lines.count { it == "היום לא אומרים תחנון – ראש חודש" })
            assertTrue("$nusach $lines", "היום לא אומרים \"למנצח\" – ראש חודש" in lines)
            assertTrue("$nusach $lines", lines.none { "מזמור לתודה" in it })
        }
        assertTrue("היום לא אומרים \"תפילה לדוד\" – ראש חודש" in skipped(content(Service.SHACHARIT, rc, nusach = Nusach.MIZRACH)))
        assertTrue("היום לא אומרים \"רבונו של עולם\" – ראש חודש" in skipped(content(Service.SHACHARIT, rc)))
        assertTrue("היום לא אומרים תחנון – ראש חודש" in skipped(content(Service.MINCHA, rc)))
    }

    @Test
    fun cholHamoedPesach() {
        val lines = skipped(content(Service.SHACHARIT, day(JewishDate.NISSAN, 17)))
        assertTrue(lines.toString(), "היום לא אומרים \"מזמור לתודה\" – חול המועד פסח" in lines)
    }

    @Test
    fun noLineOnAnOrdinaryDayOrWhenEverythingIsShown() {
        val tuesday = next(hebrew(5787, JewishDate.CHESHVAN, 15), DayOfWeek.TUESDAY)
        for (nusach in Nusach.entries) for (service in listOf(Service.SHACHARIT, Service.MINCHA, Service.ARVIT)) {
            assertEquals("$nusach $service", emptyList<String>(), skipped(content(service, tuesday, nusach = nusach)))
        }
        assertEquals(emptyList<String>(), skipped(content(Service.SHACHARIT, day(JewishDate.SHEVAT, 1), auto = false)))
        assertEquals(emptyList<String>(), skipped(content(Service.BIRKAT_HAMAZON, day(JewishDate.SHEVAT, 1))))
    }

    /** Over a year in every nusach: each line names a known prayer, and rows keep distinct keys. */
    @Test
    fun everyLineNamesItsPrayer() {
        val known = setOf("תחנון", "\"למנצח\"", "\"מזמור לתודה\"", "\"אל ארך אפיים\"", "\"יהי רצון\"", "\"אחינו כל בית ישראל\"", "\"רבונו של עולם\"", "\"תפילה לדוד\"")
        for (nusach in Nusach.entries) {
            generateSequence(LocalDate.of(2026, 9, 1)) { it.plusDays(1) }.take(365).filter { it.dayOfWeek != DayOfWeek.SATURDAY }.forEach { date ->
                for (service in listOf(Service.SHACHARIT, Service.MINCHA)) for (alone in listOf(false, true)) {
                    val c = content(service, date, nusach = nusach, alone = alone, notes = true)
                    assertEquals("$nusach $date", c.rows.size, c.rows.map { it.ordinal }.toSet().size)
                    skipped(c).forEach { line ->
                        val name = line.removePrefix("היום לא אומרים ").substringBefore(" – ")
                        assertTrue("$nusach $date $line", name in known)
                    }
                }
            }
        }
    }
}
