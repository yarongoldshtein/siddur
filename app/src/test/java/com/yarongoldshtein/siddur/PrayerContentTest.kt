package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class PrayerContentTest {
    /** The first Rosh Chodesh of 5787 after Chanukah that isn't on Shabbat. */
    private fun roshChodeshWeekday(): LocalDate = generateSequence(hebrew(5787, JewishDate.SHEVAT, 1)) { it.plusDays(1) }
        .first { it.dayOfWeek != DayOfWeek.SATURDAY && DayRules(it, Service.SHACHARIT).calendar.isRoshChodesh }

    /** A Tuesday in Cheshvan 5787: no insertions at all, apart from the rain prayer. */
    private val plainDay = next(hebrew(5787, JewishDate.CHESHVAN, 15), DayOfWeek.TUESDAY)

    @Test
    fun ordinaryDayShacharit() {
        val c = content(Service.SHACHARIT, plainDay)
        assertTrue(c.has("משיב הרוח"))
        assertFalse(c.has("מוריד הטל"))
        assertTrue(c.has("טל ומטר לברכה"))
        assertFalse(c.has("יעלה ויבא"))
        assertFalse(c.has("ועל הנסים"))
        assertTrue(c.has("האל הקדוש"))
        assertFalse(c.has("המלך הקדוש"))
        assertTrue(c.has("שומר ישראל"))
        assertFalse("והוא רחום of Monday and Thursday", c.has("ועתה אדני אלהינו אשר הוצאת"))
        assertFalse("הלל" in c.titles())
        assertFalse("מוסף לראש חודש" in c.titles())
        assertFalse("קריאת התורה" in c.titles())
        assertTrue(c.has("היום יום שלישי בשבת"))
        assertFalse(c.has("היום יום שני בשבת"))
        assertEquals(1, c.count("שלא עשני אשה"))
    }

    @Test
    fun roshChodeshShacharit() {
        val rc = roshChodeshWeekday()
        val c = content(Service.SHACHARIT, rc)
        assertTrue(c.has("יעלה ויבא"))
        assertTrue(c.has("ראש החדש הזה"))
        assertFalse(c.has("חג המצות הזה"))
        assertTrue("הלל" in c.titles())
        assertTrue("מוסף לראש חודש" in c.titles())
        assertFalse("half Hallel skips לא לנו", c.has("לא לנו יהוה לא לנו"))
        assertFalse("תחנון" in c.titles())
        assertTrue(c.has("ברכי נפשי"))
        assertFalse(c.has("למנצח מזמור לדוד: יענך"))
        // Before Mussaf, titkabal is only in the full Kaddish after Hallel: after Uva Letzion it waits for Mussaf.
        assertEquals(1, c.texts().takeWhile { !bare(it).contains("ראשי חדשים לעמך") }.count { bare(it).contains("תתקבל") })
        assertFalse("חצי קדיש" in c.titles())
    }

    @Test
    fun chanukahShacharitHasFullHallelAndHalfKaddish() {
        val day = generateSequence(hebrew(5787, JewishDate.KISLEV, 25)) { it.plusDays(1) }.first { it.dayOfWeek != DayOfWeek.SATURDAY }
        val c = content(Service.SHACHARIT, day)
        assertTrue(c.has("לא לנו יהוה לא לנו"))
        assertTrue(c.has("בימי מתתיהו"))
        assertFalse(c.has("בימי מרדכי ואסתר"))
    }

    @Test
    fun fastDayMincha() {
        val c = content(Service.MINCHA, hebrew(5787, JewishDate.TEVES, 10))
        assertTrue(c.count("עננו יהוה עננו") == 2) // the individual's and the chazan's
        assertTrue("אבינו מלכנו" in c.titles())
        assertTrue(c.has("זכרנו לחיים טובים"))
        assertFalse(c.has("כתבנו בספר חיים טובים"))
        assertTrue(c.has("ברכנו בברכה המשלשת"))
    }

    @Test
    fun saturdayNightArvit() {
        val sunday = next(LocalDate.of(2027, 1, 1), DayOfWeek.SUNDAY)
        val c = content(Service.ARVIT, sunday)
        assertTrue(c.has("אתה חוננתנו"))
        assertTrue(c.has("ויהי נעם"))
        assertEquals("one Aleinu", 1, c.count("עלינו לשבח"))
        val weekday = content(Service.ARVIT, sunday.plusDays(1))
        assertFalse(weekday.has("אתה חוננתנו"))
        assertFalse(weekday.has("ויהי נעם"))
        assertEquals(1, weekday.count("עלינו לשבח"))
    }

    @Test
    fun omerShowsOnlyTonightsCount() {
        val c = content(Service.ARVIT, hebrew(5787, JewishDate.IYAR, 18))
        assertTrue(c.has("היום שלשה ושלשים יום"))
        assertEquals(1, c.count("לעמר:"))
        assertFalse("ספירת העומר" in content(Service.ARVIT, plainDay).titles())
    }

    @Test
    fun showAllModeKeepsEverythingAndMarksWhatIsNotSaid() {
        val c = content(Service.SHACHARIT, plainDay, auto = false)
        assertTrue("הלל" in c.titles())
        val yaaleh = c.rows.filterIsInstance<Row.Text>().first { bare(plainText(it.item.text)).contains("יעלה ויבא") }
        assertFalse(yaaleh.on)
        assertEquals("ראש חודש וחול המועד", yaaleh.label)
        val auto = content(Service.SHACHARIT, plainDay)
        assertTrue(c.rows.size > auto.rows.size)
    }

    @Test
    fun notesOnlyWhenAsked() {
        val without = content(Service.SHACHARIT, plainDay)
        val with = content(Service.SHACHARIT, plainDay, notes = true)
        assertTrue(without.rows.filterIsInstance<Row.Text>().none { it.item.isNote })
        assertTrue(with.rows.filterIsInstance<Row.Text>().any { it.item.isNote })
    }

    @Test
    fun menAndWomenShareOneLine() = Nusach.entries.forEach { n ->
        val c = content(Service.SHACHARIT, plainDay, nusach = n)
        assertEquals("$n", 1, c.count("שלא עשני אשה / "))
        assertEquals("$n", 1, c.count("שעשני כרצונו"))
        assertEquals("$n", 2, c.count("מודה / מודה אני"))
        assertEquals("$n", 1, c.count("שלא עשני גוי / גויה"))
        assertEquals("$n", 1, c.count("שלא עשני עבד / שפחה"))
    }

    @Test
    fun sefardFollowsThePrintedOrder() {
        val shacharit = siddur(Nusach.SEFARD).service(Service.SHACHARIT).parts.map { it.title }
        assertTrue(shacharit.indexOf("לדוד ה' אורי") > shacharit.indexOf("קוה ועלינו"))
        val arvit = siddur(Nusach.SEFARD).service(Service.ARVIT).parts.map { it.title }
        assertEquals("ספירת העומר", arvit.last())
        assertEquals(0, content(Service.SHACHARIT, plainDay).count("הריני מקבל"))
    }

    @Test
    fun wakingStartsWithModehAniAndWashing()= Nusach.entries.forEach { n ->
        val c = content(Service.SHACHARIT, plainDay, nusach = n)
        assertEquals("$n", 0, c.count("ראשית חכמה"))
        assertEquals("$n", 1, c.count("על נטילת ידים"))
        val t = c.texts().map(::bare)
        assertTrue("$n", t.indexOfFirst { "מודה / מודה אני" in it } < t.indexOfFirst { "על נטילת ידים" in it })
    }

    @Test
    fun readingPositionSurvivesADifferentDay() {
        val plain = content(Service.SHACHARIT, plainDay)
        val rcDay = roshChodeshWeekday()
        val rc = content(Service.SHACHARIT, rcDay)
        val amidah = plain.rows.first { it is Row.PartTitle && it.title == "עמידה" }
        val row = rc.rows[rc.rowFor(amidah.ordinal)]
        assertTrue(row is Row.PartTitle && row.title == "עמידה")
    }
}
