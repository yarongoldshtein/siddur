package com.yarongoldshtein.siddur

/**
 * Writes the Divine Names as many siddurim print them: ה׳, אלוקים, קל, קה, אדו-ני, שד-י.
 * The vowels tell a Name from an ordinary word (אֵל from אֶל, אֲדֹנָי from אֲדֹנִי, יָהּ from הָיָה).
 */
object DivineName {
    /** A Hebrew word: letters and their marks; the maqaf and punctuation separate words. */
    private val WORD = Regex("[\\u05D0-\\u05EA\\u0591-\\u05BD\\u05BF\\u05C1\\u05C2\\u05C4\\u05C5\\u05C7]+")
    /** Prefix letters, with the Aramaic ד ("of", as in דַּיהֹוָה). */
    private const val PREFIX = "([והבלמשכד]*)"
    private val YHWH = Regex("${PREFIX}יהוה")
    private val ELOHIM = Regex("${PREFIX}אלה(ים|י|ינו|יך|יכם|יכן|יהם|יו|יה|ך|נו)")
    private val ELOAH = Regex("${PREFIX}אלוה")
    private val EL = Regex("${PREFIX}אל")
    /** At most one prefix: שִׁבְיָהּ ("her captivity") is not the Name. */
    private val YAH = Regex("([ובלכ]?)יה|הללויה")
    private val ADNY = Regex("${PREFIX}אדני")
    private val SHADAI = Regex("${PREFIX}שדי")

    private const val TSERE = 'ֵ'
    private const val KAMATZ = 'ָ'
    private const val DAGESH = 'ּ'
    private const val SHIN_DOT = 'ׁ'

    /** Text with every Divine Name censored; markup and everything else is kept. */
    fun censor(text: String): String = WORD.replace(text) { censorWord(it.value) }

    private class Letter(var c: Char, val marks: String)

    private fun letters(word: String): List<Letter> {
        val out = mutableListOf<Letter>()
        val lead = StringBuilder()
        var i = 0
        while (i < word.length) {
            val c = word[i++]
            if (c in 'א'..'ת') {
                val marks = StringBuilder()
                while (i < word.length && word[i] !in 'א'..'ת') marks.append(word[i++])
                out += Letter(c, marks.toString())
            } else {
                lead.append(c) // marks before any letter: not a word to change
            }
        }
        return if (lead.isEmpty()) out else emptyList()
    }

    private fun join(ls: List<Letter>) = ls.joinToString("") { it.c + it.marks }

    fun censorWord(word: String): String {
        val ls = letters(word)
        if (ls.isEmpty()) return word
        val bare = ls.joinToString("") { it.c.toString() }
        fun prefix(m: MatchResult) = m.groupValues[1].length

        YHWH.matchEntire(bare)?.let { return join(ls.take(prefix(it))) + "ה׳" }
        ELOHIM.matchEntire(bare)?.let { ls[prefix(it) + 2].c = 'ק'; return join(ls) }
        ELOAH.matchEntire(bare)?.let { ls[prefix(it) + 3].c = 'ק'; return join(ls) }
        EL.matchEntire(bare)?.let {
            val k = prefix(it)
            if (TSERE in ls[k].marks) { ls[k].c = 'ק'; return join(ls) }
        }
        YAH.matchEntire(bare)?.let {
            if (DAGESH in ls.last().marks && KAMATZ in ls[ls.size - 2].marks) { ls[ls.size - 2].c = 'ק'; return join(ls) }
        }
        ADNY.matchEntire(bare)?.let {
            val k = prefix(it)
            if (KAMATZ in ls[k + 2].marks) return join(ls.take(k + 2)) + "-" + join(ls.drop(k + 2))
        }
        SHADAI.matchEntire(bare)?.let {
            val k = prefix(it)
            if (SHIN_DOT in ls[k].marks && DAGESH in ls[k + 1].marks) return join(ls.take(k + 1)) + "-" + join(ls.drop(k + 1))
        }
        return word
    }
}
