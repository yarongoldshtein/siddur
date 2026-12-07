package com.yarongoldshtein.siddur

import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

/** The real text files, read straight from the assets folder. */
private val siddurim = mutableMapOf<Nusach, Siddur>()

fun siddur(nusach: Nusach): Siddur = siddurim.getOrPut(nusach) { Siddur.parse(File("src/main/assets/${nusach.asset}").readText()) }

/** Nusach Sefard, which most tests check. */
val SIDDUR: Siddur get() = siddur(Nusach.SEFARD)

/** The civil date of a Hebrew date. */
fun hebrew(year: Int, month: Int, day: Int): LocalDate = JewishDate(year, month, day).localDate

/** The first date from [from] on that falls on [day]. */
fun next(from: LocalDate, day: DayOfWeek): LocalDate = generateSequence(from) { it.plusDays(1) }.first { it.dayOfWeek == day }

fun content(
    service: Service,
    date: LocalDate,
    auto: Boolean = true,
    notes: Boolean = false,
    jerusalem: Boolean = false,
    gender: Gender = Gender.MALE,
    nusach: Nusach = Nusach.SEFARD,
    inIsrael: Boolean = true,
) = PrayerContent(siddur(nusach).service(service), DayRules(date, service, inIsrael = inIsrael, jerusalem = jerusalem, gender = gender), auto, notes)

fun PrayerContent.texts(): List<String> = rows.filterIsInstance<Row.Text>().map { plainText(it.item.text) }
fun PrayerContent.titles(): List<String> = rows.filterIsInstance<Row.PartTitle>().map { it.title }

/** Removes vowel points and cantillation so tests can search plain words. */
fun bare(s: String): String = s.replace(Regex("[\\u0591-\\u05C7]"), "")
fun PrayerContent.has(words: String): Boolean = texts().any { bare(it).contains(words) }
fun PrayerContent.count(words: String): Int = texts().count { bare(it).contains(words) }
