package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The day's Torah reading, checked against ten years of Hebcal's readings (made by
 * tools/hebcal_reference.py), in Israel and outside it.
 */
class ReadingsTest {
    private val reference = Json.parseToJsonElement(File("src/test/resources/hebcal_readings.json").readText()).jsonObject

    private fun appKeys(date: LocalDate, israel: Boolean): List<String> = buildList {
        DayRules(date, Service.SHACHARIT, inIsrael = israel).readingKey?.let { add(it) }
        if ("TORAH" in DayRules(date, Service.MINCHA, inIsrael = israel).flags) add("M:FAST")
    }

    private fun hebrewOf(date: LocalDate) = JewishCalendar(date)

    /** Every date from September 2026 to August 2036 that isn't Shabbat or a festival, with Hebcal's readings. */
    private fun compare(mode: String, israel: Boolean, normalize: (LocalDate, String) -> String?): List<String> {
        val table = reference.getValue(mode).jsonObject
        val wrong = mutableListOf<String>()
        generateSequence(LocalDate.of(2026, 9, 1)) { it.plusDays(1) }.takeWhile { it < LocalDate.of(2036, 9, 1) }.forEach { date ->
            if (DayRules(date, Service.SHACHARIT, israel).isShabbatOrYomTov) return@forEach
            val hebcal = table[date.toString()]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
            if ("SHUSHAN" in hebcal) return@forEach // Jerusalem's reading; checked below
            val expected = hebcal.mapNotNull { normalize(date, it) }
            val actual = appKeys(date, israel).mapNotNull { normalize(date, it) }
            // Yom HaAtzma'ut has a reading in some communities only; Hebcal lists that one instead of the parasha.
            val atzmaut = expected.isEmpty() && hebrewOf(date).jewishMonth == JewishDate.IYAR && actual.all { it.startsWith("P") }
            if (expected != actual && !atzmaut) wrong += "$date: Hebcal $expected, app $actual"
        }
        return wrong
    }

    @Test
    fun outsideIsraelEveryReadingMatchesHebcal() {
        val wrong = compare("diaspora", israel = false) { _, key -> key }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun inIsraelEveryReadingMatchesHebcal() {
        val wrong = compare("israel", israel = true) { date, key ->
            val hebrew = hebrewOf(date)
            when {
                // In Israel every aliyah of Chol HaMoed Sukkot reads the day's sacrifice (Torat Emet);
                // Hebcal adds the next day, so only the kohen's is compared. Hoshana Rabba is checked below.
                key.startsWith("SUK") -> if (hebrew.jewishDayOfMonth == 21) null else key.take(4)
                // When the first day of Pesach is Thursday, Shabbat is 17 Nisan: Torat Emet reads
                // קדש לי, אם כסף, במדבר on Sunday to Tuesday, Hebcal אם כסף, פסל לך, במדבר.
                key.startsWith("PES") && pesachOnThursday(date) -> null
                else -> key
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun shushanPurimIsReadInJerusalemOnly() {
        val dates = reference.getValue("israel").jsonObject.filter { (_, v) -> v.jsonArray.any { it.jsonPrimitive.content == "SHUSHAN" } }.keys
        assertTrue(dates.size >= 8)
        dates.map(LocalDate::parse).forEach {
            assertEquals("$it", "PURIM", DayRules(it, Service.SHACHARIT, jerusalem = true).readingKey)
            assertTrue("$it", DayRules(it, Service.SHACHARIT).readingKey?.startsWith("PURIM") != true)
        }
    }

    private fun pesachOnThursday(date: LocalDate): Boolean {
        val firstDay = hebrew(hebrewOf(date).jewishYear, JewishDate.NISSAN, 15)
        return firstDay.dayOfWeek == DayOfWeek.THURSDAY
    }

    @Test
    fun pesachWithShabbatOnTheSeventeenthInIsrael() {
        // 2027: Pesach on Thursday 22 April.
        val keys = (25..27).map { DayRules(LocalDate.of(2027, 4, it), Service.SHACHARIT).readingKey }
        assertEquals(listOf("PES2", "PES3", "PES5"), keys)
        assertEquals("PES1", DayRules(LocalDate.of(2027, 4, 23), Service.SHACHARIT).readingKey)
    }

    @Test
    fun sukkotInIsraelReadsTheDaysSacrifice() {
        val first = hebrew(5787, JewishDate.TISHREI, 16)
        (0..5).map { first.plusDays(it.toLong()) }.filter { it.dayOfWeek != DayOfWeek.SATURDAY }.forEach {
            val n = hebrewOf(it).jewishDayOfMonth - 14
            assertEquals("SUK$n$n$n$n", DayRules(it, Service.SHACHARIT).readingKey)
        }
    }

    @Test
    fun theReadingIsInTheText() {
        val monday = next(hebrew(5787, JewishDate.TEVES, 15), DayOfWeek.MONDAY)
        val c = content(Service.SHACHARIT, monday)
        assertTrue(c.rows.any { it is Row.Text && it.item.isHeading && plainText(it.item.text).let { t -> t.startsWith("פרשת") && t != "פרשת ברכת כהנים" } })
        assertEquals(1, c.rows.count { it is Row.Text && it.item.isHeading && plainText(it.item.text).let { t -> t.startsWith("פרשת") && t != "פרשת ברכת כהנים" } })
    }

    @Test
    fun readingsStayHiddenWhenEverythingIsShown() {
        val monday = next(hebrew(5787, JewishDate.TEVES, 15), DayOfWeek.MONDAY)
        val all = content(Service.SHACHARIT, monday, auto = false)
        assertEquals(1, all.rows.count { it is Row.Text && it.item.isHeading && plainText(it.item.text).let { t -> t.startsWith("פרשת") && t != "פרשת ברכת כהנים" } })
        assertFalse(all.has("ויבא עמלק"))
    }

    @Test
    fun roshChodeshTevetReadsChanukahForTheFourth() {
        val day = generateSequence(hebrew(5787, JewishDate.KISLEV, 29)) { it.plusDays(1) }
            .first { it.dayOfWeek != DayOfWeek.SATURDAY && DayRules(it, Service.SHACHARIT).calendar.isRoshChodesh }
        val c = content(Service.SHACHARIT, day)
        assertTrue(c.has("וידבר יהוה אל משה לאמר: צו את בני ישראל"))
        // In the Korbanot and in Mussaf and its repetition, but not as the fourth aliyah, as on another Rosh Chodesh.
        assertEquals(3, c.count("ובראשי חדשיכם תקריבו"))
        val shevat = generateSequence(hebrew(5787, JewishDate.SHEVAT, 1)) { it.plusDays(1) }
            .first { it.dayOfWeek != DayOfWeek.SATURDAY && DayRules(it, Service.SHACHARIT).calendar.isRoshChodesh }
        assertEquals(4, content(Service.SHACHARIT, shevat).count("ובראשי חדשיכם תקריבו"))
        val n = DayRules(day, Service.SHACHARIT).calendar.dayOfChanukah
        assertTrue(c.has(if (n == 6) "ביום הששי נשיא" else "ביום השביעי נשיא"))
    }

    @Test
    fun fastDayMinchaHasTheReadingAndHaftara() {
        val c = content(Service.MINCHA, hebrew(5787, JewishDate.TEVES, 10))
        assertTrue("קריאת התורה" in c.titles())
        assertTrue(c.has("ויחל משה"))
        assertTrue(c.has("דרשו יהוה בהמצאו"))
        assertTrue(c.has("אשר בחר בנביאים טובים"))
        val titles = c.titles()
        assertTrue(titles.indexOf("אשרי") < titles.indexOf("קריאת התורה"))
        assertTrue(titles.indexOf("קריאת התורה") < titles.indexOf("חצי קדיש"))
        assertFalse("קריאת התורה" in content(Service.MINCHA, hebrew(5787, JewishDate.TEVES, 12)).titles())
    }

    @Test
    fun tishaBavMorningReadingAndHaftara() {
        val c = content(Service.SHACHARIT, hebrew(5787, JewishDate.AV, 9).let { if (it.dayOfWeek == DayOfWeek.SATURDAY) it.plusDays(1) else it })
        assertTrue(c.has("תוליד בנים"))
        assertTrue(c.has("אסף אסיפם"))
        assertFalse(c.has("ויחל משה"))
    }

    private fun cholHamoed(month: Int, from: Int) =
        generateSequence(hebrew(5787, month, from)) { it.plusDays(1) }.first { it.dayOfWeek != DayOfWeek.SATURDAY }

    @Test
    fun cholHamoedSukkot() {
        val day = cholHamoed(JewishDate.TISHREI, 17)
        val c = content(Service.SHACHARIT, day)
        val titles = c.titles()
        listOf("הלל", "הושענות", "קריאת התורה", "מוסף לחול המועד").forEach { assertTrue(it, it in titles) }
        assertTrue(titles.indexOf("הלל") < titles.indexOf("הושענות"))
        assertTrue(titles.indexOf("הושענות") < titles.indexOf("קדיש אחרי הלל"))
        assertFalse("מוסף לראש חודש" in titles)
        assertFalse("חבטת ערבה" in titles)
        assertTrue(c.has("חג הסכות הזה"))
        val n = DayRules(day, Service.SHACHARIT).calendar.jewishDayOfMonth - 14
        val ordinal = listOf("", "", "השני", "השלישי", "הרביעי", "החמישי", "הששי", "השביעי")[n]
        assertTrue(c.has("וביום $ordinal. פרים"))
        assertEquals("one Hoshana", 1, c.count("כהושעת אלים בלוד"))
        assertEquals("in the Amidah and in Mussaf", 2, c.count("ברכנו בברכה המשלשת"))
        assertFalse(c.has("קול מבשר"))
    }

    @Test
    fun hoshanaRabba() {
        val c = content(Service.SHACHARIT, hebrew(5787, JewishDate.TISHREI, 21))
        assertTrue(c.has("קול מבשר מבשר ואומר"))
        assertTrue("חבטת ערבה" in c.titles())
        assertTrue(c.has("וביום השביעי. פרים שבעה"))
        assertTrue(c.has("למוסף יום טוב, הושענא רבה"))
    }

    @Test
    fun cholHamoedPesach() {
        val c = content(Service.SHACHARIT, cholHamoed(JewishDate.NISSAN, 17))
        assertTrue("מוסף לחול המועד" in c.titles())
        assertFalse("הושענות" in c.titles())
        assertTrue(c.has("חג המצות הזה"))
        assertFalse(c.has("חג הסכות הזה"))
        assertFalse("half Hallel", c.has("לא לנו יהוה לא לנו"))
        assertTrue(c.has("והקרבתם אשה עלה ליהוה. פרים"))
    }

    @Test
    fun roshChodeshMussafHasBirkatKohanim() {
        val day = generateSequence(hebrew(5787, JewishDate.SHEVAT, 1)) { it.plusDays(1) }
            .first { it.dayOfWeek != DayOfWeek.SATURDAY && DayRules(it, Service.SHACHARIT).calendar.isRoshChodesh }
        val c = content(Service.SHACHARIT, day)
        assertEquals(2, c.count("ברכנו בברכה המשלשת"))
        assertFalse("מוסף לחול המועד" in c.titles())
    }
}
