package com.yarongoldshtein.siddur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

class PlacesTest {
    private val list: List<Locality> by lazy { Localities.parse(File("src/main/assets/places.json").readText()) }

    @Test
    fun theFiveBuiltInPlaces() {
        assertEquals(listOf("ירושלים", "תל אביב", "חיפה", "אילת", "חריש"), CITIES.map { it.name })
        assertTrue(CITIES.first().isJerusalem)
        assertTrue(CITIES.drop(1).none { it.isJerusalem })
    }

    @Test
    fun offlineListHasTheLocalities() {
        assertTrue(list.size > 1500)
        val names = list.map { it.name }.toSet()
        listOf("חריש", "אלעד", "ביתר עילית", "מודיעין עילית", "קרית מלאכי", "רכסים", "בית שמש", "בני ברק", "צפת")
            .forEach { assertTrue("missing $it", it in names) }
        assertEquals(names.size, list.size)
        // Every place is within Israel and the territories.
        assertTrue(list.all { it.latitude in 29.4..33.4 && it.longitude in 34.2..35.95 })
    }

    @Test
    fun searchIgnoresSpellingVariants() {
        assertEquals("קרית מלאכי", Localities.search("קריית מלאכי", list).first().name)
        assertTrue(Localities.search("ביתר", list).any { it.name == "ביתר עילית" })
        assertTrue(Localities.search("תל אביב יפו", list).any { it.name.startsWith("תל אביב") })
        assertEquals("חריש", Localities.search("חריש", list).first().name)
        assertTrue(Localities.search("עילית", list).any { it.name == "מודיעין עילית" })
        assertTrue(Localities.search("  ", list).isEmpty())
    }

    @Test
    fun nearestLocalityNamesTheLocation() {
        assertEquals("חריש", Localities.nearest(32.46, 35.05, list)?.name)
        assertNull(Localities.nearest(40.71, -74.0, list))
    }

    @Test
    fun addChooseAndDeletePlaces() {
        val elad = Place("אלעד", 32.0501, 34.9522, ISRAEL_ZONE)
        var s = Settings().withPlace(elad)
        assertEquals("אלעד", s.city.name)
        assertTrue(s.isCustom("אלעד"))
        assertFalse(s.isCustom("ירושלים"))
        assertEquals(6, s.places.size)

        // The same place again is just chosen; another place with the same name gets a number.
        assertEquals(6, s.withPlace(elad).places.size)
        assertEquals("אלעד 2", s.withPlace(elad.copy(latitude = 31.0)).city.name)
        // A built-in place found in the list isn't added twice.
        assertEquals(6, s.withPlace(Place("חיפה", 32.8191, 34.9984, ISRAEL_ZONE)).places.size)

        s = s.withoutPlace("אלעד")
        assertEquals("ירושלים", s.city.name)
        assertEquals(CITIES, s.places)
    }

    @Test
    fun missingPlaceFallsBackToJerusalem() {
        assertEquals("ירושלים", Settings(placeName = "באר שבע").city.name)
        assertEquals("חריש", Settings(placeName = "חריש").city.name)
    }

    @Test
    fun savedPlacesRoundTrip() {
        val places = listOf(
            SavedPlace("אלעד", 32.0501, 34.9522, "Asia/Jerusalem"),
            SavedPlace("New York", 40.7128, -74.006, "America/New_York"),
        )
        val back = SavedPlace.decode(SavedPlace.encode(places))
        assertEquals(places, back)
        assertEquals(ZoneId.of("America/New_York"), back[1].toPlace().zone)
        assertEquals(ISRAEL_ZONE, SavedPlace("x", 0.0, 0.0, "Not/AZone").toPlace().zone)
        assertTrue(SavedPlace.decode("not json").isEmpty())
        assertTrue(SavedPlace.decode(null).isEmpty())
    }

    @Test
    fun locationIsNamedByTheNearestLocality() {
        Localities.set(list)
        try {
            val s = Settings(useLocation = true, lastLatitude = 32.05, lastLongitude = 34.95)
            assertEquals("ליד אלעד", s.place.name)
        } finally {
            Localities.set(emptyList())
        }
    }

    @Test
    fun sampleTextHasNoDivineName() {
        val letters = SAMPLE_TEXT.filter { it in 'א'..'ת' }
        listOf("יהוה", "אדני", "אלהי", "אלוה").forEach { assertFalse(it in letters) }
    }
}
