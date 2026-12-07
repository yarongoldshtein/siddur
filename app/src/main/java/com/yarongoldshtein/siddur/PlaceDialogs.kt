package com.yarongoldshtein.siddur

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Dialogs with a text field close only by their buttons or Back, so a stray tap doesn't lose what was typed. */
private val TEXT_DIALOG = DialogProperties(dismissOnClickOutside = false)

/** Choose a place, add one, or use the phone's approximate location. */
@Composable
fun PlaceDialog(store: SettingsStore, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val settings by store.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { Localities.load(context) }

    fun useLocation() {
        scope.launch {
            val fix = approximateLocation(context)
            if (fix == null) {
                message = "לא הצלחתי לקבל מיקום. אפשר לבחור מקום."
            } else {
                store.update { it.copy(useLocation = true, lastLatitude = fix.first, lastLongitude = fix.second) }
                onDismiss()
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) useLocation() else message = "בלי הרשאת מיקום הזמנים מחושבים לפי המקום שבחרת."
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
                items(settings.places, key = { it.name }) { place ->
                    val selected = !settings.useLocation && settings.city.name == place.name
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            place.name,
                            Modifier
                                .weight(1f)
                                .clickable {
                                    store.update { it.copy(useLocation = false, placeName = place.name) }
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp),
                            fontWeight = if (selected) FontWeight.Bold else null,
                        )
                        if (settings.isCustom(place.name)) {
                            IconButton(onClick = { toDelete = place.name }) {
                                Icon(Icons.Filled.Delete, contentDescription = "מחיקת ${place.name}")
                            }
                        }
                    }
                }
                item {
                    HorizontalDivider()
                    Text(
                        "+ הוספת מקום",
                        Modifier.fillMaxWidth().clickable { adding = true }.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
    )

    if (adding) AddPlaceDialog(store, onAdded = { adding = false; onDismiss() }, onCancel = { adding = false })
    toDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("למחוק את $name?") },
            text = { Text("המקום יימחק מרשימת המקומות.") },
            confirmButton = {
                TextButton(onClick = {
                    store.update { it.withoutPlace(name) }
                    toDelete = null
                }) { Text("מחיקה") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("ביטול") } },
        )
    }
}

/**
 * Adds a place: from the offline list of Israeli localities, the phone's current location,
 * or, where the phone has a geocoding service, an online search.
 */
@Composable
private fun AddPlaceDialog(store: SettingsStore, onAdded: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    val offline = remember(query) { Localities.search(query) }
    var online by remember { mutableStateOf<List<FoundPlace>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var here by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var abroad by remember { mutableStateOf<FoundPlace?>(null) }
    val canSearchOnline = remember { onlineSearchAvailable() }

    fun add(place: Place) {
        store.update { it.withPlace(place) }
        onAdded()
    }

    fun currentLocation() {
        scope.launch {
            val fix = approximateLocation(context)
            if (fix == null) message = "לא הצלחתי לקבל מיקום." else here = fix
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) currentLocation() else message = "אין הרשאת מיקום."
    }

    AlertDialog(
        onDismissRequest = onCancel,
        properties = TEXT_DIALOG,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text("ביטול") } },
        title = { Text("הוספת מקום") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; online = null },
                    label = { Text("שם היישוב") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    item {
                        Text(
                            "המיקום הנוכחי שלי",
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (hasLocationPermission(context)) currentLocation()
                                    else permission.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                                .padding(vertical = 10.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    if (query.isNotBlank()) {
                        item { HorizontalDivider() }
                        items(offline) { l ->
                            Text(l.name, Modifier.fillMaxWidth().clickable { add(l.toPlace()) }.padding(vertical = 10.dp))
                        }
                        if (offline.isEmpty()) item {
                            Text("לא נמצא ברשימת היישובים", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (canSearchOnline) {
                        item {
                            HorizontalDivider()
                            TextButton(
                                enabled = query.isNotBlank() && !searching,
                                onClick = {
                                    searching = true
                                    scope.launch {
                                        online = searchOnline(context, query.trim())
                                        searching = false
                                    }
                                },
                            ) { Text(if (searching) "מחפש…" else "חיפוש מקוון") }
                            Text(
                                "החיפוש המקוון שולח את מה שהקלדת לשירות המיקום של הטלפון (בדרך כלל של Google).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        online?.let { found ->
                            if (found.isEmpty()) item { Text("לא נמצאו תוצאות", Modifier.padding(vertical = 8.dp)) }
                            items(found) { f ->
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (f.inIsrael) add(Place(f.name, f.latitude, f.longitude, ISRAEL_ZONE)) else abroad = f
                                        }
                                        .padding(vertical = 8.dp),
                                ) {
                                    Text(f.name)
                                    if (f.detail.isNotEmpty()) Text(f.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
    )

    here?.let { (lat, lon) ->
        NamePlaceDialog(
            suggested = Localities.nearest(lat, lon)?.name ?: "המיקום שלי",
            onSave = { name -> add(Place(name, lat, lon, ZoneId.systemDefault())) },
            onCancel = { here = null },
        )
    }
    abroad?.let { f ->
        ZoneDialog(
            placeName = f.name,
            onChoose = { zone -> add(Place(f.name, f.latitude, f.longitude, zone)) },
            onCancel = { abroad = null },
        )
    }
}

@Composable
private fun NamePlaceDialog(suggested: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(suggested) }
    AlertDialog(
        onDismissRequest = onCancel,
        properties = TEXT_DIALOG,
        title = { Text("שם המקום") },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim()) }) { Text("שמירה") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("ביטול") } },
    )
}

/** The time zone of a place outside Israel; the phone's own zone first. */
@Composable
private fun ZoneDialog(placeName: String, onChoose: (ZoneId) -> Unit, onCancel: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf("") }
    val system = remember { ZoneId.systemDefault().id }
    val zones = remember { listOf(system) + ZoneId.getAvailableZoneIds().filter { '/' in it && it != system }.sorted() }
    val shown = remember(filter) { zones.filter { it.contains(filter.trim().replace(' ', '_'), ignoreCase = true) } }
    AlertDialog(
        onDismissRequest = onCancel,
        properties = TEXT_DIALOG,
        title = { Text("אזור הזמן של $placeName") },
        text = {
            Column {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    label = { Text("חיפוש (באנגלית, למשל New York)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(shown) { id ->
                        Text(
                            if (id == system) "$id (של הטלפון)" else id,
                            Modifier.fillMaxWidth().clickable { onChoose(ZoneId.of(id)) }.padding(vertical = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text("ביטול") } },
    )
}
