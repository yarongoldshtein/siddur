package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Words said only on some days in the middle of a sentence, and the references printed in the text. */
class InlineTest {
    private val ordinary = hebrew(5787, JewishDate.CHESHVAN, 10)
    private val tenDays = hebrew(5787, JewishDate.TISHREI, 5)

    /** As DayRules.isOn, for one flag. */
    private fun day(flag: String?): (String) -> Boolean = { c -> if (c.startsWith("!")) c.drop(1) != flag else c == flag }

    @Test
    fun resolvesForTheDay() {
        val html = "עוֹשֶׂה <if c=\"!AYT\">שָׁלוֹם</if><if c=\"AYT\">הַשָּׁלוֹם</if> בִּמְרוֹמָיו"
        assertEquals("עוֹשֶׂה שָׁלוֹם בִּמְרוֹמָיו", resolveInline(html, all = false, day(null)))
        assertEquals("עוֹשֶׂה הַשָּׁלוֹם בִּמְרוֹמָיו", resolveInline(html, all = false, day("AYT")))
        assertEquals("עוֹשֶׂה שָׁלוֹם (<small>בעשי\"ת</small> הַשָּׁלוֹם) בִּמְרוֹמָיו", resolveInline(html, all = true, day(null)))
    }

    @Test
    fun noParenthesesLeftForTheTenDaysOfRepentance() = Nusach.entries.forEach { n ->
        for (date in listOf(ordinary, tenDays)) {
            val c = content(Service.MINCHA, date, nusach = n)
            assertFalse("$n $date", c.texts().any { "בעשי\"ת" in it && "(" in it })
            assertFalse("$n $date", c.rows.filterIsInstance<Row.Text>().any { "<if" in it.item.text })
        }
        assertTrue("$n", content(Service.MINCHA, tenDays, nusach = n).has("עשה השלום במרומיו") ||
            content(Service.MINCHA, tenDays, nusach = n).has("עושה השלום במרומיו"))
        assertFalse("$n", content(Service.MINCHA, ordinary, nusach = n).has("השלום במרומיו"))
    }

    @Test
    fun kaddishOnTheTenDays() {
        assertTrue(content(Service.MINCHA, tenDays).has("לעלא ולעלא מכל ברכתא"))
        assertFalse(content(Service.MINCHA, tenDays).has("מן כל ברכתא"))
        assertTrue(content(Service.MINCHA, ordinary).has("לעלא מן כל ברכתא"))
        assertTrue(content(Service.MINCHA, tenDays, nusach = Nusach.ASHKENAZ).has("לעלא לעלא מכל ברכתא"))
    }

    @Test
    fun theTzaddikimHeading() {
        val c = content(Service.SHACHARIT, ordinary)
        assertTrue(c.texts().contains("על הצדיקים"))
        assertFalse(c.texts().contains("צדיקים"))
    }
}
