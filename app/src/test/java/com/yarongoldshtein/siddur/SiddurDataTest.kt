package com.yarongoldshtein.siddur

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SiddurDataTest {
    private fun allConditions() = SIDDUR.services.flatMap { s ->
        s.parts.mapNotNull { it.cond } + s.parts.flatMap { p -> p.items.mapNotNull { it.cond } }
    }

    @Test
    fun everyConditionIsKnownToTheRules() {
        val unknown = allConditions().flatMap { it.split('&') }.map { it.removePrefix("!") }.toSet()
            .filterNot { DayRules.isKnownFlag(it) }
        assertTrue("unknown conditions: $unknown", unknown.isEmpty())
    }

    @Test
    fun threeServicesWithText() {
        assertEquals(listOf("shacharit", "mincha", "arvit"), SIDDUR.services.map { it.id })
        SIDDUR.services.forEach { s ->
            assertTrue(s.parts.isNotEmpty())
            assertTrue(s.parts.all { p -> p.items.isNotEmpty() })
        }
    }

    @Test
    fun onlyKnownMarkupInTheText() {
        val tags = SIDDUR.services.flatMap { s ->
            s.parts.flatMap { p -> p.items.flatMap { Regex("</?([a-z]+)").findAll(it.text).map { m -> m.groupValues[1] }.toList() } }
        }.toSet()
        assertTrue("unexpected tags: $tags", (tags - setOf("b", "small", "big")).isEmpty())
    }

    @Test
    fun sourcesAreCredited() {
        assertEquals(setOf("CC-BY", "CC-BY-NC", "נחלת הכלל"), SIDDUR.sources.map { it.license }.toSet())
    }

    @Test
    fun styledTextDropsTagsAndKeepsText() {
        val s = styledText("<b>בָּרוּךְ</b> אַתָּה <small>(בעשי\"ת)</small>", Color.Gray)
        assertEquals("בָּרוּךְ אַתָּה (בעשי\"ת)", s.text)
    }
}
