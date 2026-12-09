package com.yarongoldshtein.siddur

import android.content.Context
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The prayer text of one nusach, built by a script in tools/ into assets/siddur_<nusach>.json. */
@Serializable
data class Siddur(val sources: List<Source>, val services: List<ServiceText>) {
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
data class Source(val title: String, val license: String, val url: String, val parts: String)

@Serializable
data class ServiceText(val id: String, val title: String, val parts: List<Part>)

@Serializable
data class Part(val title: String, val items: List<Item>, @SerialName("c") val cond: String? = null)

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

enum class Service(val id: String, val title: String) {
    SHACHARIT("shacharit", "שחרית"),
    MINCHA("mincha", "מנחה"),
    ARVIT("arvit", "ערבית"),
}
