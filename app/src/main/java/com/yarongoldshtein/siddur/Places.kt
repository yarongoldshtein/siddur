package com.yarongoldshtein.siddur

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.time.ZoneId

/** A locality from the offline list, built by tools/build_places.py from OpenStreetMap. */
data class Locality(val name: String, val latitude: Double, val longitude: Double) {
    fun toPlace() = Place(name, latitude, longitude, ISRAEL_ZONE)
}

/** The offline list of Israeli localities in assets/places.json. */
object Localities {
    @Volatile var all: List<Locality> = emptyList()
        private set

    fun parse(json: String): List<Locality> = Json.parseToJsonElement(json).jsonArray.map {
        val a = it as JsonArray
        Locality(a[0].jsonPrimitive.content, a[1].jsonPrimitive.double, a[2].jsonPrimitive.double)
    }

    fun load(context: Context) {
        if (all.isEmpty()) all = parse(context.assets.open("places.json").bufferedReader().use { it.readText() })
    }

    /** For tests. */
    fun set(list: List<Locality>) {
        all = list
    }

    /** Matches for a search: whole name first, then names starting with it, then names containing it. */
    fun search(query: String, list: List<Locality> = all, limit: Int = 40): List<Locality> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        return list.mapNotNull { l ->
            val n = normalize(l.name)
            when {
                n == q -> 0
                n.startsWith(q) -> 1
                n.split(' ').any { it.startsWith(q) } -> 2
                q in n -> 3
                else -> null
            }?.let { it to l }
        }.sortedBy { it.first }.take(limit).map { it.second }
    }

    /** The nearest locality within [maxKm], for naming the phone's location. */
    fun nearest(latitude: Double, longitude: Double, list: List<Locality> = all, maxKm: Double = 5.0): Locality? =
        list.minByOrNull { it.toPlace().distanceKm(latitude, longitude) }
            ?.takeIf { it.toPlace().distanceKm(latitude, longitude) < maxKm }

    /**
     * Letters only, so "קרית"/"קריית", "תל אביב-יפו"/"תל אביב יפו" and nikkud or geresh don't matter;
     * final letters count as regular ones.
     */
    fun normalize(s: String): String = s
        .filter { it.isLetter() || it == ' ' || it == '-' }
        .replace('-', ' ')
        .replace(Regex(" +"), " ")
        .trim()
        .map { FINAL[it] ?: it }.joinToString("")
        .replace("יי", "י")
        .replace("וו", "ו")

    private val FINAL = mapOf('ך' to 'כ', 'ם' to 'מ', 'ן' to 'נ', 'ף' to 'פ', 'ץ' to 'צ')
}

/** A place the user added, as saved in the settings. */
@Serializable
data class SavedPlace(val name: String, val latitude: Double, val longitude: Double, val zone: String) {
    fun toPlace(): Place = Place(name, latitude, longitude, runCatching { ZoneId.of(zone) }.getOrDefault(ISRAEL_ZONE))

    companion object {
        fun of(place: Place) = SavedPlace(place.name, place.latitude, place.longitude, place.zone.id)

        private val json = Json { ignoreUnknownKeys = true }
        fun encode(list: List<SavedPlace>): String = json.encodeToString(list)
        fun decode(text: String?): List<SavedPlace> =
            text?.let { runCatching { json.decodeFromString<List<SavedPlace>>(it) }.getOrNull() } ?: emptyList()
    }
}

/** A name not yet used by [existing]: the same name, or with " 2", " 3"… */
fun uniqueName(name: String, existing: Collection<String>): String {
    if (name !in existing) return name
    var n = 2
    while ("$name $n" in existing) n++
    return "$name $n"
}
