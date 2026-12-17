package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Nusach Ashkenaz, and what every nusach must do the same way. */
class NusachTest {
    private val A = Nusach.ASHKENAZ
    private fun ash(service: Service, date: LocalDate, inIsrael: Boolean = true, auto: Boolean = true) =
        content(service, date, auto = auto, nusach = A, inIsrael = inIsrael)

    private val tuesday = next(hebrew(5787, JewishDate.CHESHVAN, 15), DayOfWeek.TUESDAY)
    private val monday = next(hebrew(5787, JewishDate.CHESHVAN, 15), DayOfWeek.MONDAY)

    @Test
    fun ashkenazWeekdayShacharit() {
        val c = ash(Service.SHACHARIT, tuesday)
        assertTrue(c.has("לעמתם ברוך יאמרו"))
        assertFalse("Sefard's Kedusha", c.has("נקדישך ונעריצך"))
        assertTrue(c.has("משיב הרוח"))
        assertFalse(c.has("מוריד הטל"))
        assertTrue(c.has("טל ומטר לברכה"))
        assertFalse(c.has("יעלה ויבא"))
        assertTrue(c.has("שומר ישראל"))
        assertFalse("Monday and Thursday only", c.has("אלהי ישראל שוב מחרון אפך"))
        assertFalse("קריאת התורה" in c.titles())
        assertFalse("הלל" in c.titles())
        assertTrue(c.has("היום יום שלישי בשבת"))
        assertFalse(c.has("היום יום שני בשבת"))
    }

    @Test
    fun ashkenazMondayHasTheLongTachanunAndTheReading() {
        val c = ash(Service.SHACHARIT, monday)
        assertTrue(c.has("אלהי ישראל שוב מחרון אפך"))
        assertTrue("קריאת התורה" in c.titles())
        assertTrue(c.has("ויהי בנסע הארן"))
    }

    @Test
    fun ashkenazArvitOmitsBaruchHashemLeolamInIsrael() {
        assertFalse(ash(Service.ARVIT, tuesday).has("ברוך יהוה לעולם אמן ואמן"))
        assertTrue(ash(Service.ARVIT, tuesday, inIsrael = false).has("ברוך יהוה לעולם אמן ואמן"))
    }

    @Test
    fun ashkenazRoshChodesh() {
        val rc = generateSequence(hebrew(5787, JewishDate.SHEVAT, 1)) { it.plusDays(1) }
            .first { it.dayOfWeek != DayOfWeek.SATURDAY && DayRules(it, Service.SHACHARIT).calendar.isRoshChodesh }
        val c = ash(Service.SHACHARIT, rc)
        assertTrue(c.has("ראש החדש הזה"))
        assertFalse(c.has("חג המצות הזה"))
        assertTrue("הלל" in c.titles())
        assertFalse("half Hallel skips לא לנו", c.has("לא לנו יהוה לא לנו"))
        assertTrue("מוסף לראש חודש" in c.titles())
        assertTrue(c.has("ראשי חדשים לעמך נתת"))
        assertFalse("תחנון" in c.titles())
        assertTrue(c.has("ברכי נפשי"))
        // The Kaddish before Mussaf is a half Kaddish; the full one follows Mussaf.
        val beforeMussaf = c.texts().takeWhile { !bare(it).contains("ראשי חדשים לעמך") }
        assertEquals("only after Hallel", 1, beforeMussaf.count { bare(it).contains("תתקבל") })
    }

    @Test
    fun ashkenazCholHamoedSukkotShowsOnlyTodaysHoshanaAndSacrifice() {
        // 18 Tishrei 5787 is a weekday of Chol HaMoed; 15 Tishrei is Shabbat that year.
        val day = hebrew(5787, JewishDate.TISHREI, 18)
        val c = ash(Service.SHACHARIT, day)
        assertTrue("הושענות" in c.titles())
        assertTrue("מוסף לחול המועד" in c.titles())
        // The first words of each Hoshana: למען אמתך, אבן שתיה, אום אני חומה, אדון המושיע, אערך שועי, אל למושעות.
        val hoshanot = listOf("למען בריתך", "בית הבחירה", "ברה כחמה", "בלתך אין להושיע", "בבית שועי", "בארבע שבועות")
        assertEquals(listOf("בית הבחירה"), hoshanot.filter { c.has(it) })
        val mussaf = c.part("מוסף לחול המועד")
        assertTrue(mussaf.any { "וביום הרביעי" in bare(it) })
        assertFalse(mussaf.any { "וביום השלישי" in bare(it) || "וביום החמישי" in bare(it) })
        assertFalse(c.has("נעריצך ונקדישך"))
        // Outside Israel, the day in doubt too.
        val d = ash(Service.SHACHARIT, day, inIsrael = false).part("מוסף לחול המועד")
        assertTrue(d.any { "וביום השלישי" in bare(it) } && d.any { "וביום הרביעי" in bare(it) })
    }

    @Test
    fun ashkenazHoshanaRabba() {
        val c = ash(Service.SHACHARIT, hebrew(5787, JewishDate.TISHREI, 21))
        assertTrue(c.has("נעריצך ונקדישך"))
        assertTrue(c.has("למען בריתך") && c.has("בלתך אין להושיע") && c.has("אדם ובהמה"))
        assertTrue(c.has("וביום השביעי"))
    }

    @Test
    fun ashkenazMinchaOfTishaBavComforts() {
        val c = ash(Service.MINCHA, hebrew(5787, JewishDate.AV, 9))
        assertTrue(c.has("נחם יהוה אלהינו את אבלי ציון"))
        assertFalse(c.has("ברוך אתה יהוה בונה ירושלים"))
        assertTrue(c.has("עננו יהוה עננו"))
        assertFalse(ash(Service.MINCHA, tuesday).has("נחם יהוה אלהינו"))
    }

    /** The text of one part, as shown. */
    private fun PrayerContent.part(title: String): List<String> {
        val start = rows.indexOfFirst { it is Row.PartTitle && it.title == title }
        if (start < 0) return emptyList()
        return rows.drop(start + 1).takeWhile { it !is Row.PartTitle }.filterIsInstance<Row.Text>().map { plainText(it.item.text) }
    }

    @Test
    fun everyNusachBuildsEveryServiceAllYear() {
        val start = hebrew(5787, JewishDate.TISHREI, 1)
        Nusach.entries.forEach { n ->
            generateSequence(start) { it.plusDays(1) }.take(385).forEach { day ->
                Service.prayers.forEach { s ->
                    listOf(true, false).forEach { israel ->
                        val c = content(s, day, nusach = n, inIsrael = israel)
                        assertTrue("$n $s $day", c.texts().size > 20)
                        assertTrue("$n $s $day: no Amidah", c.has("שפתי תפתח"))
                    }
                }
                listOf(true, false).forEach { israel ->
                    val c = content(Service.BIRKAT_HAMAZON, day, nusach = n, inIsrael = israel)
                    assertTrue("$n $day: no ברכת הזן", c.has("הזן את"))
                    assertTrue("$n $day: no הטוב והמטיב", c.has("המלך הטוב"))
                }
            }
        }
    }
}
