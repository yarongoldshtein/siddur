package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import com.kosherjava.zmanim.hebrewcalendar.TefilaRules
import java.time.LocalDate
import java.time.LocalTime

enum class Gender { MALE, FEMALE }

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
    val gender: Gender = Gender.MALE,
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
        val cholHamoed = calendar.isCholHamoed
        if (rc) add("RC")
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
        }
        if (tachanun) add("TACHANUN")
        if ((ayt || fast) && tachanun) add("AVINU_MALKEINU")

        val monThu = dayOfWeek == 2 || dayOfWeek == 5
        if (monThu) add("MON_THU")
        if (service == Service.SHACHARIT && (monThu || rc || chanukah || purim || fast || cholHamoed)) add("TORAH")
        if (service == Service.SHACHARIT && rules.isHallelRecited(calendar)) {
            add("HALLEL")
            if (rules.isHallelShalemRecited(calendar)) add("HALLEL_SHALEM")
        }
        if (service == Service.SHACHARIT && rc) add("MUSSAF")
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
        add(gender.name)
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

    /** Short lines about today for the home screen. */
    fun notes(): List<String> = buildList {
        if (isShabbatOrYomTov) {
            add("שבת או יום טוב: האפליקציה כוללת רק את תפילות החול")
            return@buildList
        }
        if ("RC" in flags) add(
            if (service == Service.SHACHARIT) "ראש חודש: יעלה ויבוא, הלל ומוסף" else "ראש חודש: יעלה ויבוא",
        )
        if ("PESACH" in flags || "SUKKOT" in flags) {
            add("חול המועד: יעלה ויבוא")
            if (service == Service.SHACHARIT) add("מוסף לחול המועד אינו כלול באפליקציה")
        }
        if ("CHANUKAH" in flags) add(if (service == Service.SHACHARIT) "חנוכה: על הניסים והלל שלם" else "חנוכה: על הניסים")
        if ("PURIM" in flags) add("פורים: על הניסים")
        if ("TISHA_BAV" in flags) add("תשעה באב")
        else if ("FAST" in flags) add("תענית ציבור: עננו")
        if ("AYT" in flags) add("עשרת ימי תשובה")
        if ("HAVDALAH" in flags) add("מוצאי שבת: אתה חוננתנו")
        if ("OMER" in flags) add("ספירת העומר: היום ${calendar.dayOfOmer} לעומר")
        if (service != Service.ARVIT && "TACHANUN" !in flags) add("אין אומרים תחנון")
        if (service == Service.SHACHARIT && "MON_THU" in flags && "TACHANUN" in flags) add("שני וחמישי: והוא רחום וקריאת התורה")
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
            "MUSSAF" to "ראש חודש",
            "ELUL" to "מאלול עד הושענא רבה",
            "OMER" to "ספירת העומר",
            "MOTZASH" to "מוצאי שבת",
            "HAVDALAH" to "מוצאי שבת ויום טוב",
            "MIZMOR_LETODA" to "מזמור לתודה",
            "LAMNATZEACH" to "למנצח",
            "MALE" to "גברים",
            "FEMALE" to "נשים",
            "MOURNER" to "בבית האבל",
        )

        private val DAY_NAMES = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי")

        private fun labelFor(flag: String): String? = when {
            flag.startsWith("DOW") -> flag.removePrefix("DOW").toIntOrNull()?.let { "יום ${DAY_NAMES[it - 1]}" }
            flag.startsWith("OMER") -> flag.removePrefix("OMER").toIntOrNull()?.let { "יום $it לעומר" }
            else -> null
        }

        /** Every condition identifier the rules know, for checking the text file. */
        fun isKnownFlag(flag: String): Boolean =
            flag in LABELS || labelFor(flag) != null || flag == "AVINU_MALKEINU"

        /**
         * Arvit from midday on is the evening prayer of the next Hebrew day; after midnight
         * it still belongs to the day that began the evening before, which is today's date.
         */
        fun prayerDate(service: Service, today: LocalDate, time: LocalTime): LocalDate =
            if (service == Service.ARVIT && time >= LocalTime.NOON) today.plusDays(1) else today

        fun formatHebrewDate(calendar: JewishCalendar): String {
            val f = HebrewDateFormatter().apply {
                setHebrewFormat(true)
                setUseGershGershayim(true)
            }
            return "יום ${f.formatDayOfWeek(calendar)}, ${f.format(calendar)}"
        }
    }
}
