package com.yarongoldshtein.siddur

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun PrayerScreen(store: SettingsStore, service: Service, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by store.settings.collectAsState()
    val place = settings.place
    var chosenDate by rememberSaveable { mutableStateOf<String?>(null) }
    val date = chosenDate?.let(LocalDate::parse) ?: if (service.isBlessing) {
        // A blessing belongs to the Hebrew day: from sunset on, the next one.
        val now = java.time.ZonedDateTime.now(place.zone)
        DayRules.hebrewDay(now, DayZmanim(place, now.toLocalDate()).sunset)
    } else {
        DayRules.prayerDate(service, LocalDate.now(place.zone), LocalTime.now(place.zone))
    }
    val rules = remember(date, service, settings.inIsrael, place) {
        DayRules(date, service, settings.inIsrael, place.isJerusalem)
    }
    val nusach = settings.nusach
    val text = remember(nusach) { Siddur.get(context, nusach).service(service) }
    val content = remember(rules, settings.autoInsertions, settings.showNotes, settings.censorName, settings.alone) {
        PrayerContent(text, rules, settings.autoInsertions, settings.showNotes, settings.censorName, settings.alone)
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showToc by remember { mutableStateOf(false) }

    // Keep the screen on while praying, if chosen.
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    // Back to where the user stopped in the last 3 hours, then remember the position as they read.
    LaunchedEffect(content) {
        store.position(nusach, service)?.let { (ordinal, offset) -> listState.scrollToItem(content.rowFor(ordinal), offset) }
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .debounce(500)
            .collect { (index, offset) -> content.rows.getOrNull(index)?.let { store.savePosition(nusach, service, it.ordinal, offset) } }
    }

    Scaffold(
        topBar = {
            BackTopBar(service.title, onBack) {
                TextButton(onClick = { store.update { it.copy(textScale = (it.textScale - 0.1f).coerceAtLeast(0.7f)) } }) { Text("א-") }
                TextButton(onClick = { store.update { it.copy(textScale = (it.textScale + 0.1f).coerceAtMost(2.2f)) } }) { Text("א+") }
                IconButton(onClick = {
                    DatePickerDialog(context, { _, y, m, d -> chosenDate = LocalDate.of(y, m + 1, d).toString() }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                }) { Icon(Icons.Filled.DateRange, contentDescription = "תאריך אחר") }
                IconButton(onClick = { showToc = true }) { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "תוכן") }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            DayHeader(rules, settings.alone, isChosen = chosenDate != null, onToday = { chosenDate = null })
            HorizontalDivider()
            val prayerStyle = TextStyle(
                fontFamily = if (settings.font == TextFont.SERIF) FontFamily.Serif else FontFamily.SansSerif,
                fontSize = (20 * settings.textScale).sp,
                lineHeight = (20 * settings.textScale * 1.6f).sp,
                textAlign = TextAlign.Justify,
            )
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(content.rows, key = { _, row -> row.ordinal }) { _, row ->
                    when (row) {
                        is Row.PartTitle -> PartTitleRow(row, settings.textScale)
                        is Row.Text -> TextRow(row, prayerStyle, settings.textScale)
                        is Row.Skipped -> SkippedRow(row, settings.textScale)
                    }
                }
                item { Box(Modifier.height(96.dp)) }
            }
        }
    }

    if (showToc) {
        ModalBottomSheet(onDismissRequest = { showToc = false }) {
            LazyColumn(Modifier.padding(bottom = 24.dp)) {
                itemsIndexed(content.toc) { _, entry ->
                    Text(
                        entry.title,
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                showToc = false
                                scope.launch { listState.scrollToItem(entry.row) }
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun DayHeader(rules: DayRules, alone: Boolean, isChosen: Boolean, onToday: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(rules.hebrewDate(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (isChosen) Text("להיום", color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable(onClick = onToday))
        }
        rules.notes(alone).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun PartTitleRow(row: Row.PartTitle, scale: Float) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 6.dp)) {
        Text(
            row.title,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = (22 * scale).sp),
            color = if (row.on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
        )
        if (row.label != null) Badge(if (row.on) row.label else "${row.label} · לא היום", row.on)
        HorizontalDivider(Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun TextRow(row: Row.Text, prayerStyle: TextStyle, scale: Float) {
    val item = row.item
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val alpha = if (row.on) 1f else 0.45f
    // A blessing gets a little air around it, so one ends clearly before the next one or its heading.
    val air = if (item.isPrayer) 8.dp else 4.dp
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 16.dp, end = 16.dp, top = if (row.gap) 20.dp else air, bottom = air)) {
        // A gold bar marks text that is only said on some days.
        if (row.label != null) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.secondary.copy(alpha = alpha)))
            Box(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            if (row.label != null && (item.isPrayer || !row.on)) Badge(if (row.on) row.label else "${row.label} · לא היום", row.on)
            when {
                item.isHeading -> Text(
                    item.text,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = (17 * scale).sp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                item.isPrayer -> Text(
                    styledText(item.text, muted),
                    style = prayerStyle,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                )
                else -> Text(
                    item.text,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = ((if (item.isNote) 13 else 15) * scale).sp),
                    color = muted.copy(alpha = alpha),
                )
            }
        }
    }
}

/** One small grey line where a passage said on most weekdays is left out today, and why. */
@Composable
private fun SkippedRow(row: Row.Skipped, scale: Float) {
    Text(
        row.text,
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = (14 * scale).sp, fontStyle = FontStyle.Italic),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Badge(text: String, on: Boolean) {
    Text(
        text,
        Modifier
            .padding(vertical = 2.dp)
            .background(
                if (on) MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f) else Color.Transparent,
                RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 6.dp, vertical = 1.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
