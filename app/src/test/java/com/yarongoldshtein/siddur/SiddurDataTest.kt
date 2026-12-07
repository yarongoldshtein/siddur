package com.yarongoldshtein.siddur

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SiddurDataTest {
    private fun allConditions() = Nusach.entries.map(::siddur).flatMap { it.services }.flatMap { s ->
        s.parts.mapNotNull { it.cond } + s.parts.flatMap { p -> p.items.mapNotNull { it.cond } }
    }

    @Test
    fun everyConditionIsKnownToTheRules() {
        val unknown = allConditions().flatMap { it.split('&') }.map { it.removePrefix("!") }.toSet()
            .filterNot { DayRules.isKnownFlag(it) }
        assertTrue("unknown conditions: $unknown", unknown.isEmpty())
    }

    @Test
    fun threeServicesWithText() = Nusach.entries.forEach { n ->
        assertEquals(listOf("shacharit", "mincha", "arvit"), siddur(n).services.map { it.id })
        siddur(n).services.forEach { s ->
            assertTrue(s.parts.isNotEmpty())
            assertTrue("$n ${s.id}: empty part", s.parts.all { p -> p.items.isNotEmpty() })
        }
    }

    @Test
    fun onlyKnownMarkupInTheText() = Nusach.entries.forEach { n ->
        val tags = siddur(n).services.flatMap { s ->
            s.parts.flatMap { p -> p.items.flatMap { Regex("</?([a-z]+)").findAll(it.text).map { m -> m.groupValues[1] }.toList() } }
        }.toSet()
        assertTrue("$n: unexpected tags: $tags", (tags - setOf("b", "small", "big")).isEmpty())
    }

    @Test
    fun noPresentationFormsOrEmptyText() = Nusach.entries.forEach { n ->
        siddur(n).services.forEach { s ->
            s.parts.forEach { p ->
                p.items.forEach { it ->
                    assertTrue("$n: empty item in ${p.title}", plainText(it.text).isNotBlank())
                    assertTrue("$n: presentation form in ${p.title}", it.text.none { c -> c in '\uFB1D'..'\uFB4F' })
                }
            }
        }
    }

    @Test
    fun sourcesAreCredited() = Nusach.entries.forEach { n ->
        val licenses = siddur(n).sources.map { it.license }
        assertTrue("$n", licenses.isNotEmpty())
        assertTrue("$n: $licenses", setOf("CC-BY", "CC-BY-NC", "CC0", "נחלת הכלל").containsAll(licenses))
    }

    @Test
    fun styledTextDropsTagsAndKeepsText() {
        val s = styledText("<b>בָּרוּךְ</b> אַתָּה <small>(בעשי\"ת)</small>", Color.Gray)
        assertEquals("בָּרוּךְ אַתָּה (בעשי\"ת)", s.text)
    }
}
