package com.yarongoldshtein.siddur

/** One line on the prayer screen. */
sealed interface Row {
    /** Position of the item in the whole service, the same on every day; used to restore the reading position. */
    val ordinal: Int

    data class PartTitle(override val ordinal: Int, val title: String, val label: String?, val on: Boolean) : Row
    data class Text(override val ordinal: Int, val item: Item, val label: String?, val on: Boolean, val gap: Boolean = false) : Row

    /** In place of a passage said on most weekdays and left out today: what is left out, and why. */
    data class Skipped(override val ordinal: Int, val text: String) : Row
}

data class TocEntry(val title: String, val row: Int)

/** The lines of a service for one day, and its table of contents. */
class PrayerContent(
    text: ServiceText,
    private val rules: DayRules,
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
            if (alone && part.minyan == 1) continue
            if (!partOn && autoInsertions) {
                skipped(part.cond, null)?.let { rows.addSkipped(partStart, it) }
                continue
            }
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
                if (!on && (autoInsertions || item.onlyWhenSaid == 1)) {
                    if (autoInsertions && item.isPrayer) skipped(item.cond, item.text)?.let { rows.addSkipped(partStart + 1 + i, it) }
                    return@forEachIndexed
                }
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

    /**
     * The line shown instead of a hidden part or prayer that is left out only because today is not an
     * ordinary weekday, or null. [text]: the prayer's, to name it; null for a whole part (Tachanun).
     */
    private fun skipped(cond: String?, text: String?): String? {
        if (cond == null || rules.service.isBlessing) return null
        val terms = cond.split('&')
        val flag = terms.firstOrNull { it in SKIPPABLE && !rules.isOn(it) } ?: return null
        if (terms.any { it != flag && !rules.isOn(it) }) return null // not said today for another reason too
        val name = when {
            flag == "MIZMOR_LETODA" -> "\"מזמור לתודה\""
            flag == "LAMNATZEACH" -> "\"למנצח\""
            text == null -> "תחנון"
            else -> "\"${prayerName(text)}\""
        }
        return "היום לא אומרים $name – ${rules.skipReason}"
    }

    /** Consecutive hidden passages left out for the same reason get one line. */
    private fun MutableList<Row>.addSkipped(ordinal: Int, text: String) {
        if ((lastOrNull() as? Row.Skipped)?.text != text) add(Row.Skipped(ordinal, text))
    }
}

private val SKIPPABLE = setOf("TACHANUN", "LAMNATZEACH", "MIZMOR_LETODA")

/** The opening words prayers said only on days of Tachanun are known by. */
private val PRAYER_NAMES = listOf(
    "אל ארך" to "אל ארך אפיים",
    "יהי רצון" to "יהי רצון",
    "אחינו" to "אחינו כל בית ישראל",
    "רבונו של עולם" to "רבונו של עולם",
    "תפלה לדוד" to "תפילה לדוד",
    "למנצח" to "למנצח",
)

/** A prayer's name from its opening words, without vowels and references. */
fun prayerName(html: String): String {
    val words = plainText(html).replace('\u05BE', ' ').replace(Regex("\\([^)]*\\)"), " ")
        .replace(Regex("[\\u0591-\\u05C7]"), "").split(Regex("[^א-ת]+")).filter { it.isNotEmpty() }
    val opening = words.take(3).joinToString(" ")
    return PRAYER_NAMES.firstOrNull { opening.startsWith(it.first) }?.second ?: words.take(2).joinToString(" ")
}
