package com.yarongoldshtein.siddur

/**
 * Writes the Divine Names as many siddurim print them: ה׳, אל-הים, אדו-ני, שד-י. אֵל and יָהּ stay as written.
 * The vowels tell a Name from an ordinary word (אֲדֹנָי from אֲדֹנִי, שַׁדַּי from שָׂדָי).
 */
object DivineName {
    /** A Hebrew word: letters and their marks; the maqaf and punctuation separate words. */
    private val WORD = Regex("[\\u05D0-\\u05EA\\u0591-\\u05BD\\u05BF\\u05C1\\u05C2\\u05C4\\u05C5\\u05C7]+")
    /** Prefix letters, with the Aramaic ד ("of", as in דַּיהֹוָה). */
    private const val PREFIX = "([והבלמשכד]*)"
    private val YHWH = Regex("${PREFIX}יהוה")
    /** The Name as some siddurim print it, יְיָ (or יי unpointed); not חַיַּי or יַיִן. */
    private val YY = Regex("${PREFIX}יי")
    private val ELOHIM = Regex("${PREFIX}אלה(ים|י|ינו|יך|יכם|יכן|יהם|יו|יה|ך|נו)")
    private val ELOAH = Regex("${PREFIX}אלוה")
    private val ADNY = Regex("${PREFIX}אדני")
    private val SHADAI = Regex("${PREFIX}שדי")

    private const val KAMATZ = 'ָ'
    private const val SHEVA = "ְ"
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
        YY.matchEntire(bare)?.let {
            val k = prefix(it)
            if (ls[k].marks in setOf("", SHEVA) && ls[k + 1].marks in setOf("", KAMATZ.toString())) return join(ls.take(k)) + "ה׳"
        }
        ELOHIM.matchEntire(bare)?.let { val k = prefix(it) + 2; return join(ls.take(k)) + "-" + join(ls.drop(k)) }
        ELOAH.matchEntire(bare)?.let { val k = prefix(it) + 3; return join(ls.take(k)) + "-" + join(ls.drop(k)) }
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
