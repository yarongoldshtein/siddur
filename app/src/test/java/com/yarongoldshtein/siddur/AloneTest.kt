package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class AloneTest {
    private val monday = next(hebrew(5787, JewishDate.CHESHVAN, 10), DayOfWeek.MONDAY)

    @Test
    fun aloneHasNoKaddishBarchuRepetitionOrTorahReading() = Nusach.entries.forEach { n ->
        Service.prayers.forEach { s ->
            val c = content(s, monday, nusach = n, alone = true)
            assertFalse("$n $s: Kaddish", c.has("יתגדל ויתקדש"))
            assertFalse("$n $s: ברכו", c.has("ברכו את יהוה המברך"))
            assertFalse("$n $s: Kedusha", c.has("נקדישך") || c.has("נקדש את") || c.has("נקדש אתשמך"))
            assertFalse("$n $s: ברכת כהנים", c.has("ברכנו בברכה המשלשת"))
            assertTrue("$n $s: Amidah", c.has("שפתי תפתח"))
            assertTrue("$n $s: שים שלום / שלום רב", c.has("שים שלום") || c.has("שלום רב"))
        }
        val shacharit = content(Service.SHACHARIT, monday, nusach = n, alone = true)
        assertTrue("$n: אתה קדוש", shacharit.has("אתה קדוש"))
        assertTrue("$n: מודים", shacharit.has("מודים אנחנו לך"))
        assertFalse("$n: Torah reading", "קריאת התורה" in shacharit.titles() || "ספר תורה" in shacharit.titles())
        assertTrue("$n: ובא לציון", shacharit.has("ובא לציון"))
    }

    @Test
    fun withAMinyanEverythingStays() = Nusach.entries.forEach { n ->
        val c = content(Service.SHACHARIT, monday, nusach = n)
        assertTrue("$n", c.has("יתגדל ויתקדש"))
        assertTrue("$n", c.has("ברכו את יהוה המברך") || c.has("ברכו את יהוה"))
        assertTrue("$n", c.has("ברכנו בברכה המשלשת"))
        assertFalse("$n", c.has("ביחיד אומרים את שלוש עשרה המידות"))
    }

    @Test
    fun theThirteenAttributesAsAReadingAlone() {
        val c = content(Service.SHACHARIT, monday, alone = true)
        assertTrue(c.has("ביחיד אומרים את שלוש עשרה המידות"))
        assertTrue(c.has("ויעבר יהוה על פניו"))
    }

    @Test
    fun homeNoteWithoutTheTorahReading() {
        val notes = DayRules(monday, Service.SHACHARIT).notes(alone = true)
        assertTrue(notes.toString(), "שני וחמישי: והוא רחום" in notes)
        assertEquals(1, DayRules(monday, Service.SHACHARIT).notes().count { it.contains("קריאת התורה") })
    }
}
