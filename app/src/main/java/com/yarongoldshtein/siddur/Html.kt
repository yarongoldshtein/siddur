package com.yarongoldshtein.siddur

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em

/**
 * Turns the few tags the prayer text uses (<b>, <small>, <big>) into styled text.
 * Anything else is dropped, so the text can't contain links or markup.
 */
fun styledText(html: String, smallColor: Color): AnnotatedString = buildAnnotatedString {
    val tag = Regex("<(/?)(b|small|big)>|<[^>]*>")
    var bold = 0
    var small = 0
    var big = 0
    var last = 0
    fun flush(end: Int) {
        if (end <= last) return
        val text = decode(html.substring(last, end))
        val style = SpanStyle(
            fontWeight = if (bold > 0 || big > 0) FontWeight.Bold else null,
            fontSize = when {
                small > 0 -> 0.78.em
                big > 0 -> 1.15.em
                else -> androidx.compose.ui.unit.TextUnit.Unspecified
            },
            color = if (small > 0) smallColor else Color.Unspecified,
        )
        pushStyle(style)
        append(text)
        pop()
    }
    for (m in tag.findAll(html)) {
        flush(m.range.first)
        last = m.range.last + 1
        val closing = m.groupValues[1] == "/"
        val delta = if (closing) -1 else 1
        when (m.groupValues[2]) {
            "b" -> bold = maxOf(0, bold + delta)
            "small" -> small = maxOf(0, small + delta)
            "big" -> big = maxOf(0, big + delta)
        }
    }
    flush(html.length)
}

private val INLINE = Regex("<if c=\"([^\"]+)\">(.*?)</if>", RegexOption.DOT_MATCHES_ALL)
private val INLINE_LABEL = mapOf("AYT" to "בעשי\"ת", "SHABBAT" to "בשבת", "YOM_TOV" to "ביו\"ט", "SUKKOT" to "בסוכה")

/**
 * Words said only on some days in the middle of a sentence (<if c="AYT">הַשָּׁלוֹם</if>, and the words they replace
 * as <if c="!AYT">): kept on those days and dropped on the others. With [all], as a printed siddur shows them:
 * the usual words, and the added ones in parentheses with a small label.
 */
fun resolveInline(html: String, all: Boolean, isOn: (String) -> Boolean): String {
    if (!html.contains("<if ")) return html
    return INLINE.replace(html) { m ->
        val cond = m.groupValues[1]
        val text = m.groupValues[2]
        when {
            all && cond.startsWith("!") -> text
            all -> " (<small>${INLINE_LABEL[cond].orEmpty()}</small> $text) "
            isOn(cond) -> text
            else -> ""
        }
    }.replace(Regex(" {2,}"), " ").replace(" :", ":").replace(" )", ")")
}

/** Text without tags, for search and tests. */
fun plainText(html: String): String = decode(html.replace(Regex("<[^>]*>"), ""))

private fun decode(s: String) = s
    .replace("&nbsp;", " ")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&amp;", "&")
