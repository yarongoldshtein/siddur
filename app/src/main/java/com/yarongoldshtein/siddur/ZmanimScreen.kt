package com.yarongoldshtein.siddur

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

@Composable
fun ZmanimScreen(store: SettingsStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by store.settings.collectAsState()
    val place = settings.place
    val now = rememberNow(place.zone)
    var dateText by rememberSaveable { mutableStateOf<String?>(null) }
    val date = dateText?.let(LocalDate::parse) ?: now.toLocalDate()
    val zmanim = remember(place, date, settings.dawn, settings.night) { DayZmanim(place, date, settings.dawn, settings.night) }
    val hebrew = remember(date, settings.inIsrael) { DayRules(date, Service.SHACHARIT, settings.inIsrael).hebrewDate() }
    val isToday = date == now.toLocalDate()
    val next = if (isToday) zmanim.list.firstOrNull { it.time?.isAfter(now) == true } else null
    var choosePlace by remember { mutableStateOf(false) }

    Scaffold(topBar = { BackTopBar("זמני היום", onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { dateText = date.minusDays(1).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "יום קודם")
                }
                Column(
                    Modifier
                        .weight(1f)
                        .clickable {
                            DatePickerDialog(context, { _, y, m, d -> dateText = LocalDate.of(y, m + 1, d).toString() }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(hebrew, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(date.format(CIVIL_DATE) + if (isToday) " · היום" else "", style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = { dateText = date.plusDays(1).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "יום הבא")
                }
            }
            Row(
                Modifier.fillMaxWidth().clickable { choosePlace = true }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(place.name + if (place.approximate) " (מיקום מקורב)" else "", modifier = Modifier.weight(1f))
                Text("שינוי", color = MaterialTheme.colorScheme.primary)
            }
            if (!isToday) {
                TextButton(onClick = { dateText = null }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("חזרה להיום") }
            }
            HorizontalDivider()
            LazyColumn(Modifier.fillMaxSize()) {
                items(zmanim.list) { zman ->
                    ZmanRow(zman, isNext = zman === next, now = now)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                item {
                    Text(
                        "לפי זריחה ושקיעה בגובה פני הים. עלות השחר: ${settings.dawn.label}. צאת הכוכבים: ${settings.night.label}. " +
                            "שעות זמניות לפי הגר\"א מהנץ עד השקיעה, ולפי המג\"א מעלות השחר עד צאת הכוכבים. אפשר לשנות בהגדרות.",
                        Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (choosePlace) PlaceDialog(store, onDismiss = { choosePlace = false })
}

@Composable
private fun ZmanRow(zman: Zman, isNext: Boolean, now: ZonedDateTime) {
    val bg = if (isNext) MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
    Row(
        Modifier.fillMaxWidth().background(bg).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(zman.name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (isNext) FontWeight.Bold else null)
            zman.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (isNext && zman.time != null) Text(countdown(now, zman.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Text(zman.time.fmt(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** "בעוד 42 דקות" or "בעוד 2:05 שעות". */
fun countdown(now: ZonedDateTime, time: ZonedDateTime): String {
    val minutes = Duration.between(now, time).toMinutes().coerceAtLeast(0) + 1
    return when {
        minutes < 60 -> if (minutes == 1L) "בעוד דקה" else "בעוד $minutes דקות"
        else -> "בעוד %d:%02d שעות".format(minutes / 60, minutes % 60)
    }
}

/** Choose a city, or use the phone's approximate location. */
@Composable
fun PlaceDialog(store: SettingsStore, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val settings by store.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }

    fun useLocation() {
        scope.launch {
            val fix = approximateLocation(context)
            if (fix == null) {
                message = "לא הצלחתי לקבל מיקום. אפשר לבחור עיר."
            } else {
                store.update { it.copy(useLocation = true, lastLatitude = fix.first, lastLongitude = fix.second) }
                onDismiss()
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) useLocation() else message = "בלי הרשאת מיקום הזמנים מחושבים לפי העיר שבחרת."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגירה") } },
        title = { Text("מיקום לחישוב הזמנים") },
        text = {
            LazyColumn {
                item {
                    Text(
                        "המיקום שלי (מקורב)",
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (hasLocationPermission(context)) useLocation()
                                else permission.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                            }
                            .padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = if (settings.useLocation) FontWeight.Bold else null,
                    )
                    message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    HorizontalDivider()
                }
                items(CITIES.size) { i ->
                    val selected = !settings.useLocation && settings.cityIndex == i
                    Text(
                        CITIES[i].name,
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                store.update { it.copy(useLocation = false, cityIndex = i) }
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        fontWeight = if (selected) FontWeight.Bold else null,
                    )
                }
            }
        },
    )
}
