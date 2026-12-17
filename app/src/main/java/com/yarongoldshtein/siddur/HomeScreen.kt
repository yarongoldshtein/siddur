package com.yarongoldshtein.siddur

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
val CIVIL_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d.M.yyyy")

/** The current time, updated every 30 seconds. */
@Composable
fun rememberNow(zone: java.time.ZoneId): ZonedDateTime {
    var now by remember(zone) { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(zone) {
        while (true) {
            delay(30_000)
            now = ZonedDateTime.now(zone)
        }
    }
    return now
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(store: SettingsStore, onPray: (Service) -> Unit, onBlessings: () -> Unit, onZmanim: () -> Unit, onSettings: () -> Unit) {
    val settings by store.settings.collectAsState()
    val place = settings.place
    val now = rememberNow(place.zone)
    val zmanim = remember(place, now.toLocalDate(), settings.dawn, settings.night) {
        DayZmanim(place, now.toLocalDate(), settings.dawn, settings.night)
    }
    val current = zmanim.serviceAt(now)
    val hebrewDate = DayRules.hebrewDateAt(now, zmanim.sunset, settings.inIsrael)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("סידור יומי", fontWeight = FontWeight.Bold) },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "הגדרות") } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(hebrewDate, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${now.format(CIVIL_DATE)} · ${place.name}${if (place.approximate) " (מיקום מקורב)" else ""}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SiddurArt(
                current,
                MaterialTheme.colorScheme.background,
                Modifier
                    .fillMaxWidth()
                    .height(170.dp),
            )
            Service.prayers.forEach { service ->
                val rules = remember(service, now.toLocalDate(), now.hour >= 12, settings.inIsrael, place) {
                    DayRules(DayRules.prayerDate(service, now.toLocalDate(), now.toLocalTime()), service, settings.inIsrael, place.isJerusalem)
                }
                ServiceCard(service, rules, zmanim, settings.shmaOpinion, settings.alone, isNow = service == current, onClick = { onPray(service) })
            }
            OutlinedButton(onClick = onBlessings, modifier = Modifier.fillMaxWidth()) { Text("ברכות") }
            OutlinedButton(onClick = onZmanim, modifier = Modifier.fillMaxWidth()) { Text("זמני היום") }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ServiceCard(service: Service, rules: DayRules, zmanim: DayZmanim, opinion: ShmaOpinion, alone: Boolean, isNow: Boolean, onClick: () -> Unit) {
    val colors = if (isNow) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
    } else {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    }
    Card(
        colors = colors,
        border = if (isNow) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(service.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (isNow) Text("עכשיו", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            }
            val times = when (service) {
                Service.SHACHARIT -> {
                    val (shma, tefila) = if (opinion == ShmaOpinion.GRA) zmanim.shmaGra to zmanim.tefilaGra
                        else zmanim.shmaMga to zmanim.tefilaMga
                    "סוף זמן ק\"ש ${shma.fmt()} · סוף זמן תפילה ${tefila.fmt()} (${opinion.short})"
                }
                Service.MINCHA -> "מנחה גדולה ${zmanim.minchaGedola.fmt()} · שקיעה ${zmanim.sunset.fmt()}"
                Service.ARVIT -> "צאת הכוכבים ${zmanim.tzeis.fmt()}"
                else -> ""
            }
            Text(times, style = MaterialTheme.typography.bodyMedium)
            rules.notes(alone).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

fun ZonedDateTime?.fmt(): String = this?.format(TIME) ?: "--:--"
