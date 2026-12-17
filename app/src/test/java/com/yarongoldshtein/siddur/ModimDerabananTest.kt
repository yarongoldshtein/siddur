package com.yarongoldshtein.siddur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Modim deRabanan: small and grey, under its own heading, the same in every nusach. */
class ModimDerabananTest {

    private fun words(html: String) =
        plainText(html).replace(Regex("[֑-ׇ]"), "").replace(Regex("[^א-ת ]"), " ").split(" ").filter { it.isNotEmpty() }
            .joinToString(" ")

    private fun isDerabanan(item: Item) = item.isPrayer &&
        words(item.text).let { "מודים אנחנו לך שאתה" in it && "אל ההודאות" in it }

    @Test
    fun everyModimDerabananIsSmallUnderItsHeading() {
        for (nusach in Nusach.entries) {
            var found = 0
            for (service in siddur(nusach).services) for (part in service.parts) {
                part.items.forEachIndexed { i, item ->
                    if (!isDerabanan(item)) return@forEachIndexed
                    found++
                    val where = "$nusach ${service.id} ${part.title}"
                    assertTrue("$where: small", item.text.trim().startsWith("<small>") && item.text.trim().endsWith("</small>"))
                    assertFalse("$where: title not repeated in the text", words(item.text).startsWith("מודים דרבנן"))
                    val heading = part.items.subList(0, i).last { it.isHeading }
                    assertEquals("$where: heading", "מודים דרבנן", heading.text)
                    assertEquals("$where: heading hidden with the text when praying alone", item.minyan, heading.minyan)
                }
            }
            // Shacharit and Mincha repetitions, and Mussaf for Rosh Chodesh and Chol HaMoed.
            assertEquals("$nusach", 4, found)
        }
    }

    @Test
    fun theAmidahsOwnModimStaysFullSize() {
        for (nusach in Nusach.entries) {
            val own = siddur(nusach).services.flatMap { s -> s.parts.flatMap { it.items } }
                .filter { it.isPrayer && words(it.text).startsWith("מודים אנחנו לך") && !isDerabanan(it) }
            assertTrue("$nusach", own.isNotEmpty())
            assertTrue("$nusach", own.none { it.text.trim().startsWith("<small>") })
        }
    }
}
