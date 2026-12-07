package com.yarongoldshtein.siddur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DivineNameTest {
    private fun c(s: String) = DivineName.censor(s)

    @Test
    fun namesAreCensoredWithPrefixesAndVowels() {
        assertEquals("ה׳", c("יְהֹוָה"))
        assertEquals("לַה׳", c("לַיהֹוָה"))
        assertEquals("אֶת־ה׳", c("אֶת־יְהֹוָה"))
        assertEquals("אֱלֹקִים", c("אֱלֹהִים"))
        assertEquals("אֱלֹקֵינוּ", c("אֱלֹהֵינוּ"))
        assertEquals("וֵאלֹקֵי", c("וֵאלֹהֵי"))
        assertEquals("אֱלוֹקַּ", c("אֱלוֹהַּ"))
        assertEquals("קֵל", c("אֵל"))
        assertEquals("הָקֵל", c("הָאֵל"))
        assertEquals("קָהּ", c("יָהּ"))
        assertEquals("הַלְלוּקָהּ", c("הַלְלוּיָהּ"))
        assertEquals("אֲדֹ-נָי", c("אֲדֹנָי"))
        assertEquals("לַאדֹ-נָי", c("לַאדֹנָי"))
        assertEquals("שַׁ-דַּי", c("שַׁדַּי"))
    }

    @Test
    fun ordinaryWordsAreKept() {
        listOf("אֶל", "אַל", "וְאַל", "אֲדֹנִי", "הָיָה", "וְהָיָה", "שָׂדָי", "אֵלֶּה", "הָאֵלֶּה", "יִשְׂרָאֵל", "ה'", "צְבָאוֹת", "שְׁאֵלָה", "שִׁבְיָהּ")
            .forEach { assertEquals(it, c(it)) }
    }

    @Test
    fun markupIsKept() {
        assertEquals("<b>בָּרוּךְ</b> אַתָּה ה׳ <small>(בעשי\"ת)</small>", c("<b>בָּרוּךְ</b> אַתָּה יְהֹוָה <small>(בעשי\"ת)</small>"))
    }

    private fun allText(n: Nusach = Nusach.SEFARD) = siddur(n).services.flatMap { s -> s.parts.flatMap { p -> listOf(p.title) + p.items.map { it.text } } }

    private fun words(texts: List<String>) =
        texts.flatMap { Regex("[\\u05D0-\\u05EA\\u0591-\\u05BD\\u05BF\\u05C1\\u05C2\\u05C4\\u05C5\\u05C7]+").findAll(it).map { m -> m.value } }

    private fun bare(w: String) = w.filter { it in 'א'..'ת' }

    @Test
    fun noNameIsLeftInTheWholeSiddur() {
        val before = words(allText())
        val after = words(allText().map(::c))
        val bareText = allText().map(::c).joinToString(" ") { t -> t.replace(Regex("<[^>]+>"), " ").filter { it in 'א'..'ת' || it == ' ' } }
        val yhwh = Regex("\\S*יהוה\\S*").findAll(bareText).map { it.value }.toSet()
        assertTrue("left: $yhwh", yhwh.isEmpty())
        val elohim = Regex("[והבלמשכד]*אלה(ים|י|ינו|יך|יכם|יכן|יהם|יו|יה|ך|נו)")
        val leftElohim = after.filter { elohim.matches(bare(it)) }.toSet()
        assertTrue("left: $leftElohim", leftElohim.isEmpty())
        val leftEl = after.filter { Regex("[והבלמשכד]*אל").matches(bare(it)) && 'ֵ' in it.substring(0, it.indexOf('ל')) }.toSet()
        assertTrue("left: $leftEl", leftEl.isEmpty())
        val leftYah = after.filter { Regex("[ובלכ]?יה|הללויה").matches(bare(it)) && 'ּ' in it.substringAfterLast('ה') }.toSet()
        assertTrue("left: $leftYah", leftYah.isEmpty())
        val leftAdny = after.filter { Regex("[והבלמשכד]*אדני").matches(bare(it)) && 'ָ' in it.substringAfter('נ') }.toSet()
        assertTrue("left: $leftAdny", leftAdny.isEmpty())

        // Ordinary words are as many after as before.
        listOf("אֶל", "אַל", "הָיָה", "אֲדֹנִי", "אֵלֶּה").forEach { w ->
            assertEquals(w, before.count { it == w }, after.count { it == w })
        }
        // And there were Names to censor.
        assertTrue(before.count { "יהוה" in bare(it) } > 1000)
        assertTrue(allText().sumOf { Regex("ה׳").findAll(c(it)).count() } > 1000)
    }

    @Test
    fun noNameIsLeftInAnyNusach() = Nusach.entries.forEach { n ->
        val bareText = allText(n).map(::c).joinToString(" ") { t -> t.replace(Regex("<[^>]+>"), " ").filter { it in 'א'..'ת' || it == ' ' } }
        val yhwh = Regex("\\S*יהוה\\S*").findAll(bareText).map { it.value }.toSet()
        assertTrue("$n left: $yhwh", yhwh.isEmpty())
        val elohim = Regex("[והבלמשכד]*אלה(ים|י|ינו|יך|יכם|יכן|יהם|יו|יה|ך|נו)")
        val leftElohim = words(allText(n).map(::c)).filter { elohim.matches(bare(it)) }.toSet()
        assertTrue("$n left: $leftElohim", leftElohim.isEmpty())
    }

    @Test
    fun prayerScreenCensorsOnlyWhenChosen() {
        val rules = DayRules(LocalDate.of(2026, 12, 8), Service.SHACHARIT)
        fun text(censor: Boolean) = PrayerContent(SIDDUR.service(Service.SHACHARIT), rules, true, false, censor).rows
            .joinToString(" ") { r -> when (r) { is Row.Text -> r.item.text; is Row.PartTitle -> r.title } }
        val plain = text(false).filter { it in 'א'..'ת' || it == ' ' }
        val censored = text(true).filter { it in 'א'..'ת' || it == ' ' }
        assertTrue("יהוה" in plain)
        assertFalse("יהוה" in censored)
        assertTrue("אלקינו" in censored)
    }
}
