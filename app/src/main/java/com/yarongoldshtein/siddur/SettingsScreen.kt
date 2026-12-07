package com.yarongoldshtein.siddur

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(store: SettingsStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val s by store.settings.collectAsState()
    var choosePlace by remember { mutableStateOf(false) }

    Scaffold(topBar = { BackTopBar("הגדרות", onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionTitle("נוסח")
            RadioRows(Nusach.entries, s.nusach, { it.label }) { v -> store.update { it.copy(nusach = v) } }
            SectionTitle("טקסט")
            Text("גודל הטקסט", Modifier.padding(horizontal = 16.dp))
            Slider(
                value = s.textScale,
                onValueChange = { v -> store.update { it.copy(textScale = v) } },
                valueRange = 0.7f..2.2f,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                SAMPLE_TEXT,
                Modifier.padding(horizontal = 16.dp),
                fontSize = (20 * s.textScale).sp,
                fontFamily = if (s.font == TextFont.SERIF) FontFamily.Serif else FontFamily.SansSerif,
            )
            SwitchRow(
                "צנזור השם",
                s.censorName,
                subtitle = "שמות הקודש כמו בסידורים רבים: ה׳, אלוקים, קל, קה, אדו-ני, שד-י",
            ) { v -> store.update { it.copy(censorName = v) } }
            SectionTitle("גופן")
            RadioRows(TextFont.entries, s.font, { it.label }) { v -> store.update { it.copy(font = v) } }
            SectionTitle("ערכת צבעים")
            RadioRows(ThemeMode.entries, s.theme, { it.label }) { v -> store.update { it.copy(theme = v) } }
            SwitchRow("המסך נשאר דולק בזמן התפילה", s.keepScreenOn) { v -> store.update { it.copy(keepScreenOn = v) } }

            SectionTitle("תוספות לפי היום")
            SwitchRow(
                "להציג רק את מה שאומרים היום",
                s.autoInsertions,
                subtitle = if (s.autoInsertions) "למשל יעלה ויבוא מופיע רק בראש חודש" else "כל התוספות מוצגות, ומה שלא אומרים היום מעומעם",
            ) { v -> store.update { it.copy(autoInsertions = v) } }
            SwitchRow("הלכות והערות", s.showNotes, subtitle = "הסברים והלכות מתוך הסידור, באותיות קטנות") { v -> store.update { it.copy(showNotes = v) } }
            SwitchRow("בארץ ישראל", s.inIsrael, subtitle = "משפיע על ותן טל ומטר, על הלל ועל ימי חג") { v -> store.update { it.copy(inIsrael = v) } }
            SectionTitle("ברכות השחר")
            RadioRows(Gender.entries, s.gender, { if (it == Gender.MALE) "מתפלל (שלא עשני אשה)" else "מתפללת (שעשני כרצונו)" }) { v ->
                store.update { it.copy(gender = v) }
            }

            SectionTitle("זמני היום")
            Text(
                "מיקום: ${s.place.name}${if (s.place.approximate) " (מיקום מקורב)" else ""}",
                Modifier.fillMaxWidth().clickable { choosePlace = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                color = MaterialTheme.colorScheme.primary,
            )
            Text("עלות השחר וזמני המג\"א", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            RadioRows(DawnMethod.entries, s.dawn, { it.label }) { v -> store.update { it.copy(dawn = v) } }
            Text("צאת הכוכבים", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            RadioRows(NightMethod.entries, s.night, { it.label }) { v -> store.update { it.copy(night = v) } }

            SectionTitle("מקורות")
            Siddur.get(context, s.nusach).sources.forEach { source ->
                Column(Modifier.fillMaxWidth().clickable { openLink(context, source.url) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("${source.title} – ${source.parts}")
                    Text(if (source.license.startsWith("CC")) "רישיון ${source.license}, דרך Sefaria" else "${source.license}, דרך Sefaria", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.fillMaxWidth().clickable { openLink(context, "https://kosherjava.com") }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("זמני היום ולוח השנה: KosherJava Zmanim")
                Text("רישיון LGPL 2.1", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.fillMaxWidth().clickable { openLink(context, "https://www.openstreetmap.org/copyright") }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("רשימת היישובים: OpenStreetMap")
                Text("© OpenStreetMap contributors, רישיון ODbL", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "יש לבדוק את הזמנים מול לוח מוסמך לפני שסומכים עליהם להלכה.",
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (choosePlace) PlaceDialog(store, onDismiss = { choosePlace = false })
}

/** The text-size sample: words from the siddur without the Divine Name. */
const val SAMPLE_TEXT = "מוֹדֶה אֲנִי לְפָנֶיךָ"

/** Opens http(s) links in the browser; anything else is ignored. */
fun openLink(context: android.content.Context, url: String) {
    val uri = Uri.parse(url)
    if (uri.scheme != "https" && uri.scheme != "http") return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
    }
}
