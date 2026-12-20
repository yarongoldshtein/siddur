package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import com.kosherjava.zmanim.hebrewcalendar.TefilaRules
import java.time.LocalDate
import java.time.LocalTime

/**
 * Which day-dependent parts of a service are said on a given day.
 *
 * [date] is the civil date whose Hebrew day the prayer belongs to: for Arvit that is
 * usually tomorrow, since the Hebrew day starts in the evening (see [prayerDate]).
 */
class DayRules(
    val date: LocalDate,
    val service: Service,
    val inIsrael: Boolean = true,
    /** Jerusalem keeps Purim on 15 Adar (Shushan Purim). */
    val jerusalem: Boolean = false,
) {
    val calendar: JewishCalendar = jewishCalendar(date)
    private val rules = TefilaRules()

    private fun jewishCalendar(d: LocalDate): JewishCalendar {
        // Not inside apply {}: there, inIsrael would mean the calendar's own field.
        val calendar = JewishCalendar(d)
        calendar.setInIsrael(inIsrael)
        calendar.setIsMukafChoma(jerusalem)
        return calendar
    }

    private val month = calendar.jewishMonth
    private val day = calendar.jewishDayOfMonth
    private val dayOfWeek = calendar.dayOfWeek // 1 = Sunday … 7 = Shabbat
    private val previousDay = jewishCalendar(date.minusDays(1))

    /** Shabbat or a festival: the weekday services don't apply. */
    val isShabbatOrYomTov: Boolean = calendar.isAssurBemelacha

    val flags: Set<String> = buildSet {
        val ayt = calendar.isAseresYemeiTeshuva
        if (ayt) add("AYT")
        if (rules.isMashivHaruachRecited(calendar)) add("MASHIV")
        if (rules.isMoridHatalRecited(calendar)) add("MORID_TAL")
        if (rules.isVeseinTalUmatarRecited(calendar)) add("TAL_UMATAR")
        if (rules.isVeseinBerachaRecited(calendar)) add("BERACHA")

        val rc = calendar.isRoshChodesh
        if (rc) add("RC")
        if (cholHamoed) add("CHOL_HAMOED")
        if (!inIsrael) add("DIASPORA")
        if (rules.isYaalehVeyavoRecited(calendar)) add("YAALEH")
        if (cholHamoed && month == JewishDate.NISSAN) add("PESACH")
        if (cholHamoed && month == JewishDate.TISHREI) add("SUKKOT")

        val chanukah = calendar.isChanukah
        val purim = calendar.isPurim
        if (chanukah) add("CHANUKAH")
        if (purim) add("PURIM")
        if (rules.isAlHanissimRecited(calendar)) add("ALHANISSIM")

        val fast = calendar.isTaanis && !calendar.isYomTov
        if (fast) add("FAST")
        if (calendar.isTishaBav) add("TISHA_BAV")

        val tachanun = when (service) {
            Service.SHACHARIT -> rules.isTachanunRecitedShacharis(calendar)
            Service.MINCHA -> rules.isTachanunRecitedMincha(calendar)
            Service.ARVIT -> false
            else -> rules.isTachanunRecitedShacharis(calendar) // the blessings: whether it is a day of Tachanun
        }
        if (tachanun) add("TACHANUN")
        if ((ayt || fast) && tachanun) add("AVINU_MALKEINU")

        val monThu = dayOfWeek == 2 || dayOfWeek == 5
        if (monThu) add("MON_THU")
        if (service == Service.SHACHARIT && (monThu || rc || chanukah || purim || fast || cholHamoed)) add("TORAH")
        if (service == Service.MINCHA && fast) add("TORAH")
        readingKey?.let { key ->
            when {
                key.startsWith("SUK") -> add(if (inIsrael) "R_SUKI$day" else "R_SUKD$day")
                else -> key.split('+').forEach { add("R_$it") }
            }
        }
        if (service == Service.SHACHARIT && rules.isHallelRecited(calendar)) {
            add("HALLEL")
            if (rules.isHallelShalemRecited(calendar)) add("HALLEL_SHALEM")
        }
        if (service == Service.SHACHARIT && (rc || cholHamoed)) add("MUSSAF")
        if (service == Service.SHACHARIT && month == JewishDate.TISHREI && cholHamoed) {
            add("HOSHANOT")
            if (calendar.isHoshanaRabba) add("HOSHANA_RABBA") else hoshana()?.let { add("HOSH$it") }
            // The day's sacrifice in Mussaf; outside Israel the day in doubt too.
            add("SKORBAN${day - 14}")
            if (!inIsrael) add("SKORBAN${day - 15}")
        }
        if (dayOfWeek in 1..6) add("DOW$dayOfWeek")
        if (month == JewishDate.ELUL || (month == JewishDate.TISHREI && day <= 21)) add("ELUL")
        if (rules.isMizmorLesodaRecited(calendar)) add("MIZMOR_LETODA")
        if (!isPurimDay && !rc && !chanukah && !cholHamoed && !calendar.isTishaBav && !calendar.isYomTov &&
            !(month == JewishDate.NISSAN && day == 14) && !(month == JewishDate.TISHREI && day == 9)
        ) add("LAMNATZEACH")

        if (service == Service.ARVIT) {
            val omer = calendar.dayOfOmer
            if (omer > 0) {
                add("OMER")
                add("OMER$omer")
            }
            if (previousDay.dayOfWeek == 7) add("MOTZASH")
            if (previousDay.isAssurBemelacha) add("HAVDALAH")
        }

        if (service.isBlessing) {
            val shabbat = dayOfWeek == 7
            val yomTov = calendar.isYomTovAssurBemelacha
            val roshHashana = calendar.isRoshHashana
            val sheminiAtzeret = calendar.isShminiAtzeres || calendar.isSimchasTorah
            val festival = calendar.isPesach || calendar.isShavuos || calendar.isSuccos || sheminiAtzeret
            if (shabbat) add("SHABBAT")
            if (yomTov) add("YOM_TOV")
            if (!tachanun) add("NO_TACHANUN")
            if (roshHashana) add("ROSH_HASHANA")
            if (calendar.isPesach) add("CHAG_PESACH")
            if (calendar.isShavuos) add("SHAVUOT")
            if (calendar.isSuccos) add("CHAG_SUKKOT")
            if (sheminiAtzeret) add("SHEMINI_ATZERET")
            if (festival) add("MOADIM")
            if (rc || festival || roshHashana) add("YAALEH_MEAL")
            if (shabbat || rc || yomTov) add("FORGOT")
            val mussaf = shabbat || yomTov || rc || cholHamoed
            if (mussaf) add("MIGDOL")
            if (mussaf || previousDay.dayOfWeek == 7 || purim) add("MIGDOL_EM")
            // Which food ברכה מעין שלוש is over: every version is shown, each with its label.
            addAll(listOf("OVER_MEZONOT", "OVER_WINE", "OVER_FRUIT", "OVER_BOTH"))
        }
    }

    /**
     * Today's Shacharit Torah reading, or null: P1..P54 for the start of the parasha on Monday and
     * Thursday, RC, CHn (day n of Chanukah), RC+CHn, PURIM, FAST, TB (Tisha B'Av), PES1..PES5 for
     * Chol HaMoed Pesach, and for Chol HaMoed Sukkot SUK and the day whose sacrifice each of the four
     * aliyot reads. The same keys as tools/hebcal_reference.py.
     */
    val readingKey: String?
        get() {
            if (service != Service.SHACHARIT || isShabbatOrYomTov) return null
            val rc = calendar.isRoshChodesh
            return when {
                calendar.isTishaBav -> "TB"
                calendar.isTaanis -> "FAST"
                calendar.isChanukah -> (if (rc) "RC+" else "") + "CH${calendar.dayOfChanukah}"
                rc -> "RC"
                calendar.isPurim -> "PURIM"
                cholHamoed && month == JewishDate.NISSAN -> "PES${pesachReading()}"
                cholHamoed -> "SUK" + sukkotAliyot().joinToString("")
                dayOfWeek == 2 || dayOfWeek == 5 -> "P${parasha()}"
                else -> null
            }
        }

    private val cholHamoed: Boolean get() = calendar.isCholHamoed || calendar.isHoshanaRabba

    /**
     * Chol HaMoed Pesach, in order: שור או כשב (in Israel only), קדש לי, אם כסף, פסל לך, במדבר סיני.
     * When Shabbat falls during Chol HaMoed it reads פסל לך (as ראה אתה), and the weekdays read the rest in order.
     */
    private fun pesachReading(): Int {
        val first = if (inIsrael) 16 else 17
        val days = (first..20).map { date.plusDays((it - day).toLong()) }
        val shabbat = days.any { it.dayOfWeek == java.time.DayOfWeek.SATURDAY }
        val readings = (if (inIsrael) 1..5 else 2..5).filterNot { shabbat && it == 4 }
        val weekdays = days.filter { it.dayOfWeek != java.time.DayOfWeek.SATURDAY }
        return readings[weekdays.indexOf(date)]
    }

    /**
     * Chol HaMoed Sukkot: the day of Sukkot whose sacrifice the kohen, levi, third and fourth read.
     * In Israel all four read the day's; outside Israel also the day in doubt.
     */
    private fun sukkotAliyot(): List<Int> {
        val n = day - 14
        return when {
            inIsrael -> listOf(n, n, n, n)
            calendar.isHoshanaRabba -> listOf(5, 6, 7, 6)
            else -> listOf(n - 1, n, n + 1, n - 1)
        }
    }

    /**
     * The parasha read on Monday and Thursday: the next one in the yearly cycle, in Torah order (1..54).
     * That is the coming Shabbat's, except in Tishrei before Simchat Torah, when the next one is וזאת הברכה.
     */
    private fun parasha(): Int {
        val parsha = calendar.upcomingParshah
        if (month == JewishDate.TISHREI && day < 23 && parsha.name == "BERESHIS") return 54
        return COMBINED[parsha.name] ?: parsha.ordinal
    }

    /** The Hoshana said on a weekday of Chol HaMoed, 1..6 as in the text, by the weekday of the first day of Sukkot. */
    private fun hoshana(): Int? {
        val firstDay = jewishCalendar(date.minusDays((day - 15).toLong())).dayOfWeek
        return HOSHANOT[firstDay]?.getOrNull(day - 15)?.takeIf { it > 0 }
    }

    /** 14 and 15 Adar (Adar II in a leap year): no Lamnatzeach in either place. */
    private val isPurimDay: Boolean
        get() {
            val purimMonth = if (calendar.isJewishLeapYear) JewishDate.ADAR_II else JewishDate.ADAR
            return month == purimMonth && (day == 14 || day == 15)
        }

    /** Whether an item or part with this condition is said today. */
    fun isOn(cond: String?): Boolean = cond == null || cond.split('&').all { term ->
        if (term.startsWith("!")) term.substring(1) !in flags else term in flags
    }

    /** The label shown next to a part said only on some days, or null for ordinary text. */
    fun label(cond: String?): String? = cond?.split('&')?.firstOrNull { !it.startsWith("!") }?.let { LABELS[it] ?: labelFor(it) }

    /** Short lines about today for the home screen; [alone]: without what is said only with a minyan. */
    fun notes(alone: Boolean = false): List<String> = buildList {
        if (service.isBlessing) {
            val additions = when (service) {
                Service.BIRKAT_HAMAZON -> listOfNotNull(
                    "רצה".takeIf { "SHABBAT" in flags },
                    "יעלה ויבוא".takeIf { "YAALEH_MEAL" in flags },
                    "על הניסים".takeIf { "ALHANISSIM" in flags },
                )
                Service.MEEIN_SHALOSH -> listOfNotNull(
                    "ורצה".takeIf { "SHABBAT" in flags },
                    "וזכרנו".takeIf { "RC" in flags || "ROSH_HASHANA" in flags },
                    "ושמחנו".takeIf { "MOADIM" in flags },
                )
                else -> emptyList()
            }
            if (additions.isNotEmpty()) add("היום מוסיפים: " + additions.joinToString(", "))
            return@buildList
        }
        if (isShabbatOrYomTov) {
            add("שבת או יום טוב: האפליקציה כוללת רק את תפילות החול")
            return@buildList
        }
        if ("RC" in flags) add(
            if (service == Service.SHACHARIT) "ראש חודש: יעלה ויבוא, הלל ומוסף" else "ראש חודש: יעלה ויבוא",
        )
        if ("PESACH" in flags || "SUKKOT" in flags) add(
            when {
                service != Service.SHACHARIT -> "חול המועד: יעלה ויבוא"
                "HOSHANA_RABBA" in flags -> "הושענא רבה: יעלה ויבוא, הלל, הושענות ומוסף"
                "HOSHANOT" in flags -> "חול המועד: יעלה ויבוא, הלל, הושענות ומוסף"
                else -> "חול המועד: יעלה ויבוא, הלל ומוסף"
            },
        )
        if ("CHANUKAH" in flags) add(if (service == Service.SHACHARIT) "חנוכה: על הניסים והלל שלם" else "חנוכה: על הניסים")
        if ("PURIM" in flags) add("פורים: על הניסים")
        if ("TISHA_BAV" in flags) add("תשעה באב")
        else if ("FAST" in flags) add("תענית ציבור: עננו")
        if ("AYT" in flags) add("עשרת ימי תשובה")
        if ("HAVDALAH" in flags) add("מוצאי שבת: אתה חוננתנו")
        if ("OMER" in flags) add("ספירת העומר: היום ${calendar.dayOfOmer} לעומר")
        if (service != Service.ARVIT && "TACHANUN" !in flags) add("אין אומרים תחנון: $skipReason")
        if (service == Service.SHACHARIT && "MON_THU" in flags && "TACHANUN" in flags) add(if (alone) "שני וחמישי: והוא רחום" else "שני וחמישי: והוא רחום וקריאת התורה")
    }

    /**
     * Why what is said on an ordinary weekday (Tachanun, למנצח, מזמור לתודה) is left out today,
     * for example "ראש חודש", or at Mincha "ערב שבת".
     */
    val skipReason: String by lazy {
        val reason = when {
            service != Service.MINCHA || !rules.isTachanunRecitedShacharis(calendar) -> reasonOf(calendar)
            dayOfWeek == 6 -> "ערב שבת"
            else -> reasonOf(jewishCalendar(date.plusDays(1)))?.let { "ערב $it" }
        }
        reason ?: "יום שאין אומרים בו תחנון"
    }

    /** The name of a day on which Tachanun is not said, or null when it has none. */
    private fun reasonOf(c: JewishCalendar): String? {
        val month = c.jewishMonth
        val day = c.jewishDayOfMonth
        return when {
            c.dayOfWeek == 7 -> "שבת"
            c.isRoshChodesh && c.isChanukah -> "ראש חודש וחנוכה"
            c.isRoshChodesh -> "ראש חודש"
            c.isChanukah -> "חנוכה"
            c.yomTovIndex in NAMED_DAYS -> NAMED_DAYS[c.yomTovIndex]
            c.isIsruChag -> "אסרו חג"
            month == JewishDate.NISSAN -> "חודש ניסן"
            month == JewishDate.TISHREI && day in 11..14 -> "בין יום כיפור לסוכות"
            month == JewishDate.SIVAN && day < 14 -> if (inIsrael) "מראש חודש סיוון עד י״ב בו" else "מראש חודש סיוון עד י״ג בו"
            else -> null
        }
    }

    /** For example "יום שלישי, כ״ז כסלו תשפ״ז". */
    fun hebrewDate(): String = formatHebrewDate(calendar)

    companion object {
        val LABELS = mapOf(
            "AYT" to "עשרת ימי תשובה",
            "MASHIV" to "חורף",
            "MORID_TAL" to "קיץ",
            "TAL_UMATAR" to "ימות הגשמים",
            "BERACHA" to "ימות החמה",
            "RC" to "ראש חודש",
            "YAALEH" to "ראש חודש וחול המועד",
            "PESACH" to "חול המועד פסח",
            "SUKKOT" to "חול המועד סוכות",
            "CHANUKAH" to "חנוכה",
            "PURIM" to "פורים",
            "ALHANISSIM" to "חנוכה ופורים",
            "FAST" to "תענית ציבור",
            "TISHA_BAV" to "תשעה באב",
            "TACHANUN" to "ימים שאומרים בהם תחנון",
            "AVINU_MALKEINU" to "עשרת ימי תשובה ותעניות",
            "MON_THU" to "שני וחמישי",
            "TORAH" to "ימי קריאת התורה",
            "HALLEL" to "הלל",
            "HALLEL_SHALEM" to "הלל שלם",
            "MUSSAF" to "ראש חודש וחול המועד",
            "CHOL_HAMOED" to "חול המועד",
            "HOSHANOT" to "הושענות",
            "HOSHANA_RABBA" to "הושענא רבה",
            "DIASPORA" to "חוץ לארץ",
            "ELUL" to "מאלול עד הושענא רבה",
            "OMER" to "ספירת העומר",
            "MOTZASH" to "מוצאי שבת",
            "HAVDALAH" to "מוצאי שבת ויום טוב",
            "MIZMOR_LETODA" to "מזמור לתודה",
            "LAMNATZEACH" to "למנצח",
            // The blessings.
            "SHABBAT" to "שבת",
            "YOM_TOV" to "יום טוב",
            "NO_TACHANUN" to "שבת, חג וימים שאין אומרים בהם תחנון",
            "ROSH_HASHANA" to "ראש השנה",
            "CHAG_PESACH" to "פסח",
            "SHAVUOT" to "שבועות",
            "CHAG_SUKKOT" to "סוכות",
            "SHEMINI_ATZERET" to "שמיני עצרת",
            "MOADIM" to "חגים וחול המועד",
            "YAALEH_MEAL" to "ראש חודש, חגים וחול המועד",
            "FORGOT" to "שבת, ראש חודש ויום טוב",
            "MIGDOL" to "ימים שיש בהם מוסף",
            "MIGDOL_EM" to "ימים שיש בהם מוסף, מוצאי שבת ופורים",
            "OVER_MEZONOT" to "על מזונות",
            "OVER_WINE" to "על היין",
            "OVER_FRUIT" to "על פירות משבעת המינים",
            "OVER_BOTH" to "על מזונות ויין",
        )

        /** Days with a name of their own on which Tachanun is not said, by [JewishCalendar.getYomTovIndex]. */
        private val NAMED_DAYS = mapOf(
            JewishCalendar.EREV_PESACH to "ערב פסח",
            JewishCalendar.PESACH to "פסח",
            JewishCalendar.CHOL_HAMOED_PESACH to "חול המועד פסח",
            JewishCalendar.PESACH_SHENI to "פסח שני",
            JewishCalendar.LAG_BAOMER to "ל״ג בעומר",
            JewishCalendar.EREV_SHAVUOS to "ערב שבועות",
            JewishCalendar.SHAVUOS to "שבועות",
            JewishCalendar.TISHA_BEAV to "תשעה באב",
            JewishCalendar.TU_BEAV to "ט״ו באב",
            JewishCalendar.EREV_ROSH_HASHANA to "ערב ראש השנה",
            JewishCalendar.ROSH_HASHANA to "ראש השנה",
            JewishCalendar.EREV_YOM_KIPPUR to "ערב יום כיפור",
            JewishCalendar.YOM_KIPPUR to "יום כיפור",
            JewishCalendar.EREV_SUCCOS to "ערב סוכות",
            JewishCalendar.SUCCOS to "סוכות",
            JewishCalendar.CHOL_HAMOED_SUCCOS to "חול המועד סוכות",
            JewishCalendar.HOSHANA_RABBA to "הושענא רבה",
            JewishCalendar.SHEMINI_ATZERES to "שמיני עצרת",
            JewishCalendar.SIMCHAS_TORAH to "שמחת תורה",
            JewishCalendar.TU_BESHVAT to "ט״ו בשבט",
            JewishCalendar.PURIM to "פורים",
            JewishCalendar.SHUSHAN_PURIM to "שושן פורים",
            JewishCalendar.PURIM_KATAN to "פורים קטן",
            JewishCalendar.SHUSHAN_PURIM_KATAN to "שושן פורים קטן",
        )

        private val DAY_NAMES = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי")

        /** On Monday and Thursday before a double parasha, the first of the two is read. */
        private val COMBINED = mapOf(
            "VAYAKHEL_PEKUDEI" to 22, "TAZRIA_METZORA" to 27, "ACHREI_MOS_KEDOSHIM" to 29, "BEHAR_BECHUKOSAI" to 32,
            "CHUKAS_BALAK" to 39, "MATOS_MASEI" to 42, "NITZAVIM_VAYEILECH" to 51,
        )

        /**
         * The Hoshana of each day from 15 to 20 Tishrei, by the weekday of 15 Tishrei (Torat Emet's
         * "סדר הושענות"): 1 למען אמתך, 2 אבן שתיה, 3 אום אני חומה, 4 אדון המושיע, 5 אערוך שועי,
         * 6 אל למושעות, 0 אום נצורה on Shabbat.
         */
        private val HOSHANOT = mapOf(
            2 to listOf(1, 2, 5, 3, 6, 0),
            3 to listOf(1, 2, 5, 6, 0, 4),
            5 to listOf(1, 2, 0, 5, 6, 4),
            7 to listOf(0, 1, 5, 2, 6, 4),
        )

        private fun labelFor(flag: String): String? = when {
            flag.startsWith("DOW") -> flag.removePrefix("DOW").toIntOrNull()?.let { "יום ${DAY_NAMES[it - 1]}" }
            flag.startsWith("OMER") -> flag.removePrefix("OMER").toIntOrNull()?.let { "יום $it לעומר" }
            else -> null
        }

        /** Every condition identifier the rules know, for checking the text file. */
        fun isKnownFlag(flag: String): Boolean =
            flag in LABELS || labelFor(flag) != null || INTERNAL_FLAG.matches(flag)

        /** Flags of text shown only on its own day, so they need no label. */
        private val INTERNAL_FLAG = Regex("R_(P([1-9]|[1-4][0-9]|5[0-4])|RC|CH[1-8]|PURIM|FAST|TB|PES[1-5]|SUKI(1[6-9]|2[01])|SUKD(1[7-9]|2[01]))|HOSH[1-6]|SKORBAN[2-7]")

        /**
         * Arvit from midday on is the evening prayer of the next Hebrew day; after midnight
         * it still belongs to the day that began the evening before, which is today's date.
         */
        fun prayerDate(service: Service, today: LocalDate, time: LocalTime): LocalDate =
            if (service == Service.ARVIT && time >= LocalTime.NOON) today.plusDays(1) else today

        /** The Hebrew day at [now]: from sunset on, the next one, as in a printed calendar. */
        fun hebrewDay(now: java.time.ZonedDateTime, sunset: java.time.ZonedDateTime?): LocalDate =
            if (sunset != null && !now.isBefore(sunset)) now.toLocalDate().plusDays(1) else now.toLocalDate()

        /** "יום שלישי, כ״ח כסלו תשפ״ז", or after sunset "ליל רביעי, כ״ט כסלו תשפ״ז". */
        fun hebrewDateAt(now: java.time.ZonedDateTime, sunset: java.time.ZonedDateTime?, inIsrael: Boolean): String {
            val day = hebrewDay(now, sunset)
            val text = DayRules(day, Service.SHACHARIT, inIsrael).hebrewDate()
            return if (day == now.toLocalDate()) text else "ליל " + text.removePrefix("יום ")
        }

        fun formatHebrewDate(calendar: JewishCalendar): String {
            val f = HebrewDateFormatter().apply {
                setHebrewFormat(true)
                setUseGershGershayim(true)
            }
            return "יום ${f.formatDayOfWeek(calendar)}, ${f.format(calendar)}"
        }
    }
}
