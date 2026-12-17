package com.yarongoldshtein.siddur

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZoneId

enum class ThemeMode(val label: String) { SYSTEM("לפי הטלפון"), LIGHT("בהיר"), DARK("כהה") }
enum class TextFont(val label: String) { SERIF("סידור (עם תגים)"), SANS("פשוט") }

data class Settings(
    val welcomeSeen: Boolean = false,
    val nusach: Nusach = Nusach.SEFARD,
    val textScale: Float = 1.15f,
    val font: TextFont = TextFont.SERIF,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val keepScreenOn: Boolean = true,
    /** Off: every day-dependent part is shown, labeled. */
    val autoInsertions: Boolean = true,
    val showNotes: Boolean = false,
    /** Show the Divine Names censored (ה׳, אל-הים…), as some siddurim print them. */
    val censorName: Boolean = false,
    /** Praying alone: no Kaddish, ברכו, repetition of the Amidah or Torah reading. */
    val alone: Boolean = false,
    val inIsrael: Boolean = true,
    /** Use the phone's approximate location; otherwise the place named [placeName]. */
    val useLocation: Boolean = false,
    val placeName: String = CITIES[0].name,
    /** Places the user added, after the built-in [CITIES]. */
    val customPlaces: List<SavedPlace> = emptyList(),
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val dawn: DawnMethod = DawnMethod.DEGREES_16_1,
    val night: NightMethod = NightMethod.DEGREES_8_5,
    val shmaOpinion: ShmaOpinion = ShmaOpinion.GRA,
) {
    /** The built-in places, then the added ones. */
    val places: List<Place> get() = CITIES + customPlaces.map { it.toPlace() }

    /** The chosen place; Jerusalem if it no longer exists. */
    val city: Place get() = places.firstOrNull { it.name == placeName } ?: CITIES[0]

    fun isCustom(name: String): Boolean = customPlaces.any { it.name == name }

    /** Adds [place] (under a name not yet used) and chooses it; a place already in the list is just chosen. */
    fun withPlace(place: Place): Settings {
        places.firstOrNull { it.name == place.name.trim() && it.distanceKm(place.latitude, place.longitude) < 3 }
            ?.let { return copy(placeName = it.name, useLocation = false) }
        val name = uniqueName(place.name.trim(), places.map { it.name })
        return copy(customPlaces = customPlaces + SavedPlace.of(place.copy(name = name)), placeName = name, useLocation = false)
    }

    /** Removes an added place; if it was chosen, Jerusalem is chosen instead. */
    fun withoutPlace(name: String): Settings = copy(
        customPlaces = customPlaces.filterNot { it.name == name },
        placeName = if (placeName == name) CITIES[0].name else placeName,
    )

    /** The place zmanim are calculated for. */
    val place: Place
        get() {
            val lat = lastLatitude
            val lon = lastLongitude
            if (!useLocation || lat == null || lon == null) return city
            val near = Localities.nearest(lat, lon)?.name
                ?: CITIES.minBy { it.distanceKm(lat, lon) }.takeIf { it.distanceKm(lat, lon) < 15 }?.name
            val name = if (near != null) "ליד $near" else "המיקום שלי"
            return Place(name, lat, lon, ZoneId.systemDefault(), approximate = true)
        }
}

/** Settings and reading positions, saved in SharedPreferences. */
class SettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("siddur", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<Settings> = _settings

    private fun load(): Settings {
        val d = Settings()
        fun <E : Enum<E>> enum(key: String, values: Array<E>, default: E) =
            values.firstOrNull { it.name == prefs.getString(key, null) } ?: default
        return Settings(
            welcomeSeen = prefs.getBoolean("welcomeSeen", d.welcomeSeen),
            nusach = enum("nusach", Nusach.entries.toTypedArray(), d.nusach),
            textScale = prefs.getFloat("textScale", d.textScale),
            font = enum("font", TextFont.entries.toTypedArray(), d.font),
            theme = enum("theme", ThemeMode.entries.toTypedArray(), d.theme),
            keepScreenOn = prefs.getBoolean("keepScreenOn", d.keepScreenOn),
            autoInsertions = prefs.getBoolean("autoInsertions", d.autoInsertions),
            showNotes = prefs.getBoolean("showNotes", d.showNotes),
            censorName = prefs.getBoolean("censorName", d.censorName),
            alone = prefs.getBoolean("alone", d.alone),
            inIsrael = prefs.getBoolean("inIsrael", d.inIsrael),
            useLocation = prefs.getBoolean("useLocation", d.useLocation),
            placeName = prefs.getString("placeName", null) ?: d.placeName,
            customPlaces = SavedPlace.decode(prefs.getString("customPlaces", null)),
            lastLatitude = prefs.getString("lastLatitude", null)?.toDoubleOrNull(),
            lastLongitude = prefs.getString("lastLongitude", null)?.toDoubleOrNull(),
            dawn = enum("dawn", DawnMethod.entries.toTypedArray(), d.dawn),
            night = enum("night", NightMethod.entries.toTypedArray(), d.night),
            shmaOpinion = enum("shmaOpinion", ShmaOpinion.entries.toTypedArray(), d.shmaOpinion),
        )
    }

    fun update(change: (Settings) -> Settings) {
        val s = change(_settings.value)
        _settings.value = s
        prefs.edit()
            .putBoolean("welcomeSeen", s.welcomeSeen)
            .putString("nusach", s.nusach.name)
            .putFloat("textScale", s.textScale)
            .putString("font", s.font.name)
            .putString("theme", s.theme.name)
            .putBoolean("keepScreenOn", s.keepScreenOn)
            .putBoolean("autoInsertions", s.autoInsertions)
            .putBoolean("showNotes", s.showNotes)
            .putBoolean("censorName", s.censorName)
            .putBoolean("alone", s.alone)
            .putBoolean("inIsrael", s.inIsrael)
            .putBoolean("useLocation", s.useLocation)
            .putString("placeName", s.placeName)
            .putString("customPlaces", SavedPlace.encode(s.customPlaces))
            .remove("cityIndex")
            .putString("lastLatitude", s.lastLatitude?.toString())
            .putString("lastLongitude", s.lastLongitude?.toString())
            .putString("dawn", s.dawn.name)
            .putString("shmaOpinion", s.shmaOpinion.name)
            .putString("night", s.night.name)
            .apply()
    }

    /** Where the user stopped in a service of a nusach: the item index, kept for 3 hours. */
    fun savePosition(nusach: Nusach, service: Service, index: Int, offset: Int) {
        val key = positionKey(nusach, service)
        prefs.edit()
            .putInt("pos_$key", index)
            .putInt("off_$key", offset)
            .putLong("at_$key", System.currentTimeMillis())
            .apply()
    }

    fun position(nusach: Nusach, service: Service): Pair<Int, Int>? {
        val key = positionKey(nusach, service)
        val at = prefs.getLong("at_$key", 0)
        if (System.currentTimeMillis() - at > POSITION_KEEP_MS) return null
        return prefs.getInt("pos_$key", 0) to prefs.getInt("off_$key", 0)
    }

    /** Sefard keeps the keys of the versions before there was a choice of nusach. */
    private fun positionKey(nusach: Nusach, service: Service) =
        if (nusach == Nusach.SEFARD) service.id else "${nusach.name.lowercase()}_${service.id}"

    companion object {
        const val POSITION_KEEP_MS = 3 * 60 * 60 * 1000L

        @Volatile private var instance: SettingsStore? = null
        fun get(context: Context): SettingsStore = instance ?: synchronized(this) {
            instance ?: SettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
