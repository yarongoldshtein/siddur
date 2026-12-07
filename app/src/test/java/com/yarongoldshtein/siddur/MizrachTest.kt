package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Nusach Edot HaMizrach. */
class MizrachTest {
    private fun em(service: Service, date: LocalDate, inIsrael: Boolean = true) =
        content(service, date, nusach = Nusach.MIZRACH, inIsrael = inIsrael)

    private val tuesday = next(hebrew(5787, JewishDate.CHESHVAN, 15), DayOfWeek.TUESDAY)
    private val monday = next(hebrew(5787, JewishDate.CHESHVAN, 15), DayOfWeek.MONDAY)

    private fun weekday(from: LocalDate, until: (LocalDate) -> Boolean = { true }) =
        generateSequence(from) { it.plusDays(1) }.first { it.dayOfWeek != DayOfWeek.SATURDAY && until(it) }

    @Test
    fun weekdayShacharit() {
        val c = em(Service.SHACHARIT, tuesday)
        assertTrue(c.has("פתח אליהו הנביא"))
        assertTrue(c.has("נקדישך ונעריצך"))
        assertTrue(c.has("משיב הרוח ומוריד הגשם"))
        assertFalse(c.has("מוריד הטל"))
        assertTrue(c.has("ברך עלינו"))
        assertFalse("the summer blessing", c.has("ברכנו יהוה אלהינו"))
        assertTrue(c.has("מלך אוהב צדקה ומשפט"))
        assertFalse(c.has("המלך המשפט"))
        assertFalse(c.has("זכרנו לחיים"))
        assertFalse(c.has("יעלה ויבא"))
        assertTrue("וידוי ותחנון" in c.titles())
        assertFalse("Monday and Thursday only", c.has("תמהנו מרעות"))
        assertFalse("ספר תורה" in c.titles())
        assertFalse("הלל" in c.titles())
        assertTrue(c.has("היום יום שלישי בשבת"))
        assertFalse(c.has("היום יום שני בשבת"))
        assertEquals(1, c.count("שלא עשני אשה"))
        assertFalse(c.has("שעשני כרצונו"))
        assertFalse("before Mussaf only", "חצי קדיש לפני מוסף" in c.titles())
    }

    @Test
    fun mondayHasTheLongTachanunAndTheReading() {
        val c = em(Service.SHACHARIT, monday)
        assertTrue(c.has("תמהנו מרעות"))
        assertTrue("ספר תורה" in c.titles())
        assertTrue(c.has("משה לפני בני ישראל"))
    }

    @Test
    fun tenDaysOfRepentance() {
        val day = weekday(hebrew(5787, JewishDate.TISHREI, 3)) { DayRules(it, Service.SHACHARIT).flags.contains("AYT") }
        val c = em(Service.SHACHARIT, day)
        assertTrue(c.has("זכרנו לחיים"))
        assertTrue(c.has("המלך הקדוש"))
        assertTrue(c.has("המלך המשפט"))
        assertFalse(c.has("מלך אוהב צדקה ומשפט"))
        assertTrue(c.has("עשה השלום במרומיו"))
        assertTrue(c.has("אבינו מלכנו חטאנו לפניך"))
    }

    @Test
    fun roshChodesh() {
        val rc = weekday(hebrew(5787, JewishDate.SHEVAT, 1)) { DayRules(it, Service.SHACHARIT).calendar.isRoshChodesh }
        val c = em(Service.SHACHARIT, rc)
        assertTrue(c.has("ראש חדש הזה"))
        assertFalse(c.has("חג המצות הזה"))
        assertTrue("הלל" in c.titles())
        assertFalse("half Hallel skips לא לנו", c.has("לשמך תן כבוד"))
        assertFalse("no blessing on half Hallel", c.has("לגמור את ההלל"))
        assertTrue("מוסף לראש חודש" in c.titles())
        assertTrue(c.has("ראשי חדשים לעמך נתת"))
        assertFalse("וידוי ותחנון" in c.titles())
        assertTrue("ברכי נפשי" in c.titles())
        // Kaddish Titkabal after Hallel and after Mussaf, not after Uva Letzion.
        val beforeMussaf = c.texts().takeWhile { !bare(it).contains("ראשי חדשים לעמך") }
        assertEquals(1, beforeMussaf.count { bare(it).contains("תתקבל צלותנא") })
        assertEquals(2, c.count("תתקבל צלותנא"))
    }

    @Test
    fun chanukahHasTheWholeHallelAndAHalfKaddish() {
        val day = weekday(hebrew(5787, JewishDate.KISLEV, 25)) { !DayRules(it, Service.SHACHARIT).calendar.isRoshChodesh }
        val c = em(Service.SHACHARIT, day)
        assertTrue(c.has("לשמך תן כבוד"))
        assertTrue(c.has("לגמור את ההלל"))
        assertTrue(c.has("בימי מתתיה"))
        assertEquals("only after Uva Letzion", 1, c.count("תתקבל צלותנא"))
    }

    @Test
    fun cholHamoedSukkot() {
        val c = em(Service.SHACHARIT, hebrew(5787, JewishDate.TISHREI, 18))
        assertTrue("מוסף לחול המועד" in c.titles())
        assertTrue(c.has("חג הסכות הזה"))
        assertFalse(c.has("חג המצות הזה"))
        assertFalse("no Shabbat words", c.has("השבת הזה"))
        assertTrue(c.has("שמחתי באמרים לי"))
        assertFalse("Rosh Chodesh only", "ברכי נפשי" in c.titles())
    }

    @Test
    fun minchaOfTishaBavComforts() {
        val c = em(Service.MINCHA, hebrew(5787, JewishDate.AV, 9))
        assertTrue(c.has("נחם יהוה אלהינו את אבלי ציון"))
        assertFalse(c.has("בונה ירושלים"))
        assertTrue("קריאת התורה" in c.titles())
        assertFalse(em(Service.MINCHA, tuesday).has("נחם יהוה אלהינו"))
    }

    @Test
    fun arvitAfterShabbatAndDuringTheOmer() {
        val sunday = next(hebrew(5787, JewishDate.CHESHVAN, 15), DayOfWeek.SUNDAY)
        val c = em(Service.ARVIT, sunday)
        assertTrue(c.has("אתה חוננתנו"))
        assertTrue("ויהי נועם" in c.titles())
        assertFalse("ויהי נועם" in em(Service.ARVIT, tuesday).titles())

        val omer = em(Service.ARVIT, hebrew(5787, JewishDate.NISSAN, 25))
        assertTrue(omer.has("עשרה ימים לעמר"))
        assertFalse(omer.has("תשעה ימים לעמר"))
    }

    @Test
    fun everyNameIsSpelledSoTheCensorFindsIt() {
        val words = siddur(Nusach.MIZRACH).services.flatMap { it.parts }.flatMap { it.items }
            .flatMap { plainText(it.text).split(Regex("\\s+")) }.map { w -> w.filter { it in 'א'..'ת' } }
        assertFalse(words.any { it.length > 4 && it.toSet() == setOf('י', 'ה', 'ו') && it.startsWith("יו") && it.endsWith("הו") })
    }
}
