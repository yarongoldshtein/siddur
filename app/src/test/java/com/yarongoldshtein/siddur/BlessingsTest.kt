package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class BlessingsTest {
    private val weekday = next(hebrew(5787, JewishDate.CHESHVAN, 10), DayOfWeek.TUESDAY)
    private val shabbat = next(hebrew(5787, JewishDate.CHESHVAN, 10), DayOfWeek.SATURDAY)

    private fun bh(date: LocalDate, nusach: Nusach = Nusach.SEFARD, auto: Boolean = true) =
        content(Service.BIRKAT_HAMAZON, date, auto = auto, nusach = nusach)

    @Test
    fun weekdayHasNoAdditions() = Nusach.entries.forEach { n ->
        val c = bh(weekday, n)
        assertFalse("$n", c.has("רצה והחליצנו"))
        assertFalse("$n", c.has("יעלה ויבא"))
        assertFalse("$n", c.has("מרדכי ואסתר"))
        assertTrue("$n", c.has("מגדיל ישועות"))
        assertFalse("$n", c.has("מגדול ישועות"))
        assertFalse("$n", "מי ששכח רצה או יעלה ויבוא" in c.titles())
    }

    @Test
    fun shabbat() = Nusach.entries.forEach { n ->
        val c = bh(shabbat, n)
        assertTrue("$n", c.has("רצה והחליצנו"))
        assertTrue("$n", c.has("מגדול ישועות"))
        assertFalse("$n", c.has("מגדיל ישועות"))
        assertTrue("$n", c.has("שכלו שבת"))
        assertTrue("$n", c.has("שבתות למנוחה"))
        assertFalse("$n", c.has("יעלה ויבא"))
    }

    @Test
    fun beforeTheBlessingByTheDay() {
        assertTrue(bh(weekday).has("נהרות בבל"))
        assertFalse(bh(weekday).has("שיר המעלות בשוב"))
        assertTrue(bh(shabbat).has("שיר המעלות בשוב"))
        assertFalse(bh(shabbat).has("נהרות בבל"))
    }

    @Test
    fun roshChodesh() = Nusach.entries.forEach { n ->
        val rc = generateSequence(hebrew(5787, JewishDate.SHEVAT, 1)) { it.plusDays(30) }
            .first { it.dayOfWeek != DayOfWeek.SATURDAY && DayRules(it, Service.SHACHARIT).calendar.isRoshChodesh }
        val c = bh(rc, n)
        assertTrue("$n", c.has("יעלה ויבא"))
        assertTrue("$n", c.has("ראש החדש הזה") || c.has("ראש חדש הזה"))
        assertFalse("$n", c.has("חג המצות"))
        assertTrue("$n", c.has("יחדש עלינו את החדש"))
        assertTrue("$n", c.has("מגדול ישועות"))
    }

    @Test
    fun chanukah() = Nusach.entries.forEach { n ->
        val day = generateSequence(hebrew(5787, JewishDate.KISLEV, 26)) { it.plusDays(1) }
            .first { it.dayOfWeek != DayOfWeek.SATURDAY && !DayRules(it, Service.SHACHARIT).calendar.isRoshChodesh }
        val c = bh(day, n)
        assertTrue("$n", c.has("על הנסים"))
        assertTrue("$n", c.has("מתתיה"))
        assertFalse("$n", c.has("מרדכי ואסתר"))
    }

    @Test
    fun cholHamoed() {
        val pesach = generateSequence(hebrew(5787, JewishDate.NISSAN, 17)) { it.plusDays(1) }.first { it.dayOfWeek != DayOfWeek.SATURDAY }
        Nusach.entries.forEach { n ->
            val c = bh(pesach, n)
            assertTrue("$n", c.has("יעלה ויבא"))
            assertTrue("$n", c.has("חג המצות"))
            assertFalse("$n", c.has("חג הסכות"))
        }
        // Edot HaMizrach: ביום מקרא קדש on Chol HaMoed, ביום טוב on the festival itself.
        assertTrue(bh(pesach, Nusach.MIZRACH).has("ביום מקרא קדש"))
        assertTrue(bh(hebrew(5787, JewishDate.NISSAN, 15), Nusach.MIZRACH).has("ביום טוב מקרא קדש"))
        val sukkot = generateSequence(hebrew(5787, JewishDate.TISHREI, 17)) { it.plusDays(1) }.first { it.dayOfWeek != DayOfWeek.SATURDAY }
        assertTrue(bh(sukkot).has("חג הסכות"))
        assertTrue(bh(sukkot).has("סכת דוד"))
        assertTrue(DayRules(hebrew(5787, JewishDate.TISHREI, 21), Service.BIRKAT_HAMAZON).flags.contains("CHAG_SUKKOT"))
        assertTrue(bh(hebrew(5787, JewishDate.TISHREI, 22)).has("שמיני עצרת"))
    }

    @Test
    fun showingEveryAdditionKeepsTheDay() {
        val c = bh(weekday, auto = false)
        val retze = c.rows.filterIsInstance<Row.Text>().first { bare(plainText(it.item.text)).contains("רצה והחליצנו") }
        assertFalse(retze.on)
        assertEquals("שבת", retze.label)
        // The app has no wedding meal, so no zimun for one.
        assertFalse("זימון בסעודת נישואין" in c.titles())
    }

    @Test
    fun meeinShaloshShowsEveryFood() = Nusach.entries.forEach { n ->
        val c = content(Service.MEEIN_SHALOSH, weekday, nusach = n)
        assertTrue("$n", c.has("על המחיה"))
        assertTrue("$n", c.has("על הגפן"))
        assertTrue("$n", c.has("על העץ"))
        assertFalse("$n", c.has("ורצה והחליצנו"))
        assertTrue("$n", content(Service.MEEIN_SHALOSH, shabbat, nusach = n).has("ורצה והחליצנו"))
    }

    @Test
    fun edotHaMizrachDoesNotSayVenochal() {
        assertFalse(content(Service.MEEIN_SHALOSH, weekday, nusach = Nusach.MIZRACH).has("ונאכל מפריה"))
        assertTrue(content(Service.MEEIN_SHALOSH, weekday).has("ונאכל מפריה"))
    }

    @Test
    fun theShortBlessings() = Nusach.entries.forEach { n ->
        assertTrue("$n", content(Service.BOREI_NEFASHOT, weekday, nusach = n).has("בורא נפשות רבות"))
        assertTrue("$n", content(Service.ASHER_YATZAR, weekday, nusach = n).has("רופא כל"))
        assertTrue("$n", content(Service.TEFILAT_HADERECH, weekday, nusach = n).has("שתוליכנו לשלום"))
    }

    @Test
    fun blessingsNoteTodaysAdditionsOnly() {
        assertEquals(emptyList<String>(), DayRules(weekday, Service.BIRKAT_HAMAZON).notes())
        assertEquals(listOf("היום מוסיפים: רצה"), DayRules(shabbat, Service.BIRKAT_HAMAZON).notes())
    }
}
