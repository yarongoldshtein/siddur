package com.yarongoldshtein.siddur

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZoneId

enum class ThemeMode(val label: String) { SYSTEM("לפי הטלפון"), LIGHT("בהיר"), DARK("כהה") }
enum class TextFont(val label: String) { SERIF("סידור (עם תגים)"), SANS("פשוט") }

data class Settings(
    val welcomeSeen: Boolean = false,
    val textScale: Float = 1.15f,
    val font: TextFont = TextFont.SERIF,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val keepScreenOn: Boolean = true,
    /** Off: every day-dependent part is shown, labeled. */
    val autoInsertions: Boolean = true,
    val showNotes: Boolean = false,
    val gender: Gender = Gender.MALE,
    val inIsrael: Boolean = true,
    /** Use the phone's approximate location; otherwise [cityIndex]. */
    val useLocation: Boolean = false,
    val cityIndex: Int = 0,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val dawn: DawnMethod = DawnMethod.DEGREES_16_1,
    val night: NightMethod = NightMethod.DEGREES_8_5,
) {
    val city: Place get() = CITIES.getOrElse(cityIndex) { CITIES[0] }

    /** The place zmanim are calculated for. */
    val place: Place
        get() {
            val lat = lastLatitude
            val lon = lastLongitude
            if (!useLocation || lat == null || lon == null) return city
            val nearest = CITIES.minBy { it.distanceKm(lat, lon) }
            val name = if (nearest.distanceKm(lat, lon) < 15) "ליד ${nearest.name}" else "המיקום שלי"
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
            textScale = prefs.getFloat("textScale", d.textScale),
            font = enum("font", TextFont.entries.toTypedArray(), d.font),
            theme = enum("theme", ThemeMode.entries.toTypedArray(), d.theme),
            keepScreenOn = prefs.getBoolean("keepScreenOn", d.keepScreenOn),
            autoInsertions = prefs.getBoolean("autoInsertions", d.autoInsertions),
            showNotes = prefs.getBoolean("showNotes", d.showNotes),
            gender = enum("gender", Gender.entries.toTypedArray(), d.gender),
            inIsrael = prefs.getBoolean("inIsrael", d.inIsrael),
            useLocation = prefs.getBoolean("useLocation", d.useLocation),
            cityIndex = prefs.getInt("cityIndex", d.cityIndex),
            lastLatitude = prefs.getString("lastLatitude", null)?.toDoubleOrNull(),
            lastLongitude = prefs.getString("lastLongitude", null)?.toDoubleOrNull(),
            dawn = enum("dawn", DawnMethod.entries.toTypedArray(), d.dawn),
            night = enum("night", NightMethod.entries.toTypedArray(), d.night),
        )
    }

    fun update(change: (Settings) -> Settings) {
        val s = change(_settings.value)
        _settings.value = s
        prefs.edit()
            .putBoolean("welcomeSeen", s.welcomeSeen)
            .putFloat("textScale", s.textScale)
            .putString("font", s.font.name)
            .putString("theme", s.theme.name)
            .putBoolean("keepScreenOn", s.keepScreenOn)
            .putBoolean("autoInsertions", s.autoInsertions)
            .putBoolean("showNotes", s.showNotes)
            .putString("gender", s.gender.name)
            .putBoolean("inIsrael", s.inIsrael)
            .putBoolean("useLocation", s.useLocation)
            .putInt("cityIndex", s.cityIndex)
            .putString("lastLatitude", s.lastLatitude?.toString())
            .putString("lastLongitude", s.lastLongitude?.toString())
            .putString("dawn", s.dawn.name)
            .putString("night", s.night.name)
            .apply()
    }

    /** Where the user stopped in a service: the item index, kept for 3 hours. */
    fun savePosition(service: Service, index: Int, offset: Int) {
        prefs.edit()
            .putInt("pos_${service.id}", index)
            .putInt("off_${service.id}", offset)
            .putLong("at_${service.id}", System.currentTimeMillis())
            .apply()
    }

    fun position(service: Service): Pair<Int, Int>? {
        val at = prefs.getLong("at_${service.id}", 0)
        if (System.currentTimeMillis() - at > POSITION_KEEP_MS) return null
        return prefs.getInt("pos_${service.id}", 0) to prefs.getInt("off_${service.id}", 0)
    }

    companion object {
        const val POSITION_KEEP_MS = 3 * 60 * 60 * 1000L

        @Volatile private var instance: SettingsStore? = null
        fun get(context: Context): SettingsStore = instance ?: synchronized(this) {
            instance ?: SettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
