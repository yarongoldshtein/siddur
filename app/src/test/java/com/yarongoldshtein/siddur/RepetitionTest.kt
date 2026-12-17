package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The quiet Amidah and the chazan's repetition (חזרת הש"ץ) are separate parts, the repetition right after it. */
class RepetitionTest {

    private fun words(html: String) = bare(plainText(html)).replace(Regex("[^א-ת ]"), " ").split(" ")
        .filter { it.isNotEmpty() }.joinToString(" ")

    private val repeated = listOf("עמידה", "מוסף לראש חודש", "מוסף לחול המועד")

    @Test
    fun theQuietAmidahHasNothingOfTheRepetition() = Nusach.entries.forEach { n ->
        for (s in listOf(Service.SHACHARIT, Service.MINCHA)) {
            for (part in siddur(n).service(s).parts.filter { it.title in repeated }) {
                val where = "$n $s ${part.title}"
                assertTrue("$where: no minyan-only lines", part.items.none { it.minyan == 1 })
                val text = part.items.map { words(it.text) }
                assertFalse("$where: Kedusha", text.any { it.startsWith("נקדיש") || it.startsWith("נקדש") || it.startsWith("כתר יתנו") })
                assertFalse("$where: ברכת כהנים", text.any { "ברכנו בברכה המשלשת" in it })
                assertFalse("$where: מודים דרבנן", text.any { "אל ההודאות" in it })
                assertTrue("$where: אלהי נצור stays", text.any { it.startsWith("אלהי נצ") })
            }
        }
    }

    @Test
    fun theRepetitionIsTheWholeAmidahAgainRightAfterIt() = Nusach.entries.forEach { n ->
        for (s in listOf(Service.SHACHARIT, Service.MINCHA)) {
            val parts = siddur(n).service(s).parts
            parts.forEachIndexed { i, part ->
                if (part.title !in repeated) return@forEachIndexed
                val rep = parts[i + 1]
                val where = "$n $s ${part.title}"
                assertEquals(where, if (part.title == "עמידה") "חזרת הש\"ץ" else "חזרת הש\"ץ למוסף", rep.title)
                assertEquals("$where: only with a minyan", 1, rep.minyan)
                assertEquals("$where: same days as the Amidah", part.cond, rep.cond)
                val text = rep.items.map { words(it.text) }
                assertTrue("$where: from the start", text.any { "שפתי תפתח" in it })
                assertTrue("$where: Kedusha", text.any { it.startsWith("נקדיש") || it.startsWith("נקדש") || it.startsWith("כתר יתנו") || it.startsWith("נעריצך") })
                assertTrue("$where: the Amidah's own מודים", text.any { it.startsWith("מודים אנחנו לך") && "אל ההודאות" !in it })
                assertTrue("$where: מודים דרבנן", text.any { "אל ההודאות" in it })
                assertTrue("$where: to the last blessing", text.any { "המברך את עמו ישראל בשלום" in it.replace("אתעמו", "את עמו") })
                assertFalse("$where: no אלהי נצור", text.any { it.startsWith("אלהי נצ") })
                assertFalse("$where: no notes on mistakes", rep.items.any { !it.isPrayer && "ששכח" in words(it.text) })
                if (part.title != "עמידה" || s == Service.SHACHARIT) {
                    assertTrue("$where: ברכת כהנים", text.any { "ברכנו בברכה המשלשת" in it })
                }
            }
        }
    }

    @Test
    fun theChazanSaysAneinuOnAFastDayOnlyAsItsOwnBlessing() = Nusach.entries.forEach { n ->
        val fast = hebrew(5787, JewishDate.TEVES, 10)
        for (s in listOf(Service.SHACHARIT, Service.MINCHA)) {
            val c = content(s, fast, nusach = n)
            val start = c.rows.indexOfFirst { it is Row.PartTitle && it.title == "חזרת הש\"ץ" }
            val end = c.rows.drop(start + 1).indexOfFirst { it is Row.PartTitle }.let { if (it < 0) c.rows.size else start + 1 + it }
            val rep = c.rows.subList(start, end).filterIsInstance<Row.Text>().map { words(it.item.text) }
            assertEquals("$n $s: one עננו", 1, rep.count { it.startsWith("עננו") })
            assertTrue("$n $s: with its blessing", rep.any { "העונה" in it && "בעת צרה" in it && it.contains(Regex("ברוך אתה יהוה העונה")) })
        }
    }

    @Test
    fun alonePrayingSkipsTheRepetition() = Nusach.entries.forEach { n ->
        val c = content(Service.SHACHARIT, hebrew(5787, JewishDate.CHESHVAN, 10), nusach = n, alone = true)
        assertFalse("$n", c.titles().any { it.startsWith("חזרת הש\"ץ") })
        assertTrue("$n", "עמידה" in c.titles())
    }
}
