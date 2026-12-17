package com.yarongoldshtein.siddur

import android.content.Context
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The prayer text of one nusach, built by a script in tools/ into assets/siddur_<nusach>.json. */
@Serializable
data class Siddur(val services: List<ServiceText>) {
    fun service(service: Service): ServiceText = services.first { it.id == service.id }

    companion object {
        private val cached = mutableMapOf<Nusach, Siddur>()

        fun parse(json: String): Siddur = Json { ignoreUnknownKeys = true }.decodeFromString(serializer(), json)

        fun get(context: Context, nusach: Nusach): Siddur = synchronized(this) {
            cached.getOrPut(nusach) { parse(context.assets.open(nusach.asset).bufferedReader().use { it.readText() }) }
        }
    }
}

@Serializable
data class ServiceText(val id: String, val title: String, val parts: List<Part>)

@Serializable
data class Part(
    val title: String,
    val items: List<Item>,
    @SerialName("c") val cond: String? = null,
    /** 1: said only with a minyan, as a Kaddish or the Torah reading. */
    @SerialName("m") val minyan: Int = 0,
)

@Serializable
data class Item(
    @SerialName("k") val kind: String,
    @SerialName("t") val text: String,
    @SerialName("c") val cond: String? = null,
    /** An alternative version of ordinary text: shown or hidden, but never labeled. */
    @SerialName("q") val quiet: Int = 0,
    /** Shown only on its own day, even when every day-dependent passage is shown: a Torah reading, a Hoshana. */
    @SerialName("x") val onlyWhenSaid: Int = 0,
    /** Extra space above: where the chazan's parts (ברכו, קדיש, חזרת הש"ץ) meet what everyone says. */
    @SerialName("g") val gap: Int = 0,
    /** 1: said only with a minyan (Kaddish, ברכו, the repetition); 2: only by one praying alone. */
    @SerialName("m") val minyan: Int = 0,
) {
    val isPrayer get() = kind == "p"
    val isHeading get() = kind == "h"
    val isInstruction get() = kind == "i"
    val isNote get() = kind == "n"
}

enum class Nusach(val asset: String, val label: String) {
    SEFARD("siddur_sefard.json", "ספרד"),
    ASHKENAZ("siddur_ashkenaz.json", "אשכנז"),
    MIZRACH("siddur_mizrach.json", "עדות המזרח"),
}

/** The three weekday services, then the blessings said at other times (by the Hebrew day, from sunset the next one). */
enum class Service(val id: String, val title: String, val isBlessing: Boolean = false) {
    SHACHARIT("shacharit", "שחרית"),
    MINCHA("mincha", "מנחה"),
    ARVIT("arvit", "ערבית"),
    BIRKAT_HAMAZON("birkat_hamazon", "ברכת המזון", true),
    MEEIN_SHALOSH("meein_shalosh", "ברכה מעין שלוש", true),
    BOREI_NEFASHOT("borei_nefashot", "בורא נפשות", true),
    ASHER_YATZAR("asher_yatzar", "אשר יצר", true),
    TEFILAT_HADERECH("tefilat_haderech", "תפילת הדרך", true),
    ;

    companion object {
        val prayers: List<Service> = entries.filterNot { it.isBlessing }
        val blessings: List<Service> = entries.filter { it.isBlessing }
    }
}
