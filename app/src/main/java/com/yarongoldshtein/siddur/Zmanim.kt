package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.ComprehensiveZmanimCalendar
import com.kosherjava.zmanim.util.GeoLocation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** A place to calculate zmanim for. */
data class Place(val name: String, val latitude: Double, val longitude: Double, val zone: ZoneId, val approximate: Boolean = false) {
    /** Jerusalem keeps Shushan Purim; about 6 km around the Old City counts. */
    val isJerusalem: Boolean get() = distanceKm(31.7767, 35.2345) < 6.0

    fun distanceKm(lat: Double, lon: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat - latitude)
        val dLon = Math.toRadians(lon - longitude)
        val a = Math.sin(dLat / 2).let { it * it } +
            Math.cos(Math.toRadians(latitude)) * Math.cos(Math.toRadians(lat)) * Math.sin(dLon / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(a))
    }
}

val ISRAEL_ZONE: ZoneId = ZoneId.of("Asia/Jerusalem")

/** The built-in places; the user can add more (see Places.kt). */
val CITIES = listOf(
    Place("ירושלים", 31.7780, 35.2354, ISRAEL_ZONE),
    Place("תל אביב", 32.0853, 34.7818, ISRAEL_ZONE),
    Place("חיפה", 32.7940, 34.9896, ISRAEL_ZONE),
    Place("אילת", 29.5577, 34.9519, ISRAEL_ZONE),
    Place("חריש", 32.4596, 35.0511, ISRAEL_ZONE),
)

/** How dawn and nightfall are calculated. */
enum class DawnMethod(val label: String) { DEGREES_16_1("16.1°"), MINUTES_72("72 דקות לפני הנץ") }
/** Whose end times for Shema and the morning prayer the home screen shows. */
enum class ShmaOpinion(val label: String, val short: String) { GRA("הגר\"א", "גר\"א"), MGA("מגן אברהם", "מג\"א") }
enum class NightMethod(val label: String) { DEGREES_8_5("8.5° (צאת הכוכבים)"), MINUTES_72("72 דקות אחרי השקיעה (ר\"ת)") }

data class Zman(val name: String, val time: ZonedDateTime?, val note: String? = null)

/** The day's zmanim, calculated from sea-level sunrise and sunset as most Israeli calendars do. */
class DayZmanim(val place: Place, val date: LocalDate, dawn: DawnMethod = DawnMethod.DEGREES_16_1, night: NightMethod = NightMethod.DEGREES_8_5) {
    private val calendar = ComprehensiveZmanimCalendar(GeoLocation(place.name, place.latitude, place.longitude, place.zone)).apply {
        setLocalDate(date)
        setUseElevation(false)
    }

    private fun Instant?.local(): ZonedDateTime? = this?.atZone(place.zone)

    val alos = (if (dawn == DawnMethod.DEGREES_16_1) calendar.alos16Point1Degrees else calendar.alos72Minutes).local()
    val misheyakir = calendar.misheyakir11Point5Degrees.local()
    val sunrise = calendar.seaLevelSunrise.local()
    val shmaMga = (if (dawn == DawnMethod.DEGREES_16_1) calendar.sofZmanShmaMGA16Point1Degrees else calendar.sofZmanShmaMGA72Minutes).local()
    val shmaGra = calendar.sofZmanShmaGRA.local()
    val tefilaMga = (if (dawn == DawnMethod.DEGREES_16_1) calendar.sofZmanTfilaMGA16Point1Degrees else calendar.sofZmanTfilaMGA72Minutes).local()
    val tefilaGra = calendar.sofZmanTfilaGRA.local()
    val chatzos = calendar.chatzosHayom.local()
    val minchaGedola = calendar.minchaGedolaGRA.local()
    val minchaKetana = calendar.minchaKetanaGRA.local()
    val plag = calendar.plagHaminchaGRA.local()
    val sunset = calendar.seaLevelSunset.local()
    val tzeis = (if (night == NightMethod.DEGREES_8_5) calendar.tzaisGeonim8Point5Degrees else calendar.tzais72Minutes).local()
    val chatzosHalayla = calendar.chatzosHalayla.local()

    val list: List<Zman> = listOf(
        Zman("עלות השחר", alos),
        Zman("משיכיר", misheyakir, "זמן טלית ותפילין"),
        Zman("הנץ החמה", sunrise),
        Zman("סוף זמן ק\"ש", shmaMga, "מגן אברהם"),
        Zman("סוף זמן ק\"ש", shmaGra, "הגר\"א"),
        Zman("סוף זמן תפילה", tefilaMga, "מגן אברהם"),
        Zman("סוף זמן תפילה", tefilaGra, "הגר\"א"),
        Zman("חצות היום", chatzos),
        Zman("מנחה גדולה", minchaGedola),
        Zman("מנחה קטנה", minchaKetana),
        Zman("פלג המנחה", plag),
        Zman("שקיעה", sunset),
        Zman("צאת הכוכבים", tzeis),
        Zman("חצות הלילה", chatzosHalayla),
    )

    /**
     * The service that fits [now]: Shacharit from dawn to midday, Mincha from midday
     * to sunset, and Arvit through the night.
     */
    fun serviceAt(now: ZonedDateTime): Service {
        val dawn = alos ?: sunrise
        return when {
            dawn != null && now.isBefore(dawn) -> Service.ARVIT
            chatzos != null && now.isBefore(chatzos) -> Service.SHACHARIT
            sunset != null && now.isBefore(sunset) -> Service.MINCHA
            else -> Service.ARVIT
        }
    }
}
