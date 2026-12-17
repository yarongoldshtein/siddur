package com.yarongoldshtein.siddur

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Welcome : Screen
    data object Home : Screen
    data class Prayer(val service: Service) : Screen
    data object Blessings : Screen
    data object Zmanim : Screen
    data object Settings : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SettingsStore.get(this)
        // The locality list names the phone's location ("ליד …"); about 70 KB, read once.
        Localities.load(this)
        setContent {
            val settings by store.settings.collectAsState()
            SiddurTheme(settings.theme) {
                // The app is in Hebrew, so lay it out right-to-left on any phone language.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(color = MaterialTheme.colorScheme.background) { App(store) }
                }
            }
        }
    }
}

@Composable
fun App(store: SettingsStore) {
    val context = LocalContext.current
    val stack = remember { mutableStateListOf<Screen>(if (store.settings.value.welcomeSeen) Screen.Home else Screen.Welcome) }
    fun go(screen: Screen) = stack.add(screen)
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    // With "my location" chosen, refresh the approximate location once per launch.
    LaunchedEffect(Unit) {
        if (store.settings.value.useLocation) {
            approximateLocation(context)?.let { (lat, lon) -> store.update { it.copy(lastLatitude = lat, lastLongitude = lon) } }
        }
    }

    BackHandler(enabled = stack.size > 1) { back() }

    when (val screen = stack.last()) {
        Screen.Welcome -> WelcomeScreen(store, onDone = {
            store.update { it.copy(welcomeSeen = true) }
            stack.clear()
            stack.add(Screen.Home)
        })
        Screen.Home -> HomeScreen(
            store,
            onPray = { go(Screen.Prayer(it)) },
            onBlessings = { go(Screen.Blessings) },
            onZmanim = { go(Screen.Zmanim) },
            onSettings = { go(Screen.Settings) },
        )
        Screen.Blessings -> BlessingsScreen(onPick = { go(Screen.Prayer(it)) }, onBack = ::back)
        is Screen.Prayer -> PrayerScreen(store, screen.service, onBack = ::back)
        Screen.Zmanim -> ZmanimScreen(store, onBack = ::back)
        Screen.Settings -> SettingsScreen(store, onBack = ::back)
    }
}

/**
 * First launch: asks for approximate location for the zmanim. Saying no is fine; the
 * app then uses a city, and the location can be turned on later from the zmanim screen.
 */
@Composable
fun WelcomeScreen(store: SettingsStore, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choosePlace by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            scope.launch {
                val fix = approximateLocation(context)
                store.update { it.copy(useLocation = true, lastLatitude = fix?.first, lastLongitude = fix?.second) }
                onDone()
            }
        } else {
            refused = true
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("ברוכים הבאים לסידור יומי", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SiddurArt(Service.SHACHARIT, MaterialTheme.colorScheme.background, Modifier.fillMaxWidth().height(180.dp))
        Text("שחרית, מנחה וערבית לימות החול. באיזה נוסח?")
        val nusach = store.settings.collectAsState().value.nusach
        Column { RadioRows(Nusach.entries, nusach, { it.label }) { v -> store.update { it.copy(nusach = v) } } }
        Text("הסידור מציג לבד את מה שאומרים היום: יעלה ויבוא, על הניסים, עננו, תחנון, הלל, ספירת העומר ועוד.")
        Text(
            "כדי לחשב את זמני היום לפי המקום שלך, האפליקציה מבקשת מיקום מקורב בלבד. " +
                "המיקום נשאר בטלפון ולא נשלח לשום מקום. אפשר גם לבחור מקום.",
        )
        if (refused) Text("בסדר. הזמנים יחושבו לפי ${store.settings.value.city.name}, ואפשר לשנות בכל זמן.", color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        if (!refused) {
            Button(onClick = { permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, modifier = Modifier.fillMaxWidth()) {
                Text("שימוש במיקום מקורב")
            }
        }
        OutlinedButton(onClick = { choosePlace = true }, modifier = Modifier.fillMaxWidth()) {
            Text("בחירת מקום (עכשיו: ${store.settings.collectAsState().value.city.name})")
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("להמשיך") }
    }
    if (choosePlace) PlaceDialog(store, onDismiss = { choosePlace = false })
}
