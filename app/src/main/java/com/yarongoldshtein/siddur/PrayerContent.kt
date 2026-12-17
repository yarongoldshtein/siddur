package com.yarongoldshtein.siddur

/** One line on the prayer screen. */
sealed interface Row {
    /** Position of the item in the whole service, the same on every day; used to restore the reading position. */
    val ordinal: Int

    data class PartTitle(override val ordinal: Int, val title: String, val label: String?, val on: Boolean) : Row
    data class Text(override val ordinal: Int, val item: Item, val label: String?, val on: Boolean, val gap: Boolean = false) : Row
}

data class TocEntry(val title: String, val row: Int)

/** The lines of a service for one day, and its table of contents. */
class PrayerContent(
    text: ServiceText,
    rules: DayRules,
    autoInsertions: Boolean,
    showNotes: Boolean,
    /** Show the Divine Names censored, in the text, the titles and the table of contents. */
    censorName: Boolean = false,
    /** Praying alone: without what is said only with a minyan. */
    alone: Boolean = false,
) {
    val rows: List<Row>
    val toc: List<TocEntry>

    init {
        val rows = mutableListOf<Row>()
        val toc = mutableListOf<TocEntry>()
        var ordinal = 0
        for (part in text.parts) {
            val partOn = rules.isOn(part.cond)
            val partStart = ordinal
            ordinal += part.items.size + 1
            if (!partOn && autoInsertions) continue
            if (alone && part.minyan == 1) continue
            val title = if (censorName) DivineName.censor(part.title) else part.title
            toc += TocEntry(title, rows.size)
            // No label that only repeats the title, as in "הלל" or "מוסף לראש חודש".
            val partLabel = rules.label(part.cond)?.takeUnless { part.title.contains(it) }
            rows += Row.PartTitle(partStart, title, partLabel, partOn)
            var gap = false // the title already leaves room; a hidden item passes its space to the next one
            part.items.forEachIndexed { i, item ->
                if (item.gap == 1 && rows.last() !is Row.PartTitle) gap = true
                if (item.isNote && !showNotes) return@forEachIndexed
                if (item.minyan == (if (alone) 1 else 2)) return@forEachIndexed
                val on = partOn && rules.isOn(item.cond)
                if (!on && (autoInsertions || item.onlyWhenSaid == 1)) return@forEachIndexed
                val label = if (item.quiet == 1 || item.isHeading) null else rules.label(item.cond)
                val text = resolveInline(item.text, all = !autoInsertions) { rules.isOn(it) }
                val shown = item.copy(text = if (censorName) DivineName.censor(text) else text)
                rows += Row.Text(partStart + 1 + i, shown, label, on, gap)
                gap = false
            }
        }
        this.rows = rows
        this.toc = toc
    }

    /** The row to scroll to for a saved [ordinal]: the same item, or the next one shown today. */
    fun rowFor(ordinal: Int): Int = rows.indexOfFirst { it.ordinal >= ordinal }.takeIf { it >= 0 } ?: 0
}
